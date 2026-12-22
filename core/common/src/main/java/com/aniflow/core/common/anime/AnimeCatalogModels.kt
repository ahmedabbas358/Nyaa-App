package com.aniflow.core.common.anime

/**
 * Core pure-Kotlin domain models for the NyaaFlow Anime Platform.
 * Zero Android/Compose dependencies so every engine and repository remains testable and portable.
 */
enum class AnimeFormat(val apiValue: String, val displayLabel: String) {
    TV("TV", "TV"),
    TV_SHORT("TV_SHORT", "Short"),
    MOVIE("MOVIE", "Movie"),
    OVA("OVA", "OVA"),
    ONA("ONA", "ONA"),
    SPECIAL("SPECIAL", "Special"),
    MUSIC("MUSIC", "Music");

    companion object {
        fun fromApi(raw: String?): AnimeFormat =
            entries.firstOrNull { it.apiValue.equals(raw, ignoreCase = true) } ?: TV
    }
}

enum class AnimeAiringStatus(val apiValue: String, val displayLabel: String) {
    RELEASING("RELEASING", "Airing"),
    FINISHED("FINISHED", "Completed"),
    NOT_YET_RELEASED("NOT_YET_RELEASED", "Upcoming"),
    CANCELLED("CANCELLED", "Cancelled"),
    HIATUS("HIATUS", "Hiatus");

    companion object {
        fun fromApi(raw: String?): AnimeAiringStatus =
            entries.firstOrNull { it.apiValue.equals(raw, ignoreCase = true) } ?: FINISHED
    }
}

enum class AnimeSeason(val apiValue: String, val displayLabel: String) {
    WINTER("WINTER", "Winter"),
    SPRING("SPRING", "Spring"),
    SUMMER("SUMMER", "Summer"),
    FALL("FALL", "Fall");

    companion object {
        fun fromApi(raw: String?): AnimeSeason? =
            entries.firstOrNull { it.apiValue.equals(raw, ignoreCase = true) }

        fun currentForMonth(month1to12: Int): AnimeSeason = when (month1to12) {
            1, 2, 3 -> WINTER
            4, 5, 6 -> SPRING
            7, 8, 9 -> SUMMER
            else -> FALL
        }
    }
}

enum class AnimeSortOption(val apiValue: String, val displayLabel: String) {
    TRENDING_DESC("TRENDING_DESC", "Trending"),
    POPULARITY_DESC("POPULARITY_DESC", "Popular"),
    SCORE_DESC("SCORE_DESC", "Top Rated"),
    START_DATE_DESC("START_DATE_DESC", "Newest"),
    UPDATED_AT_DESC("UPDATED_AT_DESC", "Updated")
}

enum class AnimeListStatus(val storageKey: String, val displayLabel: String) {
    WATCHING("watching", "Watching"),
    COMPLETED("completed", "Completed"),
    PLAN_TO_WATCH("plan_to_watch", "Plan to Watch"),
    ON_HOLD("on_hold", "On Hold"),
    DROPPED("dropped", "Dropped"),
    REWATCHING("rewatching", "Rewatching");

    companion object {
        fun fromKey(raw: String?): AnimeListStatus? =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) }
    }
}

data class AnimeCatalogItem(
    val anilistId: Int,
    val malId: Int? = null,
    val titleEnglish: String? = null,
    val titleRomaji: String = "",
    val titleNative: String? = null,
    val synonyms: List<String> = emptyList(),
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val format: AnimeFormat = AnimeFormat.TV,
    val status: AnimeAiringStatus = AnimeAiringStatus.FINISHED,
    val season: AnimeSeason? = null,
    val seasonYear: Int? = null,
    val episodes: Int? = null,
    val durationMinutes: Int? = null,
    val averageScore: Int? = null, // 0..100 from AniList
    val popularity: Int = 0,
    val genres: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val synopsis: String? = null,
    val isAdult: Boolean = false,
    val nextAiringEpisode: Int? = null,
    val nextAiringAtEpochSec: Long? = null
) {
    val displayTitle: String
        get() = titleEnglish?.takeIf { it.isNotBlank() }
            ?: titleRomaji.takeIf { it.isNotBlank() }
            ?: titleNative?.takeIf { it.isNotBlank() }
            ?: "Anime #$anilistId"

    val scoreOutOf10: Double?
        get() = averageScore?.takeIf { it > 0 }?.let { it / 10.0 }
}

data class AnimeCatalogFilter(
    val query: String = "",
    val format: AnimeFormat? = null,
    val genre: String? = null,
    val year: Int? = null,
    val season: AnimeSeason? = null,
    val status: AnimeAiringStatus? = null,
    val minScorePercent: Int? = null,
    val sort: AnimeSortOption = AnimeSortOption.POPULARITY_DESC,
    val includeAdult: Boolean = false
) {
    val activeFilterCount: Int
        get() = listOfNotNull(
            format,
            genre?.takeIf { it.isNotBlank() },
            year,
            season,
            status,
            minScorePercent
        ).size
}

/**
 * Identifies the true origin of loaded catalog data so UI never shows
 * a false "Offline / CloudOff" indicator when displaying live MAL/Jikan data.
 */
