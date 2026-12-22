package com.aniflow.navigation

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aniflow.IncomingAppIntent
import com.aniflow.core.common.anime.ClipboardDetectedAction
import com.aniflow.core.common.anime.ClipboardLinkDetector
import com.aniflow.core.common.result.AniFlowResult
import com.aniflow.core.ui.R
import com.aniflow.core.ui.anime.ExternalIntegrationsRepository
import com.aniflow.core.ui.anime.MalIntegrationRepository
import com.aniflow.core.ui.components.NyaaWebPortalScreen
import com.aniflow.core.ui.media.LocalMediaResolver
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.TorrentClientBridge
import com.aniflow.core.ui.util.UiFormatters
import com.aniflow.domain.controlplane.models.ComparisonExpression
import com.aniflow.domain.controlplane.models.ComparisonOperator
import com.aniflow.domain.controlplane.models.SearchExpression
import com.aniflow.domain.controlplane.models.SearchField
import com.aniflow.domain.model.SearchRequest
import com.aniflow.domain.model.aggregate.release.ReleaseSource
import com.aniflow.domain.model.aggregate.release.ReleaseType
import com.aniflow.domain.usecase.SearchReleasesCoordinatorUseCase
import com.aniflow.domain.valueobject.SearchFilters
import com.aniflow.domain.valueobject.SearchSorting
import com.aniflow.domain.valueobject.SortDirection
import com.aniflow.domain.valueobject.SortOption
import com.aniflow.feature.collections.CollectionsScreen
import com.aniflow.feature.downloads.DownloadDetailScreen
import com.aniflow.feature.downloads.DownloadPlanScreen
import com.aniflow.feature.downloads.DownloadsScreen
import com.aniflow.feature.downloads.DownloadsViewModel
import com.aniflow.feature.downloads.ui.DownloadHistoryScreen
import com.aniflow.feature.downloads.ui.DownloadStatisticsScreen
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import com.aniflow.feature.favorites.FavoritesScreen
import com.aniflow.feature.home.HomeScreen
import com.aniflow.feature.home.HomeViewModel
import com.aniflow.feature.library.LibraryScreen
import com.aniflow.feature.library.LibraryViewModel
import com.aniflow.feature.release.AnimeSeasonScreen
import com.aniflow.feature.release.InlineNyaaReleaseItem
import com.aniflow.feature.release.ReleaseDetailScreen
import com.aniflow.feature.release.ReleaseDetailViewModel
import com.aniflow.feature.search.SearchScreen
import com.aniflow.feature.search.SearchViewModel
import com.aniflow.feature.settings.DeveloperModeScreen
import com.aniflow.feature.settings.ImportLinkScreen
import com.aniflow.feature.settings.MoreScreen
import com.aniflow.feature.settings.AboutScreen
import com.aniflow.feature.settings.SettingsScreen
import com.aniflow.feature.settings.SettingsViewModel
import com.aniflow.feature.settings.StorageScreen
import com.aniflow.feature.collections.CollectionDetailScreen
import com.aniflow.feature.storage.StorageSetupScreen
import com.aniflow.feature.library.DuplicatesScreen
import com.aniflow.feature.library.UnidentifiedMediaScreen
import com.aniflow.feature.library.UpgradesScreen
import com.aniflow.feature.settings.NotificationsScreen
import com.aniflow.feature.settings.HistoryScreen
import com.aniflow.feature.settings.RuleHistoryScreen
import com.aniflow.feature.search.SearchHistoryScreen
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

