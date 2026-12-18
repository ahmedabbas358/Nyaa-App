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
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Rich Anime Artwork & MyAnimeList metadata fetched on-demand via Jikan API v4
 * with fallback extraction from Nyaa release description images.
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

    private const val PREFS_NAME = "nyaaflow_artwork_cache"
    private const val HIT_TTL_MS = 7L * 24 * 60 * 60 * 1000L
    private const val MISS_TTL_MS = 6L * 60 * 60 * 1000L
    private const val MAX_DISK_ENTRIES = 250

    private data class CacheEntry(
        val metadata: AnimeArtworkMetadata?,
        val fetchedAtMs: Long
    )

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val memoryCache = ConcurrentHashMap<String, CacheEntry>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<AnimeArtworkMetadata?>>()
    private val semaphore = Semaphore(2)
    private val rateLimitMutex = Mutex()
    @Volatile
    private var lastRequestAtMs = 0L

    suspend fun resolve(
        context: Context,
        rawTitle: String,
        descriptionHint: String? = null
    ): AnimeArtworkMetadata? {
        val malIdFromDesc = AnimeTitleCleaner.extractMalId(descriptionHint)
        val cleanQuery = AnimeTitleCleaner.extractCleanAnimeQuery(rawTitle)
        val fallbackImage = AnimeTitleCleaner.extractFirstImageUrl(descriptionHint)

        val cacheKey = when {
            malIdFromDesc != null -> "mal:$malIdFromDesc"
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
            val ttl = if (memHit.metadata?.posterUrl != null) HIT_TTL_MS else MISS_TTL_MS
            if (now - memHit.fetchedAtMs < ttl) {
                return memHit.metadata ?: fallbackImage?.let {
                    AnimeArtworkMetadata(queryKey = cacheKey, title = cleanQuery, posterUrl = it)
                }
            }
        }

        val diskHit = readDiskCache(context, cacheKey, now)
        if (diskHit != null) {
            memoryCache[cacheKey] = diskHit
            return diskHit.metadata ?: fallbackImage?.let {
                AnimeArtworkMetadata(queryKey = cacheKey, title = cleanQuery, posterUrl = it)
            }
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
            val fetched = withContext(Dispatchers.IO) {
                semaphore.withPermit {
                    paceJikanRequest()
                    when {
                        malIdFromDesc != null -> fetchJikanById(cacheKey, malIdFromDesc)
                        cleanQuery.length >= 2 -> fetchJikanByQuery(cacheKey, cleanQuery)
                        else -> null
                    }
                }
            }
            val resolved = if (fetched?.posterUrl != null) {
                fetched
            } else if (fallbackImage != null) {
                (fetched ?: AnimeArtworkMetadata(queryKey = cacheKey, title = cleanQuery))
                    .copy(posterUrl = fallbackImage)
            } else {
                fetched
            }
            val entry = CacheEntry(resolved, System.currentTimeMillis())
            memoryCache[cacheKey] = entry
            writeDiskCache(context, cacheKey, entry)
            deferred.complete(resolved)
            resolved
        } catch (t: Throwable) {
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

    private suspend fun paceJikanRequest() {
        rateLimitMutex.withLock {
            val elapsed = System.currentTimeMillis() - lastRequestAtMs
            if (elapsed < 380L) {
                delay(380L - elapsed)
            }
            lastRequestAtMs = System.currentTimeMillis()
        }
    }

    private fun fetchJikanById(cacheKey: String, malId: Int): AnimeArtworkMetadata? {
        val url = "https://api.jikan.moe/v4/anime/$malId"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "NyaaFlow/2.3.0 (Android)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            val dataObj = JSONObject(body).optJSONObject("data") ?: return null
            return parseJikanAnimeObject(cacheKey, dataObj)
        }
    }

    private fun fetchJikanByQuery(cacheKey: String, query: String): AnimeArtworkMetadata? {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.jikan.moe/v4/anime?q=$encoded&limit=1&sfw=false"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "NyaaFlow/2.3.0 (Android)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            val dataArr = JSONObject(body).optJSONArray("data") ?: return null
            if (dataArr.length() == 0) return null
            val first = dataArr.optJSONObject(0) ?: return null
            return parseJikanAnimeObject(cacheKey, first)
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
            val ttl = if (meta?.posterUrl != null) HIT_TTL_MS else MISS_TTL_MS
            if (nowMs - ts < ttl) CacheEntry(meta, ts) else null
        }.getOrNull()
    }

    private fun writeDiskCache(context: Context, key: String, entry: CacheEntry) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.all.size > MAX_DISK_ENTRIES) {
            // Trim oldest entries cleanly without heavy IO
            val editor = prefs.edit()
            prefs.all.keys.take(40).forEach { editor.remove(it) }
            editor.apply()
        }
        val payload = JSONObject().apply {
            put("ts", entry.fetchedAtMs)
            entry.metadata?.let { put("meta", it.toJson()) }
        }
        prefs.edit().putString(key, payload.toString()).apply()
    }
}
