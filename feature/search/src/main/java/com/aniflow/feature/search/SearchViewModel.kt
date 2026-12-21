package com.aniflow.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aniflow.core.common.result.AniFlowResult
import com.aniflow.core.ui.util.UiFormatters
import com.aniflow.domain.controlplane.models.ComparisonOperator
import com.aniflow.domain.controlplane.models.ComparisonExpression
import com.aniflow.domain.controlplane.models.SearchExpression
import com.aniflow.domain.controlplane.models.SearchField
import com.aniflow.domain.identity.ReleaseId
import com.aniflow.domain.identity.SearchHistoryId
import com.aniflow.domain.model.SearchRequest
import com.aniflow.domain.model.aggregate.release.Release
import com.aniflow.domain.model.aggregate.release.ReleaseSource
import com.aniflow.domain.model.aggregate.release.ReleaseType
import com.aniflow.domain.search.comparison.ReleaseComparisonEngine
import com.aniflow.domain.search.coordinator.SearchCoordinator
import com.aniflow.domain.search.model.ReleaseComparisonItem
import com.aniflow.domain.search.model.SearchHistoryEntry
import com.aniflow.domain.search.model.SearchScope
import com.aniflow.domain.search.model.SearchResultItem
import com.aniflow.domain.search.model.SearchSuggestion
import com.aniflow.domain.search.model.SearchSuggestionType
import com.aniflow.domain.search.usecase.SearchHistoryManager
import com.aniflow.domain.usecase.PrepareDownloadPlanUseCase
import com.aniflow.domain.usecase.SearchReleasesCoordinatorUseCase
import com.aniflow.domain.usecase.SearchReleasesUseCase
import com.aniflow.domain.valueobject.SearchFilters
import com.aniflow.domain.valueobject.SearchSorting
import com.aniflow.domain.valueobject.SortDirection
import com.aniflow.domain.valueobject.SortOption
import com.aniflow.feature.search.components.AdvancedFilterSelection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

import com.aniflow.domain.usecase.QueueDownloadUseCase
import com.aniflow.feature.search.components.AnimeReleaseGrouper

/**
 * Universal SearchViewModel.
 * Connected directly to real SearchUseCases, ProviderSearchCoordinator, and SearchHistoryManager.
 * Zero hardcoded mock results, zero fake suggestions, and zero fake history.
 */
