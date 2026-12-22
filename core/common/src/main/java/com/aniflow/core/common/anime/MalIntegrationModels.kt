package com.aniflow.core.common.anime

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64

/**
 * Pure-Kotlin MyAnimeList API v2 models, RFC 7636 PKCE helper (`plain` method required by MAL),
 * bidirectional sync engine, and official MAL XML import/export codec.
 */
enum class MalListStatus(val apiValue: String, val xmlValue: String, val numericCode: Int) {
    WATCHING("watching", "Watching", 1),
    COMPLETED("completed", "Completed", 2),
    ON_HOLD("on_hold", "On-Hold", 3),
    DROPPED("dropped", "Dropped", 4),
    PLAN_TO_WATCH("plan_to_watch", "Plan to Watch", 6);

    fun toLocalStatus(isRewatching: Boolean = false): AnimeListStatus = when {
        isRewatching && this == WATCHING -> AnimeListStatus.REWATCHING
        this == WATCHING -> AnimeListStatus.WATCHING
        this == COMPLETED -> AnimeListStatus.COMPLETED
        this == ON_HOLD -> AnimeListStatus.ON_HOLD
        this == DROPPED -> AnimeListStatus.DROPPED
        else -> AnimeListStatus.PLAN_TO_WATCH
    }

    companion object {
        fun fromApi(raw: String?): MalListStatus =
            entries.firstOrNull { it.apiValue.equals(raw?.trim(), ignoreCase = true) }
                ?: when (raw?.trim()?.lowercase()) {
                    "on-hold", "on hold" -> ON_HOLD
                    "plan to watch" -> PLAN_TO_WATCH
                    else -> PLAN_TO_WATCH
                }

        fun fromNumericCode(code: Int): MalListStatus =
            entries.firstOrNull { it.numericCode == code } ?: PLAN_TO_WATCH

        fun fromLocal(local: AnimeListStatus): Pair<MalListStatus, Boolean> = when (local) {
            AnimeListStatus.WATCHING -> WATCHING to false
            AnimeListStatus.REWATCHING -> WATCHING to true
            AnimeListStatus.COMPLETED -> COMPLETED to false
            AnimeListStatus.ON_HOLD -> ON_HOLD to false
            AnimeListStatus.DROPPED -> DROPPED to false
            AnimeListStatus.PLAN_TO_WATCH -> PLAN_TO_WATCH to false
        }
    }
}

enum class MalConflictPolicy(val storageKey: String, val labelEn: String, val labelAr: String) {
    LATEST_WINS("latest_wins", "Newest Wins", "الأحدث أولاً"),
    LOCAL_WINS("local_wins", "Prefer App", "تفضيل التطبيق"),
    REMOTE_WINS("remote_wins", "Prefer MAL", "تفضيل MAL");

    companion object {
        fun fromKey(raw: String?): MalConflictPolicy =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: LATEST_WINS
    }
}

enum class MalSyncDirection {
    PULL,
    PUSH,
    BIDIRECTIONAL
}

data class MalAuthToken(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val expiresAtEpochMs: Long
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis(), skewMs: Long = 60_000L): Boolean =
        nowMs + skewMs >= expiresAtEpochMs
}

data class MalAccountProfile(
    val id: Int,
    val name: String,
    val pictureUrl: String? = null,
    val joinedAt: String? = null,
    val numItemsWatching: Int = 0,
    val numItemsCompleted: Int = 0,
    val numItemsOnHold: Int = 0,
    val numItemsDropped: Int = 0,
    val numItemsPlanToWatch: Int = 0,
    val meanScore: Double? = null
)

data class MalRelatedAnime(
    val malId: Int,
    val title: String,
    val relationType: String,
    val coverUrl: String? = null
)

/**
 * Full MyAnimeList API v2 anime metadata payload (Section 3.2).
 */
