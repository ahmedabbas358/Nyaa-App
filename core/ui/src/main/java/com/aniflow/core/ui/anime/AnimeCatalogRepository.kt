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
import com.aniflow.core.common.anime.AnimeTrailerInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Live Anime Catalog provider backed by the official public AniList GraphQL API (https://graphql.anilist.co).
 * - Multi-alias single-request Home Feed (avoids rate limits & loads in ~400ms!)
 * - Paginated Explore/Library filtering (format, genre, year, season, status, minScore, sort, query)
 * - Rich Anime Detail (characters, voice actors, relations, official trailer, streamingEpisodes, recommendations)
 * - Weekly Airing Schedule Calendar
 * - Disk + RAM TTL cache with graceful offline stale fallback (never shows fake placeholder data!)
 */
object AnimeCatalogRepository {

    private const val ANILIST_ENDPOINT = "https://graphql.anilist.co"
    private const val PREFS_CACHE = "nyaaflow_catalog_cache_v1"
    private const val KEY_HOME_FEED = "home_feed_json"
    private const val KEY_HOME_TS = "home_feed_ts"
    private const val HOME_TTL_MS = 20L * 60 * 1000L
    private const val PAGE_TTL_MS = 10L * 60 * 1000L
    private const val DETAIL_TTL_MS = 60L * 60 * 1000L
    private const val SCHEDULE_TTL_MS = 15L * 60 * 1000L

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
    @Volatile
    private var homeMemoryCache: TimedValue<AnimeHomeFeed>? = null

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
     * Falls back seamlessly to cached data when offline.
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
        val diskParsed = diskRaw?.let { runCatching { parseHomeFeedFromDataJson(JSONObject(it), diskTs, true) }.getOrNull() }
        if (!forceRefresh && diskParsed != null && now - diskTs < HOME_TTL_MS && !diskParsed.isEmpty) {
            homeMemoryCache = TimedValue(diskParsed, diskTs)
            return@withContext Result.success(diskParsed)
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

        val networkRes = executeGraphQl(query, variables)
        if (networkRes.isSuccess) {
            val dataObj = networkRes.getOrNull()?.optJSONObject("data")
            if (dataObj != null) {
                val feed = parseHomeFeedFromDataJson(dataObj, now, false)
                homeMemoryCache = TimedValue(feed, now)
                prefs.edit()
                    .putString(KEY_HOME_FEED, dataObj.toString())
                    .putLong(KEY_HOME_TS, now)
                    .apply()
                return@withContext Result.success(feed)
            }
        }

        // Offline graceful fallback to stale disk cache
        if (diskParsed != null && !diskParsed.isEmpty) {
            return@withContext Result.success(diskParsed)
        }
        Result.failure(networkRes.exceptionOrNull() ?: IllegalStateException("Unable to load anime catalog"))
    }

    /**
     * Live filtered & paginated Anime Library exploration via AniList GraphQL.
     */
    suspend fun exploreCatalog(
        filter: AnimeCatalogFilter,
        page: Int = 1,
        perPage: Int = 24
    ): Result<AnimeCatalogPage> = withContext(Dispatchers.IO) {
        val cacheKey = "${filter.hashCode()}_p${page}_n$perPage"
        val now = System.currentTimeMillis()
        pageCache[cacheKey]?.takeIf { now - it.ts < PAGE_TTL_MS }?.let {
            return@withContext Result.success(it.value.copy(isFromCache = true))
        }

        val varDefs = mutableListOf("${"$"}page: Int", "${"$"}perPage: Int", "${"$"}sort: [MediaSort]")
        val args = mutableListOf("type: ANIME", "sort: ${"$"}sort")
        val variables = JSONObject().apply {
            put("page", page)
            put("perPage", perPage)
            put("sort", JSONArray().put(filter.sort.apiValue))
        }
        if (!filter.includeAdult) {
            args += "isAdult: false"
        }
        if (filter.query.isNotBlank()) {
            varDefs += "${"$"}search: String"
            args += "search: ${"$"}search"
            variables.put("search", filter.query.trim())
        }
        if (filter.format != null) {
            varDefs += "${"$"}format: MediaFormat"
            args += "format: ${"$"}format"
            variables.put("format", filter.format.apiValue)
        }
        if (!filter.genre.isNullOrBlank()) {
            varDefs += "${"$"}genre: String"
            args += "genre: ${"$"}genre"
            variables.put("genre", filter.genre)
        }
        if (filter.year != null) {
            varDefs += "${"$"}seasonYear: Int"
            args += "seasonYear: ${"$"}seasonYear"
            variables.put("seasonYear", filter.year)
        }
        if (filter.season != null) {
            varDefs += "${"$"}season: MediaSeason"
            args += "season: ${"$"}season"
            variables.put("season", filter.season.apiValue)
        }
        if (filter.status != null) {
            varDefs += "${"$"}status: MediaStatus"
            args += "status: ${"$"}status"
            variables.put("status", filter.status.apiValue)
        }
        if (filter.minScorePercent != null && filter.minScorePercent > 0) {
            varDefs += "${"$"}minScore: Int"
            args += "averageScore_greater: ${"$"}minScore"
            variables.put("minScore", filter.minScorePercent - 1)
        }

        val query = """
            query (${varDefs.joinToString(", ")}) {
              Page(page: ${"$"}page, perPage: ${"$"}perPage) {
                pageInfo { currentPage hasNextPage }
                media(${args.joinToString(", ")}) { $MEDIA_CARD_FIELDS }
              }
            }
        """.trimIndent()

        val res = executeGraphQl(query, variables)
        if (res.isFailure) {
            pageCache[cacheKey]?.let {
                return@withContext Result.success(it.value.copy(isFromCache = true))
            }
            return@withContext Result.failure(res.exceptionOrNull() ?: IllegalStateException("Catalog request failed"))
        }

        val pageObj = res.getOrNull()?.optJSONObject("data")?.optJSONObject("Page")
            ?: return@withContext Result.failure(IllegalStateException("Malformed catalog response"))
        val hasNext = pageObj.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false) ?: false
        val items = parseMediaArray(pageObj.optJSONArray("media"))
        val catalogPage = AnimeCatalogPage(items = items, currentPage = page, hasNextPage = hasNext, isFromCache = false)
        pageCache[cacheKey] = TimedValue(catalogPage, now)
        Result.success(catalogPage)
    }

    /**
     * Fetches rich details for a single AniList title (characters, relations, trailer, episodes, recommendations).
     */
    suspend fun fetchAnimeDetail(
        anilistId: Int,
        forceRefresh: Boolean = false
    ): Result<AnimeFullDetail> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            detailCache[anilistId]?.takeIf { now - it.ts < DETAIL_TTL_MS }?.let {
                return@withContext Result.success(it.value.copy(isFromCache = true))
            }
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
        val res = executeGraphQl(query, variables)
        if (res.isFailure) {
            detailCache[anilistId]?.let {
                return@withContext Result.success(it.value.copy(isFromCache = true))
            }
            return@withContext Result.failure(res.exceptionOrNull() ?: IllegalStateException("Detail request failed"))
        }

        val m = res.getOrNull()?.optJSONObject("data")?.optJSONObject("Media")
            ?: return@withContext Result.failure(IllegalStateException("Anime not found"))
        val detail = parseFullDetail(m)
        detailCache[anilistId] = TimedValue(detail, now)
        Result.success(detail)
    }

    /**
     * Fetches real airing schedule entries in the epoch-second range [fromEpochSec, toEpochSec].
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
        val res = executeGraphQl(query, variables)
        if (res.isFailure) {
            scheduleCache[bucketKey]?.let { return@withContext Result.success(it.value) }
            return@withContext Result.failure(res.exceptionOrNull() ?: IllegalStateException("Schedule failed"))
        }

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
        scheduleCache[bucketKey] = TimedValue(list, now)
        Result.success(list)
    }

    /**
     * Quick lookup by MAL ID for bridging Nyaa release pages directly into the full Anime Details page.
     */
    suspend fun findAnilistIdByMalId(malId: Int): Int? = withContext(Dispatchers.IO) {
        val query = """
            query (${"$"}malId: Int) {
              Media(idMal: ${"$"}malId, type: ANIME) { id }
            }
        """.trimIndent()
        val res = executeGraphQl(query, JSONObject().put("malId", malId))
        res.getOrNull()?.optJSONObject("data")?.optJSONObject("Media")?.optInt("id")?.takeIf { it > 0 }
    }

    fun getCachedCatalogSnapshot(): List<AnimeCatalogItem> = buildList {
        homeMemoryCache?.value?.allUniqueItems()?.let { addAll(it) }
        pageCache.values.forEach { addAll(it.value.items) }
    }.distinctBy { it.anilistId }

    private fun executeGraphQl(query: String, variables: JSONObject): Result<JSONObject> {
        return try {
            val payload = JSONObject().apply {
                put("query", query)
                put("variables", variables)
            }
            val request = Request.Builder()
                .url(ANILIST_ENDPOINT)
                .header("Accept", "application/json")
                .header("User-Agent", "NyaaFlow-Android/6.0")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            client.newCall(request).execute().use { response ->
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
