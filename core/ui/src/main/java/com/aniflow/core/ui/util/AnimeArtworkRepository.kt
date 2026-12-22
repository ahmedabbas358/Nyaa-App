package com.aniflow.core.ui.util

import android.content.Context
import coil.request.ImageRequest
import com.aniflow.core.common.util.AnimeTitleCleaner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
 * 1. Exact ID lookup (MAL ID via AniList `idMal` / Jikan v4, or AniList ID)
 * 2. 65ms coalescing AniList GraphQL BATCH lookup (up to 10 titles per single HTTP POST -> avoids 429s!)
 * 3. Base-title fallback if a season-aware query misses
 * 4. Paced Jikan v4 (MyAnimeList) fallback
 * 5. Embedded image URL fallback parsed from Nyaa release descriptions
 *
 * Transient errors / 429 rate-limits are NEVER persisted to disk cache.
 */
data class AnimeArtworkMetadata(
    val queryKey: String,
    val anilistId: Int? = null,
    val malId: Int? = null,
    val title: String = "",
    val posterUrl: String? = null,
    val cardPosterUrl: String? = null,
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
        anilistId?.let { put("anilistId", it) }
        malId?.let { put("malId", it) }
        put("title", title)
        posterUrl?.let { put("posterUrl", it) }
        cardPosterUrl?.let { put("cardPosterUrl", it) }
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
            val fullUrl = obj.optString("posterUrl").takeIf { it.isNotBlank() }
            val cardUrl = obj.optString("cardPosterUrl").takeIf { it.isNotBlank() } ?: fullUrl
            return AnimeArtworkMetadata(
                queryKey = obj.optString("queryKey"),
                anilistId = if (obj.has("anilistId")) obj.optInt("anilistId").takeIf { it > 0 } else null,
                malId = if (obj.has("malId")) obj.optInt("malId").takeIf { it > 0 } else null,
                title = obj.optString("title"),
                posterUrl = fullUrl,
                cardPosterUrl = cardUrl,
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

    private const val PREFS_NAME = "nyaaflow_artwork_cache_v4"
    private const val HIT_TTL_MS = 14L * 24 * 60 * 60 * 1000L
    private const val EMPTY_MEMORY_TTL_MS = 8L * 60 * 1000L
    private const val MAX_DISK_ENTRIES = 420
    private const val BATCH_WINDOW_MS = 20L
    private const val MAX_BATCH_SIZE = 15

    @Volatile
    private var diskWarmedUp = false

    private data class CacheEntry(
        val metadata: AnimeArtworkMetadata?,
        val fetchedAtMs: Long
    )

    private sealed interface FetchOutcome {
        data class Hit(val metadata: AnimeArtworkMetadata) : FetchOutcome
        data object DefinitiveEmpty : FetchOutcome
        data object TransientError : FetchOutcome
    }

    private data class BatchQueryRequest(
        val cacheKey: String,
        val searchQuery: String,
        val deferred: CompletableDeferred<FetchOutcome>
    )

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private val batchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val batchMutex = Mutex()
    private val pendingBatch = mutableListOf<BatchQueryRequest>()
    private var batchFlushScheduled = false

    private val memoryCache = ConcurrentHashMap<String, CacheEntry>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<AnimeArtworkMetadata?>>()
    private val semaphore = Semaphore(4)

    /**
     * Loads all valid cached posters from SharedPreferences into RAM in one fast pass (<5ms)
     * so every previously seen anime renders at 0ms synchronously on launch.
     */
    fun warmUpFromDisk(context: Context) {
        if (diskWarmedUp) return
        synchronized(this) {
            if (diskWarmedUp) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            for ((key, value) in prefs.all) {
                val raw = value as? String ?: continue
                runCatching {
                    val wrapper = JSONObject(raw)
                    val ts = wrapper.optLong("ts", 0L)
                    val meta = wrapper.optJSONObject("meta")?.let { AnimeArtworkMetadata.fromJson(it) }
                    if (meta?.posterUrl != null && now - ts < HIT_TTL_MS) {
                        memoryCache[key] = CacheEntry(meta, ts)
                    }
                }
            }
            diskWarmedUp = true
        }
    }

    /**
     * Non-suspending synchronous cache lookup used as initial state inside AnimePosterImage
     * to prevent shimmer flicker for already-resolved covers.
     */
    fun peekMemory(rawTitle: String, descriptionHint: String? = null): AnimeArtworkMetadata? {
        val malIdFromDesc = AnimeTitleCleaner.extractMalId(descriptionHint)
        val anilistIdFromDesc = AnimeTitleCleaner.extractAnilistId(descriptionHint)
        val seasonQuery = AnimeTitleCleaner.extractSeasonAwareQuery(rawTitle)
        val cacheKey = when {
            malIdFromDesc != null -> "mal:$malIdFromDesc"
            anilistIdFromDesc != null -> "al:$anilistIdFromDesc"
            seasonQuery.isNotBlank() -> "q:${seasonQuery.lowercase()}"
            else -> return null
        }
        val hit = memoryCache[cacheKey] ?: return null
        val ttl = if (hit.metadata?.posterUrl != null) HIT_TTL_MS else EMPTY_MEMORY_TTL_MS
        return if (System.currentTimeMillis() - hit.fetchedAtMs < ttl) hit.metadata else null
    }

    /**
     * Prefetches a list of release titles in parallel coalesced GraphQL batches (15 titles per POST)
     * unified with `inFlight` so visible `AnimePosterImage` cards NEVER issue duplicate requests.
     * Pre-enqueues compact `cardPosterUrl` decoding in Coil so posters render instantly on scroll.
     */
    suspend fun prefetchTitles(
        context: Context,
        rawTitles: List<String>
    ) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        warmUpFromDisk(appCtx)
        val now = System.currentTimeMillis()
        val imageLoader = NyaaFlowImageLoader.get(appCtx)

        data class PrefetchSlot(
            val req: BatchQueryRequest,
            val sharedFlight: CompletableDeferred<AnimeArtworkMetadata?>
        )

        val misses = mutableListOf<PrefetchSlot>()
        val seenKeys = mutableSetOf<String>()

        for (raw in rawTitles) {
            val trimmed = raw.trim()
            if (trimmed.length < 2) continue
            val seasonQuery = AnimeTitleCleaner.extractSeasonAwareQuery(trimmed)
            if (seasonQuery.length < 2) continue
            val key = "q:${seasonQuery.lowercase()}"
            if (!seenKeys.add(key)) continue
            val cached = memoryCache[key]
            val cachedCardUrl = cached?.metadata?.cardPosterUrl ?: cached?.metadata?.posterUrl
            if (cached != null && !cachedCardUrl.isNullOrBlank() && now - cached.fetchedAtMs < HIT_TTL_MS) {
                imageLoader.enqueue(
                    ImageRequest.Builder(appCtx)
                        .data(cachedCardUrl)
                        .size(320, 480)
                        .build()
                )
                continue
            }
            if (misses.size < 30) {
                val flight = CompletableDeferred<AnimeArtworkMetadata?>()
                if (inFlight.putIfAbsent(key, flight) == null) {
                    misses.add(PrefetchSlot(BatchQueryRequest(key, seasonQuery, CompletableDeferred()), flight))
                }
            }
        }

        if (misses.isEmpty()) return@withContext
        val chunks = misses.chunked(MAX_BATCH_SIZE)
        coroutineScope {
            chunks.map { chunk ->
                async(Dispatchers.IO) {
                    try {
                        val outcomes = executeAniListBatchQuery(chunk.map { it.req })
                        chunk.forEachIndexed { idx, slot ->
                            val outcome = outcomes.getOrElse(idx) { FetchOutcome.TransientError }
                            val hitMeta = (outcome as? FetchOutcome.Hit)?.metadata
                            if (hitMeta != null && !hitMeta.posterUrl.isNullOrBlank()) {
                                val entry = CacheEntry(hitMeta, System.currentTimeMillis())
                                memoryCache[slot.req.cacheKey] = entry
                                writeDiskCache(appCtx, slot.req.cacheKey, entry)
                                val enqueueUrl = hitMeta.cardPosterUrl ?: hitMeta.posterUrl
                                imageLoader.enqueue(
                                    ImageRequest.Builder(appCtx)
                                        .data(enqueueUrl)
                                        .size(320, 480)
                                        .build()
                                )
                                slot.sharedFlight.complete(hitMeta)
                            } else {
                                slot.sharedFlight.complete(null)
                            }
                        }
                    } catch (_: Throwable) {
                        chunk.forEach { slot -> slot.sharedFlight.complete(null) }
                    } finally {
                        chunk.forEach { slot -> inFlight.remove(slot.req.cacheKey, slot.sharedFlight) }
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun resolve(
        context: Context,
        rawTitle: String,
        descriptionHint: String? = null
    ): AnimeArtworkMetadata? {
        val malIdFromDesc = AnimeTitleCleaner.extractMalId(descriptionHint)
        val anilistIdFromDesc = AnimeTitleCleaner.extractAnilistId(descriptionHint)
        val seasonQuery = AnimeTitleCleaner.extractSeasonAwareQuery(rawTitle)
        val baseQuery = AnimeTitleCleaner.extractCleanAnimeQuery(rawTitle)
        val fallbackImage = AnimeTitleCleaner.extractFirstImageUrl(descriptionHint)

        val cacheKey = when {
            malIdFromDesc != null -> "mal:$malIdFromDesc"
            anilistIdFromDesc != null -> "al:$anilistIdFromDesc"
            seasonQuery.isNotBlank() -> "q:${seasonQuery.lowercase()}"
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
                    AnimeArtworkMetadata(queryKey = cacheKey, title = baseQuery, posterUrl = it)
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
                AnimeArtworkMetadata(queryKey = cacheKey, title = baseQuery, posterUrl = it)
            }
        }

        val deferred = CompletableDeferred<AnimeArtworkMetadata?>()
        val prev = inFlight.putIfAbsent(cacheKey, deferred)
        if (prev != null) {
            val res = prev.await()
            return res ?: fallbackImage?.let {
                AnimeArtworkMetadata(queryKey = cacheKey, title = baseQuery, posterUrl = it)
            }
        }

        return try {
            val outcome = withContext(Dispatchers.IO) {
                resolveWithCascade(
                    cacheKey = cacheKey,
                    rawTitle = rawTitle,
                    malId = malIdFromDesc,
                    anilistId = anilistIdFromDesc,
                    seasonQuery = seasonQuery,
                    baseQuery = baseQuery
                )
            }
            val fetched = (outcome as? FetchOutcome.Hit)?.metadata
            val resolved = when {
                fetched?.posterUrl != null -> fetched
                fallbackImage != null -> (fetched ?: AnimeArtworkMetadata(queryKey = cacheKey, title = baseQuery))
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
                AnimeArtworkMetadata(queryKey = cacheKey, title = baseQuery, posterUrl = it)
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
        rawTitle: String,
        malId: Int?,
        anilistId: Int?,
        seasonQuery: String,
        baseQuery: String
    ): FetchOutcome {
        if (malId != null || anilistId != null) {
            return semaphore.withPermit {
                if (malId != null) {
                    val alByMal = fetchAniListSingle(cacheKey, malId = malId, anilistId = null, searchQuery = null)
                    if (alByMal is FetchOutcome.Hit) return@withPermit alByMal
                    val jikanById = fetchJikanById(cacheKey, malId)
                    if (jikanById is FetchOutcome.Hit) return@withPermit jikanById
                    return@withPermit if (alByMal is FetchOutcome.DefinitiveEmpty && jikanById is FetchOutcome.DefinitiveEmpty) {
                        FetchOutcome.DefinitiveEmpty
                    } else FetchOutcome.TransientError
                }
                val alById = fetchAniListSingle(cacheKey, malId = null, anilistId = anilistId, searchQuery = null)
                alById
            }
        }

        if (baseQuery.length < 2) return FetchOutcome.DefinitiveEmpty

        // 1. Batched AniList GraphQL lookup with season-aware query (Page-based -> NEVER 404s!)
        val primaryOutcome = enqueueAniListBatchSearch(cacheKey, seasonQuery)
        if (primaryOutcome is FetchOutcome.Hit) return primaryOutcome

        // 2. Try alternative clean titles (base title, Latin slash segments, parenthetical romaji)
        val fallbacks = AnimeTitleCleaner.extractAlternativeTitles(rawTitle)
            .filter { !it.equals(seasonQuery, ignoreCase = true) }
            .take(2)
        for (altQuery in fallbacks) {
            val altOutcome = enqueueAniListBatchSearch(cacheKey, altQuery)
            if (altOutcome is FetchOutcome.Hit) return altOutcome
        }

        // 3. Paced Jikan v4 (MyAnimeList) fallback
        val jikanOutcome = semaphore.withPermit {
            fetchJikanByQuery(cacheKey, fallbacks.firstOrNull() ?: baseQuery)
        }
        if (jikanOutcome is FetchOutcome.Hit) return jikanOutcome

        return if (primaryOutcome is FetchOutcome.DefinitiveEmpty && jikanOutcome is FetchOutcome.DefinitiveEmpty) {
            FetchOutcome.DefinitiveEmpty
        } else {
            FetchOutcome.TransientError
        }
    }

    private suspend fun enqueueAniListBatchSearch(
        cacheKey: String,
        searchQuery: String
    ): FetchOutcome {
        val deferred = CompletableDeferred<FetchOutcome>()
        var flushNow = false
        batchMutex.withLock {
            pendingBatch.add(BatchQueryRequest(cacheKey, searchQuery, deferred))
            if (pendingBatch.size >= MAX_BATCH_SIZE) {
                flushNow = true
            } else if (!batchFlushScheduled) {
                batchFlushScheduled = true
                batchScope.launch {
                    delay(BATCH_WINDOW_MS)
                    flushPendingBatch()
                }
            }
        }
        if (flushNow) {
            batchScope.launch { flushPendingBatch() }
        }
        return deferred.await()
    }

    private suspend fun flushPendingBatch() {
        val chunk: List<BatchQueryRequest> = batchMutex.withLock {
            if (pendingBatch.isEmpty()) {
                batchFlushScheduled = false
                return
            }
            val takeCount = minOf(MAX_BATCH_SIZE, pendingBatch.size)
            val slice = pendingBatch.subList(0, takeCount).toList()
            pendingBatch.subList(0, takeCount).clear()
            if (pendingBatch.isEmpty()) {
                batchFlushScheduled = false
            } else {
                batchScope.launch {
                    delay(BATCH_WINDOW_MS)
                    flushPendingBatch()
                }
            }
            slice
        }

        if (chunk.size == 1) {
            val req = chunk.first()
            val outcome = fetchAniListSingle(req.cacheKey, null, null, req.searchQuery)
            req.deferred.complete(outcome)
            return
        }

        val outcomes = executeAniListBatchQuery(chunk)
        chunk.forEachIndexed { idx, req ->
            req.deferred.complete(outcomes.getOrElse(idx) { FetchOutcome.TransientError })
        }
    }

    private fun executeAniListBatchQuery(requests: List<BatchQueryRequest>): List<FetchOutcome> {
        return try {
            val varDefs = requests.indices.joinToString(", ") { "\$q$it: String" }
            // Use Page(page: 1, perPage: 1) { media(...) } so AniList ALWAYS returns HTTP 200
            // even when some items in the batch have zero matches (Media(...) would 404 the entire batch!).
            val fields = requests.indices.joinToString("\n") { i ->
                """
                m$i: Page(page: 1, perPage: 1) {
                  media(search: ${'$'}q$i, type: ANIME, sort: [SEARCH_MATCH, POPULARITY_DESC]) {
                    id idMal siteUrl
                    title { english romaji native }
                    coverImage { large extraLarge }
                    averageScore episodes status seasonYear genres
                    description(asHtml: false)
                  }
                }
                """.trimIndent()
            }
            val gql = "query ($varDefs) {\n$fields\n}"
            val vars = JSONObject().apply {
                requests.forEachIndexed { idx, item ->
                    put("q$idx", item.searchQuery)
                }
            }
            val payload = JSONObject().apply {
                put("query", gql)
                put("variables", vars)
            }

            if (com.aniflow.core.ui.anime.AniListRequestGuard.isAniListInCooldown()) {
                return List(requests.size) { FetchOutcome.TransientError }
            }
            val req = Request.Builder()
                .url("https://graphql.anilist.co")
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("User-Agent", "NyaaFlow/6.2.2 (Android)")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                com.aniflow.core.ui.anime.AniListRequestGuard.recordAniListResponse(
                    httpCode = resp.code,
                    retryAfterHeader = resp.header("Retry-After"),
                    rateLimitRemainingHeader = resp.header("X-RateLimit-Remaining"),
                    rateLimitResetHeader = resp.header("X-RateLimit-Reset")
                )
                if (resp.code == 429 || (resp.code >= 500)) {
                    return List(requests.size) { FetchOutcome.TransientError }
                }
                val body = resp.body?.string()
                    ?: return List(requests.size) { FetchOutcome.TransientError }
                val data = JSONObject(body).optJSONObject("data")
                    ?: return if (resp.isSuccessful) {
                        List(requests.size) { FetchOutcome.DefinitiveEmpty }
                    } else {
                        List(requests.size) { FetchOutcome.TransientError }
                    }

                requests.mapIndexed { idx, item ->
                    val media = data.optJSONObject("m$idx")
                        ?.optJSONArray("media")
                        ?.optJSONObject(0)
                    if (media == null) {
                        FetchOutcome.DefinitiveEmpty
                    } else {
                        parseAniListMediaObject(item.cacheKey, item.searchQuery, media)
                    }
                }
            }
        } catch (_: Throwable) {
            List(requests.size) { FetchOutcome.TransientError }
        }
    }

    private fun fetchAniListSingle(
        cacheKey: String,
        malId: Int?,
        anilistId: Int?,
        searchQuery: String?
    ): FetchOutcome {
        if (com.aniflow.core.ui.anime.AniListRequestGuard.isAniListInCooldown()) {
            return FetchOutcome.TransientError
        }
        return try {
            val usePageSearch = malId == null && anilistId == null && !searchQuery.isNullOrBlank()
            val gql = if (usePageSearch) {
                """
                query (${'$'}search: String) {
                  Page(page: 1, perPage: 1) {
                    media(search: ${'$'}search, type: ANIME, sort: [SEARCH_MATCH, POPULARITY_DESC]) {
                      id idMal siteUrl
                      title { english romaji native }
                      coverImage { large extraLarge }
                      averageScore episodes status seasonYear genres
                      description(asHtml: false)
                    }
                  }
                }
                """.trimIndent()
            } else {
                """
                query (${'$'}search: String, ${'$'}id: Int, ${'$'}idMal: Int) {
                  Media(search: ${'$'}search, id: ${'$'}id, idMal: ${'$'}idMal, type: ANIME, sort: [SEARCH_MATCH, POPULARITY_DESC]) {
                    id idMal siteUrl
                    title { english romaji native }
                    coverImage { large extraLarge }
                    averageScore episodes status seasonYear genres
                    description(asHtml: false)
                  }
                }
                """.trimIndent()
            }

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
                .header("User-Agent", "NyaaFlow/6.2.2 (Android)")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                com.aniflow.core.ui.anime.AniListRequestGuard.recordAniListResponse(
                    httpCode = resp.code,
                    retryAfterHeader = resp.header("Retry-After"),
                    rateLimitRemainingHeader = resp.header("X-RateLimit-Remaining"),
                    rateLimitResetHeader = resp.header("X-RateLimit-Reset")
                )
                if (resp.code == 429 || resp.code >= 500) return FetchOutcome.TransientError
                val body = resp.body?.string() ?: return if (resp.code == 404) FetchOutcome.DefinitiveEmpty else FetchOutcome.TransientError
                val data = runCatching { JSONObject(body).optJSONObject("data") }.getOrNull()
                    ?: return if (resp.code == 404) FetchOutcome.DefinitiveEmpty else FetchOutcome.TransientError
                val media = if (usePageSearch) {
                    data.optJSONObject("Page")?.optJSONArray("media")?.optJSONObject(0)
                } else {
                    data.optJSONObject("Media")
                } ?: return FetchOutcome.DefinitiveEmpty

                parseAniListMediaObject(cacheKey, searchQuery ?: "", media)
            }
        } catch (_: Throwable) {
            FetchOutcome.TransientError
        }
    }

    private fun parseAniListMediaObject(
        cacheKey: String,
        fallbackTitle: String,
        media: JSONObject
    ): FetchOutcome {
        val coverObj = media.optJSONObject("coverImage")
        val largeUrl = coverObj?.optString("large")?.takeIf { it.isNotBlank() && it != "null" }
        val extraLargeUrl = coverObj?.optString("extraLarge")?.takeIf { it.isNotBlank() && it != "null" }
        val posterUrl = extraLargeUrl ?: largeUrl
        val cardPosterUrl = largeUrl ?: extraLargeUrl

        if (posterUrl.isNullOrBlank()) return FetchOutcome.DefinitiveEmpty

        val titleObj = media.optJSONObject("title")
        val title = listOfNotNull(
            titleObj?.optString("english"),
            titleObj?.optString("romaji"),
            titleObj?.optString("native")
        ).firstOrNull { it.isNotBlank() && it != "null" } ?: fallbackTitle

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
        val resolvedAnilistId = media.optInt("id", 0).takeIf { it > 0 }
        val resolvedMalId = media.optInt("idMal", 0).takeIf { it > 0 }
        val malOrAnilistUrl = resolvedMalId?.let { "https://myanimelist.net/anime/$it" }
            ?: media.optString("siteUrl").takeIf { it.isNotBlank() }

        val cleanDesc = media.optString("description")
            .replace(Regex("<[^>]+>"), "")
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .trim()
            .takeIf { it.isNotBlank() && it != "null" }

        return FetchOutcome.Hit(
            AnimeArtworkMetadata(
                queryKey = cacheKey,
                anilistId = resolvedAnilistId,
                malId = resolvedMalId,
                title = title,
                posterUrl = posterUrl,
                cardPosterUrl = cardPosterUrl,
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

    private suspend fun paceJikanRequest() {
        com.aniflow.core.ui.anime.AniListRequestGuard.paceJikanRequest()
    }

    private suspend fun fetchJikanById(cacheKey: String, malId: Int): FetchOutcome {
        if (com.aniflow.core.ui.anime.AniListRequestGuard.isJikanInCooldown()) {
            return FetchOutcome.TransientError
        }
        paceJikanRequest()
        return try {
            val req = Request.Builder()
                .url("https://api.jikan.moe/v4/anime/$malId")
                .header("User-Agent", "NyaaFlow/6.2.1 (Android)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) return FetchOutcome.DefinitiveEmpty
                if (resp.code == 429) {
                    com.aniflow.core.ui.anime.AniListRequestGuard.recordJikanRateLimit(resp.header("Retry-After"))
                    return FetchOutcome.TransientError
                }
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
        if (com.aniflow.core.ui.anime.AniListRequestGuard.isJikanInCooldown()) {
            return FetchOutcome.TransientError
        }
        paceJikanRequest()
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://api.jikan.moe/v4/anime?q=$encoded&limit=1&sfw=false")
                .header("User-Agent", "NyaaFlow/6.2.1 (Android)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) return FetchOutcome.DefinitiveEmpty
                if (resp.code == 429) {
                    com.aniflow.core.ui.anime.AniListRequestGuard.recordJikanRateLimit(resp.header("Retry-After"))
                    return FetchOutcome.TransientError
                }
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
            prefs.all.keys.take(60).forEach { editor.remove(it) }
            editor.apply()
        }
        val payload = JSONObject().apply {
            put("ts", entry.fetchedAtMs)
            put("meta", entry.metadata!!.toJson())
        }
        prefs.edit().putString(key, payload.toString()).apply()
    }
}
