package com.aniflow.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.ui.graphics.vector.ImageVector
import com.aniflow.core.ui.R
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Centrally defined Typed Route Model (Sections 145, 146, 158).
 * Supports typed parameterization and deep-linking without hard-coded magic strings.
 */
sealed class ScreenRoute(val route: String) {
    data object Home : ScreenRoute("home")
    data object Explore : ScreenRoute("explore?genre={genre}&format={format}&status={status}&sort={sort}") {
        fun createRoute(
            genre: String? = null,
            format: String? = null,
            status: String? = null,
            sort: String? = null
        ): String {
            val enc: (String?) -> String = { v ->
                if (v.isNullOrBlank()) "" else URLEncoder.encode(v, StandardCharsets.UTF_8.name())
            }
            return "explore?genre=${enc(genre)}&format=${enc(format)}&status=${enc(status)}&sort=${enc(sort)}"
        }
    }
    data object Calendar : ScreenRoute("calendar")
    data object MyAnime : ScreenRoute("my_anime")
    data object ProfileStats : ScreenRoute("profile_stats")
    data object AnimeCatalogDetails : ScreenRoute("anime_catalog/{anilistId}") {
        fun createRoute(anilistId: Int): String = "anime_catalog/$anilistId"
    }
    data object VideoPlayer : ScreenRoute("video_player?mediaKey={mediaKey}&title={title}&ep={ep}&anilistId={anilistId}&cover={cover}&src={src}&sub={sub}") {
        fun createRoute(
            mediaKey: String,
            title: String,
            episodeNumber: Int = 1,
            anilistId: Int? = null,
            coverUrl: String? = null,
            sourceUri: String? = null,
            subtitleUri: String? = null
        ): String {
            val enc: (String?) -> String = { v ->
                if (v.isNullOrBlank()) "" else URLEncoder.encode(v, StandardCharsets.UTF_8.name())
            }
            return "video_player?mediaKey=${enc(mediaKey)}&title=${enc(title)}&ep=$episodeNumber&anilistId=${anilistId ?: -1}&cover=${enc(coverUrl)}&src=${enc(sourceUri)}&sub=${enc(subtitleUri)}"
        }
    }
    data object Search : ScreenRoute("search")
    data object NyaaPortal : ScreenRoute("nyaa_portal?url={url}") {
        fun createRoute(url: String? = null): String {
            return if (url.isNullOrBlank()) {
                "nyaa_portal"
            } else {
                val encoded = URLEncoder.encode(url.trim(), StandardCharsets.UTF_8.name())
                "nyaa_portal?url=$encoded"
            }
        }
    }
    data object Downloads : ScreenRoute("downloads")
    data object Library : ScreenRoute("library")
    data object More : ScreenRoute("more")

    // Sub-routes & Detail destinations
    data object ReleaseDetails : ScreenRoute("release/{releaseId}") {
        fun createRoute(releaseId: String): String = "release/$releaseId"
    }

    data object BatchDetails : ScreenRoute("batch/{releaseId}") {
        fun createRoute(releaseId: String): String = "batch/$releaseId"
    }

    data object AnimeDetails : ScreenRoute("anime/{animeId}") {
        fun createRoute(animeId: String): String = "anime/$animeId"
    }

    data object SeasonDetails : ScreenRoute("anime/{animeId}/season/{seasonNumber}") {
        fun createRoute(animeId: String, seasonNumber: Int): String = "anime/$animeId/season/$seasonNumber"
    }

    data object EpisodeDetails : ScreenRoute("anime/{animeId}/episode/{episodeId}") {
        fun createRoute(animeId: String, episodeId: String): String = "anime/$animeId/episode/$episodeId"
    }

    data object SelectionReview : ScreenRoute("selection_review")
    data object DownloadPlan : ScreenRoute("download_plan")
    data object DownloadDetails : ScreenRoute("download_details/{taskId}") {
        fun createRoute(taskId: String): String = "download_details/$taskId"
    }
    data object DownloadStatistics : ScreenRoute("download_statistics")
    data object DownloadHistory : ScreenRoute("download_history")

    data object Collections : ScreenRoute("collections")
    data object CollectionDetails : ScreenRoute("collection/{collectionId}") {
        fun createRoute(collectionId: String): String = "collection/$collectionId"
    }

    data object Favorites : ScreenRoute("favorites")
    data object Watchlist : ScreenRoute("watchlist")
    data object SavedSearches : ScreenRoute("saved_searches")
    data object Automation : ScreenRoute("automation")
    data object History : ScreenRoute("history")
    data object Storage : ScreenRoute("storage")
    data object Profiles : ScreenRoute("profiles")
    data object ProfileDetails : ScreenRoute("profile/{profileId}") {
        fun createRoute(profileId: String): String = "profile/$profileId"
    }
    data object Rules : ScreenRoute("rules")
    data object RuleBuilder : ScreenRoute("rule_builder")
    data object Settings : ScreenRoute("settings")
    data object About : ScreenRoute("about")
    data object DeveloperMode : ScreenRoute("developer_mode")
    data object ImportLink : ScreenRoute("import_link")
    data object Comparison : ScreenRoute("comparison")
    data object Player : ScreenRoute("player/{mediaId}") {
        fun createRoute(mediaId: String): String = "player/$mediaId"
    }
    data object Onboarding : ScreenRoute("onboarding")
    data object StorageSetup : ScreenRoute("storage_setup")
    data object Diagnostics : ScreenRoute("diagnostics")
    data object Duplicates : ScreenRoute("duplicates")
    data object UnidentifiedMedia : ScreenRoute("unidentified_media")
    data object Upgrades : ScreenRoute("upgrades")
    data object Notifications : ScreenRoute("notifications")
    data object SearchHistory : ScreenRoute("search_history")
    data object RuleHistory : ScreenRoute("rule_history")
}

data class BottomNavDestination(
    val route: ScreenRoute,
    @StringRes val titleRes: Int,
    val titleFallback: String,
    val icon: ImageVector,
    val unselectedIcon: ImageVector = icon
)

val mainBottomNavDestinations = listOf(
    BottomNavDestination(ScreenRoute.Home, R.string.nav_home, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    BottomNavDestination(ScreenRoute.Explore, R.string.nav_explore, "Explore", Icons.Filled.Explore, Icons.Outlined.Explore),
    BottomNavDestination(ScreenRoute.Calendar, R.string.nav_calendar, "Calendar", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    BottomNavDestination(ScreenRoute.MyAnime, R.string.nav_my_anime, "My Anime", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder),
    BottomNavDestination(ScreenRoute.More, R.string.nav_more, "More", Icons.Filled.GridView, Icons.Outlined.GridView)
)
