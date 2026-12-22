package com.aniflow.core.ui.anime

import com.aniflow.core.common.anime.AniSkipInterval
import com.aniflow.core.common.anime.AniSkipJsonParser
import com.aniflow.core.common.anime.EpisodeGuideEntry
import com.aniflow.core.common.anime.JikanEpisodeGuideParser
import com.aniflow.core.common.anime.SeaDexJsonParser
import com.aniflow.core.common.anime.SeaDexReleasePick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Live external ecosystem data source powering ultra-comfort UX:
 * - AniSkip API v2 (OP / ED / Recap skip intervals)
 * - SeaDex (`releases.moe`) best curated anime release picks
 * - Jikan v4 episode guide (titles, air dates, filler & recap flags)
 * - MAL ID -> AniList ID resolution (with graceful `-malId` fallback)
 */
object ExternalIntegrationsRepository {

    private const val USER_AGENT = "NyaaFlow-Android/8.0.0"
    private const val SIX_HOURS_MS = 6L * 60L * 60L * 1000L
    private const val TWELVE_HOURS_MS = 12L * 60L * 60L * 1000L
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private data class TimedCache<T>(val value: T, val tsMs: Long)

    private val aniSkipCache = ConcurrentHashMap<String, TimedCache<List<AniSkipInterval>>>()
    private val seaDexCache = ConcurrentHashMap<Int, TimedCache<List<SeaDexReleasePick>>>()
    private val episodeGuideCache = ConcurrentHashMap<Int, TimedCache<Map<Int, EpisodeGuideEntry>>>()
    private val malToAnilistCache = ConcurrentHashMap<Int, TimedCache<Int>>()

    suspend fun fetchAniSkipTimestamps(
        malId: Int,
        episodeNumber: Int
    ): List<AniSkipInterval> = withContext(Dispatchers.IO) {
        if (malId <= 0 || episodeNumber <= 0) return@withContext emptyList()
        val key = "${malId}_$episodeNumber"
        val now = System.currentTimeMillis()
        aniSkipCache[key]?.takeIf { now - it.tsMs < TWELVE_HOURS_MS }?.let { return@withContext it.value }

        val url = "https://api.aniskip.com/v2/skip-times/$malId/$episodeNumber" +
            "?types[]=op&types[]=ed&types[]=recap&types[]=mixed-op&types[]=mixed-ed&episodeLength=0"

        val parsed = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) emptyList()
                else AniSkipJsonParser.parse(res.body?.string())
            }
        }.getOrDefault(emptyList())

        if (parsed.isNotEmpty()) {
            aniSkipCache[key] = TimedCache(parsed, now)
        }
        parsed
    }

    suspend fun fetchSeaDexBestReleases(anilistId: Int): List<SeaDexReleasePick> =
        withContext(Dispatchers.IO) {
            if (anilistId <= 0) return@withContext emptyList()
            val now = System.currentTimeMillis()
            seaDexCache[anilistId]?.takeIf { now - it.tsMs < SIX_HOURS_MS }?.let { return@withContext it.value }

            val url = "https://releases.moe/api/collections/entries/records?filter=(alID=$anilistId)&expand=trs"
            val parsed = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) emptyList()
                    else SeaDexJsonParser.parse(res.body?.string())
                }
            }.getOrDefault(emptyList())

            seaDexCache[anilistId] = TimedCache(parsed, now)
            parsed
        }

    suspend fun fetchJikanEpisodeGuide(malId: Int): Map<Int, EpisodeGuideEntry> =
        withContext(Dispatchers.IO) {
            if (malId <= 0) return@withContext emptyMap()
            val now = System.currentTimeMillis()
            episodeGuideCache[malId]?.takeIf { now - it.tsMs < SIX_HOURS_MS }?.let { return@withContext it.value }

            val combined = linkedMapOf<Int, EpisodeGuideEntry>()
            runCatching {
                for (page in 1..2) {
                    val url = "https://api.jikan.moe/v4/anime/$malId/episodes?page=$page"
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", USER_AGENT)
                        .build()
                    val parsedPage = client.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) null
                        else JikanEpisodeGuideParser.parsePage(res.body?.string())
                    } ?: break
                    combined.putAll(parsedPage.entries)
                    if (!parsedPage.hasNextPage) break
                }
            }

            if (combined.isNotEmpty()) {
                episodeGuideCache[malId] = TimedCache(combined, now)
            }
            combined
        }

    suspend fun resolveMalIdToAnilistId(malId: Int): Int? = withContext(Dispatchers.IO) {
        if (malId <= 0) return@withContext null
        val now = System.currentTimeMillis()
        malToAnilistCache[malId]?.takeIf { now - it.tsMs < TWELVE_HOURS_MS }?.let { return@withContext it.value }

        val resolved = runCatching {
            val payload = JSONObject().apply {
                put("query", "query(\$idMal: Int) { Media(idMal: \$idMal, type: ANIME) { id } }")
                put("variables", JSONObject().apply { put("idMal", malId) })
            }
            val req = Request.Builder()
                .url("https://graphql.anilist.co")
                .header("User-Agent", USER_AGENT)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) null
                else {
                    val raw = res.body?.string().orEmpty()
                    val id = JSONObject(raw)
                        .optJSONObject("data")
                        ?.optJSONObject("Media")
                        ?.optInt("id", 0) ?: 0
                    id.takeIf { it > 0 }
                }
            }
        }.getOrNull()

        val resultId = resolved ?: -malId
        if (resolved != null) {
            malToAnilistCache[malId] = TimedCache(resolved, now)
        }
        resultId
    }
}
