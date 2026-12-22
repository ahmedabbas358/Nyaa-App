package com.aniflow.core.ui.anime

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.aniflow.core.common.anime.AnimeFormat
import com.aniflow.core.common.anime.AnimeListStatus
import com.aniflow.core.ui.settings.AppBrokerPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Official AniList GraphQL v2 OAuth2 / Personal Token integration supporting:
 * - OAuth2 implicit flow (`nyaaflow://anilist-auth#access_token=...`)
 * - Direct personal access token connection
 * - Full library pull (`MediaListCollection`) & single-entry push (`SaveMediaListEntry`)
 * - Dual-sync hook chained cleanly alongside MyAnimeList auto-sync!
 */
object AniListIntegrationRepository {

    private const val ENDPOINT = "https://graphql.anilist.co"
    private const val USER_AGENT = "NyaaFlow-Android/9.0.0"
    private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Installs an automatic Dual-Sync hook wrapping any existing MAL `onEntryMutatedListener`.
     */
    fun installDualSyncHook(context: Context) {
        val appCtx = context.applicationContext
        val store = UserAnimeLibraryStore.getInstance(appCtx)
        val prefs = AppBrokerPreferences.getInstance(appCtx)
        val previousListener = store.onEntryMutatedListener
        store.onEntryMutatedListener = { entry ->
            previousListener?.invoke(entry)
            val snap = prefs.current
            if (snap.anilistAutoSync && snap.isAniListConnected && entry.anilistId in 1..999_999_999) {
                scope.launch { pushEntry(appCtx, entry) }
            }
        }
    }

    fun launchOAuthLogin(context: Context, clientId: String): Result<Unit> {
        val cleanId = clientId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your AniList Client ID first"))
        }
        return runCatching {
            val prefs = AppBrokerPreferences.getInstance(context)
            prefs.setAniListConfig(cleanId, prefs.current.anilistAutoSync)
            val url = "https://anilist.co/api/v2/oauth/authorize?client_id=$cleanId&response_type=token"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    suspend fun completeOAuthCallback(context: Context, rawUri: String): Result<String> =
        withContext(Dispatchers.IO) {
            val token = extractAccessToken(rawUri)
                ?: return@withContext Result.failure(IllegalStateException("Missing AniList access token in redirect URI"))
            connectWithPersonalToken(context, token)
        }

    suspend fun connectWithPersonalToken(context: Context, rawToken: String): Result<String> =
        withContext(Dispatchers.IO) {
            val token = rawToken.trim()
            if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("Token is empty"))
            val viewerRes = fetchViewer(token)
            viewerRes.map { (_, name) ->
                AppBrokerPreferences.getInstance(context).setAniListToken(token, name)
                name
            }
        }

    suspend fun pushEntry(context: Context, entry: TrackedAnimeEntry): Result<Unit> =
        withContext(Dispatchers.IO) {
            val token = AppBrokerPreferences.getInstance(context).current.anilistAccessToken
            if (token.isBlank()) return@withContext Result.failure(IllegalStateException("AniList not connected"))
            if (entry.anilistId <= 0 || entry.anilistId >= 1_000_000_000) {
                return@withContext Result.failure(IllegalArgumentException("No valid AniList ID for ${entry.title}"))
            }
            val mutation = """
                mutation (${"$"}mediaId: Int, ${"$"}status: MediaListStatus, ${"$"}progress: Int, ${"$"}scoreRaw: Int) {
                  SaveMediaListEntry(mediaId: ${"$"}mediaId, status: ${"$"}status, progress: ${"$"}progress, scoreRaw: ${"$"}scoreRaw) { id }
                }
            """.trimIndent()
            val vars = JSONObject().apply {
                put("mediaId", entry.anilistId)
                put("status", toAniListStatus(entry.status))
                put("progress", entry.watchedEpisodes)
                entry.personalScore?.let { put("scoreRaw", it * 10) }
            }
            executeAuthGraphQl(token, mutation, vars).map { }
        }

