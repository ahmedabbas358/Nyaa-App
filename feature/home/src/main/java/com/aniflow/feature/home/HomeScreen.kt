package com.aniflow.feature.home

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aniflow.core.common.result.AniFlowResult
import com.aniflow.core.ui.R
import com.aniflow.core.ui.components.AniEmptyState
import com.aniflow.core.ui.components.AniErrorState
import com.aniflow.core.ui.components.AniScreenHeader
import com.aniflow.core.ui.components.AniSectionHeader
import com.aniflow.core.ui.components.AniSkeletonList
import com.aniflow.core.ui.components.AnimePosterImage
import com.aniflow.core.ui.components.BentoHeroCard
import com.aniflow.core.ui.components.BentoPastelCard
import com.aniflow.core.ui.components.BentoPillChip
import com.aniflow.core.ui.components.NyaaTrustBadge
import com.aniflow.core.ui.components.SwarmMetricPill
import com.aniflow.core.ui.components.TorrentClientDispatchModal
import com.aniflow.core.ui.components.UpdateAvailableDialog
import com.aniflow.core.ui.components.UpdateBannerCard
import com.aniflow.core.ui.model.ReleaseUiModel
import com.aniflow.core.ui.model.toUiModel
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.settings.FeedDisplayMode
import com.aniflow.core.ui.settings.PersistedSavedSearch
import com.aniflow.core.ui.settings.SavedFavoriteRelease
import com.aniflow.core.ui.settings.UserCollectionsStore
import com.aniflow.core.ui.util.AnimeArtworkRepository
import com.aniflow.core.ui.util.GitHubReleaseInfo
import com.aniflow.core.ui.util.GitHubUpdateChecker
import com.aniflow.core.ui.util.TorrentClientBridge
import com.aniflow.core.ui.util.UpdateCheckResult
import androidx.compose.material3.HorizontalDivider
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppElevation
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.theme.LocalBottomBarPadding
import com.aniflow.core.ui.theme.ThemeMode
import com.aniflow.core.ui.util.BidiFormatter
import com.aniflow.core.ui.util.UiFormatters
import com.aniflow.domain.controlplane.models.ComparisonExpression
import com.aniflow.domain.controlplane.models.ComparisonOperator
import com.aniflow.domain.controlplane.models.SearchExpression
import com.aniflow.domain.controlplane.models.SearchField
import com.aniflow.domain.library.model.ContinueWatchingItem
import com.aniflow.domain.library.repository.WatchProgressRepository
import com.aniflow.domain.valueobject.SearchFilters
import com.aniflow.domain.valueobject.SearchSorting
import com.aniflow.domain.valueobject.SortDirection
import com.aniflow.domain.valueobject.SortOption
import com.aniflow.domain.model.SearchRequest
import com.aniflow.domain.model.aggregate.download.DownloadTask
import com.aniflow.domain.model.aggregate.release.Release
import com.aniflow.domain.model.aggregate.release.ReleaseSource
import com.aniflow.domain.repository.DownloadRepository
import com.aniflow.domain.repository.ReleaseRepository
import com.aniflow.domain.search.model.SearchResultItem
import com.aniflow.domain.state.DownloadState
import com.aniflow.domain.usecase.QueueDownloadUseCase
import com.aniflow.domain.usecase.SearchReleasesCoordinatorUseCase
import com.aniflow.domain.valueobject.SearchQuery
import com.aniflow.feature.automation.scheduler.NyaaRealtimeSyncScheduler
import com.aniflow.feature.automation.scheduler.NyaaSyncEvent
import com.aniflow.feature.automation.scheduler.SyncInterval
import com.aniflow.feature.search.components.AnimeReleaseGrouper
import com.aniflow.feature.search.components.EpisodeBatchSelectionSheet
import com.aniflow.feature.search.components.GroupedAnimeCard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Download Overview Widget Model for Home Dashboard (Section 22).
 */
data class DownloadHomeSummary(
    val activeCount: Int,
    val queuedCount: Int,
    val failedCount: Int,
    val completedCount: Int,
    val speedFormatted: String,
    val aggregateProgress: Float
)

/**
 * Actionable Upgrade Item Model for Home Dashboard (Section 23).
 */
data class UpgradeHomeItem(
    val episodeTitle: String,
    val currentQuality: String,
    val availableQuality: String,
    val releaseId: String
)

/**
 * UI State for AniFlow Home Screen (Section 17, 157).
 * Real-time synchronization and live YouTube-style anime discovery from Nyaa.si.
 */
enum class HomeQuickFilter(val label: String) {
    All("All"),
    AnimeEng("Anime Eng"),
    Trusted("Trusted"),
    Batches("Batches"),
    Raw("Raw"),
    TopSeeded("Top Seeded")
}

data class HomeUiState(
    val isLoading: Boolean = false,
    val isSyncing: Boolean = false,
    val isLiveSyncActive: Boolean = true,
    val syncCountdownSeconds: Long = 60L,
    val syncInterval: SyncInterval = SyncInterval.FAST_1M,
    val selectedQuickFilter: HomeQuickFilter = HomeQuickFilter.All,
    val liveReleases: List<ReleaseUiModel> = emptyList(),
    val groupedAnime: List<SearchResultItem.GroupedAnimeResult> = emptyList(),
    val selectedGroupForBatch: SearchResultItem.GroupedAnimeResult? = null,
    val showBatchSelectionSheet: Boolean = false,
    val batchSuccessNotification: String? = null,
    val continueWatching: List<ContinueWatchingItem> = emptyList(),
    val recentReleases: List<ReleaseUiModel> = emptyList(),
    val downloadSummary: DownloadHomeSummary? = null,
    val actionableUpgrades: List<UpgradeHomeItem> = emptyList(),
    val error: String? = null
)

/**
 * HomeViewModel (Section 156: ViewModel Contract).
 * Connected to live Nyaa SearchCoordinator, Realtime SyncScheduler, and 1DM/FDM Queue Engine.
 */
