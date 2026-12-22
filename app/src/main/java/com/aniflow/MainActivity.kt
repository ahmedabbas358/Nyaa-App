package com.aniflow

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.domain.repository.DownloadRepository
import com.aniflow.domain.repository.LibraryRepository
import com.aniflow.domain.repository.ReleaseRepository
import com.aniflow.domain.repository.SettingsRepository
import com.aniflow.domain.usecase.CancelDownloadUseCase
import com.aniflow.domain.usecase.PauseDownloadUseCase
import com.aniflow.domain.usecase.QueueDownloadUseCase
import com.aniflow.domain.usecase.ResumeDownloadUseCase
import com.aniflow.feature.downloads.DownloadsViewModel
import com.aniflow.feature.home.HomeViewModel
import com.aniflow.feature.library.LibraryViewModel
import com.aniflow.feature.release.ReleaseDetailViewModel
import com.aniflow.feature.search.SearchViewModel
import com.aniflow.feature.settings.SettingsViewModel
import com.aniflow.navigation.AniFlowApp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface IncomingAppIntent {
    data class OpenNyaaPortal(val url: String) : IncomingAppIntent
    data class OpenImportLink(val rawText: String) : IncomingAppIntent
    data class MalOAuthCallback(val rawUri: String) : IncomingAppIntent
    data class AniListOAuthCallback(val rawUri: String) : IncomingAppIntent
    data class OpenAniListAnime(val anilistId: Int) : IncomingAppIntent
    data class OpenMalAnime(val malId: Int) : IncomingAppIntent
    data class SearchNyaaQuery(val query: String) : IncomingAppIntent
    data class ResumeMediaKey(val mediaKey: String) : IncomingAppIntent
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var releaseRepository: ReleaseRepository
    @Inject lateinit var downloadRepository: DownloadRepository
    @Inject lateinit var libraryRepository: LibraryRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var searchReleasesCoordinatorUseCase: com.aniflow.domain.usecase.SearchReleasesCoordinatorUseCase
    @Inject lateinit var searchReleasesUseCase: com.aniflow.domain.usecase.SearchReleasesUseCase
    @Inject lateinit var prepareDownloadPlanUseCase: com.aniflow.domain.usecase.PrepareDownloadPlanUseCase
    @Inject lateinit var queueDownloadUseCase: QueueDownloadUseCase
    @Inject lateinit var pauseDownloadUseCase: PauseDownloadUseCase
    @Inject lateinit var resumeDownloadUseCase: ResumeDownloadUseCase
    @Inject lateinit var cancelDownloadUseCase: CancelDownloadUseCase
    @Inject lateinit var getReleaseDetailsUseCase: com.aniflow.domain.usecase.GetReleaseDetailsUseCase
    @Inject lateinit var watchProgressRepository: com.aniflow.domain.library.repository.WatchProgressRepository
    @Inject lateinit var downloadExecutionCoordinator: com.aniflow.download.service.DownloadExecutionCoordinator
    @Inject lateinit var nyaaProviderConfig: com.aniflow.provider.nyaa.config.NyaaProviderConfig
    @Inject lateinit var searchHistoryManager: com.aniflow.domain.search.usecase.SearchHistoryManager

    private val incomingIntentFlow = MutableStateFlow<IncomingAppIntent?>(null)

    private val homeViewModel by lazy {
        val realtimeSyncScheduler = com.aniflow.feature.automation.scheduler.NyaaRealtimeSyncScheduler(
            searchCoordinatorUseCase = searchReleasesCoordinatorUseCase,
            queueDownloadUseCase = queueDownloadUseCase
        )
        HomeViewModel(
            releaseRepository = releaseRepository,
            downloadRepository = downloadRepository,
            watchProgressRepository = watchProgressRepository,
            searchCoordinatorUseCase = searchReleasesCoordinatorUseCase,
            queueDownloadUseCase = queueDownloadUseCase,
            syncScheduler = realtimeSyncScheduler
        )
    }

    private val searchViewModel by lazy {
        SearchViewModel(
            searchReleasesUseCase = searchReleasesUseCase,
            searchCoordinatorUseCase = searchReleasesCoordinatorUseCase,
            historyManager = searchHistoryManager,
            preparePlanUseCase = prepareDownloadPlanUseCase,
            queueDownloadUseCase = queueDownloadUseCase
        )
    }

    private val downloadsViewModel by lazy {
        DownloadsViewModel(
            downloadRepository = downloadRepository,
            pauseDownloadUseCase = pauseDownloadUseCase,
            resumeDownloadUseCase = resumeDownloadUseCase,
            cancelDownloadUseCase = cancelDownloadUseCase,
            queueDownloadUseCase = queueDownloadUseCase,
            downloadController = downloadExecutionCoordinator
        )
    }

    private val libraryViewModel by lazy { LibraryViewModel(libraryRepository) }
    private val settingsViewModel by lazy { SettingsViewModel(settingsRepository) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val brokerPrefs = AppBrokerPreferences.getInstance(this)
        nyaaProviderConfig.setMirror(brokerPrefs.current.nyaaMirrorUrl)
        com.aniflow.core.ui.anime.MalIntegrationRepository.installAutoSyncHook(this)
        com.aniflow.core.ui.anime.AniListIntegrationRepository.installDualSyncHook(this)

        // Sync Nyaa mirror preference to active network config whenever changed
        lifecycleScope.launch {
            settingsRepository.observeNyaaMirror().collect { mirrorUrl ->
                nyaaProviderConfig.setMirror(mirrorUrl)
            }
        }

        // NOTE: Do NOT auto-start downloadExecutionCoordinator — NyaaFlow acts strictly as a
        // Multi-Download Relay Broker that stages links/magnets for 1DM/Flud/ADM/Aria2/qBittorrent.
        handleIncomingIntent(intent)

        setContent {
            val brokerState by brokerPrefs.state.collectAsState()
            val pendingIntent by incomingIntentFlow.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (brokerState.themeMode) {
                com.aniflow.core.ui.theme.ThemeMode.System -> systemDark
                com.aniflow.core.ui.theme.ThemeMode.Dark -> true
                com.aniflow.core.ui.theme.ThemeMode.Light -> false
            }

            SideEffect {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            AniFlowTheme(
                themeMode = brokerState.themeMode,
                themeAccent = brokerState.themeAccent
            ) {
                AniFlowApp(
                    homeViewModel = homeViewModel,
                    searchViewModel = searchViewModel,
                    downloadsViewModel = downloadsViewModel,
                    libraryViewModel = libraryViewModel,
                    settingsViewModel = settingsViewModel,
                    searchReleasesCoordinatorUseCase = searchReleasesCoordinatorUseCase,
                    pendingIncomingIntent = pendingIntent,
                    onConsumeIncomingIntent = { incomingIntentFlow.value = null },
                    releaseDetailViewModelFactory = { releaseId ->
                        ReleaseDetailViewModel(
                            releaseRepository = releaseRepository,
                            queueDownloadUseCase = queueDownloadUseCase,
                            releaseId = releaseId,
                            getReleaseDetailsUseCase = getReleaseDetailsUseCase
                        )
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            com.aniflow.core.ui.components.NyaaWebViewPool.destroy()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val extraAnilistId = intent.getIntExtra(EXTRA_OPEN_ANILIST_ID, -1)
        if (extraAnilistId > 0) {
            incomingIntentFlow.value = IncomingAppIntent.OpenAniListAnime(extraAnilistId)
            return
        }
        val extraResumeKey = intent.getStringExtra(EXTRA_RESUME_MEDIA_KEY)?.trim().orEmpty()
        if (extraResumeKey.isNotBlank()) {
            incomingIntentFlow.value = IncomingAppIntent.ResumeMediaKey(extraResumeKey)
            return
        }
        val extraSearchQuery = intent.getStringExtra(EXTRA_SEARCH_NYAA_QUERY)?.trim().orEmpty()
        if (extraSearchQuery.isNotBlank()) {
            incomingIntentFlow.value = IncomingAppIntent.SearchNyaaQuery(extraSearchQuery)
            return
        }
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data?.toString()?.trim().orEmpty()
                if (uri.isBlank()) return
                when {
                    uri.startsWith("nyaaflow://mal-auth", ignoreCase = true) -> {
                        incomingIntentFlow.value = IncomingAppIntent.MalOAuthCallback(uri)
                    }
                    uri.startsWith("nyaaflow://anilist-auth", ignoreCase = true) -> {
                        incomingIntentFlow.value = IncomingAppIntent.AniListOAuthCallback(uri)
                    }
                    uri.startsWith("magnet:?", ignoreCase = true) || uri.endsWith(".torrent", ignoreCase = true) -> {
                        incomingIntentFlow.value = IncomingAppIntent.OpenImportLink(uri)
                    }
                    else -> {
                        when (val detected = com.aniflow.core.common.anime.ClipboardLinkDetector.detect(uri)) {
                            is com.aniflow.core.common.anime.ClipboardDetectedAction.OpenAniListAnime ->
                                incomingIntentFlow.value = IncomingAppIntent.OpenAniListAnime(detected.anilistId)
                            is com.aniflow.core.common.anime.ClipboardDetectedAction.OpenMalAnime ->
                                incomingIntentFlow.value = IncomingAppIntent.OpenMalAnime(detected.malId)
                            is com.aniflow.core.common.anime.ClipboardDetectedAction.OpenPortalUrl ->
                                incomingIntentFlow.value = IncomingAppIntent.OpenNyaaPortal(detected.url)
                            is com.aniflow.core.common.anime.ClipboardDetectedAction.StageOrRelayLink ->
                                incomingIntentFlow.value = IncomingAppIntent.OpenImportLink(detected.link)
                            null -> if (uri.contains("nyaa.", ignoreCase = true)) {
                                incomingIntentFlow.value = IncomingAppIntent.OpenNyaaPortal(uri)
                            }
                        }
                    }
                }
            }
            Intent.ACTION_SEND -> {
                val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                if (shared.isNotBlank()) {
                    incomingIntentFlow.value = IncomingAppIntent.OpenImportLink(shared)
                }
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_ANILIST_ID = "extra_open_anilist_id"
        const val EXTRA_SEARCH_NYAA_QUERY = "extra_search_nyaa_query"
        const val EXTRA_RESUME_MEDIA_KEY = "extra_resume_media_key"
    }
}