enum class CatalogSource {
    ANILIST_LIVE,
    JIKAN_MAL_LIVE,
    CACHE_SNAPSHOT
}

data class AnimeCatalogPage(
    val items: List<AnimeCatalogItem>,
    val currentPage: Int,
    val hasNextPage: Boolean,
    val isFromCache: Boolean = false,
    val source: CatalogSource = if (isFromCache) CatalogSource.CACHE_SNAPSHOT else CatalogSource.ANILIST_LIVE
)

data class AnimeHomeFeed(
    val heroBanner: List<AnimeCatalogItem> = emptyList(),
    val trending: List<AnimeCatalogItem> = emptyList(),
    val currentSeason: List<AnimeCatalogItem> = emptyList(),
    val popular: List<AnimeCatalogItem> = emptyList(),
    val topRated: List<AnimeCatalogItem> = emptyList(),
    val upcoming: List<AnimeCatalogItem> = emptyList(),
    val movies: List<AnimeCatalogItem> = emptyList(),
    val classics: List<AnimeCatalogItem> = emptyList(),
    val completedHits: List<AnimeCatalogItem> = emptyList(),
    val fetchedAtMs: Long = System.currentTimeMillis(),
    val isFromCache: Boolean = false,
    val source: CatalogSource = if (isFromCache) CatalogSource.CACHE_SNAPSHOT else CatalogSource.ANILIST_LIVE
) {
    val isEmpty: Boolean
        get() = heroBanner.isEmpty() && trending.isEmpty() && popular.isEmpty()

    fun allUniqueItems(): List<AnimeCatalogItem> = buildList {
        addAll(trending)
        addAll(currentSeason)
        addAll(popular)
        addAll(topRated)
        addAll(upcoming)
        addAll(movies)
        addAll(classics)
        addAll(completedHits)
    }.distinctBy { it.anilistId }
}

data class AnimeCharacterSummary(
    val id: Int,
    val name: String,
    val role: String,
    val imageUrl: String? = null,
    val voiceActorName: String? = null
)

data class AnimeRelationSummary(
    val relationType: String,
    val item: AnimeCatalogItem
)

data class AnimeTrailerInfo(
    val site: String,
    val id: String,
    val thumbnailUrl: String? = null
) {
    val watchUrl: String?
        get() = when {
            site.equals("youtube", ignoreCase = true) && id.isNotBlank() ->
                "https://www.youtube.com/watch?v=$id"
            site.equals("dailymotion", ignoreCase = true) && id.isNotBlank() ->
                "https://www.dailymotion.com/video/$id"
            else -> null
        }
}

data class AnimeEpisodeMeta(
    val number: Int,
    val title: String,
    val thumbnailUrl: String? = null,
    val siteName: String? = null,
    val externalUrl: String? = null,
    val durationMinutes: Int? = null
)

data class AiringScheduleEntry(
    val scheduleId: Int,
    val episode: Int,
    val airingAtEpochSec: Long,
    val anime: AnimeCatalogItem
)

data class AnimeFullDetail(
    val item: AnimeCatalogItem,
    val startDateFormatted: String? = null,
    val endDateFormatted: String? = null,
    val sourceMaterial: String? = null,
    val tags: List<String> = emptyList(),
    val favourites: Int = 0,
    val trailer: AnimeTrailerInfo? = null,
    val streamingEpisodes: List<AnimeEpisodeMeta> = emptyList(),
    val characters: List<AnimeCharacterSummary> = emptyList(),
    val relations: List<AnimeRelationSummary> = emptyList(),
    val recommendations: List<AnimeCatalogItem> = emptyList(),
    val isFromCache: Boolean = false,
    val source: CatalogSource = if (isFromCache) CatalogSource.CACHE_SNAPSHOT else CatalogSource.ANILIST_LIVE
)

/**
 * Pluggable authorized streaming provider contract (Section 7 & 23).
 * Implement ONLY with licensed APIs, public-domain feeds, or user-provided local media.
 */
data class SubtitleTrackSpec(
    val label: String,
    val languageCode: String,
    val uri: String,
    val mimeType: String = "application/x-subrip"
)

data class PlaybackSource(
    val providerId: String,
    val label: String,
    val uri: String,
    val qualityLabel: String = "Auto",
    val isHlsOrDash: Boolean = false,
    val subtitles: List<SubtitleTrackSpec> = emptyList(),
    val introEndSec: Int? = null,
    val outroStartSec: Int? = null
)

interface AnimeStreamingProvider {
    val providerId: String
    val displayName: String
    val isLicensedOrLocal: Boolean
    suspend fun resolveSources(anilistId: Int, episodeNumber: Int): List<PlaybackSource>
}

/**
 * Clean cloud sync adapter interface (Section 17 & 20).
 * Local backup/restore works immediately; connect Firebase/Supabase/custom backend later
 * without changing any UI or ViewModel code.
 */
interface AccountSyncAdapter {
    val providerName: String
    val isConfigured: Boolean
    suspend fun pushBackupJson(json: String): Result<Unit>
    suspend fun pullBackupJson(): Result<String?>
}