class HomeViewModel(
    private val releaseRepository: ReleaseRepository? = null,
    private val downloadRepository: DownloadRepository? = null,
    private val watchProgressRepository: WatchProgressRepository? = null,
    private val searchCoordinatorUseCase: SearchReleasesCoordinatorUseCase? = null,
    private val queueDownloadUseCase: QueueDownloadUseCase? = null,
    private val syncScheduler: NyaaRealtimeSyncScheduler? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState(isLoading = true))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var liveFetchJob: kotlinx.coroutines.Job? = null

    init {
        observeDomainStreams()
        setupRealtimeSync()
        fetchLiveNyaaReleases()
    }

    private fun setupRealtimeSync() {
        if (syncScheduler != null) {
            syncScheduler.start()

            viewModelScope.launch {
                syncScheduler.countdownSeconds.collect { sec ->
                    _uiState.value = _uiState.value.copy(syncCountdownSeconds = sec)
                }
            }

            viewModelScope.launch {
                syncScheduler.engineState.collect { state ->
                    _uiState.value = _uiState.value.copy(
                        isLiveSyncActive = state.isRunning,
                        syncInterval = state.interval
                    )
                }
            }

            viewModelScope.launch {
                syncScheduler.events.collect { event ->
                    when (event) {
                        is NyaaSyncEvent.NewReleaseFound,
                        is NyaaSyncEvent.SyncCycleCompleted -> {
                            fetchLiveNyaaReleases()
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    fun onQuickFilterSelected(filter: HomeQuickFilter) {
        if (_uiState.value.selectedQuickFilter == filter) return
        _uiState.value = _uiState.value.copy(selectedQuickFilter = filter)
        fetchLiveNyaaReleases()
    }

    fun fetchLiveNyaaReleases(query: String = "") {
        if (searchCoordinatorUseCase == null) {
            _uiState.value = _uiState.value.copy(isLoading = false, isSyncing = false)
            return
        }

        val activeFilter = _uiState.value.selectedQuickFilter
        liveFetchJob?.cancel()
        liveFetchJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSyncing = true, error = null)
            val searchExpr = SearchExpression(
                root = ComparisonExpression(
                    field = SearchField.Anime,
                    operator = ComparisonOperator.Contains,
                    value = query
                )
            )
            val nyaaCategory = when (activeFilter) {
                HomeQuickFilter.AnimeEng -> "1_2"
                HomeQuickFilter.Raw -> "1_4"
                else -> "1_0"
            }
            val sort = if (activeFilter == HomeQuickFilter.TopSeeded) {
                SearchSorting(SortOption.Seeders, SortDirection.Descending)
            } else {
                SearchSorting(SortOption.PublishedDate, SortDirection.Descending)
            }
            val searchReq = SearchRequest(
                query = searchExpr,
                page = 1,
                sort = sort,
                filters = SearchFilters(
                    category = nyaaCategory,
                    trustedOnly = activeFilter == HomeQuickFilter.Trusted,
                    excludeRemakes = false
                )
            )

            searchCoordinatorUseCase(searchReq).collect { result ->
                when (result) {
                    is AniFlowResult.Loading -> {
                        _uiState.value = _uiState.value.copy(isSyncing = true)
                    }
                    is AniFlowResult.Success -> {
                        val filteredDomain = if (activeFilter == HomeQuickFilter.Batches) {
                            result.data.items.filter { it.isBatch }
                        } else {
                            result.data.items
                        }
                        val releaseItems = filteredDomain.map { it.toSearchResultItem() }
                        val grouped = AnimeReleaseGrouper.groupReleases(releaseItems)
                            .filterIsInstance<SearchResultItem.GroupedAnimeResult>()
                        val liveUiModels = filteredDomain.map { it.toUiModel() }

                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            isSyncing = false,
                            liveReleases = liveUiModels,
                            groupedAnime = grouped,
                            error = null
                        )
                    }
                    is AniFlowResult.Error -> {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            isSyncing = false,
                            error = result.message.ifBlank { "Unable to reach Nyaa.si — try Live Portal or switch mirror" }
                        )
                    }
                }
            }
        }
    }

    private fun observeDomainStreams() {
        val continueFlow = watchProgressRepository?.observeContinueWatching()
            ?: MutableStateFlow(emptyList())

        val downloadFlow = downloadRepository?.observeTasks()
            ?: MutableStateFlow(emptyList())

        val releasesFlow = releaseRepository?.search(SearchQuery.of(""))
            ?: MutableStateFlow(null)

        combine(continueFlow, downloadFlow, releasesFlow) { continueList, tasks, releasesResult ->
            val downloadSummary = if (tasks.isNotEmpty()) {
                val active = tasks.count { it.state.isActive }
                val queued = tasks.count { it.state == DownloadState.Queued || it.state == DownloadState.Pending }
                val failed = tasks.count { it.state == DownloadState.Failed }
                val completed = tasks.count { it.state == DownloadState.Completed }
                val progress = if (tasks.isNotEmpty()) {
                    val activeTasks = tasks.filter { it.state.isActive }
                    if (activeTasks.isNotEmpty()) 0.45f else 1.0f
                } else 0f

                DownloadHomeSummary(
                    activeCount = active,
                    queuedCount = queued,
                    failedCount = failed,
                    completedCount = completed,
                    speedFormatted = when {
                        queued > 0 -> "$queued staged"
                        completed > 0 -> "$completed relayed"
                        else -> "Ready"
                    },
                    aggregateProgress = progress
                )
            } else null

            val releasesUi = releasesResult?.getOrNull()?.items?.map { it.toUiModel() }
                ?: emptyList()

            _uiState.value.copy(
                isLoading = false,
                continueWatching = continueList,
                recentReleases = releasesUi,
                downloadSummary = downloadSummary,
                actionableUpgrades = emptyList(),
                error = _uiState.value.error
            )
        }.catch { e ->
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                error = e.localizedMessage ?: "Failed to load dashboard"
            )
        }.onEach { state ->
            _uiState.value = state
        }.launchIn(viewModelScope)
    }

    fun onRefresh() {
        _uiState.value = _uiState.value.copy(isLoading = true, error = null)
        fetchLiveNyaaReleases()
    }

    fun onTriggerImmediateSync() {
        if (syncScheduler != null) {
            syncScheduler.triggerImmediateSync()
        }
        fetchLiveNyaaReleases()
    }

    fun onSetSyncInterval(interval: SyncInterval) {
        syncScheduler?.setSyncInterval(interval)
        _uiState.value = _uiState.value.copy(syncInterval = interval)
    }

    fun onOpenBatchSelection(group: SearchResultItem.GroupedAnimeResult) {
        _uiState.value = _uiState.value.copy(
            selectedGroupForBatch = group,
            showBatchSelectionSheet = true
        )
    }

    fun onCloseBatchSelection() {
        _uiState.value = _uiState.value.copy(
            showBatchSelectionSheet = false,
            selectedGroupForBatch = null
        )
    }

    fun onQueueBatchDownloads(releases: List<SearchResultItem.ReleaseResult>) {
        val group = _uiState.value.selectedGroupForBatch
        val destinationFolder = if (group != null) {
            val safeTitle = group.title.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
            "Anime/$safeTitle/Season ${group.seasonNumber}"
        } else {
            "Anime/Downloads"
        }

        viewModelScope.launch {
            var queuedCount = 0
            for (release in releases) {
                val cleanNumericId = release.id.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
                val safeFallback = cleanNumericId
                    .takeIf { it.isNotEmpty() && it.all { ch -> ch.isDigit() } }
                    ?.let { "/download/$it.torrent" }
                val effectiveUri = release.magnetUri?.takeIf { it.isNotBlank() }
                    ?: release.torrentUrl?.takeIf { it.isNotBlank() }
                    ?: safeFallback
                    ?: continue

                queueDownloadUseCase?.queueFromLink(
                    link = effectiveUri,
                    customTitle = release.title,
                    releaseId = release.id,
                    destinationFolder = destinationFolder
                )
                queuedCount++
            }
            _uiState.value = _uiState.value.copy(
                showBatchSelectionSheet = false,
                selectedGroupForBatch = null,
                batchSuccessNotification = "Staged $queuedCount item(s) in Relay Queue"
            )
        }
    }

    fun onDismissBatchSuccessNotification() {
        _uiState.value = _uiState.value.copy(batchSuccessNotification = null)
    }

    fun onDownloadRelease(release: ReleaseUiModel) {
        val cleanNumericId = (release.providerReleaseId ?: release.id)
            .removePrefix("rel-").removePrefix("rel_nyaa_").trim()
        val safeFallback = cleanNumericId
            .takeIf { it.isNotEmpty() && it.all { ch -> ch.isDigit() } }
            ?.let { "/download/$it.torrent" }
        val effectiveUri = release.magnetUrl?.takeIf { it.isNotBlank() }
            ?: release.torrentUrl?.takeIf { it.isNotBlank() }
            ?: safeFallback
            ?: return

        viewModelScope.launch {
            val destinationFolder = if (release.seasonNumber != null) {
                val safeTitle = release.animeTitle.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
                "Anime/$safeTitle/Season ${release.seasonNumber}"
            } else {
                "Relay/Nyaa"
            }
            queueDownloadUseCase?.queueFromLink(
                link = effectiveUri,
                customTitle = release.title,
                releaseId = release.id,
                destinationFolder = destinationFolder
            )
            _uiState.value = _uiState.value.copy(
                batchSuccessNotification = "Staged in Relay Queue: ${release.title}"
            )
        }
    }

    private fun Release.toSearchResultItem(): SearchResultItem.ReleaseResult {
        val torrentSource = source as? ReleaseSource.Torrent
        val magnet = torrentSource?.magnetUri?.rawValue
        val cleanNumericId = (providerReleaseId ?: id.value)
            .removePrefix("rel-").removePrefix("rel_nyaa_").trim()
        val torrentUrl = torrentSource?.torrentUrl?.rawValue
            ?: cleanNumericId.takeIf { it.isNotEmpty() && it.all { ch -> ch.isDigit() } }
                ?.let { "/download/$it.torrent" }
        val sizeBytes = availability.size?.bytes ?: 0L
        val sizeStr = if (sizeBytes > 0) UiFormatters.formatBytes(sizeBytes) else "—"
        return SearchResultItem.ReleaseResult(
            id = id.value,
            title = title,
            animeTitle = animeIdentity?.rawTitle ?: title,
            resolution = technical.resolution?.displayName ?: "1080p",
            codec = technical.videoCodec?.displayName ?: "Unknown",
            uploader = uploader?.name ?: "Unknown",
            releaseGroup = releaseGroup?.name,
            sizeFormatted = sizeStr,
            seeders = availability.seeders ?: 0,
            leechers = availability.leechers ?: 0,
            magnetUri = magnet,
            torrentUrl = torrentUrl,
            isBatch = isBatch,
            isTrusted = isTrusted,
            isRemake = isRemake,
            categoryName = categoryName,
            commentsCount = commentsCount,
            downloadsCount = availability.completedDownloads ?: 0L,
            publishedAtLabel = publishedAt?.toString()?.take(10) ?: "",
            isDownloaded = false,
            isDownloading = false
        )
    }
}