@Composable
fun AniFlowApp(
    homeViewModel: HomeViewModel,
    searchViewModel: SearchViewModel,
    downloadsViewModel: DownloadsViewModel,
    libraryViewModel: LibraryViewModel,
    settingsViewModel: SettingsViewModel,
    releaseDetailViewModelFactory: (String) -> ReleaseDetailViewModel,
    searchReleasesCoordinatorUseCase: SearchReleasesCoordinatorUseCase? = null,
    pendingIncomingIntent: IncomingAppIntent? = null,
    onConsumeIncomingIntent: () -> Unit = {},
    navController: NavHostController = rememberNavController()
) {
    val context = LocalContext.current
    val navScope = rememberCoroutineScope()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val downloadsUiState by downloadsViewModel.uiState.collectAsState()
    val stagedTasks = downloadsUiState.rawTasks.filter {
        it.state == com.aniflow.feature.downloads.model.DownloadStateUi.Queued ||
            it.state == com.aniflow.feature.downloads.model.DownloadStateUi.Paused ||
            it.state == com.aniflow.feature.downloads.model.DownloadStateUi.Downloading
    }
    val stagedReleaseIds = remember(stagedTasks) {
        buildSet {
            stagedTasks.forEach { task ->
                task.releaseId?.value?.takeIf { it.isNotBlank() }?.let { add(it) }
                task.title.trim().lowercase().takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
    }
    val activeTask = stagedTasks.firstOrNull()
    var pendingImportText by remember { mutableStateOf("") }
    val brokerPrefs = remember { AppBrokerPreferences.getInstance(context) }
    val brokerSettings by brokerPrefs.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var clipboardBannerAction by remember { mutableStateOf<ClipboardDetectedAction?>(null) }
    var lastHandledClipboard by remember { mutableStateOf("") }

    DisposableEffect(lifecycleOwner, brokerSettings.clipboardLinkDetectorEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && brokerSettings.clipboardLinkDetectorEnabled) {
                runCatching {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val raw = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                    if (raw.isNotBlank() && raw != lastHandledClipboard) {
                        val detected = ClipboardLinkDetector.detect(raw)
                        if (detected != null) {
                            lastHandledClipboard = raw
                            clipboardBannerAction = detected
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(pendingIncomingIntent) {
        when (pendingIncomingIntent) {
            is IncomingAppIntent.OpenNyaaPortal -> {
                navController.navigate(ScreenRoute.NyaaPortal.createRoute(pendingIncomingIntent.url)) {
                    launchSingleTop = true
                }
                onConsumeIncomingIntent()
            }
            is IncomingAppIntent.OpenImportLink -> {
                pendingImportText = pendingIncomingIntent.rawText
                navController.navigate(ScreenRoute.ImportLink.route) {
                    launchSingleTop = true
                }
                onConsumeIncomingIntent()
            }
            is IncomingAppIntent.MalOAuthCallback -> {
                onConsumeIncomingIntent()
                val res = MalIntegrationRepository.completeOAuthCallback(context, pendingIncomingIntent.rawUri)
                val msg = res.fold(
                    onSuccess = { profile -> "MAL connected as ${profile.name}" },
                    onFailure = { err -> "MAL login failed: ${err.message}" }
                )
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            is IncomingAppIntent.AniListOAuthCallback -> {
                onConsumeIncomingIntent()
                val res = com.aniflow.core.ui.anime.AniListIntegrationRepository.completeOAuthCallback(context, pendingIncomingIntent.rawUri)
                val msg = res.fold(
                    onSuccess = { name -> "AniList connected as $name" },
                    onFailure = { err -> "AniList login failed: ${err.message}" }
                )
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            is IncomingAppIntent.OpenAniListAnime -> {
                onConsumeIncomingIntent()
                navController.navigate(ScreenRoute.AnimeCatalogDetails.createRoute(pendingIncomingIntent.anilistId)) {
                    launchSingleTop = true
                }
            }
            is IncomingAppIntent.OpenMalAnime -> {
                onConsumeIncomingIntent()
                val resolvedId = ExternalIntegrationsRepository.resolveMalIdToAnilistId(pendingIncomingIntent.malId)
                if (resolvedId != null) {
                    navController.navigate(ScreenRoute.AnimeCatalogDetails.createRoute(resolvedId)) {
                        launchSingleTop = true
                    }
                }
            }
            is IncomingAppIntent.SearchNyaaQuery -> {
                onConsumeIncomingIntent()
                AppBrokerPreferences.getInstance(context).setSearchDefaultTab(0)
                searchViewModel.runSavedQuery(pendingIncomingIntent.query, "1_2", "0")
                navController.navigate(ScreenRoute.Search.route) { launchSingleTop = true }
            }
            is IncomingAppIntent.ResumeMediaKey -> {
                onConsumeIncomingIntent()
                val prog = com.aniflow.core.ui.anime.UserAnimeLibraryStore.getInstance(context)
                    .getPlaybackProgress(pendingIncomingIntent.mediaKey)
                if (prog != null) {
                    navController.navigate(
                        ScreenRoute.VideoPlayer.createRoute(
                            mediaKey = prog.mediaKey,
                            title = prog.title,
                            episodeNumber = prog.episodeNumber,
                            anilistId = prog.anilistId,
                            coverUrl = prog.coverUrl,
                            sourceUri = prog.sourceUri
                        )
                    ) { launchSingleTop = true }
                }
            }
            null -> Unit
        }
    }

    val activeTitle = activeTask?.title
    val activeSpeed = activeTask?.speedFormatted ?: downloadsUiState.totalDownloadSpeedFormatted
    val activeProgress = (activeTask?.progressPercent ?: downloadsUiState.overallProgressPercent) / 100f
    val isDownloading = activeTask?.state == com.aniflow.feature.downloads.model.DownloadStateUi.Downloading
    val isPortalDetailOpen = currentRoute?.startsWith("nyaa_portal") == true &&
        !navBackStackEntry?.arguments?.getString("url").isNullOrBlank()

    AppShell(
        navController = navController,
        currentRoute = currentRoute,
        forceHideBottomDock = isPortalDetailOpen,
        onQuickImportClick = { navController.navigate(ScreenRoute.ImportLink.route) },
        stagedCount = stagedTasks.size,
        activeDownloadTitle = activeTitle,
        activeDownloadSpeed = activeSpeed,
        activeDownloadProgress = activeProgress,
        isDownloadActive = isDownloading,
        onTogglePauseResume = {
            activeTask?.let { task ->
                if (task.state == com.aniflow.feature.downloads.model.DownloadStateUi.Downloading) {
                    downloadsViewModel.pauseTask(task.id)
                } else {
                    downloadsViewModel.resumeTask(task.id)
                }
            }
        }
    ) { contentModifier ->
        Box(modifier = contentModifier.background(AniFlowTheme.colors.background)) {
        NavHost(
            navController = navController,
            startDestination = ScreenRoute.Home.route,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
            modifier = Modifier.fillMaxSize().background(AniFlowTheme.colors.background)
        ) {
            // Top Level Destinations
            composable(ScreenRoute.Home.route) {
                HomeScreen(
                    viewModel = homeViewModel,
                    stagedReleaseIds = stagedReleaseIds,
                    onNavigateToSearch = { navController.navigate(ScreenRoute.Search.route) },
                    onNavigateToDownloads = { navController.navigate(ScreenRoute.Downloads.route) },
                    onNavigateToImport = { navController.navigate(ScreenRoute.ImportLink.route) },
                    onNavigateToFavorites = { navController.navigate(ScreenRoute.Favorites.route) },
                    onSearchUploader = { uploader ->
                        AppBrokerPreferences.getInstance(context).setSearchDefaultTab(0)
                        searchViewModel.searchByUploader(uploader)
                        navController.navigate(ScreenRoute.Search.route) {
                            launchSingleTop = true
                        }
                    },
                    onRunSavedSearch = { query, categoryCode, filterMode ->
                        AppBrokerPreferences.getInstance(context).setSearchDefaultTab(0)
                        searchViewModel.runSavedQuery(query, categoryCode, filterMode)
                        navController.navigate(ScreenRoute.Search.route) {
                            launchSingleTop = true
                        }
                    },
                    onOpenPortal = { url ->
                        navController.navigate(ScreenRoute.NyaaPortal.createRoute(url))
                    },
                    onReleaseClick = { releaseId ->
                        navController.navigate(ScreenRoute.ReleaseDetails.createRoute(releaseId))
                    },
                    onMediaPlayClick = { mediaId ->
                        navController.navigate(ScreenRoute.Player.createRoute(mediaId))
                    },
                    onAnimeCatalogClick = { anilistId ->
                        navController.navigate(ScreenRoute.AnimeCatalogDetails.createRoute(anilistId))
                    },
                    onExploreWithGenre = { genre ->
                        navController.navigate(ScreenRoute.Explore.createRoute(genre = genre))
                    },
                    onExploreWithPreset = { format, status, sort ->
                        navController.navigate(ScreenRoute.Explore.createRoute(format = format, status = status, sort = sort))
                    },
                    onResumePlayback = { prog ->
                        navController.navigate(
                            ScreenRoute.VideoPlayer.createRoute(
                                mediaKey = prog.mediaKey,
                                title = prog.title,
                                episodeNumber = prog.episodeNumber,
                                anilistId = prog.anilistId,
                                coverUrl = prog.coverUrl,
                                sourceUri = prog.sourceUri
                            )
                        )
                    },
                    onNavigateToMyAnime = {
                        navController.navigate(ScreenRoute.MyAnime.route) { launchSingleTop = true }
                    },
                    onNavigateToCalendar = {
                        navController.navigate(ScreenRoute.Calendar.route) { launchSingleTop = true }
                    }
                )
            }

            composable(
                route = ScreenRoute.Explore.route,
                arguments = listOf(
                    navArgument("genre") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("format") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("status") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("sort") { type = NavType.StringType; nullable = true; defaultValue = null }
                )
            ) { backStackEntry ->
                val dec: (String) -> String? = { key ->
                    backStackEntry.arguments?.getString(key)?.takeIf { it.isNotBlank() }?.let {
                        runCatching { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }.getOrNull()
                    }
                }
                com.aniflow.feature.home.AnimeExploreScreen(
                    initialGenre = dec("genre"),
                    initialFormat = dec("format"),
                    initialStatus = dec("status"),
                    initialSort = dec("sort"),
                    onBack = { navController.popBackStack() },
                    onAnimeClick = { anilistId ->
                        navController.navigate(ScreenRoute.AnimeCatalogDetails.createRoute(anilistId))
                    },
                    onSearchNyaa = { q ->
                        AppBrokerPreferences.getInstance(context).setSearchDefaultTab(0)
                        searchViewModel.runSavedQuery(q, "0_0", "0")
                        navController.navigate(ScreenRoute.Search.route) { launchSingleTop = true }
                    }
                )
            }

            composable(ScreenRoute.Calendar.route) {
                com.aniflow.feature.home.AnimeCalendarScreen(
                    onBack = { navController.popBackStack() },
                    onAnimeClick = { anilistId ->
                        navController.navigate(ScreenRoute.AnimeCatalogDetails.createRoute(anilistId))
                    }
                )
            }

            composable(ScreenRoute.MyAnime.route) {
                com.aniflow.feature.home.MyAnimeScreen(
                    onBack = { navController.popBackStack() },
                    onAnimeClick = { anilistId ->
                        navController.navigate(ScreenRoute.AnimeCatalogDetails.createRoute(anilistId))
                    },
                    onOpenProfileStats = {
                        navController.navigate(ScreenRoute.ProfileStats.route) { launchSingleTop = true }
                    },
                    onOpenDownloads = {
                        navController.navigate(ScreenRoute.Downloads.route) { launchSingleTop = true }
                    },
                    onSearchNyaa = { query ->
                        AppBrokerPreferences.getInstance(context).setSearchDefaultTab(0)
                        searchViewModel.runSavedQuery(query, "1_2", "0")
                        navController.navigate(ScreenRoute.Search.route) { launchSingleTop = true }
                    }
                )
            }

            composable(ScreenRoute.ProfileStats.route) {
                com.aniflow.feature.settings.ProfileStatsScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = ScreenRoute.AnimeCatalogDetails.route,
                arguments = listOf(navArgument("anilistId") { type = NavType.IntType })
            ) { backStackEntry ->
                val anilistId = backStackEntry.arguments?.getInt("anilistId") ?: 0
                com.aniflow.feature.release.AnimeCatalogDetailScreen(
                    anilistId = anilistId,
                    onBack = { navController.popBackStack() },
                    onAnimeClick = { nextId ->
                        navController.navigate(ScreenRoute.AnimeCatalogDetails.createRoute(nextId))
                    },
                    onGenreClick = { g ->
                        navController.navigate(ScreenRoute.Explore.createRoute(genre = g))
                    },
                    onFindReleases = { q ->
                        AppBrokerPreferences.getInstance(context).setSearchDefaultTab(0)
                        searchViewModel.runSavedQuery(q, "1_2", "0")
                        navController.navigate(ScreenRoute.Search.route) { launchSingleTop = true }
                    },
                    onFindReleasesWithCategory = { q, cat ->
                        AppBrokerPreferences.getInstance(context).setSearchDefaultTab(0)
                        searchViewModel.runSavedQuery(q, cat, "0")
                        navController.navigate(ScreenRoute.Search.route) { launchSingleTop = true }
                    },
                    onOpenReleaseDetails = { releaseId ->
                        navController.navigate(ScreenRoute.ReleaseDetails.createRoute(releaseId))
                    },
                    onOpenNyaaPortal = { url ->
                        navController.navigate(ScreenRoute.NyaaPortal.createRoute(url))
                    },
                    onStageRelease = { relTitle, link ->
                        downloadsViewModel.queueFromLink(link = link, title = relTitle)
                    },
                    onSearchNyaaReleases = if (searchReleasesCoordinatorUseCase != null) {
                        { query, categoryCode, filterMode ->
                            val req = SearchRequest(
                                query = SearchExpression(
                                    root = ComparisonExpression(
                                        field = SearchField.Anime,
                                        operator = ComparisonOperator.Contains,
                                        value = query
                                    )
                                ),
                                page = 1,
                                sort = SearchSorting(SortOption.Seeders, SortDirection.Descending),
                                filters = SearchFilters(
                                    category = categoryCode,
                                    trustedOnly = filterMode == "2",
                                    excludeRemakes = filterMode == "1"
                                )
                            )
                            val outcome = searchReleasesCoordinatorUseCase(req).firstOrNull { it !is AniFlowResult.Loading }
                            if (outcome is AniFlowResult.Success) {
                                outcome.data.items.map { rel ->
                                    val torrentSrc = rel.source as? ReleaseSource.Torrent
                                    val cleanNumericId = (rel.providerReleaseId ?: rel.id.value)
                                        .removePrefix("rel-").removePrefix("rel_nyaa_").trim()
                                    val torrentUrl = torrentSrc?.torrentUrl?.rawValue
                                        ?: cleanNumericId.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
                                            ?.let { TorrentClientBridge.buildTorrentUrlForId(context, it) }
                                    val sizeBytes = rel.availability.size?.bytes ?: 0L
                                    InlineNyaaReleaseItem(
                                        id = rel.id.value,
                                        title = rel.title,
                                        sizeFormatted = if (sizeBytes > 0) UiFormatters.formatBytes(sizeBytes) else "—",
                                        seeders = rel.availability.seeders ?: 0,
                                        leechers = rel.availability.leechers ?: 0,
                                        resolution = rel.technical.resolution?.displayName,
                                        isTrusted = rel.isTrusted,
                                        isBatch = rel.isBatch || rel.releaseType == ReleaseType.Batch,
                                        magnetUrl = torrentSrc?.magnetUri?.rawValue,
                                        torrentUrl = torrentUrl,
                                        infoHash = torrentSrc?.infoHash?.value,
                                        sizeBytes = sizeBytes.takeIf { it > 0L },
                                        isRemake = rel.isRemake
                                    )
                                }
                            } else {
                                emptyList()
                            }
                        }
                    } else null,
                    onPlayVideo = { id, title, epNum, cover ->
                        navController.navigate(
                            ScreenRoute.VideoPlayer.createRoute(
                                mediaKey = "al_${id}_ep_$epNum",
                                title = title,
                                episodeNumber = epNum,
                                anilistId = id,
                                coverUrl = cover
                            )
                        )
                    },
                    onPlayVideoWithSource = { id, title, epNum, cover, srcUri, subUri ->
                        navController.navigate(
                            ScreenRoute.VideoPlayer.createRoute(
                                mediaKey = "al_${id}_ep_$epNum",
                                title = title,
                                episodeNumber = epNum,
                                anilistId = id,
                                coverUrl = cover,
                                sourceUri = srcUri,
                                subtitleUri = subUri
                            )
                        )
                    }
                )
            }

            composable(
                route = ScreenRoute.VideoPlayer.route,
                arguments = listOf(
                    navArgument("mediaKey") { type = NavType.StringType; nullable = true; defaultValue = "local_player" },
                    navArgument("title") { type = NavType.StringType; nullable = true; defaultValue = "NyaaFlow Player" },
                    navArgument("ep") { type = NavType.IntType; defaultValue = 1 },
                    navArgument("anilistId") { type = NavType.IntType; defaultValue = -1 },
                    navArgument("cover") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("src") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("sub") { type = NavType.StringType; nullable = true; defaultValue = null }
                )
            ) { backStackEntry ->
                val dec: (String) -> String? = { key ->
                    backStackEntry.arguments?.getString(key)?.takeIf { it.isNotBlank() }?.let {
                        runCatching { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }.getOrNull()
                    }
                }
                val ep = backStackEntry.arguments?.getInt("ep") ?: 1
                val alId = backStackEntry.arguments?.getInt("anilistId")?.takeIf { it > 0 }
                val title = dec("title") ?: "NyaaFlow Player"
                val cover = dec("cover")
                com.aniflow.feature.library.Media3VideoPlayerScreen(
                    mediaKey = dec("mediaKey") ?: "local_player",
                    title = title,
                    episodeNumber = ep,
                    anilistId = alId,
                    coverUrl = cover,
                    initialSourceUri = dec("src"),
                    initialSubtitleUri = dec("sub"),
                    onBack = { navController.popBackStack() },
                    onNextEpisode = if (alId != null) {
                        {
                            val nextEp = ep + 1
                            navScope.launch {
                                val nextLocal = runCatching {
                                    val files = LocalMediaResolver.scanAllVideos(context)
                                    LocalMediaResolver.findNextEpisodeVideo(files, title, ep)
                                }.getOrNull()
                                navController.navigate(
                                    ScreenRoute.VideoPlayer.createRoute(
                                        mediaKey = "al_${alId}_ep_$nextEp",
                                        title = title,
                                        episodeNumber = nextEp,
                                        anilistId = alId,
                                        coverUrl = cover,
                                        sourceUri = nextLocal?.uriString,
                                        subtitleUri = nextLocal?.subtitleUriString
                                    )
                                ) { popUpTo(ScreenRoute.VideoPlayer.route) { inclusive = true } }
                            }
                        }
                    } else null
                )
            }

            composable(ScreenRoute.Search.route) {
                SearchScreen(
                    viewModel = searchViewModel,
                    stagedReleaseIds = stagedReleaseIds,
                    onAnimeClick = { animeId ->
                        navController.navigate(ScreenRoute.AnimeDetails.createRoute(animeId))
                    },
                    onReleaseClick = { releaseId ->
                        navController.navigate(ScreenRoute.ReleaseDetails.createRoute(releaseId))
                    },
                    onOpenPortal = { url ->
                        navController.navigate(ScreenRoute.NyaaPortal.createRoute(url))
                    },
                    onAnimeCatalogClick = { anilistId ->
                        navController.navigate(ScreenRoute.AnimeCatalogDetails.createRoute(anilistId))
                    },
                    onExploreGenre = { genre ->
                        navController.navigate(ScreenRoute.Explore.createRoute(genre = genre))
                    },
                    catalogTabContent = { mod ->
                        com.aniflow.feature.home.AnimeExploreScreen(
                            embeddedInSearchHub = true,
                            onAnimeClick = { anilistId ->
                                navController.navigate(ScreenRoute.AnimeCatalogDetails.createRoute(anilistId))
                            },
                            onSearchNyaa = { q ->
                                AppBrokerPreferences.getInstance(context).setSearchDefaultTab(0)
                                searchViewModel.setSearchQueryExternal(q)
                            },
                            modifier = mod
                        )
                    }
                )
            }

            composable(
                route = ScreenRoute.NyaaPortal.route,
                arguments = listOf(
                    navArgument("url") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { backStackEntry ->
                val rawUrlArg = backStackEntry.arguments?.getString("url")
                val decodedUrl = remember(rawUrlArg) {
                    rawUrlArg?.let {
                        runCatching { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }.getOrNull()
                    }
                }
                NyaaWebPortalScreen(
                    initialUrl = decodedUrl,
                    onClose = if (decodedUrl != null) {
                        { navController.popBackStack() }
                    } else null,
                    onSyncComplete = { homeViewModel.onRefresh() },
                    onQuickStage = { itemTitle, link ->
                        downloadsViewModel.queueFromLink(link = link, title = itemTitle)
                    },
                    onStageBatch = { batchItems ->
                        batchItems.forEach { (itemTitle, link) ->
                            downloadsViewModel.queueFromLink(link = link, title = itemTitle)
                        }
                        navController.navigate(ScreenRoute.Downloads.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(ScreenRoute.Downloads.route) {
                DownloadsScreen(
                    viewModel = downloadsViewModel,
                    onOpenTaskDetails = { taskId ->
                        navController.navigate(ScreenRoute.DownloadDetails.createRoute(taskId))
                    },
                    onOpenStatistics = {
                        navController.navigate(ScreenRoute.DownloadStatistics.route)
                    },
                    onOpenHistory = {
                        navController.navigate(ScreenRoute.DownloadHistory.route)
                    },
                    onNavigateToImport = {
                        navController.navigate(ScreenRoute.ImportLink.route)
                    },
                    onOpenPortal = {
                        navController.navigate(ScreenRoute.NyaaPortal.createRoute(null))
                    },
                    onOpenSettings = {
                        navController.navigate(ScreenRoute.Settings.route)
                    },
                    onPlayVideo = { uri, videoTitle, epNum, subUri ->
                        navController.navigate(
                            ScreenRoute.VideoPlayer.createRoute(
                                mediaKey = "local_${uri.hashCode()}",
                                title = videoTitle,
                                episodeNumber = epNum,
                                sourceUri = uri,
                                subtitleUri = subUri
                            )
                        )
                    }
                )
            }

            composable(ScreenRoute.Library.route) {
                LibraryScreen(
                    viewModel = libraryViewModel,
                    onAnimeClick = { animeId ->
                        navController.navigate(ScreenRoute.AnimeDetails.createRoute(animeId))
                    }
                )
            }

            composable(ScreenRoute.More.route) {
                MoreScreen(
                    onNavigateToFavorites = { navController.navigate(ScreenRoute.Favorites.route) },
                    onNavigateToCollections = { navController.navigate(ScreenRoute.Collections.route) },
                    onNavigateToWatchlist = { navController.navigate(ScreenRoute.Watchlist.route) },
                    onNavigateToSavedSearches = { navController.navigate(ScreenRoute.SavedSearches.route) },
                    onNavigateToNotifications = { navController.navigate(ScreenRoute.Notifications.route) },
                    onNavigateToAutomation = { navController.navigate(ScreenRoute.Automation.route) },
                    onNavigateToRules = { navController.navigate(ScreenRoute.Rules.route) },
                    onNavigateToRuleHistory = { navController.navigate(ScreenRoute.RuleHistory.route) },
                    onNavigateToProfiles = { navController.navigate(ScreenRoute.Profiles.route) },
                    onNavigateToHistory = { navController.navigate(ScreenRoute.History.route) },
                    onNavigateToStorage = { navController.navigate(ScreenRoute.Storage.route) },
                    onNavigateToStorageSetup = { navController.navigate(ScreenRoute.StorageSetup.route) },
                    onNavigateToDuplicates = { navController.navigate(ScreenRoute.Duplicates.route) },
                    onNavigateToUnidentifiedMedia = { navController.navigate(ScreenRoute.UnidentifiedMedia.route) },
                    onNavigateToUpgrades = { navController.navigate(ScreenRoute.Upgrades.route) },
                    onNavigateToSettings = { navController.navigate(ScreenRoute.Settings.route) },
                    onNavigateToDiagnostics = { navController.navigate(ScreenRoute.Diagnostics.route) },
                    onNavigateToAbout = { navController.navigate(ScreenRoute.About.route) },
                    onNavigateToPortal = { navController.navigate(ScreenRoute.NyaaPortal.createRoute(null)) },
                    onNavigateToImport = { navController.navigate(ScreenRoute.ImportLink.route) },
                    onNavigateToRelay = { navController.navigate(ScreenRoute.Downloads.route) },
                    onNavigateToProfile = { navController.navigate(ScreenRoute.ProfileStats.route) },
                    onNavigateToPlayer = {
                        navController.navigate(
                            ScreenRoute.VideoPlayer.createRoute(
                                mediaKey = "local_player",
                                title = "NyaaFlow Player"
                            )
                        )
                    },
                    onNavigateToSearch = { navController.navigate(ScreenRoute.Search.route) },
                    onNavigateToMyAnime = { navController.navigate(ScreenRoute.MyAnime.route) },
                    onNavigateToCalendar = { navController.navigate(ScreenRoute.Calendar.route) }
                )
            }

            // Detail & Flow Destinations
            composable(ScreenRoute.ReleaseDetails.route) { backStackEntry ->
                val releaseId = backStackEntry.arguments?.getString("releaseId") ?: ""
                val viewModel = remember(releaseId) { releaseDetailViewModelFactory(releaseId) }
                ReleaseDetailScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onUploaderClick = { uploader ->
                        AppBrokerPreferences.getInstance(context).setSearchDefaultTab(0)
                        searchViewModel.searchByUploader(uploader)
                        navController.navigate(ScreenRoute.Search.route) {
                            launchSingleTop = true
                        }
                    },
                    onOpenPortal = { url ->
                        navController.navigate(ScreenRoute.NyaaPortal.createRoute(url))
                    },
                    onOpenAnimeCatalog = { anilistId ->
                        navController.navigate(ScreenRoute.AnimeCatalogDetails.createRoute(anilistId))
                    },
                    onCategoryClick = { categoryCode ->
                        AppBrokerPreferences.getInstance(context).setSearchDefaultTab(0)
                        searchViewModel.runSavedQuery("", categoryCode, "0")
                        navController.navigate(ScreenRoute.Search.route) {
                            launchSingleTop = true
                        }
                    },
                    onStreamTorrServe = { streamUrl, streamTitle, epNum ->
                        navController.navigate(
                            ScreenRoute.VideoPlayer.createRoute(
                                mediaKey = "ts_${streamUrl.hashCode()}",
                                title = streamTitle,
                                episodeNumber = epNum,
                                sourceUri = streamUrl
                            )
                        )
                    }
                )
            }

            composable(ScreenRoute.BatchDetails.route) { backStackEntry ->
                val releaseId = backStackEntry.arguments?.getString("releaseId") ?: ""
                val context = LocalContext.current
                val cleanNumericId = releaseId.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
                val safeTorrentUrl = cleanNumericId
                    .takeIf { it.isNotEmpty() && it.all { ch -> ch.isDigit() } }
                    ?.let { TorrentClientBridge.buildTorrentUrlForId(context, it) }
                val releaseViewModel = remember(releaseId) { releaseDetailViewModelFactory(releaseId) }
                val state by releaseViewModel.uiState.collectAsState()
                val rel = state.release
                val batchState = com.aniflow.feature.release.BatchDetailUiState(
                    releaseId = releaseId,
                    batchTitle = rel?.title ?: "Batch Release #$cleanNumericId",
                    size = rel?.availability?.size?.let { "${it.bytes / (1024 * 1024)} MB" } ?: "Unknown",
                    uploader = rel?.uploader?.name,
                    releaseGroup = rel?.releaseGroup?.name,
                    seeders = rel?.availability?.seeders ?: 0,
                    resolution = rel?.technical?.resolution?.displayName,
                    videoCodec = rel?.technical?.videoCodec?.displayName,
                    audioCodec = rel?.technical?.audioTracks?.firstOrNull()?.codec?.displayName,
                    subtitleSummary = rel?.technical?.subtitles?.mapNotNull { it.language?.code ?: it.label }?.joinToString(", "),
                    isCoverageInferred = true,
                    coveredEpisodes = when (val er = rel?.episodeRange) {
                        is com.aniflow.domain.valueobject.EpisodeRange.Range -> (er.start.major..er.end.major).map { ep ->
                            com.aniflow.feature.release.BatchEpisodeCoverageItem(
                                episodeNumber = ep,
                                isCovered = true
                            )
                        }
                        else -> (1..12).map { ep ->
                            com.aniflow.feature.release.BatchEpisodeCoverageItem(
                                episodeNumber = ep,
                                isCovered = true
                            )
                        }
                    },
                    magnetUri = (rel?.source as? com.aniflow.domain.model.aggregate.release.ReleaseSource.Torrent)?.magnetUri?.rawValue,
                    torrentUrl = (rel?.source as? com.aniflow.domain.model.aggregate.release.ReleaseSource.Torrent)?.torrentUrl?.rawValue
                        ?: safeTorrentUrl
                )
                com.aniflow.feature.release.BatchDetailScreen(
                    uiState = batchState,
                    onBackClick = { navController.popBackStack() },
                    onDownloadBatchClick = {
                        rel?.let { release ->
                            val magnetOrUrl = (release.source as? com.aniflow.domain.model.aggregate.release.ReleaseSource.Torrent)?.magnetUri?.rawValue
                                ?: (release.source as? com.aniflow.domain.model.aggregate.release.ReleaseSource.Torrent)?.torrentUrl?.rawValue
                                ?: safeTorrentUrl
                                ?: ""
                            if (magnetOrUrl.isNotBlank()) {
                                downloadsViewModel.queueFromLink(
                                    link = magnetOrUrl,
                                    title = release.title
                                )
                                navController.navigate(ScreenRoute.Downloads.route) {
                                    popUpTo(ScreenRoute.Home.route)
                                }
                            }
                        }
                    }
                )
            }

            composable(ScreenRoute.AnimeDetails.route) {
                AnimeSeasonScreen(
                    onBack = { navController.popBackStack() },
                    onPlanReviewClick = { navController.navigate(ScreenRoute.DownloadPlan.route) }
                )
            }

            composable(ScreenRoute.DownloadPlan.route) {
                DownloadPlanScreen(
                    onBack = { navController.popBackStack() },
                    onChangeStorageClick = { navController.navigate(ScreenRoute.Storage.route) },
                    onStartDownloadsClick = {
                        navController.navigate(ScreenRoute.Downloads.route) {
                            popUpTo(ScreenRoute.Home.route)
                        }
                    }
                )
            }

            composable(ScreenRoute.DownloadDetails.route) { backStackEntry ->
                val taskId = backStackEntry.arguments?.getString("taskId") ?: ""
                DownloadDetailScreen(
                    taskId = taskId,
                    viewModel = downloadsViewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.DownloadStatistics.route) {
                DownloadStatisticsScreen(
                    viewModel = downloadsViewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.DownloadHistory.route) {
                DownloadHistoryScreen(
                    viewModel = downloadsViewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.Collections.route) {
                CollectionsScreen(
                    onCollectionClick = { collectionId ->
                        navController.navigate(ScreenRoute.CollectionDetails.createRoute(collectionId))
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.Favorites.route) {
                FavoritesScreen(
                    onItemClick = { animeId ->
                        navController.navigate(ScreenRoute.AnimeDetails.createRoute(animeId))
                    },
                    onOpenRelease = { releaseId ->
                        navController.navigate(ScreenRoute.ReleaseDetails.createRoute(releaseId))
                    },
                    onSearchUploader = { uploader ->
                        AppBrokerPreferences.getInstance(context).setSearchDefaultTab(0)
                        searchViewModel.searchByUploader(uploader)
                        navController.navigate(ScreenRoute.Search.route) {
                            launchSingleTop = true
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.Storage.route) {
                StorageScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.Profiles.route) {
                com.aniflow.feature.settings.ProfileManagementScreen(
                    onBack = { navController.popBackStack() },
                    onSelectProfile = { profileId ->
                        navController.navigate(ScreenRoute.ProfileDetails.createRoute(profileId.value))
                    }
                )
            }

            composable(ScreenRoute.ProfileDetails.route) { backStackEntry ->
                val profileId = backStackEntry.arguments?.getString("profileId") ?: ""
                com.aniflow.feature.settings.ProfileDetailScreen(
                    profileId = com.aniflow.domain.identity.ProfileId(profileId),
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.Rules.route) {
                com.aniflow.feature.settings.RuleListScreen(
                    onBack = { navController.popBackStack() },
                    onCreateNewRule = { navController.navigate(ScreenRoute.RuleBuilder.route) }
                )
            }

            composable(ScreenRoute.RuleBuilder.route) {
                com.aniflow.feature.settings.RuleBuilderScreen(
                    onBack = { navController.popBackStack() },
                    onSaveRule = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.DeveloperMode.route) {
                DeveloperModeScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.ImportLink.route) {
                ImportLinkScreen(
                    initialLink = pendingImportText,
                    onBack = {
                        pendingImportText = ""
                        navController.popBackStack()
                    },
                    onAddToQueue = { link ->
                        downloadsViewModel.queueFromLink(link)
                        pendingImportText = ""
                        navController.navigate(ScreenRoute.Downloads.route) {
                            popUpTo(ScreenRoute.Home.route)
                        }
                    },
                    onAddBatchToQueue = { links ->
                        links.forEach { link -> downloadsViewModel.queueFromLink(link) }
                        pendingImportText = ""
                        navController.navigate(ScreenRoute.Downloads.route) {
                            popUpTo(ScreenRoute.Home.route)
                        }
                    },
                    onOpenPortal = { url ->
                        navController.navigate(ScreenRoute.NyaaPortal.createRoute(url))
                    }
                )
            }

            composable(ScreenRoute.Settings.route) {
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onBack = { navController.popBackStack() },
                    onNavigateToProfiles = { navController.navigate(ScreenRoute.Profiles.route) },
                    onNavigateToAutomation = { navController.navigate(ScreenRoute.Automation.route) },
                    onNavigateToStorage = { navController.navigate(ScreenRoute.Storage.route) },
                    onNavigateToDiagnostics = { navController.navigate(ScreenRoute.Diagnostics.route) },
                    onNavigateToAbout = { navController.navigate(ScreenRoute.About.route) }
                )
            }

            composable(ScreenRoute.Watchlist.route) {
                com.aniflow.feature.watchlist.ui.WatchlistScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.SavedSearches.route) {
                com.aniflow.feature.savedsearch.ui.SavedSearchScreen(
                    onBack = { navController.popBackStack() },
                    onAutomate = { _ -> navController.navigate(ScreenRoute.Automation.route) },
                    onRunQuery = { query, categoryCode, filterMode ->
                        AppBrokerPreferences.getInstance(context).setSearchDefaultTab(0)
                        searchViewModel.runSavedQuery(query, categoryCode, filterMode)
                        navController.navigate(ScreenRoute.Search.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(ScreenRoute.Automation.route) {
                com.aniflow.feature.automation.ui.AutomationDashboardScreen(
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate(ScreenRoute.Settings.route) }
                )
            }

            composable(ScreenRoute.About.route) {
                AboutScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.Player.route) { backStackEntry ->
                val mediaId = backStackEntry.arguments?.getString("mediaId") ?: "local_media"
                com.aniflow.feature.library.Media3VideoPlayerScreen(
                    mediaKey = mediaId,
                    title = "Media Player",
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.Onboarding.route) {
                com.aniflow.feature.home.OnboardingScreen(
                    onFinishOnboarding = {
                        navController.navigate(ScreenRoute.Home.route) {
                            popUpTo(ScreenRoute.Onboarding.route) { inclusive = true }
                        }
                    }
                )
            }

            composable(ScreenRoute.Diagnostics.route) {
                com.aniflow.feature.settings.DiagnosticsScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.StorageSetup.route) {
                StorageSetupScreen(
                    onContinue = { navController.popBackStack() },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.Duplicates.route) {
                DuplicatesScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.UnidentifiedMedia.route) {
                UnidentifiedMediaScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.Upgrades.route) {
                UpgradesScreen(
                    onBack = { navController.popBackStack() },
                    onReviewRelease = { releaseId ->
                        navController.navigate(ScreenRoute.ReleaseDetails.createRoute(releaseId))
                    }
                )
            }

            composable(ScreenRoute.Notifications.route) {
                NotificationsScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateRoute = { route -> navController.navigate(route) }
                )
            }

            composable(ScreenRoute.History.route) {
                HistoryScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateDestination = { route -> navController.navigate(route) }
                )
            }

            composable(ScreenRoute.SearchHistory.route) {
                SearchHistoryScreen(
                    onBack = { navController.popBackStack() },
                    onSearchAgain = { query ->
                        AppBrokerPreferences.getInstance(context).setSearchDefaultTab(0)
                        searchViewModel.onQueryChanged(query)
                        navController.navigate(ScreenRoute.Search.route)
                    }
                )
            }

            composable(ScreenRoute.RuleHistory.route) {
                RuleHistoryScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ScreenRoute.CollectionDetails.route) { backStackEntry ->
                val collectionId = backStackEntry.arguments?.getString("collectionId") ?: ""
                CollectionDetailScreen(
                    collectionId = collectionId,
                    onBack = { navController.popBackStack() },
                    onAnimeClick = { animeId ->
                        navController.navigate(ScreenRoute.AnimeDetails.createRoute(animeId))
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = clipboardBannerAction != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            val detected = clipboardBannerAction
            if (detected != null) {
                val colors = AniFlowTheme.colors
                val labelText = when (detected) {
                    is ClipboardDetectedAction.OpenAniListAnime ->
                        stringResource(R.string.clipboard_detected_anilist, detected.anilistId)
                    is ClipboardDetectedAction.OpenMalAnime ->
                        stringResource(R.string.clipboard_detected_mal, detected.malId)
                    is ClipboardDetectedAction.OpenPortalUrl ->
                        stringResource(R.string.clipboard_detected_portal, detected.siteLabel)
                    is ClipboardDetectedAction.StageOrRelayLink ->
                        stringResource(R.string.clipboard_detected_magnet, detected.displayLabel)
                }
                val actionText = when (detected) {
                    is ClipboardDetectedAction.StageOrRelayLink -> stringResource(R.string.clipboard_action_stage)
                    else -> stringResource(R.string.clipboard_action_open)
                }
                Surface(
                    color = colors.surfaceElevated,
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, colors.primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                        Text(
                            text = labelText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                clipboardBannerAction = null
                                when (detected) {
                                    is ClipboardDetectedAction.OpenAniListAnime -> {
                                        navController.navigate(ScreenRoute.AnimeCatalogDetails.createRoute(detected.anilistId)) {
                                            launchSingleTop = true
                                        }
                                    }
                                    is ClipboardDetectedAction.OpenMalAnime -> {
                                        navScope.launch {
                                            val resolvedId = ExternalIntegrationsRepository.resolveMalIdToAnilistId(detected.malId)
                                            if (resolvedId != null) {
                                                navController.navigate(ScreenRoute.AnimeCatalogDetails.createRoute(resolvedId)) {
                                                    launchSingleTop = true
                                                }
                                            }
                                        }
                                    }
                                    is ClipboardDetectedAction.OpenPortalUrl -> {
                                        navController.navigate(ScreenRoute.NyaaPortal.createRoute(detected.url)) {
                                            launchSingleTop = true
                                        }
                                    }
                                    is ClipboardDetectedAction.StageOrRelayLink -> {
                                        downloadsViewModel.queueFromLink(
                                            link = detected.link,
                                            title = detected.displayLabel
                                        )
                                        navController.navigate(ScreenRoute.Downloads.route) {
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(actionText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { clipboardBannerAction = null }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = colors.textMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        }
    }
}