data class MalAnimeDetail(
    val malId: Int,
    val mainTitle: String,
    val englishTitle: String? = null,
    val japaneseTitle: String? = null,
    val alternativeTitles: List<String> = emptyList(),
    val coverUrl: String? = null,
    val synopsis: String? = null,
    val background: String? = null,
    val mediaType: String? = null,
    val totalEpisodes: Int? = null,
    val airingStatus: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val season: String? = null,
    val year: Int? = null,
    val sourceMaterial: String? = null,
    val averageEpisodeDurationSec: Int? = null,
    val rating: String? = null,
    val meanScore: Double? = null,
    val rank: Int? = null,
    val popularity: Int? = null,
    val numListUsers: Int? = null,
    val genres: List<String> = emptyList(),
    val themes: List<String> = emptyList(),
    val demographics: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val producers: List<String> = emptyList(),
    val relatedAnime: List<MalRelatedAnime> = emptyList(),
    val recommendations: List<MalRelatedAnime> = emptyList(),
    val fetchedAtMs: Long = System.currentTimeMillis()
) {
    fun toUnifiedIdentity(internalId: String = "mal_$malId", anilistId: Int? = null): UnifiedAnimeIdentity =
        UnifiedAnimeIdentity(
            internalId = internalId,
            malId = malId,
            anilistId = anilistId,
            mainTitle = mainTitle,
            englishTitle = englishTitle,
            japaneseTitle = japaneseTitle,
            alternativeTitles = alternativeTitles,
            seasonYear = year,
            format = UnifiedCategoryBridge.formatFromMalMediaType(mediaType),
            totalEpisodes = totalEpisodes,
            relatedInternalIds = relatedAnime.map { "mal_${it.malId}" }
        )
}

data class MalListEntry(
    val malId: Int,
    val title: String,
    val englishTitle: String? = null,
    val coverUrl: String? = null,
    val mediaType: String? = null,
    val totalEpisodes: Int? = null,
    val averageScore: Int? = null, // normalized 0..100
    val genres: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val status: MalListStatus = MalListStatus.PLAN_TO_WATCH,
    val isRewatching: Boolean = false,
    val watchedEpisodes: Int = 0,
    val personalScore: Int? = null, // 1..10 (0 = unrated)
    val startDate: String? = null, // yyyy-MM-dd
    val finishDate: String? = null, // yyyy-MM-dd
    val rewatchCount: Int = 0,
    val rewatchValue: Int? = null, // 0..5
    val priority: Int? = null, // 0=low, 1=medium, 2=high
    val tags: List<String> = emptyList(),
    val comments: String = "",
    val updatedAtMs: Long = 0L
) {
    val localStatus: AnimeListStatus get() = status.toLocalStatus(isRewatching)
}

data class MalLocalEntrySnapshot(
    val anilistId: Int,
    val malId: Int?,
    val title: String,
    val totalEpisodes: Int? = null,
    val status: AnimeListStatus,
    val watchedEpisodes: Int,
    val personalScore: Int?,
    val startDate: String? = null,
    val finishDate: String? = null,
    val rewatchCount: Int,
    val rewatchValue: Int? = null,
    val priority: Int? = null,
    val tags: List<String> = emptyList(),
    val notes: String,
    val updatedAtMs: Long,
    val malDirty: Boolean = false
)

data class MalSyncPlan(
    val toPull: List<MalListEntry> = emptyList(),
    val toPush: List<MalLocalEntrySnapshot> = emptyList(),
    val unchangedCount: Int = 0
)

data class MalSyncLogEntry(
    val timestampMs: Long = System.currentTimeMillis(),
    val direction: String,
    val malId: Int? = null,
    val action: String,
    val success: Boolean,
    val detail: String
)

data class MalSyncResult(
    val pulledCount: Int = 0,
    val pushedCount: Int = 0,
    val skippedCount: Int = 0,
    val errorCount: Int = 0,
    val message: String = "",
    val logs: List<MalSyncLogEntry> = emptyList(),
    val syncedAtMs: Long = System.currentTimeMillis()
)