/**
 * HomeScreen (Section 17, 18, 19, 20, 21, 22, 23).
 *
 * Central personalized dashboard:
 * - Realtime Periodic Sync Header (Minutes and Seconds Countdown + Sync Now)
 * - YouTube-style 16:9 Anime & Season Discovery cards
 * - 1DM/FDM Multi-Episode Download Selection Sheet
 * - "Continue Watching" horizontal carousel with real progress
 * - "Downloads" overview card (automatically hidden when empty)
 * - "New Releases" list with 8-level information hierarchy badges
 * - Full localization (Arabic RTL + English)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    stagedReleaseIds: Set<String> = emptySet(),
    onNavigateToSearch: () -> Unit = {},
    onNavigateToDownloads: () -> Unit = {},
    onNavigateToImport: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onSearchUploader: (String) -> Unit = {},
    onRunSavedSearch: (query: String, categoryCode: String, filterMode: String) -> Unit = { _, _, _ -> },
    onOpenPortal: (String?) -> Unit = {},
    onReleaseClick: (String) -> Unit = {},
    onMediaPlayClick: (String) -> Unit = {},
    onAnimeCatalogClick: (Int) -> Unit = {},
    onExploreWithGenre: (String) -> Unit = {},
    onExploreWithPreset: (format: String?, status: String?, sort: String?) -> Unit = { _, _, _ -> },
    onResumePlayback: (com.aniflow.core.ui.anime.EpisodePlaybackProgress) -> Unit = {},
    onNavigateToMyAnime: () -> Unit = {},
    onNavigateToCalendar: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val colors = AniFlowTheme.colors
    val context = LocalContext.current
    val brokerPrefs = remember { AppBrokerPreferences.getInstance(context) }
    val brokerSettings by brokerPrefs.state.collectAsState()
    val collectionsStore = remember { UserCollectionsStore.getInstance(context) }
    val collectionsState by collectionsStore.state.collectAsState()
    val bottomDockPadding = LocalBottomBarPadding.current

    var directRelayRelease by remember { mutableStateOf<ReleaseUiModel?>(null) }
    var mirrorMenuExpanded by remember { mutableStateOf(false) }
    val selectedReleaseIds = remember { mutableStateListOf<String>() }
    var batchModalReleases by remember { mutableStateOf<List<ReleaseUiModel>?>(null) }
    var availableUpdate by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var homePlatformMode by remember { mutableStateOf(0) } // 0 = Discover (Anime Platform), 1 = Nyaa Live Feed

    LaunchedEffect(brokerSettings.autoCheckUpdates) {
        if (brokerSettings.autoCheckUpdates && availableUpdate == null) {
            when (val res = GitHubUpdateChecker.checkForUpdate(context)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    if (res.release.tagName != brokerSettings.dismissedUpdateTag) {
                        availableUpdate = res.release
                    }
                }
                else -> Unit
            }
        }
    }

    val activeMirrorHost = remember(brokerSettings.nyaaMirrorUrl) {
        runCatching { java.net.URI(brokerSettings.nyaaMirrorUrl).host }.getOrNull() ?: "nyaa.si"
    }

    val livePool = if (state.liveReleases.isNotEmpty()) state.liveReleases else state.recentReleases
    LaunchedEffect(livePool) {
        if (livePool.isNotEmpty() && brokerSettings.fetchAnimeArtwork) {
            AnimeArtworkRepository.prefetchTitles(
                context = context,
                rawTitles = livePool.take(24).map { it.animeTitle.ifBlank { it.title } }
            )
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AniScreenHeader(
                title = stringResource(R.string.app_name),
                subtitleContent = {
                    Box {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { mirrorMenuExpanded = true }
                                .padding(vertical = 1.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Public,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "$activeMirrorHost • Multi-Download Broker",
                                style = AppTypography.Caption.copy(fontSize = 11.sp),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Switch Nyaa Mirror",
                                tint = colors.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = mirrorMenuExpanded,
                            onDismissRequest = { mirrorMenuExpanded = false }
                        ) {
                            listOf("https://nyaa.si/", "https://nyaa.land/", "https://nyaa.net/", "https://nyaa.iss.one/").forEach { mirror ->
                                DropdownMenuItem(
                                    text = { Text(mirror.removePrefix("https://").trimEnd('/')) },
                                    onClick = {
                                        mirrorMenuExpanded = false
                                        brokerPrefs.setNyaaMirror(mirror)
                                        viewModel.onTriggerImmediateSync()
                                    }
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val nextMode = when (brokerSettings.feedDisplayMode) {
                                FeedDisplayMode.PosterCards -> FeedDisplayMode.PosterGrid
                                FeedDisplayMode.PosterGrid -> FeedDisplayMode.CompactList
                                FeedDisplayMode.CompactList -> FeedDisplayMode.PosterCards
                            }
                            brokerPrefs.setFeedDisplayMode(nextMode)
                        }
                    ) {
                        val viewIcon = when (brokerSettings.feedDisplayMode) {
                            FeedDisplayMode.PosterCards -> Icons.Default.ViewAgenda
                            FeedDisplayMode.PosterGrid -> Icons.Default.GridView
                            FeedDisplayMode.CompactList -> Icons.AutoMirrored.Filled.ViewList
                        }
                        Icon(
                            imageVector = viewIcon,
                            contentDescription = "Cycle Display Layout (${brokerSettings.feedDisplayMode.label})",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val nextTheme = if (colors.isDark) ThemeMode.Light else ThemeMode.Dark
                            brokerPrefs.setThemeMode(nextTheme)
                        }
                    ) {
                        Icon(
                            imageVector = if (colors.isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = if (colors.isDark) "Switch to Daylight Mode" else "Switch to Obsidian Dark Mode",
                            tint = colors.primary,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    IconButton(onClick = viewModel::onTriggerImmediateSync) {
                        if (state.isSyncing) {
                            CircularProgressIndicator(
                                color = colors.primary,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = "Sync Nyaa",
                                tint = colors.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            )
        },
        containerColor = colors.background,
        modifier = modifier
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
                // Sleek Platform Switcher: Discover (Anime Platform) | Nyaa Live Feed
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    listOf(
                        0 to stringResource(R.string.platform_tab_discover),
                        1 to stringResource(R.string.platform_tab_nyaa_live)
                    ).forEach { (idx, label) ->
                        val active = homePlatformMode == idx
                        Surface(
                            color = if (active) colors.primary else colors.surfaceVariant,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { homePlatformMode = idx }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) colors.onPrimary else colors.textSecondary
                                )
                            }
                        }
                    }
                }

                // Compact Quick-Access Strip (My Anime, Calendar, Search, Portal, Relay)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                ) {
                    val quickItems = listOf(
                        Triple(Icons.Default.Bookmark, R.string.home_quick_my_anime, onNavigateToMyAnime),
                        Triple(Icons.Default.CalendarToday, R.string.home_quick_calendar, onNavigateToCalendar),
                        Triple(Icons.Default.Search, R.string.nav_search, onNavigateToSearch),
                        Triple(Icons.Default.Public, R.string.nav_portal, { onOpenPortal(null) }),
                        Triple(Icons.AutoMirrored.Filled.Launch, R.string.home_action_relay, onNavigateToDownloads)
                    )
                    items(quickItems.size) { idx ->
                        val (iconVec, labelRes, action) = quickItems[idx]
                        val isRelayWithStaged = idx == 4 && stagedReleaseIds.isNotEmpty()
                        Surface(
                            color = if (isRelayWithStaged) colors.primarySubtle else colors.surface,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(
                                1.dp,
                                if (isRelayWithStaged) colors.primary.copy(alpha = 0.55f) else colors.border
                            ),
                            modifier = Modifier.clickable(onClick = action)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = iconVec,
                                    contentDescription = null,
                                    tint = if (isRelayWithStaged) colors.primary else colors.textSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isRelayWithStaged) "${stringResource(labelRes)} (${stagedReleaseIds.size})" else stringResource(labelRes),
                                    fontSize = 11.sp,
                                    fontWeight = if (isRelayWithStaged) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isRelayWithStaged) colors.primary else colors.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (homePlatformMode == 0) {
                    AnimeDiscoverContent(
                        onAnimeClick = onAnimeCatalogClick,
                        onExploreWithGenre = onExploreWithGenre,
                        onExploreWithPreset = onExploreWithPreset,
                        onResumePlayback = onResumePlayback,
                        onNavigateToMyAnime = onNavigateToMyAnime,
                        onNavigateToCalendar = onNavigateToCalendar,
                        bottomContentPadding = bottomDockPadding + 20.dp,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    when {
                        state.isLoading && state.groupedAnime.isEmpty() && state.liveReleases.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AniSkeletonList(count = 6)
                            }
                        }
                        state.error != null && state.groupedAnime.isEmpty() && state.liveReleases.isEmpty() -> {
                            AniErrorState(
                                title = stringResource(R.string.state_error),
                                reason = state.error.orEmpty(),
                                onRetry = viewModel::onRefresh,
                                secondaryActionText = stringResource(R.string.broker_open_live_portal),
                                onSecondaryAction = { onOpenPortal(null) },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            HomeDashboardContent(
                                state = state,
                                activeMirror = brokerSettings.nyaaMirrorUrl,
                                displayMode = brokerSettings.feedDisplayMode,
                                stagedReleaseIds = stagedReleaseIds,
                                favoriteReleaseIds = collectionsState.favoriteReleases.map { it.releaseId }.toSet(),
                                pinnedUploaders = collectionsState.pinnedUploaders,
                                savedSearches = collectionsState.savedSearches,
                                onToggleFavorite = { release ->
                                    val added = collectionsStore.toggleFavoriteRelease(
                                        SavedFavoriteRelease(
                                            releaseId = release.id,
                                            title = release.title,
                                            animeTitle = release.animeTitle.ifBlank { release.title },
                                            uploader = release.uploader,
                                            resolution = release.resolution,
                                            sizeFormatted = release.sizeFormatted,
                                            magnetUrl = release.magnetUrl,
                                            torrentUrl = TorrentClientBridge.resolveTorrentUrlOrNull(context, release.torrentUrl)
                                        )
                                    )
                                    Toast.makeText(
                                        context,
                                        if (added) "Added to Favorites" else "Removed from Favorites",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onCycleDisplayMode = {
                                    val nextMode = when (brokerSettings.feedDisplayMode) {
                                        FeedDisplayMode.PosterCards -> FeedDisplayMode.PosterGrid
                                        FeedDisplayMode.PosterGrid -> FeedDisplayMode.CompactList
                                        FeedDisplayMode.CompactList -> FeedDisplayMode.PosterCards
                                    }
                                    brokerPrefs.setFeedDisplayMode(nextMode)
                                },
                                availableUpdate = availableUpdate,
                                onViewUpdate = { showUpdateDialog = true },
                                onDismissUpdateBanner = {
                                    availableUpdate?.let { brokerPrefs.setDismissedUpdateTag(it.tagName) }
                                    availableUpdate = null
                                },
                                bottomDockPadding = bottomDockPadding,
                                selectedReleaseIds = selectedReleaseIds,
                                onToggleSelectRelease = { id ->
                                    if (selectedReleaseIds.contains(id)) selectedReleaseIds.remove(id)
                                    else selectedReleaseIds.add(id)
                                },
                                onNavigateToSearch = onNavigateToSearch,
                                onNavigateToDownloads = onNavigateToDownloads,
                                onNavigateToImport = onNavigateToImport,
                                onNavigateToFavorites = onNavigateToFavorites,
                                onSearchUploader = onSearchUploader,
                                onRunSavedSearch = onRunSavedSearch,
                                onOpenPortal = { onOpenPortal(null) },
                                onReleaseClick = onReleaseClick,
                                onQuickFilterSelected = viewModel::onQuickFilterSelected,
                                onTriggerSync = viewModel::onTriggerImmediateSync,
                                onOpenBatchSelection = viewModel::onOpenBatchSelection,
                                onDismissBatchSuccess = viewModel::onDismissBatchSuccessNotification,
                                onStageRelease = viewModel::onDownloadRelease,
                                onRelayRelease = { directRelayRelease = it },
                                contentPadding = PaddingValues(0.dp)
                            )
                        }
                    }
                }
            }

            if (selectedReleaseIds.isNotEmpty()) {
                val pool = if (state.liveReleases.isNotEmpty()) state.liveReleases else state.recentReleases
                val chosen = pool.filter { it.id in selectedReleaseIds }
                Surface(
                    color = colors.surfaceElevated,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = colors.primary.copy(alpha = 0.45f), thickness = 1.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                IconButton(
                                    onClick = { selectedReleaseIds.clear() },
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(colors.surfaceVariant)
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear", tint = colors.textPrimary, modifier = Modifier.size(15.dp))
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${selectedReleaseIds.size} selected",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.textPrimary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    color = colors.primarySubtle,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(36.dp)
                                        .clickable {
                                            chosen.forEach { viewModel.onDownloadRelease(it) }
                                            selectedReleaseIds.clear()
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = colors.primary, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Stage", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                                    }
                                }
                                Button(
                                    onClick = { if (chosen.isNotEmpty()) batchModalReleases = chosen },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Relay", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showUpdateDialog && availableUpdate != null) {
            val rel = availableUpdate!!
            val installedVer = remember { GitHubUpdateChecker.getInstalledVersionName(context) }
            UpdateAvailableDialog(
                release = rel,
                currentVersion = installedVer,
                onDismiss = { showUpdateDialog = false },
                onIgnoreVersion = {
                    brokerPrefs.setDismissedUpdateTag(rel.tagName)
                    showUpdateDialog = false
                    availableUpdate = null
                }
            )
        }

        // Mount EpisodeBatchSelectionSheet when requested
        if (state.showBatchSelectionSheet && state.selectedGroupForBatch != null) {
            EpisodeBatchSelectionSheet(
                groupedAnime = state.selectedGroupForBatch!!,
                onQueueBatchDownload = viewModel::onQueueBatchDownloads,
                onDismiss = viewModel::onCloseBatchSelection
            )
        }

        batchModalReleases?.let { list ->
            val dispatchItems = list.mapNotNull { rel ->
                val link = rel.magnetUrl?.takeIf { it.isNotBlank() }
                    ?: rel.torrentUrl?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                rel.title to link
            }
            val torrentFallbacks = list.mapNotNull { rel ->
                rel.torrentUrl?.takeIf { it.isNotBlank() }?.let { rel.title to it }
            }
            if (dispatchItems.isNotEmpty()) {
                TorrentClientDispatchModal(
                    batchTitle = "Home Selection (${dispatchItems.size})",
                    items = dispatchItems,
                    torrentFallbackItems = torrentFallbacks,
                    onRelayed = { _, _ -> selectedReleaseIds.clear() },
                    onDismiss = { batchModalReleases = null }
                )
            } else {
                batchModalReleases = null
            }
        }

        directRelayRelease?.let { release ->
            val link = release.magnetUrl?.takeIf { it.isNotBlank() }
                ?: release.torrentUrl?.takeIf { it.isNotBlank() }
            if (link != null) {
                TorrentClientDispatchModal(
                    batchTitle = release.title,
                    items = listOf(release.title to link),
                    torrentFallbackItems = release.torrentUrl?.let { listOf(release.title to it) } ?: emptyList(),
                    onDismiss = { directRelayRelease = null }
                )
            }
        }
    }
}

@Composable
private fun HomeDashboardContent(
    state: HomeUiState,
    activeMirror: String,
    displayMode: FeedDisplayMode,
    stagedReleaseIds: Set<String>,
    favoriteReleaseIds: Set<String>,
    pinnedUploaders: List<String>,
    savedSearches: List<PersistedSavedSearch>,
    onToggleFavorite: (ReleaseUiModel) -> Unit,
    onCycleDisplayMode: () -> Unit,
    availableUpdate: GitHubReleaseInfo?,
    onViewUpdate: () -> Unit,
    onDismissUpdateBanner: () -> Unit,
    bottomDockPadding: androidx.compose.ui.unit.Dp,
    selectedReleaseIds: List<String>,
    onToggleSelectRelease: (String) -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToImport: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onSearchUploader: (String) -> Unit,
    onRunSavedSearch: (query: String, categoryCode: String, filterMode: String) -> Unit,
    onOpenPortal: () -> Unit,
    onReleaseClick: (String) -> Unit,
    onQuickFilterSelected: (HomeQuickFilter) -> Unit,
    onTriggerSync: () -> Unit,
    onOpenBatchSelection: (SearchResultItem.GroupedAnimeResult) -> Unit,
    onDismissBatchSuccess: () -> Unit,
    onStageRelease: (ReleaseUiModel) -> Unit,
    onRelayRelease: (ReleaseUiModel) -> Unit,
    contentPadding: PaddingValues
) {
    val colors = AniFlowTheme.colors
    val mirrorHost = remember(activeMirror) {
        runCatching { java.net.URI(activeMirror).host }.getOrNull() ?: "nyaa.si"
    }
    val stagedCount = (state.downloadSummary?.queuedCount ?: 0) + (state.downloadSummary?.activeCount ?: 0)
    val releasesToDisplay = if (state.liveReleases.isNotEmpty()) state.liveReleases else state.recentReleases
    val multiSeriesGroups = remember(state.groupedAnime) {
        state.groupedAnime.filter { it.releases.size >= 2 }
    }
    val featuredSlides = remember(releasesToDisplay) {
        releasesToDisplay
            .sortedByDescending { it.seeders + (if (it.isTrusted) 250 else 0) }
            .distinctBy { it.animeTitle.ifBlank { it.title }.lowercase() }
            .take(5)
    }
    val featuredIds = remember(featuredSlides) { featuredSlides.map { it.id }.toSet() }
    val unifiedCarousel = remember(releasesToDisplay, multiSeriesGroups, featuredIds) {
        val groupedIds = multiSeriesGroups.flatMap { grp -> grp.releases.map { it.id } }.toSet()
        val seriesItems = multiSeriesGroups.take(6).map { grp ->
            Pair<SearchResultItem.GroupedAnimeResult?, ReleaseUiModel?>(grp, null)
        }
        val singleSpotlights = releasesToDisplay
            .filter { it.id !in groupedIds && it.id !in featuredIds }
            .sortedByDescending { it.seeders }
            .distinctBy { it.animeTitle.ifBlank { it.title }.lowercase() }
            .take(10)
            .map { rel -> Pair<SearchResultItem.GroupedAnimeResult?, ReleaseUiModel?>(null, rel) }
        (seriesItems + singleSpotlights).take(14)
    }

    LazyColumn(
        contentPadding = PaddingValues(
            top = AppSpacing.sm,
            bottom = bottomDockPadding + (if (selectedReleaseIds.isNotEmpty()) 82.dp else 20.dp)
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
    ) {
        // Optional GitHub Update Banner
        if (availableUpdate != null) {
            item(key = "home_update_banner") {
                UpdateBannerCard(
                    release = availableUpdate,
                    onViewUpdate = onViewUpdate,
                    onDismiss = onDismissUpdateBanner,
                    modifier = Modifier.padding(horizontal = AppSpacing.md)
                )
            }
        }

        // 1. Cinematic Full-Bleed Backdrop Spotlight Pager (top 5) + Slim Utility Strip
        if (featuredSlides.isNotEmpty()) {
            item(key = "home_featured_hero_pager") {
                val minutes = state.syncCountdownSeconds / 60
                val seconds = state.syncCountdownSeconds % 60
                val formattedTime = String.format("%02d:%02d", minutes, seconds)

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = AppSpacing.md)
                ) {
                    HomeSpotlightPager(
                        slides = featuredSlides,
                        formattedSyncTime = formattedTime,
                        isSyncing = state.isSyncing,
                        favoriteReleaseIds = favoriteReleaseIds,
                        onTriggerSync = onTriggerSync,
                        onReleaseClick = onReleaseClick,
                        onRelayRelease = onRelayRelease,
                        onToggleFavorite = onToggleFavorite
                    )

                    // Slim Quick Utility Strip (Search + Portal + Batch Paste + Relay Hub)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        HomeQuickActionChip(
                            icon = Icons.Default.Search,
                            label = stringResource(R.string.nav_search),
                            onClick = onNavigateToSearch,
                            modifier = Modifier.weight(1f)
                        )
                        HomeQuickActionChip(
                            icon = Icons.Default.Public,
                            label = stringResource(R.string.nav_portal),
                            onClick = onOpenPortal,
                            modifier = Modifier.weight(1f)
                        )
                        HomeQuickActionChip(
                            icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                            label = stringResource(R.string.home_action_paste),
                            onClick = onNavigateToImport,
                            modifier = Modifier.weight(1f)
                        )
                        HomeQuickActionChip(
                            icon = Icons.AutoMirrored.Filled.Launch,
                            label = if (stagedCount > 0) "${stringResource(R.string.home_action_relay)} ($stagedCount)" else stringResource(R.string.home_action_relay),
                            highlighted = stagedCount > 0,
                            onClick = onNavigateToDownloads,
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                }
            }
        }

        // Batch Success Banner if active
        if (state.batchSuccessNotification != null) {
            item(key = "home_batch_success_banner") {
                BatchSuccessBanner(
                    message = state.batchSuccessNotification,
                    onDismiss = onDismissBatchSuccess
                )
            }
        }

        // 2. Quick Filters + Live Personal Shortcuts Strip (Pinned Uploaders & Saved Searches)
        item(key = "home_quick_filters") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = AppSpacing.md),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(HomeQuickFilter.values()) { filter ->
                    BentoPillChip(
                        label = filter.label,
                        selected = state.selectedQuickFilter == filter,
                        onClick = { onQuickFilterSelected(filter) }
                    )
                }
                if (favoriteReleaseIds.isNotEmpty()) {
                    item(key = "shortcut_favorites") {
                        Surface(
                            color = colors.primarySubtle,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.clickable(onClick = onNavigateToFavorites)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                            ) {
                                Icon(Icons.Default.Favorite, contentDescription = null, tint = colors.error, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Favs (${favoriteReleaseIds.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            }
                        }
                    }
                }
                items(pinnedUploaders.take(5), key = { "pin_up_$it" }) { uploader ->
                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                        modifier = Modifier.clickable { onSearchUploader(uploader) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = colors.primary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(uploader, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                        }
                    }
                }
                items(savedSearches.take(4), key = { "pin_ss_${it.id}" }) { saved ->
                    Surface(
                        color = colors.primarySubtle,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable {
                            onRunSavedSearch(saved.query, saved.categoryCode, saved.filterMode)
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Icon(Icons.Default.Bookmark, contentDescription = null, tint = colors.primary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(saved.name, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = colors.primary, maxLines = 1)
                        }
                    }
                }
            }
        }

        // 3. Unified Trending & Season Series 2:3 Poster Carousel
        if (unifiedCarousel.isNotEmpty()) {
            item(key = "home_trending_carousel_header") {
                AniSectionHeader(
                    title = stringResource(R.string.home_trending_series),
                    subtitle = if (multiSeriesGroups.isNotEmpty()) {
                        "${multiSeriesGroups.size} multi-ep series • top-seeded now"
                    } else {
                        "Top-seeded anime right now"
                    },
                    actionText = stringResource(R.string.home_see_all),
                    onActionClick = onNavigateToSearch,
                    modifier = Modifier.padding(horizontal = AppSpacing.md)
                )
            }
            item(key = "home_trending_carousel") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = AppSpacing.md),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = unifiedCarousel,
                        key = { (grp, rel) -> grp?.let { "grp_${it.id}" } ?: "spot_${rel?.id}" }
                    ) { (grp, rel) ->
                        if (grp != null) {
                            HomeUnifiedPosterCard(
                                title = grp.title,
                                badgeLabel = "S${grp.seasonNumber} • ${grp.totalEpisodes} EP",
                                seedLabel = "${grp.releases.size} rel",
                                onClick = { onOpenBatchSelection(grp) }
                            )
                        } else if (rel != null) {
                            HomeUnifiedPosterCard(
                                title = rel.animeTitle.ifBlank { rel.title },
                                badgeLabel = if (rel.isBatch) "BATCH" else rel.resolution.ifBlank { "HD" },
                                seedLabel = "▲${rel.seeders}",
                                onClick = { onReleaseClick(rel.id) }
                            )
                        }
                    }
                }
            }
        }

        // 4. Direct Live Nyaa Releases with 3 Display Modes (Cards / Grid / Compact)
        if (releasesToDisplay.isNotEmpty()) {
            item(key = "home_new_releases_header") {
                AniSectionHeader(
                    title = stringResource(R.string.home_new_releases),
                    subtitle = "${releasesToDisplay.size} live releases from $mirrorHost",
                    actionText = "${displayMode.label} View",
                    onActionClick = onCycleDisplayMode,
                    modifier = Modifier.padding(horizontal = AppSpacing.md)
                )
            }

            val cappedReleases = releasesToDisplay.take(30)
            when (displayMode) {
                FeedDisplayMode.PosterGrid -> {
                    val rows = cappedReleases.chunked(2)
                    items(
                        items = rows,
                        key = { pair -> "grid_${pair.joinToString("_") { it.id }}" }
                    ) { rowPair ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md)
                        ) {
                            rowPair.forEach { release ->
                                HomePosterGridCard(
                                    release = release,
                                    isSelected = selectedReleaseIds.contains(release.id),
                                    onToggleSelect = { onToggleSelectRelease(release.id) },
                                    onClick = { onReleaseClick(release.id) },
                                    onRelayClick = { onRelayRelease(release) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowPair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                FeedDisplayMode.CompactList -> {
                    items(
                        items = cappedReleases,
                        key = { "cmp_${it.id}" }
                    ) { release ->
                        Box(modifier = Modifier.padding(horizontal = AppSpacing.md)) {
                            HomeCompactReleaseRow(
                                release = release,
                                isSelected = selectedReleaseIds.contains(release.id),
                                onToggleSelect = { onToggleSelectRelease(release.id) },
                                onClick = { onReleaseClick(release.id) },
                                onRelayClick = { onRelayRelease(release) }
                            )
                        }
                    }
                }

                FeedDisplayMode.PosterCards -> {
                    items(
                        items = cappedReleases,
                        key = { "rel_${it.id}" }
                    ) { release ->
                        val isStaged = stagedReleaseIds.contains(release.id) ||
                            stagedReleaseIds.contains(release.title.trim().lowercase())
                        val isFav = favoriteReleaseIds.contains(release.id)
                        Box(modifier = Modifier.padding(horizontal = AppSpacing.md)) {
                            HomeBrokerReleaseCard(
                                release = release,
                                isSelected = selectedReleaseIds.contains(release.id),
                                isStaged = isStaged,
                                isFavorite = isFav,
                                onToggleFavorite = { onToggleFavorite(release) },
                                onToggleSelect = { onToggleSelectRelease(release.id) },
                                onClick = { onReleaseClick(release.id) },
                                onStageClick = { onStageRelease(release) },
                                onRelayClick = { onRelayRelease(release) }
                            )
                        }
                    }
                }
            }
        } else if (!state.isSyncing) {
            item(key = "home_empty_hint") {
                AniEmptyState(
                    title = stringResource(R.string.state_empty),
                    message = "No releases matched the selected quick filter. Try All or open Live Nyaa Web.",
                    actionText = stringResource(R.string.broker_open_live_portal),
                    onActionClick = onOpenPortal,
                    icon = Icons.Default.Public
                )
            }
        }
    }
}

@Composable
private fun HomeSpotlightPager(
    slides: List<ReleaseUiModel>,
    formattedSyncTime: String,
    isSyncing: Boolean,
    favoriteReleaseIds: Set<String>,
    onTriggerSync: () -> Unit,
    onReleaseClick: (String) -> Unit,
    onRelayRelease: (ReleaseUiModel) -> Unit,
    onToggleFavorite: (ReleaseUiModel) -> Unit
) {
    val colors = AniFlowTheme.colors
    val pagerState = rememberPagerState(initialPage = 0) { slides.size }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val release = slides[page]
            val isFav = favoriteReleaseIds.contains(release.id)
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(24.dp),
                border = androidx.compose.foundation.BorderStroke(
                    width = 1.dp,
                    color = colors.primary.copy(alpha = if (colors.isDark) 0.25f else 0.18f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clickable { onReleaseClick(release.id) }
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Atmospheric Full-Bleed Poster Backdrop
                    AnimePosterImage(
                        rawTitle = release.animeTitle.ifBlank { release.title },
                        cornerRadius = 0.dp,
                        showScoreBadge = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (colors.isDark) 0.28f else 0.16f)
                    )
                    // Scrim Gradient ensuring crisp contrast across Obsidian & Daylight
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        colors.heroSurface.copy(alpha = if (colors.isDark) 0.94f else 0.92f),
                                        colors.surface.copy(alpha = if (colors.isDark) 0.72f else 0.78f)
                                    )
                                )
                            )
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    ) {
                        AnimePosterImage(
                            rawTitle = release.animeTitle.ifBlank { release.title },
                            cornerRadius = 14.dp,
                            showScoreBadge = true,
                            allowTapToZoom = true,
                            highRes = true,
                            modifier = Modifier
                                .width(92.dp)
                                .aspectRatio(2f / 3f)
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Surface(
                                    color = colors.primary,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = stringResource(R.string.home_spotlight_badge),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = colors.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Surface(
                                    color = colors.surfaceVariant.copy(alpha = 0.85f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.clickable(enabled = !isSyncing, onClick = onTriggerSync)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = "Sync", tint = colors.primary, modifier = Modifier.size(11.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text(formattedSyncTime, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    }
                                }
                            }
                            Text(
                                text = release.animeTitle.ifBlank { release.title },
                                fontSize = 15.5.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "▲${release.seeders} • ${release.resolution.ifBlank { "HD" }} • ${release.sizeFormatted}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                Surface(
                                    color = colors.primary,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.clickable { onRelayRelease(release) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.home_action_relay),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = colors.onPrimary
                                        )
                                    }
                                }
                                Surface(
                                    color = colors.surfaceVariant.copy(alpha = 0.9f),
                                    shape = RoundedCornerShape(50),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.clickable { onReleaseClick(release.id) }
                                ) {
                                    Text(
                                        text = stringResource(R.string.home_action_inspect),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleFavorite(release) },
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(colors.surfaceVariant.copy(alpha = 0.85f))
                                ) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = "Favorite",
                                        tint = if (isFav) colors.error else colors.textPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Compact Animated Page Indicator Dots
        if (slides.size > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                repeat(slides.size) { idx ->
                    val active = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .width(if (active) 20.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (active) colors.primary else colors.border)
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeQuickActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Surface(
        color = if (highlighted) colors.primarySubtle else colors.surface,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (highlighted) colors.primary else colors.border
        ),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) colors.primary else colors.textSecondary,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (highlighted) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = if (highlighted) colors.primary else colors.textPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomeUnifiedPosterCard(
    title: String,
    badgeLabel: String,
    seedLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Column(
        modifier = modifier
            .width(126.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(16.dp))
        ) {
            AnimePosterImage(
                rawTitle = title,
                cornerRadius = 16.dp,
                showScoreBadge = true,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))
                        )
                    )
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Surface(
                    color = colors.primary,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = badgeLabel,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.onPrimary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                Text(
                    text = seedLabel,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF6EE7B7),
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = title,
            fontSize = 11.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeBrokerReleaseCard(
    release: ReleaseUiModel,
    isSelected: Boolean,
    isStaged: Boolean = false,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onStageClick: () -> Unit,
    onRelayClick: () -> Unit
) {
    val colors = AniFlowTheme.colors
    Surface(
        color = if (isSelected) colors.primary.copy(alpha = 0.08f) else colors.surface,
        shape = RoundedCornerShape(22.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) colors.primary else colors.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                AnimePosterImage(
                    rawTitle = release.animeTitle.ifBlank { release.title },
                    cornerRadius = 14.dp,
                    allowTapToZoom = true,
                    modifier = Modifier
                        .width(70.dp)
                        .aspectRatio(2f / 3f)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            NyaaTrustBadge(
                                isTrusted = release.isTrusted,
                                isRemake = release.isRemake,
                                isBatch = release.isBatch
                            )
                            if (isStaged) {
                                Surface(
                                    color = colors.success.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = stringResource(R.string.home_staged_badge),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = colors.success,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (isFavorite) "Remove favorite" else "Favorite",
                                tint = if (isFavorite) colors.error else colors.textMuted,
                                modifier = Modifier
                                    .size(19.dp)
                                    .clickable(onClick = onToggleFavorite)
                            )
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { onToggleSelect() },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = colors.primary,
                                    checkmarkColor = colors.onPrimary
                                ),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = release.title,
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (release.resolution.isNotBlank() && release.resolution != "Unknown") {
                            Surface(
                                color = colors.primarySubtle,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = release.resolution,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = release.uploader,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SwarmMetricPill(
                    seeders = release.seeders,
                    leechers = release.leechers,
                    sizeFormatted = release.sizeFormatted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                        modifier = Modifier.clickable(onClick = onStageClick)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "Stage", tint = colors.textPrimary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stage", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                        }
                    }
                    Surface(
                        color = colors.primary,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable(onClick = onRelayClick)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = "Relay", tint = colors.onPrimary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Relay", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = colors.onPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomePosterGridCard(
    release: ReleaseUiModel,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onRelayClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) colors.primary else colors.border
        ),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
            ) {
                AnimePosterImage(
                    rawTitle = release.animeTitle.ifBlank { release.title },
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                            )
                        )
                )
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = colors.primary,
                        checkmarkColor = colors.onPrimary
                    ),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(20.dp)
                )
                Text(
                    text = "▲${release.seeders} • ${release.sizeFormatted}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = release.title,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(34.dp)
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = colors.primary,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onRelayClick)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = "Relay", tint = colors.onPrimary, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Relay", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = colors.onPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeCompactReleaseRow(
    release: ReleaseUiModel,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onRelayClick: () -> Unit
) {
    val colors = AniFlowTheme.colors
    Surface(
        color = if (isSelected) colors.primary.copy(alpha = 0.08f) else colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) colors.primary else colors.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(10.dp)
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
                colors = CheckboxDefaults.colors(
                    checkedColor = colors.primary,
                    checkmarkColor = colors.onPrimary
                ),
                modifier = Modifier.size(20.dp)
            )
            AnimePosterImage(
                rawTitle = release.animeTitle.ifBlank { release.title },
                cornerRadius = 10.dp,
                showScoreBadge = false,
                modifier = Modifier
                    .width(44.dp)
                    .aspectRatio(2f / 3f)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = release.title,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${release.sizeFormatted} • S:${release.seeders} • ${release.uploader}",
                    fontSize = 10.5.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onRelayClick,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
            ) {
                Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = "Relay", tint = colors.onPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * Real-time Live Sync Status Bar with Minute & Second Countdown and Quick Interval Selection.
 */
