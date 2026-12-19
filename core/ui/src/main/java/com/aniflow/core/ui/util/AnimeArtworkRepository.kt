package com.aniflow.core.ui.util

import android.content.Context
import com.aniflow.core.common.util.AnimeTitleCleaner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Rich Anime Artwork & MyAnimeList/AniList metadata resolved on-demand:
 * 1. Exact ID lookup (MAL ID via Jikan v4 / AniList `idMal`, or AniList ID)
 * 2. Fast AniList GraphQL title search (high rate limit, HD extraLarge portrait posters)
 * 3. Paced Jikan v4 title fallback (handling 429 rate limits cleanly)
 * 4. Embedded image URL fallback parsed from Nyaa release descriptions
 *
 * Transient errors / 429 rate-limits are NEVER persisted to disk cache.
 */
data class AnimeArtworkMetadata(
    val queryKey: String,
    val malId: Int? = null,
    val title: String = "",
    val posterUrl: String? = null,
    val score: Double? = null,
    val episodes: Int? = null,
    val status: String? = null,
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val synopsis: String? = null,
    val malUrl: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("queryKey", queryKey)
        malId?.let { put("malId", it) }
        put("title", title)
        posterUrl?.let { put("posterUrl", it) }
        score?.let { put("score", it) }
        episodes?.let { put("episodes", it) }
        status?.let { put("status", it) }
        year?.let { put("year", it) }
        put("genres", JSONArray(genres))
        synopsis?.let { put("synopsis", it) }
        malUrl?.let { put("malUrl", it) }
    }

    companion object {
        fun fromJson(obj: JSONObject): AnimeArtworkMetadata {
            val genreList = buildList {
                val arr = obj.optJSONArray("genres")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val g = arr.optString(i).trim()
                        if (g.isNotEmpty()) add(g)
                    }
                }
            }
            return AnimeArtworkMetadata(
                queryKey = obj.optString("queryKey"),
                malId = if (obj.has("malId")) obj.optInt("malId") else null,
                title = obj.optString("title"),
                posterUrl = obj.optString("posterUrl").takeIf { it.isNotBlank() },
                score = if (obj.has("score")) obj.optDouble("score") else null,
                episodes = if (obj.has("episodes")) obj.optInt("episodes") else null,
                status = obj.optString("status").takeIf { it.isNotBlank() },
                year = if (obj.has("year")) obj.optInt("year") else null,
                genres = genreList,
                synopsis = obj.optString("synopsis").takeIf { it.isNotBlank() },
                malUrl = obj.optString("malUrl").takeIf { it.isNotBlank() }
            )
        }
    }
}

object AnimeArtworkRepository {

    private const val PREFS_NAME = "nyaaflow_artwork_cache_v2"
    private const val HIT_TTL_MS = 14L * 24 * 60 * 60 * 1000L
    private const val EMPTY_MEMORY_TTL_MS = 8L * 60 * 1000L
    private const val MAX_DISK_ENTRIES = 320

    private data class CacheEntry(
        val metadata: AnimeArtworkMetadata?,
        val fetchedAtMs: Long
    )

    private sealed interface FetchOutcome {
        data class Hit(val metadata: AnimeArtworkMetadata) : FetchOutcome
        data object DefinitiveEmpty : FetchOutcome
        data object TransientError : FetchOutcome
    }

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val memoryCache = ConcurrentHashMap<String, CacheEntry>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<AnimeArtworkMetadata?>>()
    private val semaphore = Semaphore(4)
    private val jikanMutex = Mutex()
    @Volatile
    private var lastJikanRequestAtMs = 0L

