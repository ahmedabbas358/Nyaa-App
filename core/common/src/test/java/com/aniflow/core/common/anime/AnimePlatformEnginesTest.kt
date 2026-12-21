package com.aniflow.core.common.anime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class AnimePlatformEnginesTest {

    @Test
    fun recommendations_prioritizeLikedGenresAndExcludeTrackedIds() {
        val signals = listOf(
            TrackedAnimeSignal(
                anilistId = 1,
                status = AnimeListStatus.COMPLETED,
                personalScore = 9,
                isFavorite = true,
                genres = listOf("Action", "Fantasy"),
                studios = listOf("ufotable")
            ),
            TrackedAnimeSignal(
                anilistId = 2,
                status = AnimeListStatus.DROPPED,
                personalScore = 3,
                genres = listOf("Sports")
            )
        )
        val candidates = listOf(
            AnimeCatalogItem(1, titleRomaji = "Already Seen", genres = listOf("Action", "Fantasy"), averageScore = 95, popularity = 500_000),
            AnimeCatalogItem(10, titleRomaji = "Epic Fantasy", genres = listOf("Action", "Fantasy"), studios = listOf("ufotable"), averageScore = 88, popularity = 120_000),
            AnimeCatalogItem(11, titleRomaji = "Generic Sports", genres = listOf("Sports"), averageScore = 70, popularity = 80_000),
            AnimeCatalogItem(12, titleRomaji = "Hidden Gem Mystery", genres = listOf("Mystery", "Thriller"), averageScore = 84, popularity = 25_000)
        )

        val ranked = AnimeRecommendationEngine.rankRecommendedForYou(signals, candidates)
        assertTrue(ranked.none { it.item.anilistId == 1 })
        assertEquals(10, ranked.first().item.anilistId)

        val gems = AnimeRecommendationEngine.pickHiddenGems(candidates, excludedIds = setOf(1))
        assertTrue(gems.any { it.anilistId == 12 })
    }

    @Test
    fun similarity_and_levenshtein_workAccurately() {
        val anchor = AnimeCatalogItem(1, titleRomaji = "Frieren", genres = listOf("Adventure", "Drama", "Fantasy"), studios = listOf("Madhouse"), averageScore = 92)
        val similar = AnimeCatalogItem(2, titleRomaji = "Violet Evergarden", genres = listOf("Drama", "Fantasy"), studios = listOf("Kyoto Animation"), averageScore = 89)
        val unrelated = AnimeCatalogItem(3, titleRomaji = "Mech Show", genres = listOf("Mecha", "Sci-Fi"), averageScore = 72)

        val res = AnimeRecommendationEngine.findSimilarAnime(anchor, listOf(anchor, similar, unrelated))
        assertEquals(listOf(2), res.map { it.anilistId })
        assertTrue(AnimeRecommendationEngine.levenshteinDistance("frieren", "freiren") <= 2)
    }

    @Test
    fun stats_computeHoursGenresStreaksAndAchievements() {
        val today = LocalDate.of(2026, 12, 21)
        val entries = listOf(
            StatsAnimeInput(1, AnimeListStatus.COMPLETED, watchedEpisodes = 28, episodeDurationMinutes = 24, personalScore = 9, isFavorite = true, genres = listOf("Fantasy", "Adventure", "Drama")),
            StatsAnimeInput(2, AnimeListStatus.WATCHING, watchedEpisodes = 5, episodeDurationMinutes = 24, personalScore = 8, genres = listOf("Action", "Fantasy", "Sci-Fi", "Thriller"))
        )
        val events = listOf(
            today.minusDays(2),
            today.minusDays(1),
            today
        ).mapIndexed { i, day ->
            WatchEventInput(1, i + 1, 24, day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        }

        val summary = AnimeStatsEngine.compute(entries, events, today = today, zoneId = ZoneOffset.UTC)
        assertEquals(33, summary.totalEpisodesWatched)
        assertEquals(33L * 24L, summary.totalMinutesWatched)
        assertEquals(1, summary.completedCount)
        assertEquals(8.5, summary.meanPersonalScore!!, 0.01)
        assertEquals("Fantasy", summary.topGenres.first().genre)
        assertEquals(3, summary.currentStreakDays)
        assertEquals(3, summary.longestStreakDays)
        assertTrue(summary.achievements.first { it.id == "first_ep" }.unlocked)
        assertTrue(summary.achievements.first { it.id == "binge_25" }.unlocked)
        assertTrue(summary.achievements.first { it.id == "explorer_6" }.unlocked)
        assertFalse(summary.achievements.first { it.id == "otaku_100" }.unlocked)
    }
}