@Composable
private fun LiveSyncStatusBar(
    isActive: Boolean,
    isSyncing: Boolean,
    countdownSeconds: Long,
    currentInterval: SyncInterval,
    onTriggerSync: () -> Unit,
    onSetInterval: (SyncInterval) -> Unit
) {
    val colors = AniFlowTheme.colors
    val minutes = countdownSeconds / 60
    val seconds = countdownSeconds % 60
    val formattedTime = String.format("%02d:%02d", minutes, seconds)

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = AppShapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                color = if (isActive) colors.success else colors.textMuted,
                                shape = CircleShape
                            )
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isSyncing) "Syncing Nyaa..." else "Nyaa Live Sync: Active",
                        style = AppTypography.BodySmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isSyncing) colors.primary else colors.textPrimary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "• $formattedTime",
                        style = AppTypography.Caption.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.primary
                    )
                }

                IconButton(
                    onClick = onTriggerSync,
                    enabled = !isSyncing,
                    modifier = Modifier.size(32.dp)
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            color = colors.primary,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Sync Now",
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Sub-minute & minute intervals chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(SyncInterval.values()) { interval ->
                    val isSelected = currentInterval == interval
                    Surface(
                        color = if (isSelected) colors.primary.copy(alpha = 0.2f) else colors.surfaceElevated,
                        shape = AppShapes.small,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isSelected) colors.primary else colors.border
                        ),
                        modifier = Modifier.clickable { onSetInterval(interval) }
                    ) {
                        Text(
                            text = when (interval) {
                                SyncInterval.ULTRA_FAST_30S -> "30s"
                                SyncInterval.FAST_1M -> "1m"
                                SyncInterval.STANDARD_2M -> "2m"
                                SyncInterval.RELAXED_5M -> "5m"
                                SyncInterval.POWER_SAVER_15M -> "15m"
                            },
                            style = AppTypography.Caption.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 11.sp
                            ),
                            color = if (isSelected) colors.primary else colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Batch Download Queued Notification Banner.
 */
@Composable
private fun BatchSuccessBanner(
    message: String,
    onDismiss: () -> Unit
) {
    val colors = AniFlowTheme.colors

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.success.copy(alpha = 0.15f)),
        shape = AppShapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.success.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = colors.success,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = message,
                    style = AppTypography.BodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss",
                    tint = colors.textMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/**
 * Editorial Search Input Trigger on Home.
 */
@Composable
private fun HomeSearchTrigger(onClick: () -> Unit) {
    val colors = AniFlowTheme.colors

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = AppShapes.pill,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        elevation = CardDefaults.cardElevation(defaultElevation = AppElevation.card),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md)
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text(
                text = stringResource(R.string.search_hint),
                style = AppTypography.Body,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Continue Watching Card (Section 19).
 * 16:9 thumbnail ratio, clear episode badge, progress line, and resume CTA.
 */
@Composable
private fun ContinueWatchingCard(
    item: ContinueWatchingItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = AppShapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        modifier = modifier
            .width(240.dp)
            .clickable(onClick = onClick)
    ) {
        Column {
            // 16:9 Thumbnail Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(colors.surfaceElevated)
            ) {
                // Placeholder artwork monogram
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Text(
                        text = item.animeTitle.take(2).uppercase(),
                        style = AppTypography.LargeTitle,
                        color = colors.primary.copy(alpha = 0.35f),
                        fontWeight = FontWeight.Bold
                    )
                }

                // Play Button Overlay
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .align(Alignment.Center)
                        .background(colors.primary.copy(alpha = 0.85f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.continue_resume_action),
                        tint = colors.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Bottom Progress Bar
                LinearProgressIndicator(
                    progress = { item.progress.progressFraction },
                    color = colors.primary,
                    trackColor = colors.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter)
                )
            }

            // Metadata & Details
            Column(modifier = Modifier.padding(AppSpacing.sm)) {
                Text(
                    text = item.animeTitle,
                    style = AppTypography.Title,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val epFormatted = BidiFormatter.isolateLtr(
                        stringResource(
                            R.string.continue_episode_format,
                            item.seasonNumber,
                            item.episodeNumber.toInt()
                        )
                    )
                    Text(
                        text = epFormatted,
                        style = AppTypography.BodySmall,
                        color = colors.textSecondary
                    )

                    val remainingMin = item.progress.remainingMinutes.toInt().coerceAtLeast(1)
                    Text(
                        text = stringResource(R.string.continue_remaining_format, remainingMin),
                        style = AppTypography.Caption,
                        color = colors.textMuted
                    )
                }
            }
        }
    }
}