    suspend fun pullUserList(context: Context): Result<Int> = withContext(Dispatchers.IO) {
        val prefs = AppBrokerPreferences.getInstance(context)
        val token = prefs.current.anilistAccessToken
        if (token.isBlank()) return@withContext Result.failure(IllegalStateException("AniList not connected"))
        val (userId, userName) = fetchViewer(token).getOrElse { return@withContext Result.failure(it) }
        prefs.setAniListToken(token, userName)

        val query = """
            query (${"$"}userId: Int) {
              MediaListCollection(userId: ${"$"}userId, type: ANIME) {
                lists {
                  entries {
                    status
                    progress
                    score(format: POINT_10)
                    repeat
                    updatedAt
                    media {
                      id
                      idMal
                      title { romaji english native }
                      coverImage { large }
                      bannerImage
                      format
                      episodes
                      duration
                      averageScore
                      genres
                      studios(isMain: true) { nodes { name } }
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val vars = JSONObject().apply { put("userId", userId) }
        val dataObj = executeAuthGraphQl(token, query, vars).getOrElse { return@withContext Result.failure(it) }
        val lists = dataObj.optJSONObject("MediaListCollection")?.optJSONArray("lists")
            ?: return@withContext Result.success(0)

        val store = UserAnimeLibraryStore.getInstance(context)
        var imported = 0
        for (i in 0 until lists.length()) {
            val entries = lists.optJSONObject(i)?.optJSONArray("entries") ?: continue
            for (j in 0 until entries.length()) {
                val e = entries.optJSONObject(j) ?: continue
                val media = e.optJSONObject("media") ?: continue
                val alId = media.optInt("id", -1)
                if (alId <= 0) continue
                val titleObj = media.optJSONObject("title")
                val title = titleObj?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: titleObj?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: titleObj?.optString("native")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: "Anime #$alId"
                val genres = readStringArray(media.optJSONArray("genres"))
                val studiosArr = media.optJSONObject("studios")?.optJSONArray("nodes")
                val studios = buildList {
                    if (studiosArr != null) {
                        for (k in 0 until studiosArr.length()) {
                            studiosArr.optJSONObject(k)?.optString("name")?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
                val tracked = TrackedAnimeEntry(
                    anilistId = alId,
                    malId = media.optInt("idMal", -1).takeIf { it > 0 },
                    title = title,
                    nativeTitle = titleObj?.optString("native")?.takeIf { it.isNotBlank() && it != "null" },
                    coverUrl = media.optJSONObject("coverImage")?.optString("large")?.takeIf { it.isNotBlank() },
                    bannerUrl = media.optString("bannerImage").takeIf { it.isNotBlank() && it != "null" },
                    format = AnimeFormat.fromApi(media.optString("format")),
                    totalEpisodes = media.optInt("episodes", -1).takeIf { it > 0 },
                    episodeDurationMinutes = media.optInt("duration", 24).coerceIn(1, 240),
                    averageScore = media.optInt("averageScore", -1).takeIf { it > 0 },
                    genres = genres,
                    studios = studios,
                    status = fromAniListStatus(e.optString("status")),
                    watchedEpisodes = e.optInt("progress", 0).coerceAtLeast(0),
                    personalScore = e.optDouble("score", 0.0).toInt().takeIf { it in 1..10 },
                    rewatchCount = e.optInt("repeat", 0).coerceAtLeast(0),
                    updatedAtMs = e.optLong("updatedAt", 0L) * 1000L
                )
                store.applyAniListRemoteEntry(tracked)
                imported++
            }
        }
        Result.success(imported)
    }

    suspend fun pushAllTrackedEntries(context: Context): Result<Int> = withContext(Dispatchers.IO) {
        val store = UserAnimeLibraryStore.getInstance(context)
        var pushed = 0
        store.state.value.entries.values
            .filter { it.anilistId in 1..999_999_999 }
            .forEach { entry ->
                if (pushEntry(context, entry).isSuccess) pushed++
            }
        Result.success(pushed)
    }

    private fun fetchViewer(token: String): Result<Pair<Int, String>> =
        executeAuthGraphQl(token, "query { Viewer { id name } }", JSONObject()).mapCatching { data ->
            val viewer = data.getJSONObject("Viewer")
            viewer.getInt("id") to viewer.getString("name")
        }

    private fun executeAuthGraphQl(token: String, query: String, variables: JSONObject): Result<JSONObject> =
        runCatching {
            val payload = JSONObject().apply {
                put("query", query)
                put("variables", variables)
            }
            val req = Request.Builder()
                .url(ENDPOINT)
                .header("Authorization", "Bearer $token")
                .header("User-Agent", USER_AGENT)
                .post(payload.toString().toRequestBody(JSON_TYPE))
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("AniList HTTP ${res.code}: ${raw.take(120)}")
                val root = JSONObject(raw)
                val errors = root.optJSONArray("errors")
                if (errors != null && errors.length() > 0) {
                    error(errors.optJSONObject(0)?.optString("message") ?: "AniList GraphQL error")
                }
                root.getJSONObject("data")
            }
        }

    private fun extractAccessToken(rawUri: String): String? {
        val normalized = rawUri.replace('#', '?')
        val uri = runCatching { Uri.parse(normalized) }.getOrNull() ?: return null
        return uri.getQueryParameter("access_token")?.takeIf { it.isNotBlank() }
    }

    private fun toAniListStatus(status: AnimeListStatus): String = when (status) {
        AnimeListStatus.WATCHING -> "CURRENT"
        AnimeListStatus.COMPLETED -> "COMPLETED"
        AnimeListStatus.PLAN_TO_WATCH -> "PLANNING"
        AnimeListStatus.ON_HOLD -> "PAUSED"
        AnimeListStatus.DROPPED -> "DROPPED"
        AnimeListStatus.REWATCHING -> "REPEATING"
    }

    private fun fromAniListStatus(raw: String): AnimeListStatus = when (raw.uppercase()) {
        "CURRENT" -> AnimeListStatus.WATCHING
        "COMPLETED" -> AnimeListStatus.COMPLETED
        "PLANNING" -> AnimeListStatus.PLAN_TO_WATCH
        "PAUSED" -> AnimeListStatus.ON_HOLD
        "DROPPED" -> AnimeListStatus.DROPPED
        "REPEATING" -> AnimeListStatus.REWATCHING
        else -> AnimeListStatus.PLAN_TO_WATCH
    }

    private fun readStringArray(arr: JSONArray?): List<String> = buildList {
        if (arr != null) {
            for (i in 0 until arr.length()) {
                arr.optString(i)?.takeIf { it.isNotBlank() }?.let(::add)
            }
        }
    }
}