    suspend fun resolve(
        context: Context,
        rawTitle: String,
        descriptionHint: String? = null
    ): AnimeArtworkMetadata? {
        val malIdFromDesc = AnimeTitleCleaner.extractMalId(descriptionHint)
        val anilistIdFromDesc = AnimeTitleCleaner.extractAnilistId(descriptionHint)
        val cleanQuery = AnimeTitleCleaner.extractCleanAnimeQuery(rawTitle)
        val fallbackImage = AnimeTitleCleaner.extractFirstImageUrl(descriptionHint)

        val cacheKey = when {
            malIdFromDesc != null -> "mal:$malIdFromDesc"
            anilistIdFromDesc != null -> "al:$anilistIdFromDesc"
            cleanQuery.isNotBlank() -> "q:${cleanQuery.lowercase()}"
            else -> null
        }

        if (cacheKey == null) {
            return fallbackImage?.let {
                AnimeArtworkMetadata(queryKey = rawTitle.take(32), title = rawTitle, posterUrl = it)
            }
        }

        val now = System.currentTimeMillis()
        val memHit = memoryCache[cacheKey]
        if (memHit != null) {
            val ttl = if (memHit.metadata?.posterUrl != null) HIT_TTL_MS else EMPTY_MEMORY_TTL_MS
            if (now - memHit.fetchedAtMs < ttl) {
                return memHit.metadata ?: fallbackImage?.let {
                    AnimeArtworkMetadata(queryKey = cacheKey, title = cleanQuery, posterUrl = it)
                }
            }
        }

        val diskHit = readDiskCache(context, cacheKey, now)
        if (diskHit != null && diskHit.metadata?.posterUrl != null) {
            memoryCache[cacheKey] = diskHit
            return diskHit.metadata
        }

        val existingFlight = inFlight[cacheKey]
        if (existingFlight != null) {
            val res = existingFlight.await()
            return res ?: fallbackImage?.let {
                AnimeArtworkMetadata(queryKey = cacheKey, title = cleanQuery, posterUrl = it)
            }
        }

        val deferred = CompletableDeferred<AnimeArtworkMetadata?>()
        val prev = inFlight.putIfAbsent(cacheKey, deferred)
        if (prev != null) {
            val res = prev.await()
            return res ?: fallbackImage?.let {
                AnimeArtworkMetadata(queryKey = cacheKey, title = cleanQuery, posterUrl = it)
            }
        }

        return try {
            val outcome = withContext(Dispatchers.IO) {
                semaphore.withPermit {
                    resolveWithCascade(
                        cacheKey = cacheKey,
                        malId = malIdFromDesc,
                        anilistId = anilistIdFromDesc,
                        cleanQuery = cleanQuery
                    )
                }
            }
            val fetched = (outcome as? FetchOutcome.Hit)?.metadata
            val resolved = when {
                fetched?.posterUrl != null -> fetched
                fallbackImage != null -> (fetched ?: AnimeArtworkMetadata(queryKey = cacheKey, title = cleanQuery))
                    .copy(posterUrl = fallbackImage)
                else -> fetched
            }

            if (resolved?.posterUrl != null) {
                val entry = CacheEntry(resolved, System.currentTimeMillis())
                memoryCache[cacheKey] = entry
                writeDiskCache(context, cacheKey, entry)
            } else if (outcome is FetchOutcome.DefinitiveEmpty) {
                memoryCache[cacheKey] = CacheEntry(null, System.currentTimeMillis())
            }

            deferred.complete(resolved)
            resolved
        } catch (_: Throwable) {
            deferred.complete(null)
            fallbackImage?.let {
                AnimeArtworkMetadata(queryKey = cacheKey, title = cleanQuery, posterUrl = it)
            }
        } finally {
            inFlight.remove(cacheKey, deferred)
        }
    }

