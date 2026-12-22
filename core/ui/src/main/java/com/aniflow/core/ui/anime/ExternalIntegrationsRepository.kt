package com.aniflow.core.ui.anime

import com.aniflow.core.common.anime.AniSkipInterval
import com.aniflow.core.common.anime.AniSkipJsonParser
import com.aniflow.core.common.anime.AnimeToshoEntry
import com.aniflow.core.common.anime.AnimeToshoJsonParser
import com.aniflow.core.common.anime.EpisodeGuideEntry
import com.aniflow.core.common.anime.JikanEpisodeGuideParser
import com.aniflow.core.common.anime.SeaDexJsonParser
import com.aniflow.core.common.anime.SeaDexReleasePick
import com.aniflow.core.common.anime.TraceMoeJsonParser
import com.aniflow.core.common.anime.TraceMoeMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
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
    private val animeToshoCache = ConcurrentHashMap<String, TimedCache<List<AnimeToshoEntry>>>()
    private const val TWO_HOURS_MS = 2L * 60L * 60L * 1000L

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

    /**
     * Fetches matching AnimeTosho entries (direct downloads + extracted subtitle attachments)
     * by exact BitTorrent infoHash first, falling back to title search.
     */
    suspend fun fetchAnimeToshoEntries(
        infoHash: String?,
        fallbackQuery: String?
    ): List<AnimeToshoEntry> = withContext(Dispatchers.IO) {
        val queryTerm = infoHash?.trim()?.takeIf { it.length >= 32 }
            ?: fallbackQuery?.trim()?.takeIf { it.length >= 3 }
            ?: return@withContext emptyList()
        val cacheKey = queryTerm.lowercase()
        val now = System.currentTimeMillis()
        animeToshoCache[cacheKey]?.takeIf { now - it.tsMs < TWO_HOURS_MS }?.let { return@withContext it.value }

        val encoded = URLEncoder.encode(queryTerm, StandardCharsets.UTF_8.name())
        val url = "https://feed.animetosho.org/json?qx=1&q=$encoded"
        val entries = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) emptyList()
                else AnimeToshoJsonParser.parseEntries(res.body?.string())
            }
        }.getOrDefault(emptyList())

        val filtered = if (!infoHash.isNullOrBlank()) {
            entries.filter { it.infoHash.equals(infoHash.trim(), ignoreCase = true) }.ifEmpty { entries.take(3) }
        } else {
            entries.take(3)
        }
        if (filtered.isNotEmpty()) {
            animeToshoCache[cacheKey] = TimedCache(filtered, now)
        }
        filtered
    }

    /**
     * Reverse-searches an anime screenshot image via the official trace.moe API.
     */
    suspend fun searchAnimeByScreenshot(
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg"
    ): Result<List<TraceMoeMatch>> = withContext(Dispatchers.IO) {
        if (imageBytes.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Empty image"))
        runCatching {
            val body = imageBytes.toRequestBody(mimeType.toMediaType())
            val req = Request.Builder()
                .url("https://api.trace.moe/search?anilistInfo")
                .header("User-Agent", USER_AGENT)
                .post(body)
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    error("trace.moe HTTP ${res.code}: ${raw.take(120)}")
                }
                TraceMoeJsonParser.parseMatches(raw)
            }
        }
    }

    /**
     * Validates a user-provided Real-Debrid API token (BYOK).
     */
    suspend fun testRealDebridConnection(apiKey: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val clean = apiKey.trim()
        if (clean.isBlank()) return@withContext false to "Real-Debrid API key is empty"
        try {
            val req = Request.Builder()
                .url("https://api.real-debrid.com/rest/1.0/user")
                .header("Authorization", "Bearer $clean")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) return@withContext false to "Real-Debrid HTTP ${res.code}"
                val obj = JSONObject(raw)
                val user = obj.optString("username", "User")
                val type = obj.optString("type", "free")
                true to "Connected: $user ($type)"
            }
        } catch (e: Exception) {
            false to (e.message ?: "Failed reaching Real-Debrid")
        }
    }

    /**
     * Converts a magnet link into direct high-speed HTTPS stream/download URLs via user's Real-Debrid key.
     */
    suspend fun unrestrictMagnetViaRealDebrid(
        apiKey: String,
        magnetUri: String
    ): Result<List<Pair<String, String>>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) return@withContext Result.failure(IllegalStateException("Configure Real-Debrid API key in Settings"))
        if (!magnetUri.startsWith("magnet:?", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("Real-Debrid requires a valid magnet URI"))
        }
        runCatching {
            val auth = "Bearer $cleanKey"
            // 1. Add magnet
            val addReq = Request.Builder()
                .url("https://api.real-debrid.com/rest/1.0/torrents/addMagnet")
                .header("Authorization", auth)
                .post(FormBody.Builder().add("magnet", magnetUri).build())
                .build()
            val torrentId = client.newCall(addReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("RD addMagnet HTTP ${res.code}: ${raw.take(100)}")
                JSONObject(raw).getString("id")
            }

            // 2. Select all files
            val selectReq = Request.Builder()
                .url("https://api.real-debrid.com/rest/1.0/torrents/selectFiles/$torrentId")
                .header("Authorization", auth)
                .post(FormBody.Builder().add("files", "all").build())
                .build()
            client.newCall(selectReq).execute().use { res ->
                if (res.code !in listOf(200, 202, 204)) {
                    error("RD selectFiles HTTP ${res.code}")
                }
            }

            // 3. Poll torrent info for hoster links
            val infoReq = Request.Builder()
                .url("https://api.real-debrid.com/rest/1.0/torrents/info/$torrentId")
                .header("Authorization", auth)
                .get()
                .build()
            val infoObj = client.newCall(infoReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("RD info HTTP ${res.code}")
                JSONObject(raw)
            }
            val linksArr = infoObj.optJSONArray("links")
            val status = infoObj.optString("status", "")
            if (linksArr == null || linksArr.length() == 0) {
                error("Torrent added to Real-Debrid (status: $status). It is still caching on RD servers.")
            }

            // 4. Unrestrict links (cap at 12 files per call to stay responsive)
            val resolved = mutableListOf<Pair<String, String>>()
            val limit = linksArr.length().coerceAtMost(12)
            for (i in 0 until limit) {
                val rdLink = linksArr.optString(i).takeIf { it.isNotBlank() } ?: continue
                val unReq = Request.Builder()
                    .url("https://api.real-debrid.com/rest/1.0/unrestrict/link")
                    .header("Authorization", auth)
                    .post(FormBody.Builder().add("link", rdLink).build())
                    .build()
                client.newCall(unReq).execute().use { res ->
                    if (res.isSuccessful) {
                        val uObj = JSONObject(res.body?.string().orEmpty())
                        val dl = uObj.optString("download")
                        val fn = uObj.optString("filename", "Episode ${i + 1}")
                        if (dl.isNotBlank()) resolved += fn to dl
                    }
                }
            }
            if (resolved.isEmpty()) error("No unrestricted links returned from Real-Debrid")
            resolved
        }
    }

    /**
     * Validates a user-provided TorBox API token (BYOK).
     */
    suspend fun testTorBoxConnection(apiKey: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val clean = apiKey.trim()
        if (clean.isBlank()) return@withContext false to "TorBox API key is empty"
        try {
            val req = Request.Builder()
                .url("https://api.torbox.app/v1/api/user/me")
                .header("Authorization", "Bearer $clean")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) return@withContext false to "TorBox HTTP ${res.code}"
                val data = JSONObject(raw).optJSONObject("data")
                val email = data?.optString("email")?.takeIf { it.isNotBlank() } ?: "TorBox User"
                val plan = data?.optInt("plan", 0) ?: 0
                true to "Connected: $email (Plan $plan)"
            }
        } catch (e: Exception) {
            false to (e.message ?: "Failed reaching TorBox")
        }
    }

    /**
     * Adds a magnet to TorBox and returns direct HTTPS download/stream links for its files.
     */
    suspend fun unrestrictMagnetViaTorBox(
        apiKey: String,
        magnetUri: String
    ): Result<List<Pair<String, String>>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) return@withContext Result.failure(IllegalStateException("Configure TorBox API key in Settings"))
        if (!magnetUri.startsWith("magnet:?", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("TorBox requires a valid magnet URI"))
        }
        runCatching {
            val auth = "Bearer $cleanKey"
            val createReq = Request.Builder()
                .url("https://api.torbox.app/v1/api/torrents/createtorrent")
                .header("Authorization", auth)
                .post(FormBody.Builder().add("magnet", magnetUri).build())
                .build()
            val torrentId = client.newCall(createReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("TorBox create HTTP ${res.code}: ${raw.take(100)}")
                JSONObject(raw).optJSONObject("data")?.optInt("torrent_id", -1)
                    ?.takeIf { it > 0 }
                    ?: error("TorBox did not return a torrent_id")
            }

            val listReq = Request.Builder()
                .url("https://api.torbox.app/v1/api/torrents/mylist?id=$torrentId&bypass_cache=true")
                .header("Authorization", auth)
                .get()
                .build()
            val dataObj = client.newCall(listReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("TorBox list HTTP ${res.code}")
                JSONObject(raw).optJSONObject("data")
            } ?: error("Torrent added to TorBox (#$torrentId), awaiting cache")

            val filesArr = dataObj.optJSONArray("files")
            if (filesArr == null || filesArr.length() == 0) {
                error("Torrent added to TorBox (#$torrentId). Still caching on TorBox servers.")
            }

            val resolved = mutableListOf<Pair<String, String>>()
            val limit = filesArr.length().coerceAtMost(12)
            for (i in 0 until limit) {
                val f = filesArr.optJSONObject(i) ?: continue
                val fileId = f.optInt("id", -1)
                if (fileId < 0) continue
                val name = f.optString("short_name").ifBlank { f.optString("name", "Episode ${i + 1}") }
                val dlReq = Request.Builder()
                    .url("https://api.torbox.app/v1/api/torrents/requestdl?token=$cleanKey&torrent_id=$torrentId&file_id=$fileId&redirect=false")
                    .header("Authorization", auth)
                    .get()
                    .build()
                client.newCall(dlReq).execute().use { res ->
                    if (res.isSuccessful) {
                        val direct = JSONObject(res.body?.string().orEmpty()).optString("data")
                        if (direct.startsWith("http")) resolved += name to direct
                    }
                }
            }
            if (resolved.isEmpty()) error("No direct links ready on TorBox yet")
            resolved
        }
    }
}