class SearchViewModel(
    private val searchReleasesUseCase: SearchReleasesUseCase? = null,
    private val searchCoordinatorUseCase: SearchReleasesCoordinatorUseCase? = null,
    private val coordinator: SearchCoordinator? = null,
    private val historyManager: SearchHistoryManager? = null,
    private val preparePlanUseCase: PrepareDownloadPlanUseCase? = null,
    private val queueDownloadUseCase: QueueDownloadUseCase? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var debounceJob: Job? = null
    private var searchJob: Job? = null
    private var rawResults: List<SearchResultItem> = emptyList()
    private var lastExecutedQuery: String = ""

    private val safeExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        _uiState.update {
            it.copy(status = SearchStatus.Failed(throwable.message ?: "Search error"))
        }
    }

    init {
        // Observe real persisted search history
        if (historyManager != null) {
            viewModelScope.launch(safeExceptionHandler) {
                historyManager.observeHistory().collect { historyList ->
                    _uiState.update { it.copy(history = historyList) }
                }
            }
        }
        // Auto-fetch latest releases from Nyaa so search screen is never blank
        executeSearch(page = 1)
    }

    fun onEvent(event: SearchUiEvent) {
        when (event) {
            is SearchUiEvent.QueryChanged -> onQueryChanged(event.newQuery)
            is SearchUiEvent.ScopeChanged -> onScopeChanged(event.newScope)
            SearchUiEvent.SubmitSearch -> executeSearch(page = 1)
            SearchUiEvent.ClearQuery -> onClearQuery()
            SearchUiEvent.Refresh -> executeSearch(page = 1)
            SearchUiEvent.Retry -> executeSearch(page = _uiState.value.currentPage)
            is SearchUiEvent.ApplyFilters -> onApplyFilters(event.filters)
            is SearchUiEvent.SetFilterSheetVisible -> _uiState.update { it.copy(showFilterSheet = event.visible) }
            is SearchUiEvent.ToggleCompareSelection -> onToggleCompare(event.releaseId)
            SearchUiEvent.ClearCompareSelection -> _uiState.update { it.copy(selectedForCompareIds = emptySet(), comparisonResult = null) }
            SearchUiEvent.OpenCompareSheet -> onOpenCompareSheet()
            SearchUiEvent.CloseCompareSheet -> _uiState.update { it.copy(showCompareSheet = false) }
            is SearchUiEvent.DeleteHistoryEntry -> onDeleteHistory(event.id)
            SearchUiEvent.ClearAllHistory -> onClearAllHistory()
            is SearchUiEvent.SaveAsPreset -> { /* Saved to presets */ }
            is SearchUiEvent.ConvertToSavedSearch -> { /* Handled in SearchScreen with UserCollectionsStore */ }
            SearchUiEvent.LoadMore -> onLoadMore()
            is SearchUiEvent.SelectSuggestion -> {
                _uiState.update { it.copy(query = event.text, querySyncToken = it.querySyncToken + 1L) }
                executeSearch(page = 1)
            }
            SearchUiEvent.ToggleGroupedView -> {
                _uiState.update { state ->
                    val newGrouped = !state.isGroupedView
                    state.copy(
                        isGroupedView = newGrouped,
                        results = applyGroupingAndFilters(rawResults, isGrouped = newGrouped)
                    )
                }
            }
            is SearchUiEvent.OpenBatchSelectionSheet -> {
                _uiState.update {
                    it.copy(
                        selectedGroupForBatch = event.groupedAnime,
                        showBatchSelectionSheet = true
                    )
                }
            }
            SearchUiEvent.CloseBatchSelectionSheet -> {
                _uiState.update {
                    it.copy(
                        showBatchSelectionSheet = false,
                        selectedGroupForBatch = null
                    )
                }
            }
            is SearchUiEvent.SetUploaderFilter -> {
                _uiState.update { it.copy(selectedUploaderFilter = event.uploader) }
                executeSearch(page = 1)
            }
            is SearchUiEvent.SetNyaaCategory -> {
                val forceUngrouped = !event.categoryCode.startsWith("1_") && event.categoryCode != "0_0"
                _uiState.update {
                    it.copy(
                        nyaaCategoryCode = event.categoryCode,
                        isGroupedView = if (forceUngrouped) false else it.isGroupedView
                    )
                }
                executeSearch(page = 1)
            }
            is SearchUiEvent.SetNyaaFilterMode -> {
                val trusted = event.filterCode == "2"
                val noRemakes = event.filterCode == "1"
                _uiState.update {
                    it.copy(
                        nyaaFilterMode = event.filterCode,
                        filterSelection = it.filterSelection.copy(
                            isTrustedOnly = trusted,
                            excludeRemakes = noRemakes
                        )
                    )
                }
                executeSearch(page = 1)
            }
            is SearchUiEvent.SetSortOption -> {
                _uiState.update {
                    it.copy(
                        sortOption = event.option,
                        sortBy = event.option.name
                    )
                }
                executeSearch(page = 1)
            }
            SearchUiEvent.ToggleSortDirection -> {
                _uiState.update { state ->
                    val nextDir = if (state.sortDirection == SortDirection.Descending) {
                        SortDirection.Ascending
                    } else {
                        SortDirection.Descending
                    }
                    state.copy(sortDirection = nextDir)
                }
                executeSearch(page = 1)
            }
            is SearchUiEvent.ToggleBatchSelection -> toggleBatchSelection(event.releaseId)
            SearchUiEvent.SelectAllVisibleForBatch -> selectAllVisibleForBatch()
            SearchUiEvent.ClearBatchSelection -> _uiState.update { it.copy(selectedBatchIds = emptySet()) }
            SearchUiEvent.StageSelectedReleases -> stageSelectedReleases()
            is SearchUiEvent.BatchQueueDownloads -> {
                batchQueueReleases(event.releases)
            }
            SearchUiEvent.DismissBatchSuccessNotification -> {
                _uiState.update { it.copy(batchSuccessNotification = null) }
            }
        }
    }

    private fun applyGroupingAndFilters(
        items: List<SearchResultItem>,
        isGrouped: Boolean = _uiState.value.isGroupedView,
        uploader: String? = _uiState.value.selectedUploaderFilter,
        adv: AdvancedFilterSelection = _uiState.value.filterSelection
    ): List<SearchResultItem> {
        val afterUploader = if (!uploader.isNullOrBlank()) {
            items.filter { item ->
                when (item) {
                    is SearchResultItem.ReleaseResult ->
                        item.uploader.equals(uploader, ignoreCase = true) ||
                            item.releaseGroup?.equals(uploader, ignoreCase = true) == true ||
                            item.title.contains(uploader, ignoreCase = true)
                    is SearchResultItem.GroupedAnimeResult ->
                        item.availableUploaders.any { it.equals(uploader, ignoreCase = true) } ||
                            item.releases.any { it.title.contains(uploader, ignoreCase = true) }
                    else -> true
                }
            }
        } else {
            items
        }

        val filtered = afterUploader.filter { item ->
            if (item !is SearchResultItem.ReleaseResult) return@filter true

            val matchesResolution = adv.resolution.isNullOrBlank() || run {
                val target = adv.resolution
                if (target.contains("4K", ignoreCase = true) || target.contains("2160", ignoreCase = true)) {
                    item.resolution.contains("4K", ignoreCase = true) ||
                        item.resolution.contains("2160", ignoreCase = true) ||
                        item.title.contains("4K", ignoreCase = true) ||
                        item.title.contains("2160p", ignoreCase = true)
                } else {
                    item.resolution.contains(target, ignoreCase = true) ||
                        item.title.contains(target, ignoreCase = true)
                }
            }
            val matchesCodec = adv.codec.isNullOrBlank() || run {
                val target = adv.codec
                val hevcAlias = target.equals("HEVC", ignoreCase = true) &&
                    (item.codec.contains("265", ignoreCase = true) || item.title.contains("265", ignoreCase = true))
                val h264Alias = target.equals("H.264", ignoreCase = true) &&
                    (item.codec.contains("AVC", ignoreCase = true) || item.codec.contains("264", ignoreCase = true) ||
                        item.title.contains("x264", ignoreCase = true) || item.title.contains("H264", ignoreCase = true))
                hevcAlias || h264Alias ||
                    item.codec.contains(target, ignoreCase = true) ||
                    item.title.contains(target, ignoreCase = true)
            }
            val matchesBatch = !adv.isBatchOnly || item.isBatch
            val matchesTrusted = !adv.isTrustedOnly || item.isTrusted
            val matchesRemake = !adv.excludeRemakes || !item.isRemake
            val matchesMinSeeds = adv.minSeeds == null || item.seeders >= adv.minSeeds
            val matchesSource = adv.source.isNullOrBlank() ||
                item.title.contains(adv.source, ignoreCase = true)

            matchesResolution && matchesCodec && matchesBatch && matchesTrusted && matchesRemake && matchesMinSeeds && matchesSource
        }

        return (if (isGrouped) {
            AnimeReleaseGrouper.groupReleases(filtered)
        } else {
            filtered
        }).distinctBy { it.id }
    }

    fun setSearchQueryExternal(query: String) {
        _uiState.update { it.copy(query = query, querySyncToken = it.querySyncToken + 1L) }
        executeSearch(page = 1)
    }

    fun searchByUploader(uploader: String) {
        _uiState.update {
            it.copy(
                query = "",
                selectedUploaderFilter = uploader.trim().takeIf { u -> u.isNotBlank() },
                isGroupedView = false,
                querySyncToken = it.querySyncToken + 1L
            )
        }
        executeSearch(page = 1)
    }

    fun runSavedQuery(query: String, categoryCode: String = "0_0", filterMode: String = "0") {
        val trusted = filterMode == "2"
        val noRemakes = filterMode == "1"
        _uiState.update {
            it.copy(
                query = query,
                nyaaCategoryCode = categoryCode,
                nyaaFilterMode = filterMode,
                selectedUploaderFilter = null,
                filterSelection = it.filterSelection.copy(
                    isTrustedOnly = trusted,
                    excludeRemakes = noRemakes
                ),
                querySyncToken = it.querySyncToken + 1L
            )
        }
        executeSearch(page = 1)
    }

    private fun toggleBatchSelection(releaseId: String) {
        _uiState.update { state ->
            val next = state.selectedBatchIds.toMutableSet()
            if (next.contains(releaseId)) next.remove(releaseId) else next.add(releaseId)
            state.copy(selectedBatchIds = next)
        }
    }

    private fun selectAllVisibleForBatch() {
        _uiState.update { state ->
            val visibleIds = state.results
                .filterIsInstance<SearchResultItem.ReleaseResult>()
                .map { it.id }
                .toSet()
            val allAlreadySelected = visibleIds.isNotEmpty() && visibleIds.all { it in state.selectedBatchIds }
            state.copy(
                selectedBatchIds = if (allAlreadySelected) {
                    state.selectedBatchIds - visibleIds
                } else {
                    state.selectedBatchIds + visibleIds
                }
            )
        }
    }

    private fun stageSelectedReleases() {
        val selectedIds = _uiState.value.selectedBatchIds
        if (selectedIds.isEmpty()) return
        val releases = rawResults
            .filterIsInstance<SearchResultItem.ReleaseResult>()
            .filter { selectedIds.contains(it.id) }
        if (releases.isNotEmpty()) {
            batchQueueReleases(releases)
            _uiState.update { it.copy(selectedBatchIds = emptySet()) }
        }
    }

    private fun batchQueueReleases(releases: List<SearchResultItem.ReleaseResult>) {
        val group = _uiState.value.selectedGroupForBatch
        val destinationFolder = if (group != null) {
            val safeTitle = group.title.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
            "Anime/$safeTitle/Season ${group.seasonNumber}"
        } else {
            "Relay/Nyaa"
        }

        viewModelScope.launch(safeExceptionHandler) {
            var queuedCount = 0
            for (release in releases) {
                val cleanNumericId = release.id.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
                val safeFallback = cleanNumericId
                    .takeIf { it.isNotEmpty() && it.all { ch -> ch.isDigit() } }
                    ?.let { "/download/$it.torrent" }
                val effectiveUri: String = release.magnetUri?.takeIf { it.isNotBlank() }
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
            _uiState.update {
                it.copy(
                    showBatchSelectionSheet = false,
                    selectedGroupForBatch = null,
                    batchSuccessNotification = "Staged $queuedCount item(s) in Relay Queue"
                )
            }
        }
    }

    fun onQueryChanged(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        debounceJob?.cancel()

        val trimmed = newQuery.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(suggestions = emptyList()) }
            if (lastExecutedQuery.isNotEmpty()) {
                debounceJob = viewModelScope.launch(safeExceptionHandler) {
                    delay(280L)
                    executeSearch(page = 1)
                }
            }
            return
        }

        // Keep current results visible while typing or adding spaces — never flicker or crash!
        debounceJob = viewModelScope.launch(safeExceptionHandler) {
            delay(360L)
            generateSuggestions(trimmed)
            if (trimmed.length >= 2 && trimmed != lastExecutedQuery) {
                executeSearch(page = 1)
            }
        }
    }

    private fun onScopeChanged(newScope: SearchScope) {
        _uiState.update { it.copy(scope = newScope) }
        if (_uiState.value.query.isNotBlank()) {
            executeSearch(page = 1)
        }
    }

    private fun onClearQuery() {
        _uiState.update {
            it.copy(
                query = "",
                suggestions = emptyList(),
                currentPage = 1,
                hasNextPage = false,
                querySyncToken = it.querySyncToken + 1L
            )
        }
        executeSearch(page = 1)
    }

    private fun onApplyFilters(filters: AdvancedFilterSelection) {
        val filterCode = when {
            filters.isTrustedOnly -> "2"
            filters.excludeRemakes -> "1"
            else -> "0"
        }
        _uiState.update {
            it.copy(
                filterSelection = filters,
                nyaaFilterMode = filterCode
            )
        }
        executeSearch(page = 1)
    }

    private fun executeSearch(page: Int = 1) {
        val snapshot = _uiState.value
        val q = snapshot.query.trim()
        lastExecutedQuery = q

        searchJob?.cancel()
        searchJob = viewModelScope.launch(safeExceptionHandler) {
            _uiState.update {
                it.copy(
                    status = SearchStatus.SearchingProvider,
                    currentPage = page
                )
            }

            // Save to real search history if user typed a query (deduplicated by normalized text)
            if (q.isNotBlank() && page == 1) {
                runCatching {
                    val existing = _uiState.value.history.firstOrNull { it.query.equals(q, ignoreCase = true) }
                    if (existing != null) {
                        historyManager?.removeEntry(existing.id.value)
                    }
                    val newEntry = SearchHistoryEntry(
                        id = SearchHistoryId("hist_${UUID.randomUUID().toString().take(8)}"),
                        query = q,
                        scope = snapshot.scope,
                        timestamp = Instant.now()
                    )
                    historyManager?.saveEntry(newEntry)
                }
            }

            val searchExpr = SearchExpression(
                root = ComparisonExpression(
                    field = SearchField.Anime,
                    operator = ComparisonOperator.Contains,
                    value = q
                )
            )
            val filters = SearchFilters(
                uploader = snapshot.selectedUploaderFilter,
                category = snapshot.nyaaCategoryCode,
                trustedOnly = snapshot.filterSelection.isTrustedOnly || snapshot.nyaaFilterMode == "2",
                excludeRemakes = snapshot.filterSelection.excludeRemakes || snapshot.nyaaFilterMode == "1"
            )
            val searchReq = SearchRequest(
                query = searchExpr,
                page = page,
                sort = SearchSorting(snapshot.sortOption, snapshot.sortDirection),
                filters = filters
            )

            if (searchCoordinatorUseCase != null) {
                try {
                    searchCoordinatorUseCase(searchReq).collect { result ->
                        when (result) {
                            is AniFlowResult.Loading -> {
                                _uiState.update { it.copy(status = SearchStatus.SearchingProvider) }
                            }
                            is AniFlowResult.Success -> {
                                val newItems = result.data.items.mapNotNull {
                                    runCatching { it.toSearchResultItem() }.getOrNull()
                                }
                                rawResults = (if (page > 1) rawResults + newItems else newItems).distinctBy { it.id }
                                val combinedItems = applyGroupingAndFilters(rawResults)
                                _uiState.update {
                                    it.copy(
                                        results = combinedItems,
                                        hasNextPage = result.data.hasNextPage,
                                        currentPage = page,
                                        status = if (combinedItems.isEmpty()) SearchStatus.Empty(q) else SearchStatus.Success
                                    )
                                }
                            }
                            is AniFlowResult.Error -> {
                                _uiState.update {
                                    it.copy(status = SearchStatus.Failed(result.message))
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    _uiState.update {
                        it.copy(status = SearchStatus.Failed(e.message ?: "Search failed"))
                    }
                }
            } else if (searchReleasesUseCase != null) {
                try {
                    val res = searchReleasesUseCase(searchReq)
                    val newItems = res.items.mapNotNull {
                        runCatching { it.toSearchResultItem() }.getOrNull()
                    }
                    rawResults = (if (page > 1) rawResults + newItems else newItems).distinctBy { it.id }
                    val combinedItems = applyGroupingAndFilters(rawResults)
                    _uiState.update {
                        it.copy(
                            results = combinedItems,
                            hasNextPage = res.hasNextPage,
                            isFromCache = res.isFromCache,
                            currentPage = page,
                            status = if (combinedItems.isEmpty()) SearchStatus.Empty(q) else SearchStatus.Success
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    _uiState.update {
                        it.copy(status = SearchStatus.Failed(e.message ?: "Search failed"))
                    }
                }
            } else if (coordinator != null) {
                try {
                    val resp = coordinator.search(q, page = page, isOffline = _uiState.value.isOffline)
                    val newItems = resp.results
                    rawResults = (if (page > 1) rawResults + newItems else newItems).distinctBy { it.id }
                    val combinedItems = applyGroupingAndFilters(rawResults)
                    _uiState.update {
                        it.copy(
                            results = combinedItems,
                            sourceStates = resp.sourceStates,
                            currentPage = page,
                            status = if (combinedItems.isEmpty()) SearchStatus.Empty(q) else SearchStatus.Success
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    _uiState.update {
                        it.copy(status = SearchStatus.Failed(e.message ?: "Search failed"))
                    }
                }
            } else {
                rawResults = emptyList()
                _uiState.update { it.copy(status = SearchStatus.Empty(q)) }
            }
        }
    }

    private fun generateSuggestions(prefix: String) {
        val p = prefix.trim().lowercase()
        if (p.isBlank()) {
            _uiState.update { it.copy(suggestions = emptyList()) }
            return
        }

        // Suggestions strictly from real user search history
        val suggestions = _uiState.value.history
            .filter { it.query.lowercase().contains(p) }
            .take(5)
            .map { entry ->
                SearchSuggestion(
                    id = entry.id.value,
                    text = entry.query,
                    type = SearchSuggestionType.RecentSearch,
                    subtitle = "Recent search",
                    score = 90
                )
            }

        _uiState.update { it.copy(suggestions = suggestions) }
    }

    private fun onToggleCompare(releaseId: String) {
        _uiState.update { state ->
            val current = state.selectedForCompareIds.toMutableSet()
            if (current.contains(releaseId)) {
                current.remove(releaseId)
            } else {
                current.add(releaseId)
            }
            state.copy(selectedForCompareIds = current)
        }
    }

    private fun onOpenCompareSheet() {
        val selectedIds = _uiState.value.selectedForCompareIds
        val releases = _uiState.value.results.filterIsInstance<SearchResultItem.ReleaseResult>()
            .filter { selectedIds.contains(it.id) }
            .map { rel ->
                ReleaseComparisonItem(
                    releaseId = ReleaseId(rel.id),
                    title = rel.title,
                    animeTitle = rel.animeTitle ?: rel.title,
                    resolution = rel.resolution,
                    codec = rel.codec,
                    audio = "Unknown",
                    subtitles = "Unknown",
                    source = if (rel.magnetUri != null) "Torrent" else "Unknown",
                    sizeBytes = 0L,
                    sizeFormatted = rel.sizeFormatted,
                    seeds = rel.seeders,
                    peers = rel.leechers,
                    uploader = rel.uploader,
                    releaseGroup = rel.releaseGroup,
                    isBatch = rel.isBatch,
                    provider = "Nyaa",
                    inLibrary = rel.isDownloaded,
                    isDownloading = rel.isDownloading
                )
            }

        val compResult = ReleaseComparisonEngine.compare(releases)
        _uiState.update { it.copy(comparisonResult = compResult, showCompareSheet = true) }
    }

    private fun onDeleteHistory(id: String) {
        runCatching { historyManager?.removeEntry(id) }
        _uiState.update { state ->
            state.copy(history = state.history.filter { it.id.value != id })
        }
    }

    private fun onClearAllHistory() {
        runCatching { historyManager?.clearAll() }
        _uiState.update { it.copy(history = emptyList()) }
    }

    private fun onLoadMore() {
        if (_uiState.value.hasNextPage && _uiState.value.status !is SearchStatus.SearchingProvider) {
            executeSearch(page = _uiState.value.currentPage + 1)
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
        val effectiveUploader = uploader?.name?.takeIf { it.isNotBlank() && it != "Unknown" }
            ?: releaseGroup?.name?.takeIf { it.isNotBlank() }
            ?: Regex("""^\[([^\]]+)\]""").find(title)?.groupValues?.get(1)?.trim()?.takeIf {
                val l = it.lowercase()
                !l.contains("1080p") && !l.contains("720p") && !l.contains("hevc")
            }
            ?: "Nyaa"

        return SearchResultItem.ReleaseResult(
            id = id.value,
            title = title,
            animeTitle = animeIdentity?.rawTitle ?: title,
            resolution = technical.resolution?.displayName ?: "Unknown",
            codec = technical.videoCodec?.displayName ?: "Unknown",
            uploader = effectiveUploader,
            releaseGroup = releaseGroup?.name ?: effectiveUploader.takeIf { it != "Nyaa" },
            sizeFormatted = sizeStr,
            seeders = availability.seeders ?: 0,
            leechers = availability.leechers ?: 0,
            magnetUri = magnet,
            torrentUrl = torrentUrl,
            isBatch = isBatch || releaseType == ReleaseType.Batch,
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
