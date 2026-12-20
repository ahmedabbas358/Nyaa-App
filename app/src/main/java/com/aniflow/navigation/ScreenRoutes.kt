package com.aniflow.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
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
    BottomNavDestination(ScreenRoute.Search, R.string.nav_search, "Search", Icons.Filled.Search, Icons.Outlined.Search),
    BottomNavDestination(ScreenRoute.NyaaPortal, R.string.nav_portal, "Portal", Icons.Filled.Public, Icons.Outlined.Public),
    BottomNavDestination(ScreenRoute.Downloads, R.string.nav_downloads, "Relay", Icons.Filled.Download, Icons.Outlined.Download),
    BottomNavDestination(ScreenRoute.More, R.string.nav_more, "More", Icons.Filled.GridView, Icons.Outlined.GridView)
)
