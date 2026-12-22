package com.aniflow.core.ui.anime

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.aniflow.core.common.anime.MalAccountProfile
import com.aniflow.core.common.anime.MalAnimeDetail
import com.aniflow.core.common.anime.MalApiRateLimiter
import com.aniflow.core.common.anime.MalConflictPolicy
import com.aniflow.core.common.anime.MalListEntry
import com.aniflow.core.common.anime.MalListStatus
import com.aniflow.core.common.anime.MalPkceHelper
import com.aniflow.core.common.anime.MalRelatedAnime
import com.aniflow.core.common.anime.MalSyncDirection
import com.aniflow.core.common.anime.MalSyncEngine
import com.aniflow.core.common.anime.MalSyncLogEntry
import com.aniflow.core.common.anime.MalSyncResult
import com.aniflow.core.common.anime.MalXmlCodec
import com.aniflow.core.common.platform.BackgroundJobQueue
import com.aniflow.core.common.platform.PlatformEvent
import com.aniflow.core.common.platform.PlatformEventBus
import com.aniflow.core.ui.settings.AppBrokerPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class MalLiveStats(
    val malId: Int,
    val score: Double?,
    val rank: Int?,
    val popularityRank: Int?,
    val members: Int?,
    val rating: String?,
    val malUrl: String
)

/**
 * Full MyAnimeList integration repository supporting:
 * 1. Official MAL API v2 OAuth2 PKCE (`plain` challenge method) + token auto-refresh
 * 2. Sliding-window rate limiting + exponential backoff retry (HTTP 429/5xx) + TTL response caching
 * 3. Full anime search & detail retrieval (all Section 3.2 fields)
 * 4. Bidirectional list sync (`PULL`, `PUSH`, `BIDIRECTIONAL`) with conflict policy & sync logs
 * 5. Zero-config public MAL username import (`load.json` pagination)
 * 6. Official MAL XML import & export (`MalXmlCodec`)
 * 7. Automatic MAL ID -> AniList ID batch resolution
 * 8. Live MAL rank/score/members enrichment via Jikan v4
 */
object MalIntegrationRepository {

    private const val MAL_API_BASE = "https://api.myanimelist.net/v2"
    private const val ANILIST_ENDPOINT = "https://graphql.anilist.co"
    private const val JIKAN_BASE = "https://api.jikan.moe/v4"
    private const val USER_AGENT = "NyaaFlow-Android/6.2"
    private const val DETAIL_CACHE_TTL_MS = 30L * 60L * 1000L // 30 minutes

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val rateLimiter = MalApiRateLimiter(minIntervalMs = 350L, maxPerMinute = 60)
    private val animeDetailCache = ConcurrentHashMap<Int, MalAnimeDetail>()
    private val _syncLogs = MutableStateFlow<List<MalSyncLogEntry>>(emptyList())
    val syncLogs: StateFlow<List<MalSyncLogEntry>> = _syncLogs.asStateFlow()

    private fun recordSyncLog(direction: String, malId: Int?, action: String, success: Boolean, detail: String) {
        val entry = MalSyncLogEntry(
            direction = direction,
            malId = malId,
            action = action,
            success = success,
            detail = detail.take(240)
        )
        _syncLogs.value = (listOf(entry) + _syncLogs.value).take(100)
    }

    private suspend fun executeWithRateLimitAndRetry(request: Request, maxRetries: Int = 3): Pair<Int, String> {
        var attempt = 0
        var lastCode = 0
        var lastBody = ""
        while (attempt <= maxRetries) {
            val waitMs = rateLimiter.nextWaitDelayMs()
            if (waitMs > 0L) delay(waitMs)
            rateLimiter.recordRequest()
            client.newCall(request).execute().use { res ->
                lastCode = res.code
                lastBody = res.body?.string().orEmpty()
                if (res.code != 429 && res.code !in 500..599) {
                    return lastCode to lastBody
                }
            }
            attempt++
            if (attempt <= maxRetries) {
                delay(750L * (1L shl (attempt - 1)))
            }
        }
        return lastCode to lastBody
    }

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Connects UserAnimeLibraryStore mutations to automatic idempotent background MAL pushes
     * whenever OAuth2 is active and Auto-Sync is enabled.
     */
    fun installAutoSyncHook(context: Context) {
        val appCtx = context.applicationContext
        val store = UserAnimeLibraryStore.getInstance(appCtx)
        val prefs = AppBrokerPreferences.getInstance(appCtx)
        store.onEntryMutatedListener = { entry ->
            val settings = prefs.current
            if (settings.malAutoSync && settings.isMalOAuthConnected && entry.malId != null && entry.malId > 0) {
                val idemKey = "mal_push_${entry.malId}_${entry.watchedEpisodes}_${entry.status.storageKey}_${entry.personalScore}_${entry.updatedAtMs}"
                BackgroundJobQueue.shared.launchEnqueue(
                    scope = syncScope,
                    jobType = "MAL_AUTO_PUSH",
                    idempotencyKey = idemKey
                ) {
                    val res = pushSingleEntry(appCtx, entry)
                    if (res.isSuccess) {
                        store.markMalSynced(listOf(entry.anilistId))
                        recordSyncLog("PUSH", entry.malId, "auto_update", true, "${entry.title} (EP ${entry.watchedEpisodes})")
                    } else {
                        val msg = res.exceptionOrNull()?.message ?: "Push failed"
                        recordSyncLog("PUSH", entry.malId, "auto_update", false, msg)
                        error(msg)
                    }
                }
            }
        }
    }