    fun clearCache(context: Context) {
        memoryCache.clear()
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

    private suspend fun resolveWithCascade(
        cacheKey: String,
        malId: Int?,
        anilistId: Int?,
        cleanQuery: String
    ): FetchOutcome {
        if (malId != null) {
            val alByMal = fetchAniList(cacheKey, malId = malId, anilistId = null, searchQuery = null)
            if (alByMal is FetchOutcome.Hit) return alByMal
            val jikanById = fetchJikanById(cacheKey, malId)
            if (jikanById is FetchOutcome.Hit) return jikanById
            return if (alByMal is FetchOutcome.DefinitiveEmpty && jikanById is FetchOutcome.DefinitiveEmpty) {
                FetchOutcome.DefinitiveEmpty
            } else {
                FetchOutcome.TransientError
            }
        }

        if (anilistId != null) {
            val alById = fetchAniList(cacheKey, malId = null, anilistId = anilistId, searchQuery = null)
            if (alById is FetchOutcome.Hit) return alById
        }

        if (cleanQuery.length < 2) return FetchOutcome.DefinitiveEmpty

        // 1. Primary fast lookup via AniList GraphQL (high throughput & crisp 2:3 extraLarge covers)
        val anilistOutcome = fetchAniList(cacheKey, malId = null, anilistId = null, searchQuery = cleanQuery)
        if (anilistOutcome is FetchOutcome.Hit) return anilistOutcome

        // 2. Secondary fallback via paced Jikan v4 (MyAnimeList)
        val jikanOutcome = fetchJikanByQuery(cacheKey, cleanQuery)
        if (jikanOutcome is FetchOutcome.Hit) return jikanOutcome

        return if (anilistOutcome is FetchOutcome.DefinitiveEmpty && jikanOutcome is FetchOutcome.DefinitiveEmpty) {
            FetchOutcome.DefinitiveEmpty
        } else {
            FetchOutcome.TransientError
        }
    }

    private fun fetchAniList(
        cacheKey: String,
        malId: Int?,
        anilistId: Int?,
        searchQuery: String?
    ): FetchOutcome {
        return try {
            val gql = """
                query (${'$'}search: String, ${'$'}id: Int, ${'$'}idMal: Int) {
                  Media(search: ${'$'}search, id: ${'$'}id, idMal: ${'$'}idMal, type: ANIME, sort: [SEARCH_MATCH, POPULARITY_DESC]) {
                    id
                    idMal
                    siteUrl
                    title { english romaji native }
                    coverImage { extraLarge large }
                    averageScore
                    episodes
                    status
                    seasonYear
                    genres
                    description(asHtml: false)
                  }
                }
            """.trimIndent()

            val vars = JSONObject().apply {
                if (!searchQuery.isNullOrBlank()) put("search", searchQuery)
                if (anilistId != null) put("id", anilistId)
                if (malId != null) put("idMal", malId)
            }
            val payload = JSONObject().apply {
                put("query", gql)
                put("variables", vars)
            }

            val req = Request.Builder()
                .url("https://graphql.anilist.co")
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("User-Agent", "NyaaFlow/2.4.0 (Android)")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) return FetchOutcome.DefinitiveEmpty
                if (resp.code == 429 || !resp.isSuccessful) return FetchOutcome.TransientError
                val body = resp.body?.string() ?: return FetchOutcome.TransientError
                val media = JSONObject(body)
                    .optJSONObject("data")
                    ?.optJSONObject("Media")
                    ?: return FetchOutcome.DefinitiveEmpty

                val coverObj = media.optJSONObject("coverImage")
                val posterUrl = listOfNotNull(
                    coverObj?.optString("extraLarge"),
                    coverObj?.optString("large")
                ).firstOrNull { it.isNotBlank() }

                if (posterUrl.isNullOrBlank()) return FetchOutcome.DefinitiveEmpty

                val titleObj = media.optJSONObject("title")
                val title = listOfNotNull(
                    titleObj?.optString("english"),
                    titleObj?.optString("romaji"),
                    titleObj?.optString("native")
                ).firstOrNull { it.isNotBlank() && it != "null" } ?: (searchQuery ?: "")

                val rawScore = media.optInt("averageScore", 0)
                val malScore = if (rawScore > 0) rawScore / 10.0 else null
                val genres = buildList {
                    val arr = media.optJSONArray("genres")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val g = arr.optString(i).trim()
                            if (g.isNotEmpty()) add(g)
                        }
                    }
                }
                val resolvedMalId = media.optInt("idMal", 0).takeIf { it > 0 }
                val malOrAnilistUrl = resolvedMalId?.let { "https://myanimelist.net/anime/$it" }
                    ?: media.optString("siteUrl").takeIf { it.isNotBlank() }

                val cleanDesc = media.optString("description")
                    .replace(Regex("<[^>]+>"), "")
                    .replace("&quot;", "\"")
                    .replace("&amp;", "&")
                    .trim()
                    .takeIf { it.isNotBlank() && it != "null" }

