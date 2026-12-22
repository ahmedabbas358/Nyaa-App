package com.aniflow.feature.downloads

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.R
import com.aniflow.core.ui.components.AniScreenHeader
import com.aniflow.core.ui.components.BentoHeroCard
import com.aniflow.core.ui.components.BentoPastelCard
import com.aniflow.core.ui.components.BentoPillChip
import com.aniflow.core.ui.components.TorrentClientDispatchModal
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.theme.LocalBottomBarPadding
import com.aniflow.core.ui.util.TorrentClientBridge
import com.aniflow.domain.identity.DownloadTaskId
import com.aniflow.feature.downloads.model.DownloadFilterCategory
import com.aniflow.feature.downloads.model.DownloadStateUi
import com.aniflow.feature.downloads.model.DownloadTaskUiModel
import com.aniflow.feature.downloads.ui.DownloadDetailsScreen
import com.aniflow.feature.downloads.ui.DownloadTaskCard

/**
 * DownloadsScreen — Multi-Download Relay Hub.
 * Stages magnets & .torrent links from Nyaa Search, Season Batches, Live Web Portal, or Multi-Link Import
 * and relays them cleanly to 1DM/1DM+, ADM, FDM, Flud, LibreTorrent, Aria2, or qBittorrent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    viewModel: DownloadsViewModel? = null,
    onOpenTaskDetails: (String) -> Unit = {},
    onOpenStatistics: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onNavigateToImport: () -> Unit = {},
    onOpenPortal: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onPlayVideo: (uri: String, title: String, episodeNumber: Int, subtitleUri: String?) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val uiState by viewModel?.uiState?.collectAsState() ?: remember { mutableStateOf(DownloadsUiState()) }
    val context = LocalContext.current
    val brokerSettings by remember { AppBrokerPreferences.getInstance(context) }.state.collectAsState()
    val colors = AniFlowTheme.colors

    var activeHubTab by remember { mutableStateOf(0) } // 0 = Relay Queue, 1 = Live Torrents, 2 = Local Files
    var isSearchVisible by remember { mutableStateOf(false) }
    var topMenuExpanded by remember { mutableStateOf(false) }
    var selectedTaskForDetail by remember { mutableStateOf<DownloadTaskUiModel?>(null) }
    var modalTasks by remember { mutableStateOf<List<DownloadTaskUiModel>?>(null) }
    var modalTitle by remember { mutableStateOf("NyaaFlow Relay Dispatch") }

    val selectedBulkTasks = remember { mutableStateListOf<DownloadTaskId>() }
    val isSelectionMode = selectedBulkTasks.isNotEmpty()

    val stagedTasks = remember(uiState.rawTasks) {
        uiState.rawTasks.filter {
            it.state == DownloadStateUi.Queued ||
                it.state == DownloadStateUi.Paused ||
                it.state == DownloadStateUi.Waiting ||
                it.state.isActive
        }
    }
    val relayedTasks = remember(uiState.rawTasks) {
        uiState.rawTasks.filter { it.state == DownloadStateUi.Completed }
    }
    val failedTasks = remember(uiState.rawTasks) {
        uiState.rawTasks.filter { it.state == DownloadStateUi.Failed }
    }

    val displayedTasks = remember(uiState.rawTasks, uiState.selectedFilter, uiState.searchQuery) {
        val base = when (uiState.selectedFilter) {
            DownloadFilterCategory.All -> uiState.rawTasks
            DownloadFilterCategory.Queued, DownloadFilterCategory.Active -> stagedTasks
            DownloadFilterCategory.Completed -> relayedTasks
            DownloadFilterCategory.Failed -> failedTasks
            else -> uiState.filteredTasks
        }
        if (uiState.searchQuery.isBlank()) base else {
            base.filter {
                it.title.contains(uiState.searchQuery, ignoreCase = true) ||
                    it.animeTitle.contains(uiState.searchQuery, ignoreCase = true)
            }
        }
    }

    val installedClients = remember { TorrentClientBridge.getInstalledTorrentClients(context) }
    val pinnedClientLabel = remember(brokerSettings.preferredClientPackage, installedClients) {
        if (brokerSettings.preferredClientPackage.isBlank()) {
            "Ask / Choose Target App"
        } else {
            installedClients.firstOrNull { it.packageName == brokerSettings.preferredClientPackage }?.displayName
                ?: brokerSettings.preferredClientPackage
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isTabletLandscape = maxWidth > 840.dp

        Row(modifier = Modifier.fillMaxSize()) {
            val bottomDockPadding = LocalBottomBarPadding.current
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                modifier = Modifier
                    .weight(if (isTabletLandscape) 1.2f else 1f)
                    .fillMaxHeight(),
                topBar = {
                    if (isSearchVisible) {
                        TopAppBar(
                            title = {
                                OutlinedTextField(
                                    value = uiState.searchQuery,
                                    onValueChange = { viewModel?.setSearchQuery(it) },
                                    placeholder = { Text("Filter relay queue…", style = AppTypography.caption) },
                                    singleLine = true,
                                    trailingIcon = {
                                        IconButton(onClick = {
                                            viewModel?.setSearchQuery("")
                                            isSearchVisible = false
                                        }) {
                                            Icon(Icons.Default.Close, contentDescription = "Close search", tint = colors.textMuted)
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = colors.primary,
                                        unfocusedBorderColor = colors.border,
                                        focusedTextColor = colors.textPrimary,
                                        unfocusedTextColor = colors.textPrimary
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
                        )
                    } else {
                        AniScreenHeader(
                            title = stringResource(R.string.relay_hub_title),
                            subtitle = "${stagedTasks.size} staged • ${relayedTasks.size} relayed",
                            actions = {
                                if (activeHubTab == 0) {
                                    IconButton(onClick = { isSearchVisible = true }) {
                                        Icon(Icons.Default.Search, contentDescription = "Search", tint = colors.textPrimary, modifier = Modifier.size(21.dp))
                                    }
                                    if (displayedTasks.isNotEmpty()) {
                                        IconButton(onClick = {
                                            if (selectedBulkTasks.size == displayedTasks.size) {
                                                selectedBulkTasks.clear()
                                            } else {
                                                selectedBulkTasks.clear()
                                                selectedBulkTasks.addAll(displayedTasks.map { it.id })
                                            }
                                        }) {
                                            Icon(Icons.Default.SelectAll, contentDescription = "Select All", tint = colors.primary, modifier = Modifier.size(21.dp))
                                        }
                                    }
                                }
                                Box {
                                    IconButton(onClick = { topMenuExpanded = true }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "More Relay Options", tint = colors.textPrimary, modifier = Modifier.size(21.dp))
                                    }
                                    DropdownMenu(
                                        expanded = topMenuExpanded,
                                        onDismissRequest = { topMenuExpanded = false }
                                    ) {
                                        if (relayedTasks.isNotEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text("Clear Relayed (${relayedTasks.size})") },
                                                leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                                                onClick = {
                                                    topMenuExpanded = false
                                                    viewModel?.clearCompleted()
                                                }
                                            )
                                        }
                                        if (failedTasks.isNotEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.relay_clear_failed, failedTasks.size)) },
                                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = colors.error) },
                                                onClick = {
                                                    topMenuExpanded = false
                                                    failedTasks.forEach { viewModel?.deleteTask(it.id) }
                                                }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text("Relay Statistics") },
                                            leadingIcon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                                            onClick = {
                                                topMenuExpanded = false
                                                onOpenStatistics()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Relay History") },
                                            leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                                            onClick = {
                                                topMenuExpanded = false
                                                onOpenHistory()
                                            }
                                        )
                                    }
                                }
                            }
                        )
                    }
                },
                containerColor = colors.background
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = 6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val tabs = listOf(
                            0 to R.string.downloads_tab_relay_queue,
                            1 to R.string.downloads_tab_live_torrents,
                            2 to R.string.downloads_tab_local_files
                        )
                        items(tabs, key = { it.first }) { (tabIndex, labelRes) ->
                            val labelText = if (tabIndex == 0 && stagedTasks.isNotEmpty()) {
                                "${stringResource(labelRes)} (${stagedTasks.size})"
                            } else {
                                stringResource(labelRes)
                            }
                            BentoPillChip(
                                label = labelText,
                                selected = activeHubTab == tabIndex,
                                onClick = {
                                    activeHubTab = tabIndex
                                    if (tabIndex != 0) isSearchVisible = false
                                }
                            )
                        }
                    }

                    when (activeHubTab) {
                        1 -> LiveTorrentsPanel(
                            brokerSettings = brokerSettings,
                            onOpenSettings = onOpenSettings,
                            onPlayStreamUrl = onPlayVideo,
                            onBackToQueue = { activeHubTab = 0 },
                            onOpenPortal = onOpenPortal,
                            modifier = Modifier.weight(1f)
                        )
                        2 -> LocalFilesPanel(
                            onPlayLocalVideo = onPlayVideo,
                            modifier = Modifier.weight(1f)
                        )
                        else -> LazyColumn(
                            contentPadding = PaddingValues(
                                start = AppSpacing.md,
                                end = AppSpacing.md,
                                top = AppSpacing.xs,
                                bottom = bottomDockPadding + 20.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                    // 1. Hero Relay Card
                    item(key = "relay_hero") {
                        BentoHeroCard(
                            eyebrow = stringResource(R.string.relay_eyebrow),
                            title = if (stagedTasks.isNotEmpty()) {
                                stringResource(R.string.relay_ready_count, stagedTasks.size)
                            } else {
                                stringResource(R.string.relay_empty_hero)
                            },
                            subtitle = stringResource(R.string.relay_target_prefix, pinnedClientLabel),
                            badgeText = stringResource(R.string.relay_count_badge, relayedTasks.size),
                            actionText = if (stagedTasks.isNotEmpty()) {
                                stringResource(R.string.relay_all_staged_btn, stagedTasks.size)
                            } else {
                                stringResource(R.string.relay_import_batch_btn)
                            },
                            onActionClick = {
                                if (stagedTasks.isNotEmpty()) {
                                    modalTitle = "Relay All Staged (${stagedTasks.size})"
                                    modalTasks = stagedTasks
                                } else {
                                    onNavigateToImport()
                                }
                            }
                        )
                    }

                    // 2. Two-Column Pastel Bento Quick Action Cards
                    item(key = "relay_pastel_actions") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            BentoPastelCard(
                                title = stringResource(R.string.relay_paste_title),
                                subtitle = stringResource(R.string.relay_paste_sub),
                                metricBadge = "PASTE",
                                containerColor = colors.pastelCardA,
                                contentColor = colors.onPastelCardA,
                                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                                onClick = onNavigateToImport,
                                modifier = Modifier.weight(1f)
                            )
                            BentoPastelCard(
                                title = stringResource(R.string.relay_save_torrents_title),
                                subtitle = stringResource(R.string.relay_save_torrents_sub),
                                metricBadge = "${stagedTasks.count { TorrentClientBridge.resolveTorrentUrlOrNull(context, it.torrentUrl ?: it.sourceUrlOrMagnet) != null }} READY",
                                containerColor = colors.pastelCardB,
                                contentColor = colors.onPastelCardB,
                                icon = Icons.Default.Download,
                                onClick = {
                                    val pool = if (selectedBulkTasks.isNotEmpty()) {
                                        uiState.rawTasks.filter { it.id in selectedBulkTasks }
                                    } else {
                                        stagedTasks.ifEmpty { uiState.rawTasks }
                                    }
                                    val itemsToDownload = pool.mapNotNull { model ->
                                        val url = TorrentClientBridge.resolveTorrentUrlOrNull(
                                            context,
                                            model.torrentUrl ?: model.sourceUrlOrMagnet
                                        )
                                        if (url != null) model.title to url else null
                                    }
                                    if (itemsToDownload.isNotEmpty()) {
                                        TorrentClientBridge.batchDownloadTorrentFiles(
                                            context = context,
                                            items = itemsToDownload,
                                            subfolderName = "NyaaFlow_Relay"
                                        )
                                    } else {
                                        Toast.makeText(context, "No .torrent URLs found in queue", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // 3. Multi-Select Bulk Action Bar
                    item(key = "relay_bulk_bar") {
                        AnimatedVisibility(visible = isSelectionMode, enter = fadeIn(), exit = fadeOut()) {
                            Surface(
                                color = colors.heroSurface,
                                shape = RoundedCornerShape(18.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${selectedBulkTasks.size} selected",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = colors.heroOnSurface
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(
                                            onClick = {
                                                val chosen = uiState.rawTasks.filter { it.id in selectedBulkTasks }
                                                modalTitle = "Relay Selected (${chosen.size})"
                                                modalTasks = chosen
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.heroOnSurface, contentColor = colors.heroSurface),
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null, tint = colors.heroSurface, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Relay", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.heroSurface)
                                        }
                                        IconButton(
                                            onClick = {
                                                selectedBulkTasks.toList().forEach { id -> viewModel?.deleteTask(id) }
                                                selectedBulkTasks.clear()
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = colors.heroOnSurface)
                                        }
                                        IconButton(
                                            onClick = { selectedBulkTasks.clear() },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = colors.heroOnSurface)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. Pill Filter Chips (All / Staged / Relayed / Failed)
                    item(key = "relay_filter_chips") {
                        val filterItems = listOf(
                            DownloadFilterCategory.All to stringResource(R.string.relay_filter_all_count, uiState.rawTasks.size),
                            DownloadFilterCategory.Queued to stringResource(R.string.relay_filter_staged_count, stagedTasks.size),
                            DownloadFilterCategory.Completed to stringResource(R.string.relay_filter_relayed_count, relayedTasks.size),
                            DownloadFilterCategory.Failed to stringResource(R.string.relay_filter_failed_count, failedTasks.size)
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(filterItems) { (cat, label) ->
                                val selected = uiState.selectedFilter == cat ||
                                    (cat == DownloadFilterCategory.Queued && uiState.selectedFilter == DownloadFilterCategory.Active)
                                BentoPillChip(
                                    label = label,
                                    selected = selected,
                                    onClick = { viewModel?.setFilter(cat) }
                                )
                            }
                        }
                    }

                    // 5. Task Cards or Empty State
                    if (displayedTasks.isEmpty()) {
                        item(key = "relay_empty") {
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(22.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(stringResource(R.string.relay_empty_title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(R.string.relay_empty_desc),
                                        style = AppTypography.caption,
                                        color = colors.textMuted
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = onNavigateToImport,
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(stringResource(R.string.relay_import_batch_btn), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        androidx.compose.material3.OutlinedButton(
                                            onClick = onOpenPortal,
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(stringResource(R.string.relay_browse_nyaa), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(displayedTasks, key = { it.id.value }) { task ->
                            val isSelected = selectedBulkTasks.contains(task.id)
                            DownloadTaskCard(
                                task = task.copy(isSelectedForBulk = isSelected),
                                isSelectionMode = isSelectionMode,
                                onClick = {
                                    if (isTabletLandscape) {
                                        selectedTaskForDetail = task
                                    } else {
                                        onOpenTaskDetails(task.id.value)
                                    }
                                },
                                onToggleSelect = { selected ->
                                    if (selected) {
                                        if (!selectedBulkTasks.contains(task.id)) selectedBulkTasks.add(task.id)
                                    } else {
                                        selectedBulkTasks.remove(task.id)
                                    }
                                },
                                onRelay = {
                                    modalTitle = task.title
                                    modalTasks = listOf(task)
                                },
                                onCancel = { viewModel?.deleteTask(task.id) },
                                onRemoveHistory = { viewModel?.deleteTask(task.id) }
                            )
                        }
                    }
                    }
                }
                }
            }

            if (isTabletLandscape) {
                Box(
                    modifier = Modifier
                        .weight(1.6f)
                        .fillMaxHeight()
                        .background(colors.background)
                        .border(1.dp, colors.border)
                ) {
                    val detailTask = selectedTaskForDetail ?: displayedTasks.firstOrNull()
                    if (detailTask != null) {
                        DownloadDetailsScreen(task = detailTask)
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Select a staged release to inspect", style = AppTypography.body, color = colors.textMuted)
                        }
                    }
                }
            }
        }

        modalTasks?.let { tasksToDispatch ->
            val items = tasksToDispatch.mapNotNull { model ->
                val uri = model.sourceUrlOrMagnet?.takeIf { it.isNotBlank() } ?: model.torrentUrl
                if (!uri.isNullOrBlank()) model.title to uri else null
            }
            val torrentFallbacks = tasksToDispatch.mapNotNull { model ->
                val url = TorrentClientBridge.resolveTorrentUrlOrNull(
                    context,
                    model.torrentUrl ?: model.sourceUrlOrMagnet
                )
                if (url != null) model.title to url else null
            }
            if (items.isNotEmpty()) {
                TorrentClientDispatchModal(
                    batchTitle = modalTitle,
                    items = items,
                    torrentFallbackItems = torrentFallbacks,
                    onRelayed = { _, _ ->
                        viewModel?.markTasksAsRelayed(tasksToDispatch.map { it.id })
                        selectedBulkTasks.removeAll(tasksToDispatch.map { it.id }.toSet())
                    },
                    onDismiss = { modalTasks = null }
                )
            } else {
                Toast.makeText(context, "No relay links found in selected items", Toast.LENGTH_SHORT).show()
                modalTasks = null
            }
        }
    }
}
