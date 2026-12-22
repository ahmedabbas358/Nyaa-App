package com.aniflow.core.ui.anime

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CatalogFallbackAndGuardTest {

    @Before
    fun setUp() {
        AniListRequestGuard.resetForTest()
    }

    @After
    fun tearDown() {
        AniListRequestGuard.resetForTest()
    }

    @Test
    fun defaultStateIsNotInCooldown() {
        val now = 1_000_000L
        assertFalse(AniListRequestGuard.isAniListInCooldown(now))
        assertFalse(AniListRequestGuard.isJikanInCooldown(now))
        assertEquals(0L, AniListRequestGuard.aniListCooldownRemainingSec(now))
        assertNull(AniListRequestGuard.lastAniListErrorCode)
    }

    @Test
    fun http429WithoutRetryAfterAppliesDefault45SecondCooldown() {
        val now = 1_000_000L
        AniListRequestGuard.recordAniListResponse(429, null, nowMs = now)

        assertEquals(429, AniListRequestGuard.lastAniListErrorCode)
        assertTrue(AniListRequestGuard.isAniListInCooldown(now))
        assertTrue(AniListRequestGuard.isAniListInCooldown(now + 44_999L))
        assertFalse(AniListRequestGuard.isAniListInCooldown(now + 45_000L))
        assertEquals(45L, AniListRequestGuard.aniListCooldownRemainingSec(now))
    }

    @Test
    fun http429RetryAfterClampsToTenAndOneHundredTwentySeconds() {
        val now = 2_000_000L
        AniListRequestGuard.recordAniListResponse(429, "3", nowMs = now)
        assertEquals(10L, AniListRequestGuard.aniListCooldownRemainingSec(now))
        assertTrue(AniListRequestGuard.isAniListInCooldown(now + 9_999L))
        assertFalse(AniListRequestGuard.isAniListInCooldown(now + 10_000L))

        AniListRequestGuard.resetForTest()
        AniListRequestGuard.recordAniListResponse(429, "300", nowMs = now)
        assertEquals(120L, AniListRequestGuard.aniListCooldownRemainingSec(now))
        assertTrue(AniListRequestGuard.isAniListInCooldown(now + 119_999L))
        assertFalse(AniListRequestGuard.isAniListInCooldown(now + 120_000L))
    }

    @Test
    fun http429WithInvalidRetryAfterUsesDefaultCooldown() {
        val now = 3_000_000L
        AniListRequestGuard.recordAniListResponse(429, "not-a-number", nowMs = now)
        assertEquals(45L, AniListRequestGuard.aniListCooldownRemainingSec(now))

        AniListRequestGuard.resetForTest()
        AniListRequestGuard.recordAniListResponse(429, "-5", nowMs = now)
        assertEquals(45L, AniListRequestGuard.aniListCooldownRemainingSec(now))
    }

    @Test
    fun http5xxAppliesFifteenSecondCooldownAnd2xxClearsCooldown() {
        val now = 4_000_000L
        AniListRequestGuard.recordAniListResponse(503, null, nowMs = now)
        assertEquals(503, AniListRequestGuard.lastAniListErrorCode)
        assertEquals(15L, AniListRequestGuard.aniListCooldownRemainingSec(now))
        assertTrue(AniListRequestGuard.isAniListInCooldown(now + 14_999L))
        assertFalse(AniListRequestGuard.isAniListInCooldown(now + 15_000L))

        AniListRequestGuard.recordAniListResponse(200, null, nowMs = now + 1_000L)
        assertNull(AniListRequestGuard.lastAniListErrorCode)
        assertFalse(AniListRequestGuard.isAniListInCooldown(now + 1_000L))
        assertEquals(0L, AniListRequestGuard.aniListCooldownRemainingSec(now + 1_000L))
    }

    @Test
    fun cooldownNeverShrinksWhenShorterErrorArrives() {
        val now = 5_000_000L
        AniListRequestGuard.recordAniListResponse(429, "60", nowMs = now)
        AniListRequestGuard.recordAniListResponse(502, null, nowMs = now + 1_000L)
        assertEquals(59L, AniListRequestGuard.aniListCooldownRemainingSec(now + 1_000L))
    }

    @Test
    fun jikanRateLimitDefaultAndClamping() {
        val now = 6_000_000L
        AniListRequestGuard.recordJikanRateLimit(null, nowMs = now)
        assertTrue(AniListRequestGuard.isJikanInCooldown(now + 11_999L))
        assertFalse(AniListRequestGuard.isJikanInCooldown(now + 12_000L))

        AniListRequestGuard.resetForTest()
        AniListRequestGuard.recordJikanRateLimit("1", nowMs = now)
        assertTrue(AniListRequestGuard.isJikanInCooldown(now + 4_999L))
        assertFalse(AniListRequestGuard.isJikanInCooldown(now + 5_000L))

        AniListRequestGuard.resetForTest()
        AniListRequestGuard.recordJikanRateLimit("120", nowMs = now)
        assertTrue(AniListRequestGuard.isJikanInCooldown(now + 59_999L))
        assertFalse(AniListRequestGuard.isJikanInCooldown(now + 60_000L))
    }

    @Test
    fun rateLimitHeadersAdjustPacingAndPauseProactivelyBefore429() {
        val now = 7_000_000L
        AniListRequestGuard.recordAniListResponse(
            httpCode = 200,
            retryAfterHeader = null,
            rateLimitRemainingHeader = "6",
            rateLimitResetHeader = null,
            nowMs = now
        )
        assertEquals(6, AniListRequestGuard.lastAniListRemaining)
        assertEquals(2_100L, AniListRequestGuard.currentAniListIntervalMs())
        assertFalse(AniListRequestGuard.isAniListInCooldown(now))

        val resetEpochSec = (now + 12_000L) / 1000L
        AniListRequestGuard.recordAniListResponse(
            httpCode = 200,
            retryAfterHeader = null,
            rateLimitRemainingHeader = "1",
            rateLimitResetHeader = resetEpochSec.toString(),
            nowMs = now
        )
        assertEquals(1, AniListRequestGuard.lastAniListRemaining)
        assertTrue(AniListRequestGuard.isAniListInCooldown(now + 1_000L))
        assertEquals(12L, AniListRequestGuard.aniListCooldownRemainingSec(now))

        AniListRequestGuard.recordAniListResponse(
            httpCode = 200,
            retryAfterHeader = null,
            rateLimitRemainingHeader = "28",
            rateLimitResetHeader = null,
            nowMs = now + 15_000L
        )
        assertEquals(28, AniListRequestGuard.lastAniListRemaining)
        assertEquals(650L, AniListRequestGuard.currentAniListIntervalMs())
        assertFalse(AniListRequestGuard.isAniListInCooldown(now + 15_000L))
    }

    @Test
    fun catalogSourceDefaultsReflectLiveVsCacheSnapshot() {
        val liveFeed = com.aniflow.core.common.anime.AnimeHomeFeed(isFromCache = false)
        assertEquals(com.aniflow.core.common.anime.CatalogSource.ANILIST_LIVE, liveFeed.source)

        val cachedFeed = com.aniflow.core.common.anime.AnimeHomeFeed(isFromCache = true)
        assertEquals(com.aniflow.core.common.anime.CatalogSource.CACHE_SNAPSHOT, cachedFeed.source)

        val jikanFeed = com.aniflow.core.common.anime.AnimeHomeFeed(
            isFromCache = false,
            source = com.aniflow.core.common.anime.CatalogSource.JIKAN_MAL_LIVE
        )
        assertEquals(com.aniflow.core.common.anime.CatalogSource.JIKAN_MAL_LIVE, jikanFeed.source)
        assertFalse(jikanFeed.isFromCache)

        val livePage = com.aniflow.core.common.anime.AnimeCatalogPage(
            items = emptyList(),
            currentPage = 1,
            hasNextPage = false,
            isFromCache = false
        )
        assertEquals(com.aniflow.core.common.anime.CatalogSource.ANILIST_LIVE, livePage.source)

        val cachedPage = livePage.copy(
            isFromCache = true,
            source = com.aniflow.core.common.anime.CatalogSource.CACHE_SNAPSHOT
        )
        assertEquals(com.aniflow.core.common.anime.CatalogSource.CACHE_SNAPSHOT, cachedPage.source)

        val sampleItem = com.aniflow.core.common.anime.AnimeCatalogItem(
            anilistId = 1,
            titleRomaji = "Cowboy Bebop"
        )
        val liveDetail = com.aniflow.core.common.anime.AnimeFullDetail(item = sampleItem, isFromCache = false)
        assertEquals(com.aniflow.core.common.anime.CatalogSource.ANILIST_LIVE, liveDetail.source)

        val jikanDetail = com.aniflow.core.common.anime.AnimeFullDetail(
            item = sampleItem,
            isFromCache = false,
            source = com.aniflow.core.common.anime.CatalogSource.JIKAN_MAL_LIVE
        )
        assertEquals(com.aniflow.core.common.anime.CatalogSource.JIKAN_MAL_LIVE, jikanDetail.source)
        assertFalse(jikanDetail.isFromCache)
    }
}

