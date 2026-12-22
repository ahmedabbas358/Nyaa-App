package com.aniflow.core.ui.anime

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

/**
 * Process-wide rate limiter and circuit cooldown shared by:
 * - AnimeCatalogRepository (Discover, Explore, Detail, Calendar)
 * - AnimeArtworkRepository (Nyaa release poster enrichment)
 * - MalIntegrationRepository (MAL <-> AniList batch lookups)
 *
 * Prevents burst HTTP 429 storms on graphql.anilist.co (especially common on shared 4G/CGNAT IPs)
 * and immediately routes callers to the Jikan v4 (MyAnimeList) fallback during cooldown.
 */
object AniListRequestGuard {
    private const val ANILIST_MIN_INTERVAL_MS = 650L
    private const val ANILIST_CAUTIOUS_INTERVAL_MS = 2_100L
    private const val JIKAN_MIN_INTERVAL_MS = 450L
    private const val DEFAULT_429_COOLDOWN_MS = 45_000L
    private const val MAX_COOLDOWN_MS = 120_000L

    private val aniListMutex = Mutex()
    private val jikanMutex = Mutex()
    private val lastAniListAtMs = AtomicLong(0L)
    private val lastJikanAtMs = AtomicLong(0L)
    @Volatile private var aniListDynamicIntervalMs: Long = ANILIST_MIN_INTERVAL_MS
    @Volatile private var aniListCooldownUntilMs: Long = 0L
    @Volatile private var jikanCooldownUntilMs: Long = 0L
    @Volatile var lastAniListErrorCode: Int? = null
        private set
    @Volatile var lastAniListRemaining: Int? = null
        private set

    fun isAniListInCooldown(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs < aniListCooldownUntilMs

    fun aniListCooldownRemainingSec(nowMs: Long = System.currentTimeMillis()): Long =
        ((aniListCooldownUntilMs - nowMs).coerceAtLeast(0L) + 999L) / 1000L

    fun isJikanInCooldown(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs < jikanCooldownUntilMs

    internal fun currentAniListIntervalMs(): Long = aniListDynamicIntervalMs

    suspend fun awaitAniListSlot() {
        aniListMutex.withLock {
            val now = System.currentTimeMillis()
            val minGap = aniListDynamicIntervalMs
            val elapsed = now - lastAniListAtMs.get()
            if (elapsed < minGap) {
                delay(minGap - elapsed)
            }
            lastAniListAtMs.set(System.currentTimeMillis())
        }
    }

    suspend fun paceJikanRequest() {
        jikanMutex.withLock {
            val now = System.currentTimeMillis()
            val elapsed = now - lastJikanAtMs.get()
            if (elapsed < JIKAN_MIN_INTERVAL_MS) {
                delay(JIKAN_MIN_INTERVAL_MS - elapsed)
            }
            lastJikanAtMs.set(System.currentTimeMillis())
        }
    }

    fun recordAniListResponse(
        httpCode: Int,
        retryAfterHeader: String?,
        rateLimitRemainingHeader: String? = null,
        rateLimitResetHeader: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val remaining = rateLimitRemainingHeader?.trim()?.toIntOrNull()
        if (remaining != null && remaining >= 0) {
            lastAniListRemaining = remaining
        }
        val resetEpochSec = rateLimitResetHeader?.trim()?.toLongOrNull()

        if (httpCode in 200..299) {
            lastAniListErrorCode = null
            aniListCooldownUntilMs = 0L
            when {
                remaining != null && remaining <= 2 -> {
                    aniListDynamicIntervalMs = ANILIST_CAUTIOUS_INTERVAL_MS
                    val untilResetMs = if (resetEpochSec != null && resetEpochSec * 1000L > nowMs) {
                        (resetEpochSec * 1000L - nowMs).coerceIn(2_000L, 60_000L)
                    } else {
                        8_000L
                    }
                    aniListCooldownUntilMs = nowMs + untilResetMs
                }
                remaining != null && remaining <= 8 -> {
                    aniListDynamicIntervalMs = ANILIST_CAUTIOUS_INTERVAL_MS
                }
                else -> {
                    aniListDynamicIntervalMs = ANILIST_MIN_INTERVAL_MS
                }
            }
            return
        }
        lastAniListErrorCode = httpCode
        if (httpCode == 429) {
            aniListDynamicIntervalMs = ANILIST_CAUTIOUS_INTERVAL_MS
            val parsedSec = retryAfterHeader?.trim()?.toLongOrNull()
            val cooldownMs = when {
                parsedSec != null && parsedSec > 0L -> (parsedSec * 1000L).coerceIn(10_000L, MAX_COOLDOWN_MS)
                resetEpochSec != null && resetEpochSec * 1000L > nowMs -> (resetEpochSec * 1000L - nowMs).coerceIn(10_000L, MAX_COOLDOWN_MS)
                else -> DEFAULT_429_COOLDOWN_MS
            }
            aniListCooldownUntilMs = maxOf(aniListCooldownUntilMs, nowMs + cooldownMs)
        } else if (httpCode in 500..599) {
            aniListCooldownUntilMs = maxOf(aniListCooldownUntilMs, nowMs + 15_000L)
        }
    }

    fun recordJikanRateLimit(retryAfterHeader: String?, nowMs: Long = System.currentTimeMillis()) {
        val parsedSec = retryAfterHeader?.trim()?.toLongOrNull()
        val cooldownMs = if (parsedSec != null && parsedSec > 0L) {
            (parsedSec * 1000L).coerceIn(5_000L, 60_000L)
        } else {
            12_000L
        }
        jikanCooldownUntilMs = maxOf(jikanCooldownUntilMs, nowMs + cooldownMs)
    }

    fun resetForTest() {
        aniListCooldownUntilMs = 0L
        jikanCooldownUntilMs = 0L
        aniListDynamicIntervalMs = ANILIST_MIN_INTERVAL_MS
        lastAniListErrorCode = null
        lastAniListRemaining = null
        lastAniListAtMs.set(0L)
        lastJikanAtMs.set(0L)
    }
}