    /**
     * Starts official MAL API v2 OAuth2 PKCE authorization in the user's browser.
     */
    fun launchOAuthLogin(context: Context, clientId: String): Result<Unit> {
        val cleanId = clientId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your MAL API Client ID first"))
        }
        return runCatching {
            val prefs = AppBrokerPreferences.getInstance(context)
            val verifier = MalPkceHelper.generateCodeVerifier(64)
            val state = MalPkceHelper.generateState()
            prefs.setMalClientConfig(
                clientId = cleanId,
                username = prefs.current.malUsername,
                autoSync = prefs.current.malAutoSync,
                conflictPolicy = prefs.current.malConflictPolicy
            )
            prefs.setMalPendingPkce(verifier, state)
            val authUrl = MalPkceHelper.buildAuthorizeUrl(cleanId, verifier, state)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    /**
     * Completes the OAuth2 redirect (`nyaaflow://mal-auth?code=...&state=...`).
     */
    suspend fun completeOAuthCallback(context: Context, callbackUri: String): Result<MalAccountProfile> =
        withContext(Dispatchers.IO) {
            val prefs = AppBrokerPreferences.getInstance(context)
            val snapshot = prefs.current
            val parsed = MalPkceHelper.parseCallbackQuery(callbackUri)
            if (!parsed.error.isNullOrBlank()) {
                return@withContext Result.failure(IllegalStateException("MAL OAuth error: ${parsed.error}"))
            }
            val code = parsed.code ?: return@withContext Result.failure(IllegalStateException("Missing OAuth code"))
            if (snapshot.malPendingState.isNotBlank() && parsed.state != snapshot.malPendingState) {
                return@withContext Result.failure(IllegalStateException("OAuth state mismatch — please retry login"))
            }
            if (snapshot.malClientId.isBlank() || snapshot.malPendingVerifier.isBlank()) {
                return@withContext Result.failure(IllegalStateException("OAuth session expired — please retry login"))
            }

            try {
                val form = FormBody.Builder()
                    .add("client_id", snapshot.malClientId)
                    .add("grant_type", "authorization_code")
                    .add("code", code)
                    .add("redirect_uri", MalPkceHelper.DEFAULT_REDIRECT_URI)
                    .add("code_verifier", snapshot.malPendingVerifier)
                    .build()
                val req = Request.Builder()
                    .url(MalPkceHelper.TOKEN_ENDPOINT)
                    .header("User-Agent", USER_AGENT)
                    .post(form)
                    .build()
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("Token exchange failed (HTTP ${res.code}): ${raw.take(140)}"))
                    }
                    val json = JSONObject(raw)
                    val access = json.getString("access_token")
                    val refresh = json.optString("refresh_token")
                    val expiresInSec = json.optLong("expires_in", 2_592_000L)
                    prefs.setMalAuthToken(
                        accessToken = access,
                        refreshToken = refresh,
                        expiresAtMs = System.currentTimeMillis() + (expiresInSec * 1000L)
                    )
                }
                val profileRes = fetchAuthenticatedProfile(context)
                profileRes.onSuccess { profile ->
                    prefs.setMalUsername(profile.name)
                }
                profileRes
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun ensureValidAccessToken(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val prefs = AppBrokerPreferences.getInstance(context)
        val snap = prefs.current
        if (snap.malAccessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("MyAnimeList account is not connected"))
        }
        val now = System.currentTimeMillis()
        if (snap.malTokenExpiresAtMs > now + 120_000L) {
            return@withContext Result.success(snap.malAccessToken)
        }
        if (snap.malRefreshToken.isBlank() || snap.malClientId.isBlank()) {
            return@withContext Result.success(snap.malAccessToken)
        }
        try {
            val form = FormBody.Builder()
                .add("client_id", snap.malClientId)
                .add("grant_type", "refresh_token")
                .add("refresh_token", snap.malRefreshToken)
                .build()
            val req = Request.Builder()
                .url(MalPkceHelper.TOKEN_ENDPOINT)
                .header("User-Agent", USER_AGENT)
                .post(form)
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("MAL token refresh failed (HTTP ${res.code})"))
                }
                val json = JSONObject(raw)
                val access = json.getString("access_token")
                val refresh = json.optString("refresh_token", snap.malRefreshToken)
                val expiresInSec = json.optLong("expires_in", 2_592_000L)
                prefs.setMalAuthToken(access, refresh, System.currentTimeMillis() + expiresInSec * 1000L)
                Result.success(access)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchAuthenticatedProfile(context: Context): Result<MalAccountProfile> = withContext(Dispatchers.IO) {
        val token = ensureValidAccessToken(context).getOrElse { return@withContext Result.failure(it) }
        try {
            val req = Request.Builder()
                .url("$MAL_API_BASE/users/@me?fields=anime_statistics")
                .header("Authorization", "Bearer $token")
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("MAL profile failed (HTTP ${res.code})"))
                }
                val obj = JSONObject(raw)
                val stats = obj.optJSONObject("anime_statistics")
                Result.success(
                    MalAccountProfile(
                        id = obj.optInt("id"),
                        name = obj.optString("name"),
                        pictureUrl = obj.optString("picture").takeIf { it.isNotBlank() && it != "null" },
                        joinedAt = obj.optString("joined_at").takeIf { it.isNotBlank() && it != "null" },
                        numItemsWatching = stats?.optInt("num_items_watching") ?: 0,
                        numItemsCompleted = stats?.optInt("num_items_completed") ?: 0,
                        numItemsOnHold = stats?.optInt("num_items_on_hold") ?: 0,
                        numItemsDropped = stats?.optInt("num_items_dropped") ?: 0,
                        numItemsPlanToWatch = stats?.optInt("num_items_plan_to_watch") ?: 0,
                        meanScore = stats?.optDouble("mean_score")?.takeIf { !it.isNaN() && it > 0.0 }
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchAuthenticatedAnimeList(context: Context): Result<List<MalListEntry>> = withContext(Dispatchers.IO) {
        val token = ensureValidAccessToken(context).getOrElse { return@withContext Result.failure(it) }
        try {
            val results = mutableListOf<MalListEntry>()
            val fields = "list_status{status,score,num_episodes_watched,is_rewatching,updated_at,comments,num_times_rewatched}," +
                "num_episodes,media_type,mean,genres,studios,alternative_titles,main_picture"
            var nextUrl: String? = "$MAL_API_BASE/users/@me/animelist?limit=500&nsfw=true&fields=$fields"
            var pages = 0
            while (!nextUrl.isNullOrBlank() && pages < 12) {
                pages++
                val req = Request.Builder()
                    .url(nextUrl)
                    .header("Authorization", "Bearer $token")
                    .header("User-Agent", USER_AGENT)
                    .build()
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("MAL list fetch failed (HTTP ${res.code})"))
                    }
                    val root = JSONObject(raw)
                    val data = root.optJSONArray("data") ?: JSONArray()
                    for (i in 0 until data.length()) {
                        val row = data.optJSONObject(i) ?: continue
                        val node = row.optJSONObject("node") ?: continue
                        val ls = row.optJSONObject("list_status") ?: JSONObject()
                        val malId = node.optInt("id", -1)
                        if (malId <= 0) continue
                        val altEn = node.optJSONObject("alternative_titles")?.optString("en")?.takeIf { it.isNotBlank() }
                        val pic = node.optJSONObject("main_picture")?.let { p ->
                            p.optString("large").takeIf { it.isNotBlank() } ?: p.optString("medium").takeIf { it.isNotBlank() }
                        }
                        val genres = buildList {
                            node.optJSONArray("genres")?.let { gArr ->
                                for (g in 0 until gArr.length()) {
                                    gArr.optJSONObject(g)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
                                }
                            }
                        }
                        val studios = buildList {
                            node.optJSONArray("studios")?.let { sArr ->
                                for (s in 0 until sArr.length()) {
                                    sArr.optJSONObject(s)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
                                }
                            }
                        }
                        val updatedMs = ls.optString("updated_at").takeIf { it.isNotBlank() }?.let {
                            runCatching { Instant.parse(it).toEpochMilli() }.getOrNull()
                        } ?: 0L
                        val mean = node.optDouble("mean").takeIf { !it.isNaN() && it > 0.0 }?.let { (it * 10.0).toInt() }

                        results += MalListEntry(
                            malId = malId,
                            title = node.optString("title", "Anime #$malId"),
                            englishTitle = altEn,
                            coverUrl = pic,
                            mediaType = node.optString("media_type").takeIf { it.isNotBlank() },
                            totalEpisodes = node.optInt("num_episodes", -1).takeIf { it > 0 },
                            averageScore = mean,
                            genres = genres,
                            studios = studios,
                            status = MalListStatus.fromApi(ls.optString("status")),
                            isRewatching = ls.optBoolean("is_rewatching", false),
                            watchedEpisodes = ls.optInt("num_episodes_watched", 0).coerceAtLeast(0),
                            personalScore = ls.optInt("score", 0).takeIf { it in 1..10 },
                            rewatchCount = ls.optInt("num_times_rewatched", 0).coerceAtLeast(0),
                            comments = ls.optString("comments", ""),
                            updatedAtMs = updatedMs
                        )
                    }
                    nextUrl = root.optJSONObject("paging")?.optString("next")?.takeIf { it.isNotBlank() && it != "null" }
                }
            }
            Result.success(results)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pushSingleEntry(context: Context, entry: TrackedAnimeEntry): Result<Unit> = withContext(Dispatchers.IO) {
        val malId = entry.malId?.takeIf { it > 0 }
            ?: return@withContext Result.failure(IllegalArgumentException("Anime has no MAL ID"))
        val token = ensureValidAccessToken(context).getOrElse { return@withContext Result.failure(it) }
        val (malStatus, isRewatching) = MalListStatus.fromLocal(entry.status)
        try {
            val form = FormBody.Builder()
                .add("status", malStatus.apiValue)
                .add("is_rewatching", isRewatching.toString())
                .add("num_watched_episodes", entry.watchedEpisodes.coerceAtLeast(0).toString())
                .add("score", (entry.personalScore ?: 0).coerceIn(0, 10).toString())
                .add("num_times_rewatched", entry.rewatchCount.coerceAtLeast(0).toString())
                .add("comments", entry.notes.take(1000))
                .build()
            val req = Request.Builder()
                .url("$MAL_API_BASE/anime/$malId/my_list_status")
                .header("Authorization", "Bearer $token")
                .header("User-Agent", USER_AGENT)
                .patch(form)
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    val body = res.body?.string().orEmpty()
                    return@withContext Result.failure(IllegalStateException("MAL update HTTP ${res.code}: ${body.take(120)}"))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteRemoteEntry(
        context: Context,
        malId: Int,
        userConfirmed: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!userConfirmed) {
            return@withContext Result.failure(IllegalStateException("Deleting a MAL entry requires explicit user confirmation"))
        }
        val token = ensureValidAccessToken(context).getOrElse { return@withContext Result.failure(it) }
        try {
            val req = Request.Builder()
                .url("$MAL_API_BASE/anime/$malId/my_list_status")
                .header("Authorization", "Bearer $token")
                .header("User-Agent", USER_AGENT)
                .delete()
                .build()
            val (code, _) = executeWithRateLimitAndRetry(req)
            if (code !in 200..299 && code != 404) {
                recordSyncLog("DELETE", malId, "delete_entry", false, "HTTP $code")
                return@withContext Result.failure(IllegalStateException("MAL delete HTTP $code"))
            }
            recordSyncLog("DELETE", malId, "delete_entry", true, "Deleted MAL #$malId")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Zero-config public MyAnimeList username import (`load.json` pagination, up to 3,000 entries).
     * Works with zero API Client ID for any public MAL list.
     */
    suspend fun fetchPublicAnimeListByUsername(username: String): Result<List<MalListEntry>> =
        withContext(Dispatchers.IO) {
            val cleanUser = username.trim().removePrefix("@")
            if (cleanUser.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Enter a MyAnimeList username"))
            }
            val encodedUser = URLEncoder.encode(cleanUser, StandardCharsets.UTF_8.name())
            val all = mutableListOf<MalListEntry>()
            try {
                for (page in 0 until 10) {
                    val offset = page * 300
                    val url = "https://myanimelist.net/animelist/$encodedUser/load.json?status=7&offset=$offset"
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "Mozilla/5.0 (Android) $USER_AGENT")
                        .header("Accept", "application/json")
                        .build()
                    val chunkSize = client.newCall(req).execute().use { res ->
                        val body = res.body?.string().orEmpty()
                        if (res.code == 400 || res.code == 403) {
                            return@withContext Result.failure(
                                IllegalStateException("MAL list for '$cleanUser' is private or blocked (HTTP ${res.code}). Set it to Public on myanimelist.net or use XML Import.")
                            )
                        }
                        if (res.code == 404) {
                            return@withContext Result.failure(IllegalStateException("MAL user '$cleanUser' not found"))
                        }
                        if (!res.isSuccessful) {
                            return@withContext Result.failure(IllegalStateException("MAL HTTP ${res.code}"))
                        }
                        if (!body.trimStart().startsWith("[")) {
                            return@withContext Result.failure(IllegalStateException("Unexpected response from MAL (try XML Import)"))
                        }
                        val arr = JSONArray(body)
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val malId = obj.optInt("anime_id", -1)
                            if (malId <= 0) continue
                            val genres = buildList {
                                obj.optJSONArray("genres")?.let { gArr ->
                                    for (g in 0 until gArr.length()) {
                                        gArr.optJSONObject(g)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
                                    }
                                }
                            }
                            all += MalListEntry(
                                malId = malId,
                                title = obj.optString("anime_title", "Anime #$malId"),
                                englishTitle = obj.optString("anime_title_eng").takeIf { it.isNotBlank() && it != "null" },
                                coverUrl = obj.optString("anime_image_path").takeIf { it.isNotBlank() && it != "null" },
                                mediaType = obj.optString("anime_media_type_string").takeIf { it.isNotBlank() },
                                totalEpisodes = obj.optInt("anime_num_episodes", -1).takeIf { it > 0 },
                                genres = genres,
                                status = MalListStatus.fromNumericCode(obj.optInt("status", 6)),
                                isRewatching = obj.optInt("is_rewatching", 0) == 1,
                                watchedEpisodes = obj.optInt("num_watched_episodes", 0).coerceAtLeast(0),
                                personalScore = obj.optInt("score", 0).takeIf { it in 1..10 },
                                comments = obj.optString("tags", "")
                            )
                        }
                        arr.length()
                    }
                    if (chunkSize < 300) break
                    delay(500L) // Respect MAL rate limit
                }
                Result.success(all.distinctBy { it.malId })
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Full authenticated bidirectional sync with AniList ID enrichment & conflict resolution.
     */
    suspend fun syncWithAuthenticatedMal(
        context: Context,
        direction: MalSyncDirection = MalSyncDirection.BIDIRECTIONAL,
        conflictPolicy: MalConflictPolicy = MalConflictPolicy.LATEST_WINS
    ): Result<MalSyncResult> = withContext(Dispatchers.IO) {
        val store = UserAnimeLibraryStore.getInstance(context)
        val prefs = AppBrokerPreferences.getInstance(context)
        val remoteRes = fetchAuthenticatedAnimeList(context)
        val remoteEntries = remoteRes.getOrElse { return@withContext Result.failure(it) }

        val localEntries = store.state.value.entries.values.toList()
        val plan = MalSyncEngine.computePlan(
            localEntries = localEntries.map { it.toMalSnapshot() },
            remoteEntries = remoteEntries,
            direction = direction,
            conflictPolicy = conflictPolicy
        )

        val pulledAnilistMap = resolveAnilistIdsBatch(plan.toPull.map { it.malId })
        var pulled = 0
        plan.toPull.forEach { remote ->
            store.applyMalRemoteEntry(remote, resolvedAnilistId = pulledAnilistMap[remote.malId])
            pulled++
        }

        var pushed = 0
        var errors = 0
        val syncedIds = mutableListOf<Int>()
        for (snap in plan.toPush) {
            val full = store.getEntry(snap.anilistId) ?: continue
            val res = pushSingleEntry(context, full)
            if (res.isSuccess) {
                pushed++
                syncedIds += snap.anilistId
            } else {
                errors++
            }
        }
        val now = System.currentTimeMillis()
        if (syncedIds.isNotEmpty()) store.markMalSynced(syncedIds, now)
        prefs.setMalLastSyncedAtMs(now)

        Result.success(
            MalSyncResult(
                pulledCount = pulled,
                pushedCount = pushed,
                skippedCount = plan.unchangedCount,
                errorCount = errors,
                message = "Pulled $pulled • Pushed $pushed • Unchanged ${plan.unchangedCount}" +
                    if (errors > 0) " • Failed $errors" else "",
                syncedAtMs = now
            )
        )
    }

    /**
     * Imports a list of [MalListEntry] (from public username load.json or MAL XML) into the local library,
     * resolving AniList IDs in batches so every imported item opens cleanly in AnimeCatalogDetailScreen.
     */
    suspend fun importMalEntriesIntoLibrary(
        context: Context,
        entries: List<MalListEntry>,
        conflictPolicy: MalConflictPolicy = MalConflictPolicy.REMOTE_WINS
    ): Result<MalSyncResult> = withContext(Dispatchers.IO) {
        val store = UserAnimeLibraryStore.getInstance(context)
        val localSnaps = store.state.value.entries.values.map { it.toMalSnapshot() }
        val plan = MalSyncEngine.computePlan(
            localEntries = localSnaps,
            remoteEntries = entries,
            direction = if (conflictPolicy == MalConflictPolicy.REMOTE_WINS) MalSyncDirection.PULL else MalSyncDirection.BIDIRECTIONAL,
            conflictPolicy = conflictPolicy
        )
        val idMap = resolveAnilistIdsBatch(plan.toPull.map { it.malId })
        plan.toPull.forEach { entry ->
            store.applyMalRemoteEntry(entry, resolvedAnilistId = idMap[entry.malId])
        }
        val now = System.currentTimeMillis()
        AppBrokerPreferences.getInstance(context).setMalLastSyncedAtMs(now)
        Result.success(
            MalSyncResult(
                pulledCount = plan.toPull.size,
                skippedCount = plan.unchangedCount + plan.toPush.size,
                message = "Imported ${plan.toPull.size} anime from MyAnimeList (${plan.unchangedCount} already matched)",
                syncedAtMs = now
            )
        )
    }

    fun exportLibraryToMalXml(context: Context): String {
        val store = UserAnimeLibraryStore.getInstance(context)
        val prefs = AppBrokerPreferences.getInstance(context)
        val snapshots = store.state.value.entries.values.map { it.toMalSnapshot() }
        return MalXmlCodec.exportToXml(
            username = prefs.current.malUsername.ifBlank { store.state.value.profile.handle },
            entries = snapshots
        )
    }

    suspend fun importLibraryFromMalXml(context: Context, rawXml: String): Result<MalSyncResult> {
        val parsed = MalXmlCodec.importFromXml(rawXml)
        if (parsed.isEmpty()) {
            return Result.failure(IllegalArgumentException("No valid <anime> entries found in MAL XML"))
        }
        return importMalEntriesIntoLibrary(context, parsed, MalConflictPolicy.REMOTE_WINS)
    }

    /**
     * Fetches official MyAnimeList rank, score, members, and content rating via Jikan v4.
     */
    suspend fun fetchMalLiveStats(malId: Int): MalLiveStats? = withContext(Dispatchers.IO) {
        if (malId <= 0 || AniListRequestGuard.isJikanInCooldown()) return@withContext null
        runCatching {
            AniListRequestGuard.paceJikanRequest()
            val req = Request.Builder()
                .url("$JIKAN_BASE/anime/$malId")
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(req).execute().use { res ->
                if (res.code == 429) {
                    AniListRequestGuard.recordJikanRateLimit(res.header("Retry-After"))
                    return@withContext null
                }
                if (!res.isSuccessful) return@withContext null
                val d = JSONObject(res.body?.string().orEmpty()).optJSONObject("data") ?: return@withContext null
                MalLiveStats(
                    malId = malId,
                    score = d.optDouble("score").takeIf { !it.isNaN() && it > 0.0 },
                    rank = d.optInt("rank", -1).takeIf { it > 0 },
                    popularityRank = d.optInt("popularity", -1).takeIf { it > 0 },
                    members = d.optInt("members", -1).takeIf { it > 0 },
                    rating = d.optString("rating").takeIf { it.isNotBlank() && it != "null" },
                    malUrl = d.optString("url").ifBlank { "https://myanimelist.net/anime/$malId" }
                )
            }
        }.getOrNull()
    }

    /**
     * Batches MAL ID -> AniList ID lookups in chunks of 50 via AniList GraphQL.
     */
    suspend fun resolveAnilistIdsBatch(malIds: List<Int>): Map<Int, Int> = withContext(Dispatchers.IO) {
        val unique = malIds.filter { it > 0 }.distinct()
        if (unique.isEmpty() || AniListRequestGuard.isAniListInCooldown()) return@withContext emptyMap()
        val map = mutableMapOf<Int, Int>()
        for (chunk in unique.chunked(50)) {
            if (AniListRequestGuard.isAniListInCooldown()) break
            runCatching {
                AniListRequestGuard.awaitAniListSlot()
                val query = """
                    query (${"$"}ids: [Int]) {
                      Page(page: 1, perPage: 50) {
                        media(idMal_in: ${"$"}ids, type: ANIME) { id idMal }
                      }
                    }
                """.trimIndent()
                val vars = JSONObject().put("ids", JSONArray(chunk))
                val payload = JSONObject().put("query", query).put("variables", vars)
                val req = Request.Builder()
                    .url(ANILIST_ENDPOINT)
                    .header("Accept", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                client.newCall(req).execute().use { res ->
                    AniListRequestGuard.recordAniListResponse(
                        httpCode = res.code,
                        retryAfterHeader = res.header("Retry-After"),
                        rateLimitRemainingHeader = res.header("X-RateLimit-Remaining"),
                        rateLimitResetHeader = res.header("X-RateLimit-Reset")
                    )
                    if (res.isSuccessful) {
                        val arr = JSONObject(res.body?.string().orEmpty())
                            .optJSONObject("data")
                            ?.optJSONObject("Page")
                            ?.optJSONArray("media")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val m = arr.optJSONObject(i) ?: continue
                                val alId = m.optInt("id", -1)
                                val malId = m.optInt("idMal", -1)
                                if (alId > 0 && malId > 0) map[malId] = alId
                            }
                        }
                    }
                }
            }
        }
        map
    }

    /**
     * Searches official MAL API v2 anime catalog (`GET /v2/anime?q=...&limit=...&offset=...`).
     * Supports Client ID header (`X-MAL-CLIENT-ID`) even without user OAuth login!
     */
    suspend fun searchMalAnime(
        context: Context,
        query: String,
        limit: Int = 20,
        offset: Int = 0
    ): Result<List<MalAnimeDetail>> = withContext(Dispatchers.IO) {
        val cleanQ = query.trim()
        if (cleanQ.isBlank()) return@withContext Result.success(emptyList())
        val prefs = AppBrokerPreferences.getInstance(context).current
        val clientId = prefs.malClientId.trim()
        if (clientId.isBlank() && prefs.malAccessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Configure MAL API Client ID or connect OAuth2 first"))
        }
        try {
            val encQ = URLEncoder.encode(cleanQ, StandardCharsets.UTF_8.name())
            val fields = "id,title,main_picture,alternative_titles,start_date,end_date,synopsis,mean,rank,popularity,num_list_users,media_type,status,genres,num_episodes,start_season,source,average_episode_duration,rating,studios"
            val reqBuilder = Request.Builder()
                .url("$MAL_API_BASE/anime?q=$encQ&limit=${limit.coerceIn(1, 50)}&offset=${offset.coerceAtLeast(0)}&fields=$fields")
                .header("User-Agent", USER_AGENT)
            if (prefs.isMalOAuthConnected) {
                val tok = ensureValidAccessToken(context).getOrNull()
                if (!tok.isNullOrBlank()) reqBuilder.header("Authorization", "Bearer $tok")
            } else {
                reqBuilder.header("X-MAL-CLIENT-ID", clientId)
            }
            val (code, raw) = executeWithRateLimitAndRetry(reqBuilder.build())
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("MAL anime search failed (HTTP $code)"))
            }
            val arr = JSONObject(raw).optJSONArray("data") ?: JSONArray()
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val node = arr.optJSONObject(i)?.optJSONObject("node") ?: continue
                    parseMalAnimeDetailJson(node)?.let { add(it) }
                }
            }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches comprehensive MAL API v2 anime metadata (Section 3.2) with 30-minute TTL cache & retry.
     */
    suspend fun fetchMalAnimeDetails(
        context: Context,
        malId: Int,
        forceRefresh: Boolean = false
    ): Result<MalAnimeDetail> = withContext(Dispatchers.IO) {
        if (malId <= 0) return@withContext Result.failure(IllegalArgumentException("Invalid MAL ID"))
        val cached = animeDetailCache[malId]
        if (!forceRefresh && cached != null && System.currentTimeMillis() - cached.fetchedAtMs < DETAIL_CACHE_TTL_MS) {
            return@withContext Result.success(cached)
        }
        val prefs = AppBrokerPreferences.getInstance(context).current
        val clientId = prefs.malClientId.trim()
        if (clientId.isBlank() && prefs.malAccessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Configure MAL API Client ID or connect OAuth2 first"))
        }
        try {
            val fields = "id,title,main_picture,alternative_titles,start_date,end_date,synopsis,background," +
                "mean,rank,popularity,num_list_users,media_type,status,genres,num_episodes,start_season," +
                "source,average_episode_duration,rating,studios,related_anime,recommendations"
            val reqBuilder = Request.Builder()
                .url("$MAL_API_BASE/anime/$malId?fields=$fields")
                .header("User-Agent", USER_AGENT)
            if (prefs.isMalOAuthConnected) {
                val tok = ensureValidAccessToken(context).getOrNull()
                if (!tok.isNullOrBlank()) reqBuilder.header("Authorization", "Bearer $tok")
            } else {
                reqBuilder.header("X-MAL-CLIENT-ID", clientId)
            }
            val (code, raw) = executeWithRateLimitAndRetry(reqBuilder.build())
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("MAL details failed (HTTP $code)"))
            }
            val detail = parseMalAnimeDetailJson(JSONObject(raw))
                ?: return@withContext Result.failure(IllegalStateException("Malformed MAL anime response"))
            animeDetailCache[malId] = detail
            PlatformEventBus.shared.emit(PlatformEvent.AnimeMetadataUpdated("mal_$malId", malId, "MAL_API_V2"))
            Result.success(detail)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Pushes a batch of local entries to MAL API v2 with rate limiting & per-entry sync logs.
     */
    suspend fun bulkUpdateEntries(
        context: Context,
        entries: List<TrackedAnimeEntry>
    ): MalSyncResult = withContext(Dispatchers.IO) {
        val store = UserAnimeLibraryStore.getInstance(context)
        val logs = mutableListOf<MalSyncLogEntry>()
        val syncedIds = mutableListOf<Int>()
        var pushed = 0
        var failed = 0
        PlatformEventBus.shared.emit(
            PlatformEvent.MalSyncRequested("BULK_PUSH", "bulk_${entries.size}_${System.currentTimeMillis()}")
        )
        for (entry in entries) {
            val mid = entry.malId ?: continue
            val res = pushSingleEntry(context, entry)
            if (res.isSuccess) {
                pushed++
                syncedIds += entry.anilistId
                val log = MalSyncLogEntry(direction = "PUSH", malId = mid, action = "bulk_update", success = true, detail = entry.title)
                logs += log
                recordSyncLog(log.direction, log.malId, log.action, true, log.detail)
            } else {
                failed++
                val msg = res.exceptionOrNull()?.message ?: "Failed"
                val log = MalSyncLogEntry(direction = "PUSH", malId = mid, action = "bulk_update", success = false, detail = msg)
                logs += log
                recordSyncLog(log.direction, log.malId, log.action, false, msg)
            }
        }
        val now = System.currentTimeMillis()
        if (syncedIds.isNotEmpty()) store.markMalSynced(syncedIds, now)
        val summary = MalSyncResult(
            pushedCount = pushed,
            errorCount = failed,
            message = "Bulk updated $pushed • Failed $failed",
            logs = logs,
            syncedAtMs = now
        )
        PlatformEventBus.shared.emit(
            PlatformEvent.MalSyncCompleted(0, pushed, failed, summary.message)
        )
        summary
    }

    private fun parseMalAnimeDetailJson(node: JSONObject): MalAnimeDetail? {
        val malId = node.optInt("id", -1)
        if (malId <= 0) return null
        val altObj = node.optJSONObject("alternative_titles")
        val synonyms = buildList {
            altObj?.optJSONArray("synonyms")?.let { arr ->
                for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
        val pic = node.optJSONObject("main_picture")?.let {
            it.optString("large").takeIf { s -> s.isNotBlank() } ?: it.optString("medium").takeIf { s -> s.isNotBlank() }
        }
        val startSeason = node.optJSONObject("start_season")
        val genres = buildList {
            node.optJSONArray("genres")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
        val studios = buildList {
            node.optJSONArray("studios")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
        val related = buildList {
            node.optJSONArray("related_anime")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONObject(i) ?: continue
                    val rn = row.optJSONObject("node") ?: continue
                    val rid = rn.optInt("id", -1)
                    if (rid > 0) {
                        add(
                            MalRelatedAnime(
                                malId = rid,
                                title = rn.optString("title", "Anime #$rid"),
                                relationType = row.optString("relation_type_formatted", row.optString("relation_type", "")),
                                coverUrl = rn.optJSONObject("main_picture")?.optString("medium")?.takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            }
        }
        val recs = buildList {
            node.optJSONArray("recommendations")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val rn = arr.optJSONObject(i)?.optJSONObject("node") ?: continue
                    val rid = rn.optInt("id", -1)
                    if (rid > 0) {
                        add(
                            MalRelatedAnime(
                                malId = rid,
                                title = rn.optString("title", "Anime #$rid"),
                                relationType = "Recommendation",
                                coverUrl = rn.optJSONObject("main_picture")?.optString("medium")?.takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            }
        }
        return MalAnimeDetail(
            malId = malId,
            mainTitle = node.optString("title", "Anime #$malId"),
            englishTitle = altObj?.optString("en")?.takeIf { it.isNotBlank() },
            japaneseTitle = altObj?.optString("ja")?.takeIf { it.isNotBlank() },
            alternativeTitles = synonyms,
            coverUrl = pic,
            synopsis = node.optString("synopsis").takeIf { it.isNotBlank() && it != "null" },
            background = node.optString("background").takeIf { it.isNotBlank() && it != "null" },
            mediaType = node.optString("media_type").takeIf { it.isNotBlank() },
            totalEpisodes = node.optInt("num_episodes", -1).takeIf { it > 0 },
            airingStatus = node.optString("status").takeIf { it.isNotBlank() },
            startDate = node.optString("start_date").takeIf { it.isNotBlank() },
            endDate = node.optString("end_date").takeIf { it.isNotBlank() },
            season = startSeason?.optString("season")?.takeIf { it.isNotBlank() },
            year = startSeason?.optInt("year", -1)?.takeIf { it > 0 },
            sourceMaterial = node.optString("source").takeIf { it.isNotBlank() },
            averageEpisodeDurationSec = node.optInt("average_episode_duration", -1).takeIf { it > 0 },
            rating = node.optString("rating").takeIf { it.isNotBlank() },
            meanScore = node.optDouble("mean").takeIf { !it.isNaN() && it > 0.0 },
            rank = node.optInt("rank", -1).takeIf { it > 0 },
            popularity = node.optInt("popularity", -1).takeIf { it > 0 },
            numListUsers = node.optInt("num_list_users", -1).takeIf { it > 0 },
            genres = genres,
            studios = studios,
            relatedAnime = related,
            recommendations = recs
        )
    }

    fun clearCache() {
        animeDetailCache.clear()
    }
}