                FetchOutcome.Hit(
                    AnimeArtworkMetadata(
                        queryKey = cacheKey,
                        malId = resolvedMalId,
                        title = title,
                        posterUrl = posterUrl,
                        score = malScore,
                        episodes = media.optInt("episodes", 0).takeIf { it > 0 },
                        status = media.optString("status").takeIf { it.isNotBlank() && it != "null" },
                        year = media.optInt("seasonYear", 0).takeIf { it > 1960 },
                        genres = genres,
                        synopsis = cleanDesc,
                        malUrl = malOrAnilistUrl
                    )
                )
            }
        } catch (_: Throwable) {
            FetchOutcome.TransientError
        }
    }

    private suspend fun paceJikanRequest() {
        jikanMutex.withLock {
            val elapsed = System.currentTimeMillis() - lastJikanRequestAtMs
            if (elapsed < 420L) {
                delay(420L - elapsed)
            }
            lastJikanRequestAtMs = System.currentTimeMillis()
        }
    }

    private suspend fun fetchJikanById(cacheKey: String, malId: Int): FetchOutcome {
        paceJikanRequest()
        return try {
            val req = Request.Builder()
                .url("https://api.jikan.moe/v4/anime/$malId")
                .header("User-Agent", "NyaaFlow/2.4.0 (Android)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) return FetchOutcome.DefinitiveEmpty
                if (!resp.isSuccessful) return FetchOutcome.TransientError
                val body = resp.body?.string() ?: return FetchOutcome.TransientError
                val dataObj = JSONObject(body).optJSONObject("data") ?: return FetchOutcome.DefinitiveEmpty
                FetchOutcome.Hit(parseJikanAnimeObject(cacheKey, dataObj))
            }
        } catch (_: Throwable) {
            FetchOutcome.TransientError
        }
    }

    private suspend fun fetchJikanByQuery(cacheKey: String, query: String): FetchOutcome {
        paceJikanRequest()
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://api.jikan.moe/v4/anime?q=$encoded&limit=1&sfw=false")
                .header("User-Agent", "NyaaFlow/2.4.0 (Android)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) return FetchOutcome.DefinitiveEmpty
                if (!resp.isSuccessful) return FetchOutcome.TransientError
                val body = resp.body?.string() ?: return FetchOutcome.TransientError
                val dataArr = JSONObject(body).optJSONArray("data") ?: return FetchOutcome.DefinitiveEmpty
                if (dataArr.length() == 0) return FetchOutcome.DefinitiveEmpty
                val first = dataArr.optJSONObject(0) ?: return FetchOutcome.DefinitiveEmpty
                val meta = parseJikanAnimeObject(cacheKey, first)
                if (meta.posterUrl.isNullOrBlank()) FetchOutcome.DefinitiveEmpty else FetchOutcome.Hit(meta)
            }
        } catch (_: Throwable) {
            FetchOutcome.TransientError
        }
    }

    private fun parseJikanAnimeObject(cacheKey: String, obj: JSONObject): AnimeArtworkMetadata {
        val images = obj.optJSONObject("images")
        val webp = images?.optJSONObject("webp")
        val jpg = images?.optJSONObject("jpg")
        val posterUrl = listOfNotNull(
            webp?.optString("large_image_url"),
            webp?.optString("image_url"),
            jpg?.optString("large_image_url"),
            jpg?.optString("image_url")
        ).firstOrNull { it.isNotBlank() }

        val genres = buildList {
            val arr = obj.optJSONArray("genres")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val name = arr.optJSONObject(i)?.optString("name")?.trim()
                    if (!name.isNullOrEmpty()) add(name)
                }
            }
        }

        val airedPropYear = obj.optJSONObject("aired")
            ?.optJSONObject("prop")
            ?.optJSONObject("from")
            ?.optInt("year", 0)
            ?.takeIf { it > 1960 }

        return AnimeArtworkMetadata(
            queryKey = cacheKey,
            malId = obj.optInt("mal_id").takeIf { it > 0 },
            title = obj.optString("title"),
            posterUrl = posterUrl,
            score = obj.optDouble("score").takeIf { !it.isNaN() && it > 0.0 },
            episodes = obj.optInt("episodes").takeIf { it > 0 },
            status = obj.optString("status").takeIf { it.isNotBlank() },
            year = obj.optInt("year").takeIf { it > 1960 } ?: airedPropYear,
            genres = genres,
            synopsis = obj.optString("synopsis").takeIf { it.isNotBlank() },
            malUrl = obj.optString("url").takeIf { it.isNotBlank() }
        )
    }

    private fun readDiskCache(context: Context, key: String, nowMs: Long): CacheEntry? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(key, null) ?: return null
        return runCatching {
            val wrapper = JSONObject(raw)
            val ts = wrapper.optLong("ts", 0L)
            val meta = wrapper.optJSONObject("meta")?.let { AnimeArtworkMetadata.fromJson(it) }
            if (meta?.posterUrl != null && nowMs - ts < HIT_TTL_MS) {
                CacheEntry(meta, ts)
            } else {
                null
            }
        }.getOrNull()
    }

    private fun writeDiskCache(context: Context, key: String, entry: CacheEntry) {
        if (entry.metadata?.posterUrl.isNullOrBlank()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.all.size > MAX_DISK_ENTRIES) {
            val editor = prefs.edit()
            prefs.all.keys.take(50).forEach { editor.remove(it) }
            editor.apply()
        }
        val payload = JSONObject().apply {
            put("ts", entry.fetchedAtMs)
            put("meta", entry.metadata!!.toJson())
        }
        prefs.edit().putString(key, payload.toString()).apply()
    }
}