/**
 * Downloads Home Widget (Section 22).
 * Shows active, queued, failed counts, aggregate speed, and progress.
 */
@Composable
private fun HomeDownloadsWidget(
    summary: DownloadHomeSummary,
    onClick: () -> Unit
) {
    val colors = AniFlowTheme.colors

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = AppShapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        elevation = CardDefaults.cardElevation(defaultElevation = AppElevation.card),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md)
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(AppSpacing.md)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text(
                        text = stringResource(R.string.home_downloads_overview),
                        style = AppTypography.Title,
                        color = colors.textPrimary
                    )
                }

                // Speed indicator
                if (summary.activeCount > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Speed,
                            contentDescription = null,
                            tint = colors.info,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = summary.speedFormatted,
                            style = AppTypography.numericSpeed,
                            color = colors.info
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            // Linear Progress Bar
            LinearProgressIndicator(
                progress = { summary.aggregateProgress },
                color = colors.primary,
                trackColor = colors.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(AppShapes.pill)
            )

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            // State Badges Row
            Row(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (summary.activeCount > 0) {
                    Surface(
                        color = colors.primary.copy(alpha = 0.12f),
                        shape = AppShapes.small,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.primary.copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = stringResource(R.string.downloads_active_count, summary.activeCount),
                            style = AppTypography.Caption,
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                if (summary.queuedCount > 0) {
                    Surface(
                        color = colors.warning.copy(alpha = 0.12f),
                        shape = AppShapes.small,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.warning.copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = stringResource(R.string.downloads_queued_count, summary.queuedCount),
                            style = AppTypography.Caption,
                            color = colors.warning,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                if (summary.failedCount > 0) {
                    Surface(
                        color = colors.error.copy(alpha = 0.12f),
                        shape = AppShapes.small,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.error.copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = stringResource(R.string.downloads_failed_count, summary.failedCount),
                            style = AppTypography.Caption,
                            color = colors.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Upgrades Widget for Home (Section 23).
 */
@Composable
private fun HomeUpgradesWidget(
    upgrades: List<UpgradeHomeItem>,
    onReview: (String) -> Unit
) {
    val colors = AniFlowTheme.colors

    Column(modifier = Modifier.padding(horizontal = AppSpacing.md)) {
        AniSectionHeader(
            title = stringResource(R.string.home_upgrades_available),
            subtitle = null,
            actionText = null
        )

        Spacer(modifier = Modifier.height(AppSpacing.xs))

        upgrades.forEach { upgrade ->
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                shape = AppShapes.medium,
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = upgrade.episodeTitle,
                            style = AppTypography.Title,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(
                                R.string.upgrade_diff_format,
                                upgrade.currentQuality,
                                upgrade.availableQuality
                            ),
                            style = AppTypography.BodySmall,
                            color = colors.textSecondary
                        )
                    }

                    Button(
                        onClick = { onReview(upgrade.releaseId) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        ),
                        shape = AppShapes.small,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.upgrade_review_action),
                            style = AppTypography.BodySmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.onPrimary
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Previews (Section 149: Design Validation)
// ---------------------------------------------------------------------------

@Preview(name = "Home - Dark Theme", showBackground = true, backgroundColor = 0xFF0B0F17)
@Composable
fun HomeScreenDarkPreview() {
    AniFlowTheme(themeMode = ThemeMode.Dark) {
        HomeScreen(
            viewModel = HomeViewModel()
        )
    }
}

@Preview(name = "Home - Light Theme", showBackground = true, backgroundColor = 0xFFF7F8FA)
@Composable
fun HomeScreenLightPreview() {
    AniFlowTheme(themeMode = ThemeMode.Light) {
        HomeScreen(
            viewModel = HomeViewModel()
        )
    }
}

@Preview(name = "Home - Arabic RTL", locale = "ar", showBackground = true, backgroundColor = 0xFF0B0F17)
@Composable
fun HomeScreenArabicPreview() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        AniFlowTheme(themeMode = ThemeMode.Dark) {
            HomeScreen(
                viewModel = HomeViewModel()
            )
        }
    }
}

@Preview(name = "Home - Tablet Expanded", widthDp = 900, heightDp = 600, showBackground = true, backgroundColor = 0xFF0B0F17)
@Composable
fun HomeScreenTabletPreview() {
    AniFlowTheme(themeMode = ThemeMode.Dark) {
        HomeScreen(
            viewModel = HomeViewModel()
        )
    }
}
