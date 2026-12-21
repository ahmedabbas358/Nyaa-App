package com.aniflow.core.common.anime

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class StatsAnimeInput(
    val anilistId: Int,
    val status: AnimeListStatus,
    val watchedEpisodes: Int,
    val episodeDurationMinutes: Int = 24,
    val personalScore: Int? = null,
    val isFavorite: Boolean = false,
    val rewatchCount: Int = 0,
    val genres: List<String> = emptyList()
)

data class WatchEventInput(
    val anilistId: Int,
    val episodeNumber: Int,
    val durationMinutes: Int = 24,
    val timestampMs: Long
)

data class GenreStatEntry(
    val genre: String,
    val animeCount: Int,
    val sharePercent: Float
)

data class AchievementBadge(
    val id: String,
    val titleEn: String,
    val titleAr: String,
    val descriptionEn: String,
    val descriptionAr: String,
    val progressCurrent: Int,
    val progressTarget: Int
) {
    val unlocked: Boolean get() = progressCurrent >= progressTarget
    val fraction: Float get() = (progressCurrent.toFloat() / progressTarget.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
}

data class AnimeUserStatsSummary(
    val totalTracked: Int,
    val countsByStatus: Map<AnimeListStatus, Int>,
    val totalEpisodesWatched: Int,
    val totalMinutesWatched: Long,
    val meanPersonalScore: Double?,
    val favoritesCount: Int,
    val topGenres: List<GenreStatEntry>,
    val currentStreakDays: Int,
    val longestStreakDays: Int,
    val achievements: List<AchievementBadge>
) {
    val totalHoursWatched: Double get() = totalMinutesWatched / 60.0
    val totalDaysWatched: Double get() = totalMinutesWatched / (60.0 * 24.0)
    val completedCount: Int get() = countsByStatus[AnimeListStatus.COMPLETED] ?: 0
    val watchingCount: Int get() = countsByStatus[AnimeListStatus.WATCHING] ?: 0
}

/**
 * Pure-Kotlin statistics, watching streak, and achievements engine (Section 12).
 */
object AnimeStatsEngine {

    fun compute(
        entries: List<StatsAnimeInput>,
        events: List<WatchEventInput>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): AnimeUserStatsSummary {
        val countsByStatus = AnimeListStatus.entries.associateWith { st ->
            entries.count { it.status == st }
        }
        val totalEpisodes = entries.sumOf { it.watchedEpisodes.coerceAtLeast(0) }
        val totalMinutes = entries.sumOf {
            val dur = it.episodeDurationMinutes.coerceIn(1, 240).toLong()
            val eps = it.watchedEpisodes.coerceAtLeast(0).toLong()
            eps * dur
        }
        val scored = entries.mapNotNull { it.personalScore?.takeIf { s -> s in 1..10 } }
        val meanScore = if (scored.isNotEmpty()) scored.average() else null
        val favoritesCount = entries.count { it.isFavorite }

        val genreCounts = mutableMapOf<String, Int>()
        entries.forEach { entry ->
            entry.genres.distinct().forEach { g ->
                val clean = g.trim()
                if (clean.isNotEmpty()) {
                    genreCounts[clean] = (genreCounts[clean] ?: 0) + 1
                }
            }
        }
        val maxDenominator = entries.size.coerceAtLeast(1).toFloat()
        val topGenres = genreCounts.entries
            .sortedByDescending { it.value }
            .take(8)
            .map { (g, count) ->
                GenreStatEntry(
                    genre = g,
                    animeCount = count,
                    sharePercent = (count.toFloat() / maxDenominator) * 100f
                )
            }

        val eventDays = events
            .map { Instant.ofEpochMilli(it.timestampMs).atZone(zoneId).toLocalDate() }
            .toSortedSet()

        val (currentStreak, longestStreak) = computeStreaks(eventDays, today)
        val completedCount = countsByStatus[AnimeListStatus.COMPLETED] ?: 0
        val distinctGenresCount = genreCounts.size
        val rewatchedCount = entries.count { it.rewatchCount > 0 || it.status == AnimeListStatus.REWATCHING }

        val achievements = listOf(
            AchievementBadge(
                id = "first_ep",
                titleEn = "First Step",
                titleAr = "الخطوة الأولى",
                descriptionEn = "Watch your first anime episode",
                descriptionAr = "شاهد أول حلقة أنمي",
                progressCurrent = totalEpisodes.coerceAtMost(1),
                progressTarget = 1
            ),
            AchievementBadge(
                id = "binge_25",
                titleEn = "Marathon Starter",
                titleAr = "بداية الماراثون",
                descriptionEn = "Watch 25 episodes",
                descriptionAr = "شاهد 25 حلقة",
                progressCurrent = totalEpisodes.coerceAtMost(25),
                progressTarget = 25
            ),
            AchievementBadge(
                id = "otaku_100",
                titleEn = "Centurion",
                titleAr = "مئوية الحلقات",
                descriptionEn = "Watch 100 episodes",
                descriptionAr = "شاهد 100 حلقة",
                progressCurrent = totalEpisodes.coerceAtMost(100),
                progressTarget = 100
            ),
            AchievementBadge(
                id = "completionist_5",
                titleEn = "Completionist",
                titleAr = "مُكمل السلاسل",
                descriptionEn = "Complete 5 anime series",
                descriptionAr = "أكمل 5 أنميات",
                progressCurrent = completedCount.coerceAtMost(5),
                progressTarget = 5
            ),
            AchievementBadge(
                id = "critic_5",
                titleEn = "Anime Critic",
                titleAr = "ناقد الأنمي",
                descriptionEn = "Rate 5 anime titles",
                descriptionAr = "قيّم 5 أنميات",
                progressCurrent = scored.size.coerceAtMost(5),
                progressTarget = 5
            ),
            AchievementBadge(
                id = "explorer_6",
                titleEn = "Genre Explorer",
                titleAr = "مستكشف التصنيفات",
                descriptionEn = "Track anime across 6+ genres",
                descriptionAr = "تابع أنميات من 6 تصنيفات أو أكثر",
                progressCurrent = distinctGenresCount.coerceAtMost(6),
                progressTarget = 6
            ),
            AchievementBadge(
                id = "streak_7",
                titleEn = "7-Day Streak",
                titleAr = "سلسلة 7 أيام",
                descriptionEn = "Watch anime 7 days in a row",
                descriptionAr = "شاهد الأنمي 7 أيام متتالية",
                progressCurrent = longestStreak.coerceAtMost(7),
                progressTarget = 7
            ),
            AchievementBadge(
                id = "rewatcher",
                titleEn = "True Fan",
                titleAr = "مشاهد وفيّ",
                descriptionEn = "Rewatch a favorite anime",
                descriptionAr = "أعد مشاهدة أنمي مفضل",
                progressCurrent = rewatchedCount.coerceAtMost(1),
                progressTarget = 1
            )
        )

        return AnimeUserStatsSummary(
            totalTracked = entries.size,
            countsByStatus = countsByStatus,
            totalEpisodesWatched = totalEpisodes,
            totalMinutesWatched = totalMinutes,
            meanPersonalScore = meanScore,
            favoritesCount = favoritesCount,
            topGenres = topGenres,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            achievements = achievements
        )
    }

    internal fun computeStreaks(days: Set<LocalDate>, today: LocalDate): Pair<Int, Int> {
        if (days.isEmpty()) return 0 to 0
        val sorted = days.sorted()
        var longest = 1
        var run = 1
        for (i in 1 until sorted.size) {
            if (sorted[i] == sorted[i - 1].plusDays(1)) {
                run++
                if (run > longest) longest = run
            } else if (sorted[i] != sorted[i - 1]) {
                run = 1
            }
        }
        var current = 0
        var cursor = if (today in days) today else today.minusDays(1)
        if (cursor !in days) return 0 to longest
        while (cursor in days) {
            current++
            cursor = cursor.minusDays(1)
        }
        return current to longest
    }
}
