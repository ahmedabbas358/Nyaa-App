package com.aniflow.core.common.anime

import com.aniflow.core.common.platform.IndexerReleaseSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeReleaseMatcherAndRegistryTest {

    @Test
    fun releaseTitleParser_extractsStructuredMetadataAccurately() {
        val meta = ReleaseTitleParser.parse(
            "[Judas] Attack on Titan (Shingeki no Kyojin) - S04E28 v2 (2023) [1080p][HEVC x265 10bit][BluRay][Opus][Dual-Audio][Eng Sub].mkv"
        )
        assertEquals("Judas", meta.releaseGroup)
        assertEquals(4, meta.seasonNumber)
        assertEquals(28, meta.episodeNumber)
        assertEquals(2, meta.version)
        assertEquals(2023, meta.year)
        assertEquals("1080p", meta.resolution)
        assertEquals("HEVC", meta.videoCodec)
        assertEquals("10-bit", meta.bitDepth)
        assertEquals("BluRay", meta.sourceType)
        assertEquals("Opus", meta.audioCodec)
        assertTrue(meta.isDualAudio)
        assertTrue(meta.subtitleLanguages.contains("en"))
        assertEquals("mkv", meta.fileExtension)

        // Ensure absent fields stay null (never fabricated)
        val minimal = ReleaseTitleParser.parse("Random Clip")
        assertNull(minimal.resolution)
        assertNull(minimal.videoCodec)
        assertNull(minimal.audioCodec)
        assertNull(minimal.episodeNumber)
    }

    @Test
    fun seasonEpisodeMapper_handlesCourOffsetsAndManualOverrides() {
        val rules = listOf(
            EpisodeMappingRule("mal_1", seasonNumber = 1, courNumber = 1, externalEpisodeStart = 1, malEpisodeOffset = 0),
            EpisodeMappingRule("mal_1", seasonNumber = 1, courNumber = 2, externalEpisodeStart = 1, malEpisodeOffset = 12, isManualOverride = true),
            EpisodeMappingRule("mal_1", seasonNumber = 2, externalEpisodeStart = 1, malEpisodeOffset = 24)
        )
        assertEquals(13, SeasonEpisodeMapper.resolveMalEpisode(1, 1, rules)) // manual override wins
        assertEquals(26, SeasonEpisodeMapper.resolveMalEpisode(2, 2, rules))
        assertTrue(SeasonEpisodeMapper.isRecapTitle("Attack on Titan S03 Recap Special"))
        assertFalse(SeasonEpisodeMapper.isRecapTitle("Attack on Titan S03E01"))
    }

    @Test
    fun animeReleaseMatcher_ranksConfidenceAndDeduplicatesByInfoHash() {
        val identity = UnifiedAnimeIdentity(
            internalId = "mal_52991",
            malId = 52991,
            anilistId = 154587,
            mainTitle = "Sousou no Frieren",
            englishTitle = "Frieren: Beyond Journey's End",
            seasonYear = 2023
        )
        val goodRelease = IndexerReleaseSummary(
            releaseId = "r1",
            providerId = "nyaa",
            title = "[SubsPlease] Sousou no Frieren - 05 (1080p) [HEVC].mkv",
            categoryCode = "1_2",
            infoHash = "AAA111",
            sizeBytes = 650L * 1024 * 1024,
            seeders = 40,
            isTrusted = true
        )
        val duplicateHash = goodRelease.copy(releaseId = "r1_dup", seeders = 10)
        val remakeRelease = IndexerReleaseSummary(
            releaseId = "r2",
            providerId = "nyaa",
            title = "[Anon] Sousou no Frieren - 05 (720p) [x264].mkv",
            categoryCode = "1_2",
            infoHash = "BBB222",
            sizeBytes = 300L * 1024 * 1024,
            seeders = 500,
            isRemake = true
        )
        val unrelatedRelease = IndexerReleaseSummary(
            releaseId = "r3",
            providerId = "nyaa",
            title = "[Group] Naruto Shippuden - 120 (480p).mkv",
            categoryCode = "1_2",
            infoHash = "CCC333",
            seeders = 200
        )

        val ranked = AnimeReleaseMatcher.matchAndRankReleases(
            identity = identity,
            releases = listOf(goodRelease, duplicateHash, remakeRelease, unrelatedRelease),
            targetEpisode = 5,
            minConfidence = MatchConfidence.POSSIBLE_MATCH,
            hideRemakes = false
        )
        // Duplicate infoHash collapsed; unrelated excluded
        assertEquals(2, ranked.size)
        assertEquals("r1", ranked.first().release.releaseId)
        assertEquals(MatchConfidence.EXACT_MATCH, ranked.first().confidence)
        assertTrue(ranked.first().confidence.canAutoLink)
        assertFalse(ranked.first().requiresManualReview)
        assertTrue(ranked.first().qualityScore > ranked[1].qualityScore)

        val noRemakes = AnimeReleaseMatcher.matchAndRankReleases(
            identity = identity,
            releases = listOf(goodRelease, remakeRelease),
            targetEpisode = 5,
            hideRemakes = true
        )
        assertEquals(1, noRemakes.size)
    }

    @Test
    fun dynamicCategoryRegistry_supportsHideFavoritesCountsAndJsonUpdates() {
        val registry = DynamicCategoryRegistry()
        assertEquals(24, registry.allCategories(includeHidden = true).size)

        registry.setHidden("6_0", true)
        assertFalse(registry.allCategories().any { it.code == "6_0" })
        assertTrue(registry.allCategories(includeHidden = true).any { it.code == "6_0" })

        // Root 0_0 cannot be hidden
        registry.setHidden("0_0", true)
        assertTrue(registry.allCategories().any { it.code == "0_0" })

        registry.setFavorite("1_4", true)
        assertTrue(registry.favoriteCategories().any { it.code == "1_4" })
        registry.updateResultCount("1_2", 75)
        assertEquals(75, registry.getResultCount("1_2"))

        val overrideJson = """
            [{"code":"1_2","parentCode":"1_0","labelEn":"Anime - EN Sub (Updated)","labelAr":"أنمي - إنجليزي","qbitCategory":"Anime","enabled":true,"resultCount":120}]
        """.trimIndent()
        val applied = registry.applyJsonOverrides(overrideJson)
        assertTrue(applied.isSuccess)
        assertEquals(1, applied.getOrNull())
        assertEquals(120, registry.getResultCount("1_2"))
    }

    @Test
    fun malApiRateLimiter_enforcesMinimumSpacingAndWindowLimit() {
        val limiter = MalApiRateLimiter(minIntervalMs = 300L, maxPerMinute = 2)
        assertEquals(0L, limiter.nextWaitDelayMs(1000L))
        limiter.recordRequest(1000L)
        assertTrue(limiter.nextWaitDelayMs(1100L) >= 200L)
        limiter.recordRequest(1400L)
        // Window full (2 requests inside 60s)
        assertTrue(limiter.nextWaitDelayMs(2000L) > 50_000L)
        assertNotNull(
            MalAnimeDetail(malId = 1, mainTitle = "Cowboy Bebop").toUnifiedIdentity().malId
        )
    }
}
