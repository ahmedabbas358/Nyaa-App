package com.aniflow.feature.release

import com.aniflow.core.common.anime.AnimeCatalogItem
import com.aniflow.core.common.anime.AnimeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeNyaaMatcherTest {

    private val sampleAnime = AnimeCatalogItem(
        anilistId = 154587,
        malId = 52991,
        titleRomaji = "Sousou no Frieren",
        titleEnglish = "Frieren: Beyond Journey's End",
        format = AnimeFormat.TV,
        episodes = 12,
        seasonYear = 2023
    )

    @Test
    fun rankInlineReleasesDeduplicatesByInfoHashAndPrefersTrustedExactEpisode() {
        val releases = listOf(
            InlineNyaaReleaseItem(
                id = "r1",
                title = "[SomeGroup] Sousou no Frieren - 03 (720p).mkv",
                sizeFormatted = "400 MB",
                seeders = 10,
                leechers = 1,
                resolution = "720p",
                isTrusted = false,
                infoHash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
            ),
            InlineNyaaReleaseItem(
                id = "r2",
                title = "[SubsPlease] Sousou no Frieren - 03 (1080p) [ABC123].mkv",
                sizeFormatted = "1.4 GB",
                seeders = 120,
                leechers = 8,
                resolution = "1080p",
                isTrusted = true,
                infoHash = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
            ),
            InlineNyaaReleaseItem(
                id = "r3",
                title = "[SubsPlease] Sousou no Frieren - 03 (1080p) [DUP].mkv",
                sizeFormatted = "1.4 GB",
                seeders = 120,
                leechers = 8,
                resolution = "1080p",
                isTrusted = true,
                infoHash = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
            ),
            InlineNyaaReleaseItem(
                id = "r4",
                title = "[Other] Sousou no Frieren - 09 (1080p).mkv",
                sizeFormatted = "1.3 GB",
                seeders = 90,
                leechers = 5,
                resolution = "1080p",
                isTrusted = true,
                infoHash = "cccccccccccccccccccccccccccccccccccccccc"
            )
        )

        val ranked = rankInlineReleasesForAnime(sampleAnime, releases, targetEpisode = 3)
        assertEquals(3, ranked.size) // deduplicated r2/r3 by infoHash
        assertEquals("r2", ranked.first().item.id)
        assertTrue(ranked.first().match.confidence.canAutoLink)
    }

    @Test
    fun selectMissingEpisodeMatchesFindsBestBatchAndIndividualEpisodes() {
        val pool = listOf(
            InlineNyaaReleaseItem(
                id = "batch1",
                title = "[Judas] Sousou no Frieren (Season 01) [1080p][HEVC][Batch]",
                sizeFormatted = "9.8 GB",
                seeders = 250,
                leechers = 20,
                resolution = "1080p",
                isTrusted = true,
                isBatch = true,
                infoHash = "1111111111111111111111111111111111111111"
            ),
            InlineNyaaReleaseItem(
                id = "ep3",
                title = "[SubsPlease] Sousou no Frieren - 03 (1080p).mkv",
                sizeFormatted = "1.4 GB",
                seeders = 95,
                leechers = 3,
                resolution = "1080p",
                isTrusted = true,
                infoHash = "2222222222222222222222222222222222222222"
            ),
            InlineNyaaReleaseItem(
                id = "ep4_remake",
                title = "[Bad] Sousou no Frieren - 04 (1080p).mkv",
                sizeFormatted = "1.2 GB",
                seeders = 5,
                leechers = 1,
                resolution = "1080p",
                isRemake = true,
                infoHash = "3333333333333333333333333333333333333333"
            )
        )

        val plan = selectMissingEpisodeMatches(
            anime = sampleAnime,
            missingEpisodes = listOf(3, 4),
            pool = pool,
            hideRemakes = true
        )
        assertNotNull(plan.bestBatch)
        assertEquals("batch1", plan.bestBatch?.item?.id)
        assertEquals("ep3", plan.perEpisode[3]?.item?.id)
        assertNull(plan.perEpisode[4]) // filtered out because isRemake == true
    }
}