/**
 * Pure-JVM sliding-window rate limiter protecting MAL API v2 quotas (Section 3.1).
 */
class MalApiRateLimiter(
    private val minIntervalMs: Long = 350L,
    private val maxPerMinute: Int = 60
) {
    private val recentTimestamps = ArrayDeque<Long>()

    @Synchronized
    fun nextWaitDelayMs(nowMs: Long = System.currentTimeMillis()): Long {
        while (recentTimestamps.isNotEmpty() && nowMs - recentTimestamps.first() > 60_000L) {
            recentTimestamps.removeFirst()
        }
        var waitMs = 0L
        recentTimestamps.lastOrNull()?.let { last ->
            val gap = nowMs - last
            if (gap < minIntervalMs) waitMs = maxOf(waitMs, minIntervalMs - gap)
        }
        if (recentTimestamps.size >= maxPerMinute) {
            val oldest = recentTimestamps.first()
            waitMs = maxOf(waitMs, (60_000L - (nowMs - oldest)).coerceAtLeast(0L))
        }
        return waitMs
    }

    @Synchronized
    fun recordRequest(nowMs: Long = System.currentTimeMillis()) {
        recentTimestamps.addLast(nowMs)
    }
}

/**
 * Generates RFC 7636 PKCE verifier/state & official MAL API v2 OAuth2 authorization URLs.
 * NOTE: MyAnimeList API v2 strictly requires `code_challenge_method=plain`.
 */
object MalPkceHelper {

    const val DEFAULT_REDIRECT_URI = "nyaaflow://mal-auth"
    const val AUTHORIZE_ENDPOINT = "https://myanimelist.net/v1/oauth2/authorize"
    const val TOKEN_ENDPOINT = "https://myanimelist.net/v1/oauth2/token"

    fun generateCodeVerifier(length: Int = 64): String {
        val safeLen = length.coerceIn(43, 128)
        val random = SecureRandom()
        val bytes = ByteArray(safeLen)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).take(safeLen)
    }

    fun generateState(): String = generateCodeVerifier(43)

    fun buildAuthorizeUrl(
        clientId: String,
        codeVerifier: String,
        state: String,
        redirectUri: String = DEFAULT_REDIRECT_URI
    ): String {
        require(clientId.isNotBlank()) { "MAL Client ID must not be blank" }
        require(codeVerifier.length in 43..128) { "PKCE verifier must be 43..128 chars" }
        val enc: (String) -> String = { URLEncoder.encode(it, StandardCharsets.UTF_8.name()) }
        return buildString {
            append(AUTHORIZE_ENDPOINT)
            append("?response_type=code")
            append("&client_id=").append(enc(clientId.trim()))
            append("&state=").append(enc(state))
            append("&redirect_uri=").append(enc(redirectUri))
            append("&code_challenge=").append(enc(codeVerifier))
            append("&code_challenge_method=plain")
        }
    }

    data class OAuthCallback(val code: String?, val state: String?, val error: String?)

    fun parseCallbackQuery(rawUri: String): OAuthCallback {
        val query = rawUri.substringAfter('?', "").substringBefore('#')
        if (query.isBlank()) return OAuthCallback(null, null, "Missing callback query parameters")
        val params = query.split('&').mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else {
                val k = java.net.URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name())
                val v = java.net.URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
                k to v
            }
        }.toMap()
        return OAuthCallback(
            code = params["code"]?.takeIf { it.isNotBlank() },
            state = params["state"]?.takeIf { it.isNotBlank() },
            error = params["error_description"] ?: params["error"]
        )
    }
}

/**
 * Pure deterministic diff & conflict resolution engine between local library & remote MAL list.
 */
object MalSyncEngine {

