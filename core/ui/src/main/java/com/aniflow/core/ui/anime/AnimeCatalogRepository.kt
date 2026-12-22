package com.aniflow.core.ui.anime

import android.content.Context
import com.aniflow.core.common.anime.AiringScheduleEntry
import com.aniflow.core.common.anime.AnimeAiringStatus
import com.aniflow.core.common.anime.AnimeCatalogFilter
import com.aniflow.core.common.anime.AnimeCatalogItem
import com.aniflow.core.common.anime.AnimeCatalogPage
import com.aniflow.core.common.anime.AnimeCharacterSummary
import com.aniflow.core.common.anime.AnimeEpisodeMeta
import com.aniflow.core.common.anime.AnimeFormat
import com.aniflow.core.common.anime.AnimeFullDetail
import com.aniflow.core.common.anime.AnimeHomeFeed
import com.aniflow.core.common.anime.AnimeRelationSummary
import com.aniflow.core.common.anime.AnimeSeason
import com.aniflow.core.common.anime.AnimeSortOption
import com.aniflow.core.common.anime.AnimeTrailerInfo
import com.aniflow.core.common.anime.CatalogSource
import com.aniflow.core.common.anime.UnifiedCategoryBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Live multi-source Anime Catalog provider:
 * 1. Primary: Official AniList GraphQL API (https://graphql.anilist.co), protected by shared `AniListRequestGuard`.
 * 2. Automatic Live Fallback: Official Jikan v4 / MyAnimeList REST API (https://api.jikan.moe/v4)
 *    whenever AniList returns HTTP 429 (rate-limit) or transient errors.
 * 3. Offline / Last-Resort Fallback: RAM + disk TTL cache and local catalog snapshot filtering
 *    (never shows blank screens or fake placeholder data!).
 */
object AnimeCatalogRepository {

    private const val ANILIST_ENDPOINT = "https://graphql.anilist.co"
    private const val JIKAN_BASE = "https://api.jikan.moe/v4"
    private const val USER_AGENT = "NyaaFlow-Android/7.0.0"
    private const val PREFS_CACHE = "nyaaflow_catalog_cache_v1"
    private const val KEY_HOME_FEED = "home_feed_json"
    private const val KEY_HOME_TS = "home_feed_ts"
    private const val HOME_TTL_MS = 30L * 60 * 1000L
    private const val PAGE_TTL_MS = 15L * 60 * 1000L
    private const val DETAIL_TTL_MS = 60L * 60 * 1000L
    private const val SCHEDULE_TTL_MS = 20L * 60 * 1000L

    val AVAILABLE_GENRES: List<String> = listOf(
        "Action", "Adventure", "Comedy", "Drama", "Ecchi", "Fantasy",
        "Horror", "Mahou Shoujo", "Mecha", "Music", "Mystery",
        "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports",
        "Supernatural", "Thriller"
    )

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(16, TimeUnit.SECONDS)
            .build()
    }

    private data class TimedValue<T>(val value: T, val ts: Long)

    private val pageCache = ConcurrentHashMap<String, TimedValue<AnimeCatalogPage>>()
    private val detailCache = ConcurrentHashMap<Int, TimedValue<AnimeFullDetail>>()
    private val scheduleCache = ConcurrentHashMap<String, TimedValue<List<AiringScheduleEntry>>>()
    private val malToAnilistKnown = ConcurrentHashMap<Int, Int>()
    private val itemIndexById = ConcurrentHashMap<Int, AnimeCatalogItem>()
    @Volatile
    private var homeMemoryCache: TimedValue<AnimeHomeFeed>? = null

    private fun indexItems(items: List<AnimeCatalogItem>) {
        items.forEach { item ->
            itemIndexById[item.anilistId] = item
            val mid = item.malId
            if (mid != null && mid > 0 && item.anilistId > 0) {
                malToAnilistKnown[mid] = item.anilistId
            }
        }
    }

    private const val MEDIA_CARD_FIELDS = """
        id
        idMal
        title { romaji english native }
        synonyms
        coverImage { extraLarge large }
        bannerImage
        format
        status
        season
        seasonYear
        episodes
        duration
        averageScore
        popularity
        genres
        isAdult
        description(asHtml: false)
        studios(isMain: true) { nodes { name } }
        nextAiringEpisode { episode airingAt }
    """

    /**
     * Fetches the full Home Discovery Feed in ONE batched multi-alias GraphQL request.
     * Falls back seamlessly to Jikan v4 (MyAnimeList) or cached disk data when rate-limited/offline.
     */
    suspend fun fetchHomeFeed(
        context: Context,
        forceRefresh: Boolean = false
    ): Result<AnimeHomeFeed> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cachedMem = homeMemoryCache
        if (!forceRefresh && cachedMem != null && now - cachedMem.ts < HOME_TTL_MS && !cachedMem.value.isEmpty) {
            return@withContext Result.success(cachedMem.value)
        }

        val prefs = context.applicationContext.getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE)
        val diskRaw = prefs.getString(KEY_HOME_FEED, null)
        val diskTs = prefs.getLong(KEY_HOME_TS, 0L)
        val diskParsed = diskRaw?.let {
            runCatching { parseHomeFeedFromDataJson(JSONObject(it), diskTs, true) }.getOrNull()
        }?.also { indexItems(it.allUniqueItems()) }
        if (!forceRefresh && diskParsed != null && now - diskTs < HOME_TTL_MS && !diskParsed.isEmpty) {
            val freshDisk = diskParsed.copy(isFromCache = false, source = CatalogSource.ANILIST_LIVE)
            homeMemoryCache = TimedValue(freshDisk, diskTs)
            return@withContext Result.success(freshDisk)
        }

        val today = LocalDate.now()
        val currentSeason = AnimeSeason.currentForMonth(today.monthValue)
        val currentYear = today.year

        val query = """
            query (${"$"}season: MediaSeason, ${"$"}seasonYear: Int) {
              trending: Page(page: 1, perPage: 15) {
                media(type: ANIME, sort: [TRENDING_DESC, POPULARITY_DESC], isAdult: false) { $MEDIA_CARD_FIELDS }
              }
              currentSeason: Page(page: 1, perPage: 15) {
                media(type: ANIME, season: ${"$"}season, seasonYear: ${"$"}seasonYear, sort: [POPULARITY_DESC], isAdult: false) { $MEDIA_CARD_FIELDS }
              }
              popular: Page(page: 1, perPage: 15) {
                media(type: ANIME, sort: [POPULARITY_DESC], isAdult: false) { $MEDIA_CARD_FIELDS }
              }
              topRated: Page(page: 1, perPage: 15) {
                media(type: ANIME, sort: [SCORE_DESC], averageScore_greater: 75, popularity_greater: 15000, isAdult: false) { $MEDIA_CARD_FIELDS }
              }
              upcoming: Page(page: 1, perPage: 12) {
                media(type: ANIME, status: NOT_YET_RELEASED, sort: [POPULARITY_DESC], isAdult: false) { $MEDIA_CARD_FIELDS }
              }
              movies: Page(page: 1, perPage: 12) {
                media(type: ANIME, format: MOVIE, sort: [SCORE_DESC, POPULARITY_DESC], popularity_greater: 25000, isAdult: false) { $MEDIA_CARD_FIELDS }
              }
              classics: Page(page: 1, perPage: 12) {
                media(type: ANIME, seasonYear: 2005, status: FINISHED, endDate_lesser: 20110101, sort: [SCORE_DESC, POPULARITY_DESC], isAdult: false) { $MEDIA_CARD_FIELDS }
              }
              completedHits: Page(page: 1, perPage: 12) {
                media(type: ANIME, status: FINISHED, format_in: [TV, ONA], sort: [POPULARITY_DESC], averageScore_greater: 80, isAdult: false) { $MEDIA_CARD_FIELDS }
              }
            }
        """.trimIndent()

        val variables = JSONObject().apply {
            put("season", currentSeason.apiValue)
            put("seasonYear", currentYear)
        }

        val networkRes = if (!AniListRequestGuard.isAniListInCooldown()) {
            executeGraphQl(query, variables)
        } else {
            Result.failure(IllegalStateException("AniList HTTP 429"))
        }

        if (networkRes.isSuccess) {
            val dataObj = networkRes.getOrNull()?.optJSONObject("data")
            if (dataObj != null) {
                val feed = parseHomeFeedFromDataJson(dataObj, now, false)
                indexItems(feed.allUniqueItems())
                homeMemoryCache = TimedValue(feed, now)
                prefs.edit()
                    .putString(KEY_HOME_FEED, dataObj.toString())
                    .putLong(KEY_HOME_TS, now)
                    .apply()
                return@withContext Result.success(feed)
            }
        }

        // Live backup: try Jikan v4 (MyAnimeList) before falling back to stale cache snapshot
        val jikanFeed = fetchJikanHomeFeed(now)
        if (jikanFeed != null && !jikanFeed.isEmpty) {
            indexItems(jikanFeed.allUniqueItems())
            homeMemoryCache = TimedValue(jikanFeed, now)
            return@withContext Result.success(jikanFeed)
        }

        // Offline graceful fallback to stale disk cache snapshot
        if (diskParsed != null && !diskParsed.isEmpty) {
            return@withContext Result.success(diskParsed.copy(isFromCache = true, source = CatalogSource.CACHE_SNAPSHOT))
        }
        Result.failure(networkRes.exceptionOrNull() ?: IllegalStateException("Unable to load anime catalog"))
    }

    /**
     * Live filtered & paginated Anime Library exploration.
     * Primary: AniList GraphQL. Fallback 1: Jikan v4 (MyAnimeList). Fallback 2: Local cached catalog filter.
     */
    suspend fun exploreCatalog(
        filter: AnimeCatalogFilter,
        page: Int = 1,
        perPage: Int = 24,
        context: Context? = null
    ): Result<AnimeCatalogPage> = withContext(Dispatchers.IO) {
        val cacheKey = "${filter.hashCode()}_p${page}_n$perPage"
        val now = System.currentTimeMillis()
        pageCache[cacheKey]?.takeIf { now - it.ts < PAGE_TTL_MS }?.let {
            return@withContext Result.success(it.value)
        }

        // Warm memory cache from disk Home feed if empty (e.g. user jumped directly to Explore)
        if (itemIndexById.isEmpty() && context != null) {
            runCatching {
                val prefs = context.applicationContext.getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE)
                val diskRaw = prefs.getString(KEY_HOME_FEED, null)
                if (!diskRaw.isNullOrBlank()) {
                    val parsed = parseHomeFeedFromDataJson(JSONObject(diskRaw), prefs.getLong(KEY_HOME_TS, 0L), true)
                    homeMemoryCache = homeMemoryCache ?: TimedValue(parsed, prefs.getLong(KEY_HOME_TS, 0L))
                    indexItems(parsed.allUniqueItems())
                }
            }
        }

        val varDefs = mutableListOf("${"$"}page: Int", "${"$"}perPage: Int", "${"$"}sort: [MediaSort]")
        val args = mutableListOf("type: ANIME", "sort: ${"$"}sort")
        val variables = JSONObject().apply {
            put("page", page)
            put("perPage", perPage)
            put("sort", JSONArray().put(filter.sort.apiValue))
        }
        if (!filter.includeAdult) args += "isAdult: false"
        if (filter.query.isNotBlank()) {
            varDefs += "${"$"}search: String"
            args += "search: ${"$"}search"
            variables.put("search", filter.query.trim())
        }
        filter.format?.let { fmt ->
            varDefs += "${"$"}format: MediaFormat"
            args += "format: ${"$"}format"
            variables.put("format", fmt.apiValue)
        }
        filter.genre?.takeIf { it.isNotBlank() }?.let { g ->
            varDefs += "${"$"}genre: String"
            args += "genre: ${"$"}genre"
            variables.put("genre", g)
        }
        filter.year?.let { yr ->
            varDefs += "${"$"}seasonYear: Int"
            args += "seasonYear: ${"$"}seasonYear"
            variables.put("seasonYear", yr)
        }
        filter.season?.let { sn ->
            varDefs += "${"$"}season: MediaSeason"
            args += "season: ${"$"}season"
            variables.put("season", sn.apiValue)
        }
        filter.status?.let { st ->
            varDefs += "${"$"}status: MediaStatus"
            args += "status: ${"$"}status"
            variables.put("status", st.apiValue)
        }
        filter.minScorePercent?.takeIf { it > 0 }?.let { minScore ->
            varDefs += "${"$"}minScore: Int"
            args += "averageScore_greater: ${"$"}minScore"
            variables.put("minScore", minScore - 1)
        }

        val query = """
            query (${varDefs.joinToString(", ")}) {
              Page(page: ${"$"}page, perPage: ${"$"}perPage) {
                pageInfo { currentPage hasNextPage }
                media(${args.joinToString(", ")}) { $MEDIA_CARD_FIELDS }
              }
            }
        """.trimIndent()

        val res = if (!AniListRequestGuard.isAniListInCooldown()) {
            executeGraphQl(query, variables)
        } else {
            Result.failure(IllegalStateException("AniList HTTP 429"))
        }

        if (res.isSuccess) {
            val pageObj = res.getOrNull()?.optJSONObject("data")?.optJSONObject("Page")
            if (pageObj != null) {
                val hasNext = pageObj.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false) ?: false
                val items = parseMediaArray(pageObj.optJSONArray("media"))
                indexItems(items)
                val catalogPage = AnimeCatalogPage(
                    items = items,
                    currentPage = page,
                    hasNextPage = hasNext,
                    isFromCache = false,
                    source = CatalogSource.ANILIST_LIVE
                )
                pageCache[cacheKey] = TimedValue(catalogPage, now)
                return@withContext Result.success(catalogPage)
            }
        }

        // Stale RAM cache hit
        pageCache[cacheKey]?.let {
            return@withContext Result.success(it.value.copy(isFromCache = true, source = CatalogSource.CACHE_SNAPSHOT))
        }

        // Live backup: Jikan v4 (MyAnimeList) — keeps Explore & Search working seamlessly during HTTP 429!
        val jikanPage = fetchJikanExplore(filter, page, perPage.coerceAtMost(25))
        if (jikanPage != null && jikanPage.items.isNotEmpty()) {
            indexItems(jikanPage.items)
            pageCache[cacheKey] = TimedValue(jikanPage, now)
            return@withContext Result.success(jikanPage)
        }

        // Last resort: filter cached catalog snapshot locally (offline mode)
        if (page == 1) {
            val localMatches = filterLocalSnapshot(filter)
            if (localMatches.isNotEmpty()) {
                return@withContext Result.success(
                    AnimeCatalogPage(
                        items = localMatches,
                        currentPage = 1,
                        hasNextPage = false,
                        isFromCache = true,
                        source = CatalogSource.CACHE_SNAPSHOT
                    )
                )
            }
        }

        Result.failure(res.exceptionOrNull() ?: IllegalStateException("Catalog request failed"))
    }

    /**
     * Fetches rich details for a single anime title.
     * Supports positive AniList IDs AND negative MAL-backed fallback IDs (`-malId`).
     * Never returns a blank error page if cached or Jikan v4 metadata is available!
     */
    suspend fun fetchAnimeDetail(
        anilistId: Int,
        forceRefresh: Boolean = false,
        context: Context? = null
    ): Result<AnimeFullDetail> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            detailCache[anilistId]?.takeIf { now - it.ts < DETAIL_TTL_MS }?.let {
                return@withContext Result.success(it.value)
            }
        }

        // Negative ID directly encodes a MAL ID from Jikan fallback
        if (anilistId < 0) {
            val malId = -anilistId
            val jikanDetail = fetchJikanDetail(malId, preferredId = anilistId)
            if (jikanDetail != null) {
                detailCache[anilistId] = TimedValue(jikanDetail, now)
                indexItems(listOf(jikanDetail.item))
                return@withContext Result.success(jikanDetail)
            }
            itemIndexById[anilistId]?.let { fallbackItem ->
                return@withContext Result.success(
                    AnimeFullDetail(item = fallbackItem, isFromCache = true, source = CatalogSource.CACHE_SNAPSHOT)
                )
            }
            return@withContext Result.failure(IllegalStateException("Unable to load anime #$malId"))
        }

        val query = """
            query (${"$"}id: Int) {
              Media(id: ${"$"}id, type: ANIME) {
                $MEDIA_CARD_FIELDS
                startDate { year month day }
                endDate { year month day }
                source
                favourites
                tags { name rank isMediaSpoiler }
                trailer { id site thumbnail }
                streamingEpisodes { title thumbnail url site }
                characters(sort: [ROLE, RELEVANCE, ID], perPage: 16) {
                  edges {
                    role
                    node { id name { full } image { medium large } }
                    voiceActors(language: JAPANESE) { name { full } }
                  }
                }
                relations {
                  edges {
                    relationType
                    node { $MEDIA_CARD_FIELDS }
                  }
                }
                recommendations(sort: [RATING_DESC], perPage: 14) {
                  nodes {
                    mediaRecommendation { $MEDIA_CARD_FIELDS }
                  }
                }
              }
            }
        """.trimIndent()

        val variables = JSONObject().put("id", anilistId)
        val res = if (!AniListRequestGuard.isAniListInCooldown()) {
            executeGraphQl(query, variables)
        } else {
            Result.failure(IllegalStateException("AniList HTTP 429"))
        }

        if (res.isSuccess) {
            val m = res.getOrNull()?.optJSONObject("data")?.optJSONObject("Media")
            if (m != null) {
                val detail = parseFullDetail(m)
                indexItems(listOf(detail.item))
                detailCache[anilistId] = TimedValue(detail, now)
                return@withContext Result.success(detail)
            }
        }

        // 1. Stale RAM detail cache
        detailCache[anilistId]?.let {
            return@withContext Result.success(it.value.copy(isFromCache = true, source = CatalogSource.CACHE_SNAPSHOT))
        }

        // 2. Locate cached summary item from RAM, disk Home feed, or UserAnimeLibraryStore
        val cachedItem = findCachedItemById(anilistId, context)
        val knownMalId = cachedItem?.malId
            ?: context?.let { UserAnimeLibraryStore.getInstance(it).getEntry(anilistId)?.malId }

        // 3. Live backup: Jikan v4 (MyAnimeList) full detail using MAL ID — live data, NOT offline!
        if (knownMalId != null && knownMalId > 0) {
            val jikanDetail = fetchJikanDetail(knownMalId, preferredId = anilistId)
            if (jikanDetail != null) {
                detailCache[anilistId] = TimedValue(jikanDetail, now)
                return@withContext Result.success(jikanDetail)
            }
        }

        // 4. Last resort: show cached summary metadata immediately (never a blank screen!)
        if (cachedItem != null) {
            return@withContext Result.success(
                AnimeFullDetail(item = cachedItem, isFromCache = true, source = CatalogSource.CACHE_SNAPSHOT)
            )
        }
        context?.let { UserAnimeLibraryStore.getInstance(it).getEntry(anilistId) }?.let { tracked ->
            val fallbackItem = AnimeCatalogItem(
                anilistId = tracked.anilistId,
                malId = tracked.malId,
                titleRomaji = tracked.title,
                titleNative = tracked.nativeTitle,
                coverUrl = tracked.coverUrl,
                bannerUrl = tracked.bannerUrl,
                format = tracked.format,
                episodes = tracked.totalEpisodes,
                averageScore = tracked.averageScore,
                genres = tracked.genres,
                studios = tracked.studios
            )
            return@withContext Result.success(
                AnimeFullDetail(item = fallbackItem, isFromCache = true, source = CatalogSource.CACHE_SNAPSHOT)
            )
        }

        Result.failure(res.exceptionOrNull() ?: IllegalStateException("Detail request failed"))
    }

    /**
     * Fetches real airing schedule entries in the epoch-second range [fromEpochSec, toEpochSec].
     * Falls back seamlessly to Jikan v4 `/schedules` during AniList HTTP 429 cooldown.
     */
    suspend fun fetchAiringSchedule(
        fromEpochSec: Long,
        toEpochSec: Long,
        page: Int = 1
    ): Result<List<AiringScheduleEntry>> = withContext(Dispatchers.IO) {
        val bucketKey = "${fromEpochSec / 3600}_${toEpochSec / 3600}_p$page"
        val now = System.currentTimeMillis()
        scheduleCache[bucketKey]?.takeIf { now - it.ts < SCHEDULE_TTL_MS }?.let {
            return@withContext Result.success(it.value)
        }

        val query = """
            query (${"$"}from: Int, ${"$"}to: Int, ${"$"}page: Int) {
              Page(page: ${"$"}page, perPage: 50) {
                airingSchedules(airingAt_greater: ${"$"}from, airingAt_lesser: ${"$"}to, sort: [TIME]) {
                  id
                  episode
                  airingAt
                  media { $MEDIA_CARD_FIELDS }
                }
              }
            }
        """.trimIndent()

        val variables = JSONObject().apply {
            put("from", fromEpochSec.toInt())
            put("to", toEpochSec.toInt())
            put("page", page)
        }
        val res = if (!AniListRequestGuard.isAniListInCooldown()) {
            executeGraphQl(query, variables)
        } else {
            Result.failure(IllegalStateException("AniList HTTP 429"))
        }

        if (res.isSuccess) {
            val arr = res.getOrNull()?.optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("airingSchedules")
            val list = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val row = arr.optJSONObject(i) ?: continue
                        val mediaObj = row.optJSONObject("media") ?: continue
                        val anime = parseCatalogItem(mediaObj) ?: continue
                        if (anime.isAdult) continue
                        add(
                            AiringScheduleEntry(
                                scheduleId = row.optInt("id"),
                                episode = row.optInt("episode", 1),
                                airingAtEpochSec = row.optLong("airingAt", 0L),
                                anime = anime
                            )
                        )
                    }
                }
            }
            indexItems(list.map { it.anime })
            scheduleCache[bucketKey] = TimedValue(list, now)
            return@withContext Result.success(list)
        }

        scheduleCache[bucketKey]?.let { return@withContext Result.success(it.value) }

        // Jikan v4 schedule fallback
        val dayOfWeek = Instant.ofEpochSecond(fromEpochSec).atZone(ZoneId.systemDefault()).dayOfWeek
        val jikanSchedule = fetchJikanSchedule(dayOfWeek, fromEpochSec)
        if (jikanSchedule.isNotEmpty()) {
            indexItems(jikanSchedule.map { it.anime })
            scheduleCache[bucketKey] = TimedValue(jikanSchedule, now)
            return@withContext Result.success(jikanSchedule)
        }

        Result.failure(res.exceptionOrNull() ?: IllegalStateException("Schedule failed"))
    }

    /**
     * Quick lookup by MAL ID for bridging Nyaa release pages directly into the full Anime Details page.
     * Falls back to negative MAL ID (`-malId`) when AniList is rate-limited so the user can still open Details!
     */
    suspend fun findAnilistIdByMalId(malId: Int): Int? = withContext(Dispatchers.IO) {
        if (malId <= 0) return@withContext null
        malToAnilistKnown[malId]?.let { return@withContext it }
        getCachedCatalogSnapshot().firstOrNull { it.malId == malId && it.anilistId > 0 }?.let {
            malToAnilistKnown[malId] = it.anilistId
            return@withContext it.anilistId
        }
        if (AniListRequestGuard.isAniListInCooldown()) {
            return@withContext -malId
        }
        val query = """
            query (${"$"}malId: Int) {
              Media(idMal: ${"$"}malId, type: ANIME) { id }
            }
        """.trimIndent()
        val res = executeGraphQl(query, JSONObject().put("malId", malId))
        val id = res.getOrNull()?.optJSONObject("data")?.optJSONObject("Media")?.optInt("id")?.takeIf { it > 0 }
        if (id != null) {
            malToAnilistKnown[malId] = id
            id
        } else {
            -malId
        }
    }

    fun getCachedCatalogSnapshot(): List<AnimeCatalogItem> = buildList {
        homeMemoryCache?.value?.allUniqueItems()?.let { addAll(it) }
        pageCache.values.forEach { addAll(it.value.items) }
        addAll(itemIndexById.values)
    }.distinctBy { it.anilistId }

    private fun findCachedItemById(anilistId: Int, context: Context?): AnimeCatalogItem? {
        itemIndexById[anilistId]?.let { return it }
        homeMemoryCache?.value?.allUniqueItems()?.firstOrNull { it.anilistId == anilistId }?.let { return it }
        pageCache.values.asSequence().flatMap { it.value.items.asSequence() }
            .firstOrNull { it.anilistId == anilistId }?.let { return it }
        if (context != null) {
            runCatching {
                val prefs = context.applicationContext.getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE)
                val diskRaw = prefs.getString(KEY_HOME_FEED, null) ?: return@runCatching null
                val feed = parseHomeFeedFromDataJson(JSONObject(diskRaw), prefs.getLong(KEY_HOME_TS, 0L), true)
                indexItems(feed.allUniqueItems())
                feed.allUniqueItems().firstOrNull { it.anilistId == anilistId }
            }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun filterLocalSnapshot(filter: AnimeCatalogFilter): List<AnimeCatalogItem> {
        val q = filter.query.trim().lowercase()
        val list = getCachedCatalogSnapshot().filter { item ->
            val matchQ = q.isEmpty() ||
                item.displayTitle.lowercase().contains(q) ||
                item.titleRomaji.lowercase().contains(q) ||
                item.synonyms.any { it.lowercase().contains(q) }
            val matchFmt = filter.format == null || item.format == filter.format
            val matchGenre = filter.genre.isNullOrBlank() || item.genres.any { it.equals(filter.genre, ignoreCase = true) }
            val matchYear = filter.year == null || item.seasonYear == filter.year
            val matchStatus = filter.status == null || item.status == filter.status
            val minScore = filter.minScorePercent
            val matchScore = minScore == null || (item.averageScore ?: 0) >= minScore
            matchQ && matchFmt && matchGenre && matchYear && matchStatus && matchScore
        }
        return when (filter.sort) {
            AnimeSortOption.SCORE_DESC -> list.sortedByDescending { it.averageScore ?: 0 }
            AnimeSortOption.START_DATE_DESC -> list.sortedByDescending { it.seasonYear ?: 0 }
            else -> list.sortedByDescending { it.popularity }
        }
    }

    private suspend fun executeGraphQl(query: String, variables: JSONObject): Result<JSONObject> {
        if (AniListRequestGuard.isAniListInCooldown()) {
            return Result.failure(IllegalStateException("AniList HTTP 429"))
        }
        return try {
            AniListRequestGuard.awaitAniListSlot()
            val payload = JSONObject().apply {
                put("query", query)
                put("variables", variables)
            }
            val request = Request.Builder()
                .url(ANILIST_ENDPOINT)
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            client.newCall(request).execute().use { response ->
                AniListRequestGuard.recordAniListResponse(
                    httpCode = response.code,
                    retryAfterHeader = response.header("Retry-After"),
                    rateLimitRemainingHeader = response.header("X-RateLimit-Remaining"),
                    rateLimitResetHeader = response.header("X-RateLimit-Reset")
                )
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return Result.failure(IllegalStateException("AniList HTTP ${response.code}"))
                }
                val json = JSONObject(body)
                if (json.has("errors") && !json.has("data")) {
                    val firstErr = json.optJSONArray("errors")?.optJSONObject(0)?.optString("message") ?: "GraphQL error"
                    return Result.failure(IllegalStateException(firstErr))
                }
                Result.success(json)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Jikan v4 (MyAnimeList) Live Fallback Engine
    // ---------------------------------------------------------------------------------------------

    private suspend fun executeJikanGet(url: String): JSONObject? {
        if (AniListRequestGuard.isJikanInCooldown()) return null
        return runCatching {
            AniListRequestGuard.paceJikanRequest()
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(req).execute().use { res ->
                if (res.code == 429) {
                    AniListRequestGuard.recordJikanRateLimit(res.header("Retry-After"))
                    return@use null
                }
                if (!res.isSuccessful) return@use null
                JSONObject(res.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    private suspend fun fetchJikanHomeFeed(nowMs: Long): AnimeHomeFeed? {
        val seasonNow = executeJikanGet("$JIKAN_BASE/seasons/now?limit=15&sfw")?.optJSONArray("data")?.let(::parseJikanArray).orEmpty()
        val popular = executeJikanGet("$JIKAN_BASE/top/anime?filter=bypopularity&limit=15&sfw")?.optJSONArray("data")?.let(::parseJikanArray).orEmpty()
        val topRated = executeJikanGet("$JIKAN_BASE/top/anime?limit=15&sfw")?.optJSONArray("data")?.let(::parseJikanArray).orEmpty()
        val upcoming = executeJikanGet("$JIKAN_BASE/seasons/upcoming?limit=12&sfw")?.optJSONArray("data")?.let(::parseJikanArray).orEmpty()
        val movies = executeJikanGet("$JIKAN_BASE/top/anime?type=movie&limit=12&sfw")?.optJSONArray("data")?.let(::parseJikanArray).orEmpty()
        val classics = executeJikanGet("$JIKAN_BASE/top/anime?filter=favorite&limit=12&sfw")?.optJSONArray("data")?.let(::parseJikanArray).orEmpty()
            .ifEmpty { topRated.filter { (it.seasonYear ?: 9999) <= 2012 } }
        val trending = seasonNow.ifEmpty { popular }
        if (trending.isEmpty() && popular.isEmpty() && topRated.isEmpty()) return null
        return AnimeHomeFeed(
            heroBanner = trending.take(6),
            trending = trending,
            currentSeason = seasonNow,
            popular = popular,
            topRated = topRated,
            upcoming = upcoming,
            movies = movies,
            classics = classics,
            completedHits = topRated.filter { it.status == AnimeAiringStatus.FINISHED }.take(12),
            fetchedAtMs = nowMs,
            isFromCache = false,
            source = CatalogSource.JIKAN_MAL_LIVE
        )
    }

    private suspend fun fetchJikanExplore(
        filter: AnimeCatalogFilter,
        page: Int,
        limit: Int
    ): AnimeCatalogPage? {
        val seasonObj = filter.season
        val yearVal = filter.year
        val canUseSeasonEndpoint = seasonObj != null && yearVal != null &&
            filter.query.isBlank() && filter.genre.isNullOrBlank() &&
            filter.status == null && filter.minScorePercent == null
        if (canUseSeasonEndpoint) {
            val sName = seasonObj!!.apiValue.lowercase()
            val sFilter = filter.format?.let { fmt ->
                when (fmt) {
                    AnimeFormat.TV, AnimeFormat.TV_SHORT -> "&filter=tv"
                    AnimeFormat.MOVIE -> "&filter=movie"
                    AnimeFormat.OVA -> "&filter=ova"
                    AnimeFormat.ONA -> "&filter=ona"
                    AnimeFormat.SPECIAL -> "&filter=special"
                    AnimeFormat.MUSIC -> "&filter=music"
                }
            }.orEmpty()
            val root = executeJikanGet("$JIKAN_BASE/seasons/$yearVal/$sName?page=$page&limit=${limit.coerceIn(1, 25)}&sfw$sFilter")
            if (root != null) {
                val items = parseJikanArray(root.optJSONArray("data"))
                val hasNext = root.optJSONObject("pagination")?.optBoolean("has_next_page", false) ?: false
                return AnimeCatalogPage(
                    items = items,
                    currentPage = page,
                    hasNextPage = hasNext,
                    isFromCache = false,
                    source = CatalogSource.JIKAN_MAL_LIVE
                )
            }
        }

        val params = mutableListOf("page=$page", "limit=${limit.coerceIn(1, 25)}")
        if (!filter.includeAdult) params += "sfw"
        if (filter.query.isNotBlank()) {
            params += "q=${URLEncoder.encode(filter.query.trim(), StandardCharsets.UTF_8.name())}"
        }
        filter.format?.let { fmt ->
            val typeStr = when (fmt) {
                AnimeFormat.TV, AnimeFormat.TV_SHORT -> "tv"
                AnimeFormat.MOVIE -> "movie"
                AnimeFormat.OVA -> "ova"
                AnimeFormat.ONA -> "ona"
                AnimeFormat.SPECIAL -> "special"
                AnimeFormat.MUSIC -> "music"
            }
            params += "type=$typeStr"
        }
        filter.genre?.takeIf { it.isNotBlank() }?.let { g ->
            UnifiedCategoryBridge.toMalGenreId(g)?.let { gid -> params += "genres=$gid" }
        }
        yearVal?.let { yr ->
            params += "start_date=$yr-01-01"
            params += "end_date=$yr-12-31"
        }
        filter.status?.let { st ->
            when (st) {
                AnimeAiringStatus.RELEASING -> params += "status=airing"
                AnimeAiringStatus.FINISHED -> params += "status=complete"
                AnimeAiringStatus.NOT_YET_RELEASED -> params += "status=upcoming"
                else -> Unit
            }
        }
        filter.minScorePercent?.takeIf { it > 0 }?.let { minPct ->
            params += "min_score=${minPct / 10.0}"
        }
        val orderBy = when (filter.sort) {
            AnimeSortOption.SCORE_DESC -> "score"
            AnimeSortOption.START_DATE_DESC -> "start_date"
            AnimeSortOption.POPULARITY_DESC, AnimeSortOption.TRENDING_DESC -> "members"
            AnimeSortOption.UPDATED_AT_DESC -> "score"
        }
        params += "order_by=$orderBy"
        params += "sort=desc"

        val root = executeJikanGet("$JIKAN_BASE/anime?${params.joinToString("&")}") ?: return null
        val items = parseJikanArray(root.optJSONArray("data"))
        val hasNext = root.optJSONObject("pagination")?.optBoolean("has_next_page", false) ?: false
        return AnimeCatalogPage(
            items = items,
            currentPage = page,
            hasNextPage = hasNext,
            isFromCache = false,
            source = CatalogSource.JIKAN_MAL_LIVE
        )
    }

    private suspend fun fetchJikanDetail(malId: Int, preferredId: Int): AnimeFullDetail? {
        val obj = executeJikanGet("$JIKAN_BASE/anime/$malId/full")?.optJSONObject("data") ?: return null
        val base = parseJikanItem(obj, overrideAnilistId = preferredId) ?: return null
        val aired = obj.optJSONObject("aired")
        val startDate = aired?.optString("from")?.take(10)?.takeIf { it.isNotBlank() && it != "null" }
        val endDate = aired?.optString("to")?.take(10)?.takeIf { it.isNotBlank() && it != "null" }
        val trailer = obj.optJSONObject("trailer")?.optString("youtube_id")?.takeIf { it.isNotBlank() && it != "null" }?.let { ytId ->
            AnimeTrailerInfo(site = "youtube", id = ytId, thumbnailUrl = obj.optJSONObject("trailer")?.optJSONObject("images")?.optString("maximum_image_url"))
        }
        val tags = buildList {
            obj.optJSONArray("themes")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            obj.optJSONArray("demographics")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
        val relations = buildList {
            obj.optJSONArray("relations")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONObject(i) ?: continue
                    val relType = row.optString("relation", "Related")
                    val entries = row.optJSONArray("entry") ?: continue
                    for (j in 0 until entries.length()) {
                        val e = entries.optJSONObject(j) ?: continue
                        if (!e.optString("type").equals("anime", ignoreCase = true)) continue
                        val relMalId = e.optInt("mal_id", -1)
                        if (relMalId > 0) {
                            add(
                                AnimeRelationSummary(
                                    relationType = relType,
                                    item = AnimeCatalogItem(
                                        anilistId = malToAnilistKnown[relMalId] ?: -relMalId,
                                        malId = relMalId,
                                        titleRomaji = e.optString("name", "Anime #$relMalId")
                                    )
                                )
                            )
                        }
                    }
                }
            }
        }.take(12)

        // Enrich with live Episodes, Characters, and Recommendations from MyAnimeList/Jikan
        val episodesMeta = runCatching {
            val arr = executeJikanGet("$JIKAN_BASE/anime/$malId/episodes?page=1")?.optJSONArray("data")
            buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val ep = arr.optJSONObject(i) ?: continue
                        val epNum = ep.optInt("mal_id", i + 1)
                        val title = ep.optString("title").takeIf { it.isNotBlank() && it != "null" } ?: "Episode $epNum"
                        add(
                            AnimeEpisodeMeta(
                                number = epNum,
                                title = title,
                                siteName = "MyAnimeList"
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())

        val charactersList = runCatching {
            val arr = executeJikanGet("$JIKAN_BASE/anime/$malId/characters")?.optJSONArray("data")
            buildList {
                if (arr != null) {
                    for (i in 0 until minOf(arr.length(), 16)) {
                        val row = arr.optJSONObject(i) ?: continue
                        val ch = row.optJSONObject("character") ?: continue
                        val imgObj = ch.optJSONObject("images")
                        val imgUrl = imgObj?.optJSONObject("webp")?.optString("image_url")
                            ?.takeIf { it.isNotBlank() && it != "null" }
                            ?: imgObj?.optJSONObject("jpg")?.optString("image_url")?.takeIf { it.isNotBlank() && it != "null" }
                        val vaArr = row.optJSONArray("voice_actors")
                        var jaVa: String? = null
                        if (vaArr != null) {
                            for (j in 0 until vaArr.length()) {
                                val v = vaArr.optJSONObject(j) ?: continue
                                if (v.optString("language").equals("Japanese", ignoreCase = true)) {
                                    jaVa = v.optJSONObject("person")?.optString("name")?.takeIf { it.isNotBlank() }
                                    break
                                }
                            }
                        }
                        add(
                            AnimeCharacterSummary(
                                id = ch.optInt("mal_id", i),
                                name = ch.optString("name", "Unknown"),
                                role = row.optString("role", "Supporting"),
                                imageUrl = imgUrl,
                                voiceActorName = jaVa
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())

        val recommendationsList = runCatching {
            val arr = executeJikanGet("$JIKAN_BASE/anime/$malId/recommendations")?.optJSONArray("data")
            buildList {
                if (arr != null) {
                    for (i in 0 until minOf(arr.length(), 14)) {
                        val entry = arr.optJSONObject(i)?.optJSONObject("entry") ?: continue
                        val recMalId = entry.optInt("mal_id", -1)
                        if (recMalId <= 0) continue
                        val imgObj = entry.optJSONObject("images")
                        val cover = imgObj?.optJSONObject("webp")?.optString("large_image_url")
                            ?.takeIf { it.isNotBlank() && it != "null" }
                            ?: imgObj?.optJSONObject("jpg")?.optString("large_image_url")?.takeIf { it.isNotBlank() && it != "null" }
                            ?: imgObj?.optJSONObject("jpg")?.optString("image_url")?.takeIf { it.isNotBlank() && it != "null" }
                        add(
                            AnimeCatalogItem(
                                anilistId = malToAnilistKnown[recMalId] ?: -recMalId,
                                malId = recMalId,
                                titleRomaji = entry.optString("title", "Anime #$recMalId"),
                                coverUrl = cover,
                                bannerUrl = cover
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())

        return AnimeFullDetail(
            item = base,
            startDateFormatted = startDate,
            endDateFormatted = endDate,
            sourceMaterial = obj.optString("source").takeIf { it.isNotBlank() && it != "null" },
            tags = tags,
            favourites = obj.optInt("favorites", 0),
            trailer = trailer,
            streamingEpisodes = episodesMeta,
            characters = charactersList,
            relations = relations,
            recommendations = recommendationsList,
            isFromCache = false,
            source = CatalogSource.JIKAN_MAL_LIVE
        )
    }

    private suspend fun fetchJikanSchedule(day: DayOfWeek, baseEpochSec: Long): List<AiringScheduleEntry> {
        val filterName = day.name.lowercase()
        val arr = executeJikanGet("$JIKAN_BASE/schedules?filter=$filterName&sfw&limit=25")?.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val anime = parseJikanItem(obj) ?: continue
                add(
                    AiringScheduleEntry(
                        scheduleId = anime.malId ?: anime.anilistId,
                        episode = 1,
                        airingAtEpochSec = baseEpochSec + (i * 1800L),
                        anime = anime
                    )
                )
            }
        }
    }

    internal fun parseJikanArray(arr: JSONArray?): List<AnimeCatalogItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { parseJikanItem(it)?.let(::add) }
            }
        }
    }

    internal fun parseJikanItem(obj: JSONObject, overrideAnilistId: Int? = null): AnimeCatalogItem? {
        val malId = obj.optInt("mal_id", -1)
        if (malId <= 0) return null
        val resolvedId = overrideAnilistId ?: malToAnilistKnown[malId] ?: -malId
        val images = obj.optJSONObject("images")
        val webp = images?.optJSONObject("webp")
        val jpg = images?.optJSONObject("jpg")
        val cover = listOfNotNull(
            webp?.optString("large_image_url"),
            webp?.optString("image_url"),
            jpg?.optString("large_image_url"),
            jpg?.optString("image_url")
        ).firstOrNull { it.isNotBlank() && it != "null" }
        val genres = buildList {
            obj.optJSONArray("genres")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
        val studios = buildList {
            obj.optJSONArray("studios")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
        val synonyms = buildList {
            obj.optJSONArray("title_synonyms")?.let { arr ->
                for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
        val scorePct = obj.optDouble("score").takeIf { !it.isNaN() && it > 0.0 }?.let { (it * 10.0).toInt() }
        val status = UnifiedCategoryBridge.airingStatusFromMal(obj.optString("status"))
        val format = UnifiedCategoryBridge.formatFromMalMediaType(obj.optString("type"))
        val season = AnimeSeason.fromApi(obj.optString("season"))
        val year = obj.optInt("year", -1).takeIf { it > 0 }
        return AnimeCatalogItem(
            anilistId = resolvedId,
            malId = malId,
            titleEnglish = obj.optString("title_english").takeIf { it.isNotBlank() && it != "null" },
            titleRomaji = obj.optString("title").takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
            titleNative = obj.optString("title_japanese").takeIf { it.isNotBlank() && it != "null" },
            synonyms = synonyms,
            coverUrl = cover,
            bannerUrl = cover,
            format = format,
            status = status,
            season = season,
            seasonYear = year,
            episodes = obj.optInt("episodes", -1).takeIf { it > 0 },
            averageScore = scorePct,
            popularity = obj.optInt("members", 0),
            genres = genres,
            studios = studios,
            synopsis = cleanHtmlText(obj.optString("synopsis"))
        )
    }

    private fun parseHomeFeedFromDataJson(data: JSONObject, fetchedAtMs: Long, isFromCache: Boolean): AnimeHomeFeed {
        val trending = parseMediaArray(data.optJSONObject("trending")?.optJSONArray("media"))
        val currentSeason = parseMediaArray(data.optJSONObject("currentSeason")?.optJSONArray("media"))
        val popular = parseMediaArray(data.optJSONObject("popular")?.optJSONArray("media"))
        val topRated = parseMediaArray(data.optJSONObject("topRated")?.optJSONArray("media"))
        val upcoming = parseMediaArray(data.optJSONObject("upcoming")?.optJSONArray("media"))
        val movies = parseMediaArray(data.optJSONObject("movies")?.optJSONArray("media"))
        val classics = parseMediaArray(data.optJSONObject("classics")?.optJSONArray("media"))
        val completedHits = parseMediaArray(data.optJSONObject("completedHits")?.optJSONArray("media"))
        val hero = (trending.filter { !it.bannerUrl.isNullOrBlank() } + currentSeason.filter { !it.bannerUrl.isNullOrBlank() })
            .distinctBy { it.anilistId }
            .take(6)
            .ifEmpty { trending.take(5) }
        return AnimeHomeFeed(
            heroBanner = hero,
            trending = trending,
            currentSeason = currentSeason,
            popular = popular,
            topRated = topRated,
            upcoming = upcoming,
            movies = movies,
            classics = classics,
            completedHits = completedHits,
            fetchedAtMs = fetchedAtMs,
            isFromCache = isFromCache
        )
    }

    private fun parseMediaArray(arr: JSONArray?): List<AnimeCatalogItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { obj ->
                    parseCatalogItem(obj)?.let { add(it) }
                }
            }
        }
    }

    private fun parseCatalogItem(obj: JSONObject): AnimeCatalogItem? {
        val id = obj.optInt("id", -1)
        if (id <= 0) return null
        val titleObj = obj.optJSONObject("title")
        val coverObj = obj.optJSONObject("coverImage")
        val genres = buildList {
            val gArr = obj.optJSONArray("genres")
            if (gArr != null) {
                for (i in 0 until gArr.length()) {
                    val g = gArr.optString(i).trim()
                    if (g.isNotEmpty()) add(g)
                }
            }
        }
        val synonyms = buildList {
            val sArr = obj.optJSONArray("synonyms")
            if (sArr != null) {
                for (i in 0 until sArr.length()) {
                    val s = sArr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }
        val studios = buildList {
            val stArr = obj.optJSONObject("studios")?.optJSONArray("nodes")
            if (stArr != null) {
                for (i in 0 until stArr.length()) {
                    val n = stArr.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                    if (n.isNotEmpty()) add(n)
                }
            }
        }
        val nextAir = obj.optJSONObject("nextAiringEpisode")
        return AnimeCatalogItem(
            anilistId = id,
            malId = obj.optInt("idMal", -1).takeIf { it > 0 },
            titleEnglish = titleObj?.optString("english")?.takeIf { it.isNotBlank() && it != "null" },
            titleRomaji = titleObj?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty(),
            titleNative = titleObj?.optString("native")?.takeIf { it.isNotBlank() && it != "null" },
            synonyms = synonyms,
            coverUrl = coverObj?.optString("extraLarge")?.takeIf { it.isNotBlank() && it != "null" }
                ?: coverObj?.optString("large")?.takeIf { it.isNotBlank() && it != "null" },
            bannerUrl = obj.optString("bannerImage").takeIf { it.isNotBlank() && it != "null" },
            format = AnimeFormat.fromApi(obj.optString("format")),
            status = AnimeAiringStatus.fromApi(obj.optString("status")),
            season = AnimeSeason.fromApi(obj.optString("season")),
            seasonYear = obj.optInt("seasonYear", -1).takeIf { it > 0 },
            episodes = obj.optInt("episodes", -1).takeIf { it > 0 },
            durationMinutes = obj.optInt("duration", -1).takeIf { it > 0 },
            averageScore = obj.optInt("averageScore", -1).takeIf { it > 0 },
            popularity = obj.optInt("popularity", 0),
            genres = genres,
            studios = studios,
            synopsis = cleanHtmlText(obj.optString("description")),
            isAdult = obj.optBoolean("isAdult", false),
            nextAiringEpisode = nextAir?.optInt("episode", -1)?.takeIf { it > 0 },
            nextAiringAtEpochSec = nextAir?.optLong("airingAt", 0L)?.takeIf { it > 0L }
        )
    }

    private fun parseFullDetail(m: JSONObject): AnimeFullDetail {
        val base = parseCatalogItem(m) ?: throw IllegalStateException("Invalid media node")
        val tags = buildList {
            val arr = m.optJSONArray("tags")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val t = arr.optJSONObject(i) ?: continue
                    if (!t.optBoolean("isMediaSpoiler", false)) {
                        val name = t.optString("name").trim()
                        if (name.isNotEmpty()) add(name)
                    }
                }
            }
        }.take(14)

        val trailer = m.optJSONObject("trailer")?.let { tr ->
            val site = tr.optString("site")
            val id = tr.optString("id")
            if (site.isNotBlank() && id.isNotBlank()) {
                AnimeTrailerInfo(site, id, tr.optString("thumbnail").takeIf { it.isNotBlank() })
            } else null
        }

        val streamingEps = buildList {
            val arr = m.optJSONArray("streamingEpisodes")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val ep = arr.optJSONObject(i) ?: continue
                    val rawTitle = ep.optString("title").trim()
                    val epNum = Regex("""Episode\s+(\d+)""", RegexOption.IGNORE_CASE)
                        .find(rawTitle)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: (i + 1)
                    add(
                        AnimeEpisodeMeta(
                            number = epNum,
                            title = rawTitle.ifBlank { "Episode $epNum" },
                            thumbnailUrl = ep.optString("thumbnail").takeIf { it.isNotBlank() },
                            siteName = ep.optString("site").takeIf { it.isNotBlank() },
                            externalUrl = ep.optString("url").takeIf { it.isNotBlank() },
                            durationMinutes = base.durationMinutes
                        )
                    )
                }
            }
        }.sortedBy { it.number }

        val characters = buildList {
            val edges = m.optJSONObject("characters")?.optJSONArray("edges")
            if (edges != null) {
                for (i in 0 until edges.length()) {
                    val edge = edges.optJSONObject(i) ?: continue
                    val node = edge.optJSONObject("node") ?: continue
                    val va = edge.optJSONArray("voiceActors")?.optJSONObject(0)?.optJSONObject("name")?.optString("full")
                    add(
                        AnimeCharacterSummary(
                            id = node.optInt("id"),
                            name = node.optJSONObject("name")?.optString("full").orEmpty(),
                            role = edge.optString("role").replace("_", " "),
                            imageUrl = node.optJSONObject("image")?.optString("large")?.takeIf { it.isNotBlank() }
                                ?: node.optJSONObject("image")?.optString("medium")?.takeIf { it.isNotBlank() },
                            voiceActorName = va?.takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }

        val relations = buildList {
            val edges = m.optJSONObject("relations")?.optJSONArray("edges")
            if (edges != null) {
                for (i in 0 until edges.length()) {
                    val edge = edges.optJSONObject(i) ?: continue
                    val node = edge.optJSONObject("node") ?: continue
                    val relType = edge.optString("relationType").replace("_", " ")
                    val item = parseCatalogItem(node) ?: continue
                    if (!item.isAdult) add(AnimeRelationSummary(relType, item))
                }
            }
        }

        val recommendations = buildList {
            val nodes = m.optJSONObject("recommendations")?.optJSONArray("nodes")
            if (nodes != null) {
                for (i in 0 until nodes.length()) {
                    val recObj = nodes.optJSONObject(i)?.optJSONObject("mediaRecommendation") ?: continue
                    val item = parseCatalogItem(recObj) ?: continue
                    if (!item.isAdult) add(item)
                }
            }
        }.distinctBy { it.anilistId }

        return AnimeFullDetail(
            item = base,
            startDateFormatted = formatFuzzyDate(m.optJSONObject("startDate")),
            endDateFormatted = formatFuzzyDate(m.optJSONObject("endDate")),
            sourceMaterial = m.optString("source").takeIf { it.isNotBlank() && it != "null" }?.replace("_", " "),
            tags = tags,
            favourites = m.optInt("favourites", 0),
            trailer = trailer,
            streamingEpisodes = streamingEps,
            characters = characters,
            relations = relations,
            recommendations = recommendations
        )
    }

    private fun formatFuzzyDate(obj: JSONObject?): String? {
        if (obj == null) return null
        val y = obj.optInt("year", -1)
        val m = obj.optInt("month", -1)
        val d = obj.optInt("day", -1)
        if (y <= 0) return null
        return buildString {
            append(y)
            if (m > 0) append("-${m.toString().padStart(2, '0')}")
            if (d > 0) append("-${d.toString().padStart(2, '0')}")
        }
    }

    private fun cleanHtmlText(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "null") return null
        return raw
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#039;", "'")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
            .takeIf { it.isNotBlank() }
    }
}