    fun computePlan(
        localEntries: List<MalLocalEntrySnapshot>,
        remoteEntries: List<MalListEntry>,
        direction: MalSyncDirection = MalSyncDirection.BIDIRECTIONAL,
        conflictPolicy: MalConflictPolicy = MalConflictPolicy.LATEST_WINS
    ): MalSyncPlan {
        val localByMalId = localEntries.filter { it.malId != null && it.malId > 0 }.associateBy { it.malId!! }
        val remoteByMalId = remoteEntries.filter { it.malId > 0 }.associateBy { it.malId }

        val toPull = mutableListOf<MalListEntry>()
        val toPush = mutableListOf<MalLocalEntrySnapshot>()
        var unchanged = 0

        val allIds = (localByMalId.keys + remoteByMalId.keys).toSortedSet()
        for (malId in allIds) {
            val local = localByMalId[malId]
            val remote = remoteByMalId[malId]

            when {
                local == null && remote != null -> {
                    if (direction == MalSyncDirection.PULL || direction == MalSyncDirection.BIDIRECTIONAL) {
                        toPull += remote
                    } else {
                        unchanged++
                    }
                }
                local != null && remote == null -> {
                    if (direction == MalSyncDirection.PUSH || direction == MalSyncDirection.BIDIRECTIONAL) {
                        toPush += local
                    } else {
                        unchanged++
                    }
                }
                local != null && remote != null -> {
                    if (isEquivalent(local, remote)) {
                        unchanged++
                        continue
                    }
                    when (direction) {
                        MalSyncDirection.PULL -> toPull += remote
                        MalSyncDirection.PUSH -> toPush += local
                        MalSyncDirection.BIDIRECTIONAL -> {
                            when (conflictPolicy) {
                                MalConflictPolicy.LOCAL_WINS -> toPush += local
                                MalConflictPolicy.REMOTE_WINS -> toPull += remote
                                MalConflictPolicy.LATEST_WINS -> {
                                    when {
                                        local.malDirty && remote.updatedAtMs <= local.updatedAtMs -> toPush += local
                                        local.updatedAtMs > remote.updatedAtMs -> toPush += local
                                        remote.updatedAtMs > local.updatedAtMs -> toPull += remote
                                        local.watchedEpisodes > remote.watchedEpisodes -> toPush += local
                                        else -> toPull += remote
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return MalSyncPlan(toPull = toPull, toPush = toPush, unchangedCount = unchanged)
    }

    private fun isEquivalent(local: MalLocalEntrySnapshot, remote: MalListEntry): Boolean {
        val (mappedStatus, mappedRewatch) = MalListStatus.fromLocal(local.status)
        return mappedStatus == remote.status &&
            mappedRewatch == remote.isRewatching &&
            local.watchedEpisodes == remote.watchedEpisodes &&
            (local.personalScore ?: 0) == (remote.personalScore ?: 0) &&
            local.rewatchCount == remote.rewatchCount &&
            local.notes.trim() == remote.comments.trim()
    }
}

/**
 * Pure-Kotlin codec for official MyAnimeList XML export/import (`myanimelist.net/panel.php?go=export`).
 * Works offline for every MAL user regardless of OAuth setup or private list settings.
 */
object MalXmlCodec {

    private val ANIME_BLOCK_REGEX = Regex("""<anime>(.*?)</anime>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

    fun exportToXml(
        username: String,
        entries: List<MalLocalEntrySnapshot>
    ): String {
        val malEntries = entries.filter { it.malId != null && it.malId > 0 }
        val counts = malEntries.groupingBy { MalListStatus.fromLocal(it.status).first }.eachCount()
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8" ?>""")
            appendLine("<myanimelist>")
            appendLine("  <myinfo>")
            appendLine("    <user_name>${escapeXml(username.ifBlank { "nyaaflow_user" })}</user_name>")
            appendLine("    <user_export_type>1</user_export_type>")
            appendLine("    <user_total_anime>${malEntries.size}</user_total_anime>")
            appendLine("    <user_total_watching>${counts[MalListStatus.WATCHING] ?: 0}</user_total_watching>")
            appendLine("    <user_total_completed>${counts[MalListStatus.COMPLETED] ?: 0}</user_total_completed>")
            appendLine("    <user_total_onhold>${counts[MalListStatus.ON_HOLD] ?: 0}</user_total_onhold>")
            appendLine("    <user_total_dropped>${counts[MalListStatus.DROPPED] ?: 0}</user_total_dropped>")
            appendLine("    <user_total_plantowatch>${counts[MalListStatus.PLAN_TO_WATCH] ?: 0}</user_total_plantowatch>")
            appendLine("  </myinfo>")
            malEntries.forEach { e ->
                val (malStatus, isRewatching) = MalListStatus.fromLocal(e.status)
                appendLine("  <anime>")
                appendLine("    <series_animedb_id>${e.malId}</series_animedb_id>")
                appendLine("    <series_title>${wrapCdata(e.title)}</series_title>")
                appendLine("    <series_episodes>${e.totalEpisodes ?: 0}</series_episodes>")
                appendLine("    <my_watched_episodes>${e.watchedEpisodes}</my_watched_episodes>")
                appendLine("    <my_score>${e.personalScore ?: 0}</my_score>")
                appendLine("    <my_status>${malStatus.xmlValue}</my_status>")
                appendLine("    <my_comments>${wrapCdata(e.notes)}</my_comments>")
                appendLine("    <my_times_watched>${e.rewatchCount}</my_times_watched>")
                appendLine("    <my_rewatching>${if (isRewatching) 1 else 0}</my_rewatching>")
                appendLine("    <update_on_import>1</update_on_import>")
                appendLine("  </anime>")
            }
            appendLine("</myanimelist>")
        }
    }

    fun importFromXml(xml: String): List<MalListEntry> {
        if (xml.isBlank() || !xml.contains("<anime>", ignoreCase = true)) return emptyList()
        return ANIME_BLOCK_REGEX.findAll(xml).mapNotNull { match ->
            val block = match.groupValues[1]
            val malId = extractTag(block, "series_animedb_id")?.toIntOrNull()?.takeIf { it > 0 }
                ?: return@mapNotNull null
            val title = extractTag(block, "series_title").orEmpty().ifBlank { "Anime #$malId" }
            val totalEps = extractTag(block, "series_episodes")?.toIntOrNull()?.takeIf { it > 0 }
            val watchedEps = extractTag(block, "my_watched_episodes")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val score = extractTag(block, "my_score")?.toIntOrNull()?.takeIf { it in 1..10 }
            val statusRaw = extractTag(block, "my_status")
            val isRewatching = extractTag(block, "my_rewatching") == "1"
            val rewatchCount = extractTag(block, "my_times_watched")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val comments = extractTag(block, "my_comments").orEmpty()
            val mediaType = extractTag(block, "series_type")?.lowercase()

            MalListEntry(
                malId = malId,
                title = title,
                mediaType = mediaType,
                totalEpisodes = totalEps,
                status = MalListStatus.fromApi(statusRaw),
                isRewatching = isRewatching,
                watchedEpisodes = watchedEps,
                personalScore = score,
                rewatchCount = rewatchCount,
                comments = comments
            )
        }.toList()
    }

    private fun extractTag(block: String, tag: String): String? {
        val regex = Regex("""<$tag>(.*?)</$tag>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val raw = regex.find(block)?.groupValues?.getOrNull(1)?.trim() ?: return null
        val unwrapped = if (raw.startsWith("<![CDATA[") && raw.endsWith("]]>")) {
            raw.removePrefix("<![CDATA[").removeSuffix("]]>")
        } else {
            unescapeXml(raw)
        }
        return unwrapped.trim()
    }

    private fun wrapCdata(text: String): String {
        val safe = text.replace("]]>", "]]]]><![CDATA[>")
        return "<![CDATA[$safe]]>"
    }

    private fun escapeXml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun unescapeXml(text: String): String = text
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&#039;", "'")
        .replace("&amp;", "&")
}
