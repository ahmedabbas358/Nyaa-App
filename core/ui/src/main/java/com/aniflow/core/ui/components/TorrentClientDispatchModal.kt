package com.aniflow.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.aniflow.core.common.transfer.BatchDispatchPlanner
import com.aniflow.core.ui.R
import com.aniflow.core.ui.dispatch.DispatchOutcome
import com.aniflow.core.ui.dispatch.ExternalLinkDispatcher
import com.aniflow.core.ui.settings.ActivityCategory
import com.aniflow.core.ui.settings.AppActivityLogStore
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.transfer.BatchItemStatus
import com.aniflow.core.ui.transfer.BatchTransferEngine
import com.aniflow.core.ui.transfer.BatchTransferPhase
import com.aniflow.core.ui.util.BidiFormatter
import com.aniflow.core.ui.util.PreparedTorrentBatch
import com.aniflow.core.ui.util.RelayDispatchItem
import com.aniflow.core.ui.util.RemoteServerRelay
import com.aniflow.core.ui.util.TorrentClientBridge
import com.aniflow.core.ui.util.UiFormatters
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val SYSTEM_PICKER_PACKAGE = "__ANY_APP_SYSTEM_PICKER__"

private enum class QueueFilter {
    ALL, READY, PENDING, FAILED, SENT
}

/**
 * Universal High-Speed Multi-Download Broker Modal (v5.1).
 *
 * Key upgrades:
 * - Official 1DM / 1DM+ / 1DM Lite multi-file Intent API (`url_list`, `url_list_delimited`)
 *   + Start All / Pause All remote service controls
 * - Binder-safe **Chunked Batch Dispatch** (15 / 25 / 40 / All + 28 KB UTF-8 cap)
 *   eliminating `TransactionTooLargeException` and dropped links on 50–500+ anime!
 * - **Compact Magnet Mode** cutting batch size ~70% automatically when needed
 * - Fixed `ensureBatchPrepared()` waiting for full engine completion (zero partial-batch bug!)
 * - Index-keyed cache & magnet maps preventing duplicate/long-title collisions
 * - Full `LazyColumn` rendering + queue search & status filters for 60/120fps scrolling
 * - Bilingual Arabic (RTL) & English strings throughout
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorrentClientDispatchModal(
    batchTitle: String,
    items: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    torrentFallbackItems: List<Pair<String, String>> = emptyList(),
    onRelayed: (clientName: String, count: Int) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val prefs = remember { AppBrokerPreferences.getInstance(context) }
    val brokerSettings by prefs.state.collectAsState()
    val installedApps = remember(brokerSettings.preferredClientPackage) {
        TorrentClientBridge.getInstalledTorrentClients(context)
    }

    val relayItems = remember(items, torrentFallbackItems, context) {
        val fallbackMap = torrentFallbackItems.toMap()
        items.map { (title, uri) ->
            val clean = uri.trim()
            val isMagnet = clean.startsWith("magnet:?", ignoreCase = true)
            val rawTorrent = fallbackMap[title] ?: if (!isMagnet) clean else null
            val resolvedTorrent = TorrentClientBridge.resolveTorrentUrlOrNull(context, rawTorrent)
            RelayDispatchItem(
                title = title,
                magnetUrl = if (isMagnet) clean else null,
                torrentUrl = resolvedTorrent
            )
        }
    }

    var selectedAppPackage by remember(installedApps) {
        mutableStateOf(
            installedApps.firstOrNull { it.packageName == brokerSettings.preferredClientPackage }?.packageName
                ?: installedApps.firstOrNull()?.packageName
                ?: SYSTEM_PICKER_PACKAGE
        )
    }
    val transferEngine = remember(items, torrentFallbackItems) { BatchTransferEngine(scope) }
    val transferState by transferEngine.state.collectAsState()
    DisposableEffect(transferEngine) {
        onDispose { transferEngine.dispose() }
    }

    var isWorking by remember { mutableStateOf(false) }
    var progressRatio by remember { mutableFloatStateOf(0f) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var autoRelayActive by remember(items) { mutableStateOf(false) }
    var autoNextOnReturn by remember { mutableStateOf(true) }
    var waitingForExternalReturn by remember(items) { mutableStateOf(false) }
    var autoAdvanceWaiting by remember { mutableStateOf(false) }
    var autoAdvanceJob by remember { mutableStateOf<Job?>(null) }
    var selectedBatchTab by remember { mutableIntStateOf(0) } // 0 = Direct Auto-Relay, 1 = Batch / 1DM Safe
    var queueFilter by remember { mutableStateOf(QueueFilter.ALL) }
    var queueSearchQuery by remember { mutableStateOf("") }
    var sentChunkIndices by remember(items, selectedAppPackage) { mutableStateOf(emptySet<Int>()) }
    var compactOverride by remember(items) { mutableStateOf(brokerSettings.compactMagnetsForBatch) }
    var chunkSizeOverride by remember(items) { mutableIntStateOf(brokerSettings.batchChunkSize) }
    val colors = AniFlowTheme.colors

    val effectiveItems = remember(transferState.items, relayItems) {
        if (transferState.items.isNotEmpty()) transferState.items.map { it.item } else relayItems
    }
    val relayedIndices = remember(transferState.items) {
        transferState.items.filter { it.relayed }.map { it.index }.toSet()
    }
    val torrentDispatchItems = remember(effectiveItems) {
        effectiveItems.mapNotNull { item ->
            item.torrentUrl?.takeIf { it.isNotBlank() }?.let { item.title to it }
        }
    }
    val hasHttpTorrents = torrentDispatchItems.isNotEmpty()
    val hasAria2 = brokerSettings.aria2RpcUrl.isNotBlank()
    val hasQbit = brokerSettings.qbittorrentUrl.isNotBlank()
    val hasTransmission = brokerSettings.transmissionUrl.isNotBlank()
    val freeStorageBytes = remember {
        runCatching {
            val stat = android.os.StatFs(android.os.Environment.getExternalStorageDirectory().path)
            stat.availableBytes
        }.getOrDefault(0L)
    }
    val effectiveTargetPackage = selectedAppPackage.takeIf { it != SYSTEM_PICKER_PACKAGE }
    val selectedApp = installedApps.find { it.packageName == effectiveTargetPackage }
    val is1dmSelected = TorrentClientBridge.is1dmPackage(effectiveTargetPackage)

    // Precompute payload metrics and Binder-safe chunks
    val enrichedForPlanning = remember(effectiveItems, transferState.items) {
        val byIndex = transferState.items.associateBy { it.index }
        effectiveItems.mapIndexed { idx, item ->
            val mag = item.magnetUrl?.takeIf { it.isNotBlank() }
                ?: byIndex[idx]?.synthesizedMagnet
            item.copy(magnetUrl = mag)
        }
    }
    val plannedPayloadItems = remember(enrichedForPlanning, compactOverride, context) {
        TorrentClientBridge.buildDispatchPayloadItems(context, enrichedForPlanning, compactMode = compactOverride)
    }
    val payloadMetrics = remember(plannedPayloadItems) {
        BatchDispatchPlanner.analyze(plannedPayloadItems)
    }
    val safeChunks = remember(plannedPayloadItems, chunkSizeOverride) {
        BatchDispatchPlanner.planChunks(
            items = plannedPayloadItems,
            maxItemsPerChunk = chunkSizeOverride,
            maxBytesPerChunk = BatchDispatchPlanner.MAX_INTENT_TEXT_BYTES
        )
    }
    val nextChunkIndex = remember(safeChunks, sentChunkIndices) {
        safeChunks.indexOfFirst { it.index !in sentChunkIndices }.takeIf { it >= 0 } ?: 0
    }

    // Smart default tab: 1DM / ADM / FDM / PikPak open on All-at-Once Batch tab
    LaunchedEffect(selectedAppPackage, effectiveItems.size) {
        if (effectiveItems.size > 1 && selectedApp?.isClipboardBatchDownloader == true) {
            selectedBatchTab = 1
        } else if (effectiveItems.size > 1 && selectedApp?.isClipboardBatchDownloader == false && selectedBatchTab == 1) {
            selectedBatchTab = 0
        }
    }

    var hasAutoCompacted by remember(items) { mutableStateOf(false) }
    // Auto-enable compact mode once per batch if payload is oversized to protect 1DM/Binder
    LaunchedEffect(relayItems, payloadMetrics.exceedsIntentSafeLimit) {
        if (!hasAutoCompacted && payloadMetrics.exceedsIntentSafeLimit && !compactOverride) {
            hasAutoCompacted = true
            compactOverride = true
        }
    }

    // Fixed ensureBatchPrepared: waits for active BatchTransferEngine to finish instead of returning partial results!
    val ensureBatchPrepared: suspend () -> PreparedTorrentBatch = {
        if (transferEngine.state.value.phase == BatchTransferPhase.RUNNING) {
            statusBanner = "Waiting for verification pool to finish…"
            transferEngine.state.first { it.phase != BatchTransferPhase.RUNNING }
        }
        val current = transferEngine.buildPreparedBatch()
        val missingCount = effectiveItems.indices.count { idx ->
            val item = effectiveItems[idx]
            val hasTorrent = !item.torrentUrl.isNullOrBlank()
            val hasResult = current.filesByIndex.containsKey(idx) || current.synthesizedMagnetsByIndex.containsKey(idx)
            hasTorrent && !hasResult
        }
        if (missingCount == 0 || !hasHttpTorrents || current.successCount >= effectiveItems.size) {
            current
        } else if (current.successCount > 0) {
            // Respect user's already-completed pool if some mirrors simply failed
            current
        } else {
            TorrentClientBridge.prepareAllTorrentsForBatch(
                context = context,
                items = effectiveItems,
                maxConcurrency = maxOf(brokerSettings.maxConcurrentRelays, 4)
            ) { done, count, currentTitle ->
                progressRatio = if (count > 0) done.toFloat() / count.toFloat() else 1f
                statusBanner = "Pre-fetching $done / $count: $currentTitle"
            }
        }
    }

    val resolveWithPrepared: (PreparedTorrentBatch) -> List<RelayDispatchItem> = { batch ->
        effectiveItems.mapIndexed { idx, item ->
            val mag = item.magnetUrl?.takeIf { it.isNotBlank() }
                ?: batch.synthesizedMagnetsByIndex[idx]
                ?: batch.synthesizedMagnetsByTitle[item.title]
            item.copy(magnetUrl = mag)
        }
    }

    // Automatically validate, deduplicate, and pre-fetch via BatchTransferEngine on modal open
    LaunchedEffect(relayItems) {
        if (relayItems.isNotEmpty()) {
            transferEngine.prepareBatch(
                context = context,
                batchTitle = batchTitle,
                rawItems = relayItems,
                maxConcurrency = maxOf(brokerSettings.maxConcurrentRelays, 4)
            )
        }
    }

    val dispatchChunk: (Int) -> Unit = { chunkIdx ->
        val chunk = safeChunks.getOrNull(chunkIdx)
        if (chunk != null) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val engineByIndex = transferState.items.associateBy { it.index }
            val chunkSourceIndices = chunk.sourceIndices.filter { it in effectiveItems.indices }
            val enrichedChunk = chunkSourceIndices.map { globalIdx ->
                val item = effectiveItems[globalIdx]
                val engineItem = engineByIndex[globalIdx]
                item.copy(magnetUrl = item.magnetUrl?.takeIf { it.isNotBlank() } ?: engineItem?.synthesizedMagnet)
            }
            val chunkTitle = if (safeChunks.size > 1) {
                "$batchTitle (${chunk.displayNumber}/${safeChunks.size})"
            } else batchTitle

            val outcome = if (is1dmSelected && !effectiveTargetPackage.isNullOrBlank()) {
                val res = TorrentClientBridge.dispatchBatchTo1dm(
                    context = context,
                    items = enrichedChunk,
                    targetPackage = effectiveTargetPackage,
                    batchTitle = chunkTitle,
                    compactMode = compactOverride
                )
                if (res.launched) DispatchOutcome.SentDirect(effectiveTargetPackage, res.itemCount, res.channel.name)
                else DispatchOutcome.CopiedFallback(res.itemCount, res.message)
            } else {
                ExternalLinkDispatcher.dispatchBatchLinks(
                    context = context,
                    items = enrichedChunk,
                    targetPackage = effectiveTargetPackage,
                    batchTitle = chunkTitle,
                    compactMode = compactOverride
                )
            }

            if (outcome is DispatchOutcome.SentDirect || outcome is DispatchOutcome.OpenedChooser) {
                sentChunkIndices = sentChunkIndices + chunkIdx
                transferEngine.markIndicesRelayed(chunkSourceIndices)
                val totalSent = (sentChunkIndices + chunkIdx).size
                if (totalSent >= safeChunks.size) {
                    onRelayed(selectedApp?.displayName ?: "External App", effectiveItems.size)
                }
            }
            statusBanner = when (outcome) {
                is DispatchOutcome.SentDirect ->
                    "Chunk ${chunk.displayNumber}/${safeChunks.size} (${chunk.rangeLabel}) → ${selectedApp?.displayName ?: outcome.targetName}"
                is DispatchOutcome.OpenedChooser ->
                    "Chunk ${chunk.displayNumber}/${safeChunks.size} opened in picker"
                is DispatchOutcome.CopiedFallback -> outcome.instruction
                is DispatchOutcome.ValidationFailed -> outcome.reason
                is DispatchOutcome.OpenedBrowser -> "Opened ${outcome.url}"
            }
        }
    }

    val dispatchOneItem: (index: Int, item: RelayDispatchItem, dismissOnSingleSuccess: Boolean) -> Boolean =
        dispatch@{ idx, item, dismissOnSingleSuccess ->
            val pkg = effectiveTargetPackage
            val app = selectedApp
            val engineItem = transferState.items.firstOrNull { it.index == idx }
            val cachedFile = engineItem?.cachedFile
            val effectiveMagnet = item.magnetUrl?.takeIf { it.isNotBlank() }
                ?: engineItem?.synthesizedMagnet
            val magnetAllowed = app == null || app.handlesMagnet

            // 1. Instant 0ms local cached .torrent file launch if supported
            if (cachedFile != null && cachedFile.exists() && (app == null || app.handlesTorrentFile)) {
                if (effectiveItems.size > 1 && autoRelayActive && autoNextOnReturn) {
                    waitingForExternalReturn = true
                }
                val ok = TorrentClientBridge.openTorrentFileInExternalApp(context, cachedFile, pkg)
                if (ok) {
                    transferEngine.markRelayed(idx)
                    AppActivityLogStore.getInstance(context).record(
                        ActivityCategory.RELAY,
                        item.title,
                        "Sent .torrent to ${app?.displayName ?: "External App"}"
                    )
                    val newSent = (relayedIndices + idx).size
                    statusBanner = "Relayed $newSent/${effectiveItems.size}: ${item.title}"
                    if (dismissOnSingleSuccess && effectiveItems.size == 1) {
                        onRelayed(app?.displayName ?: "External App", 1)
                        onDismiss()
                    } else if (newSent >= effectiveItems.size) {
                        autoRelayActive = false
                        waitingForExternalReturn = false
                        onRelayed(app?.displayName ?: "External App", effectiveItems.size)
                    }
                    return@dispatch true
                } else {
                    waitingForExternalReturn = false
                }
            }

            // 2. Instant magnet handoff via ExternalLinkDispatcher if available & supported
            if (!effectiveMagnet.isNullOrBlank() && magnetAllowed) {
                if (effectiveItems.size > 1 && autoRelayActive && autoNextOnReturn) {
                    waitingForExternalReturn = true
                }
                val outcome = ExternalLinkDispatcher.dispatchMagnetOrTorrent(
                    context = context,
                    rawUri = effectiveMagnet,
                    title = item.title,
                    targetPackage = pkg
                )
                val ok = outcome is DispatchOutcome.SentDirect || outcome is DispatchOutcome.OpenedChooser
                if (ok) {
                    transferEngine.markRelayed(idx)
                    val newSent = (relayedIndices + idx).size
                    statusBanner = "Relayed $newSent/${effectiveItems.size}: ${item.title}"
                    if (dismissOnSingleSuccess && effectiveItems.size == 1) {
                        onRelayed(app?.displayName ?: "External App", 1)
                        onDismiss()
                    } else if (newSent >= effectiveItems.size) {
                        autoRelayActive = false
                        waitingForExternalReturn = false
                        onRelayed(app?.displayName ?: "External App", effectiveItems.size)
                    }
                    return@dispatch true
                } else {
                    waitingForExternalReturn = false
                }
            }

            // 3. Verified HTTP .torrent fetch + foreground launch
            val tUrl = item.torrentUrl?.takeIf { it.isNotBlank() }
            if (tUrl != null) {
                isWorking = true
                progressRatio = 0.35f
                statusBanner = "Fetching & verifying .torrent: ${item.title}…"
                scope.launch {
                    if (effectiveItems.size > 1 && autoRelayActive && autoNextOnReturn) {
                        waitingForExternalReturn = true
                    }
                    val (ok, msg) = TorrentClientBridge.fetchVerifyAndOpenTorrent(
                        context = context,
                        torrentUrl = tUrl,
                        title = item.title,
                        targetPackage = pkg
                    )
                    isWorking = false
                    progressRatio = 1f
                    statusBanner = msg
                    if (ok) {
                        transferEngine.markRelayed(idx)
                        AppActivityLogStore.getInstance(context).record(
                            ActivityCategory.RELAY,
                            item.title,
                            "Sent verified .torrent to ${app?.displayName ?: "External App"}"
                        )
                        val newSent = (relayedIndices + idx).size
                        if (dismissOnSingleSuccess && effectiveItems.size == 1) {
                            onRelayed(app?.displayName ?: "External App", 1)
                            onDismiss()
                        } else if (newSent >= effectiveItems.size) {
                            autoRelayActive = false
                            waitingForExternalReturn = false
                            onRelayed(app?.displayName ?: "External App", effectiveItems.size)
                        }
                    } else {
                        waitingForExternalReturn = false
                    }
                }
                return@dispatch true
            }

            // 4. Universal system chooser fallback
            val launched = TorrentClientBridge.openSystemChooserForLink(
                context = context,
                magnetUri = effectiveMagnet,
                torrentUrl = null,
                title = item.title
            )
            if (launched) {
                transferEngine.markRelayed(idx)
                if (dismissOnSingleSuccess && effectiveItems.size == 1) {
                    onRelayed("System Picker", 1)
                    onDismiss()
                }
            } else {
                statusBanner = "${app?.displayName ?: "Selected app"} cannot open this link — copied."
            }
            launched
        }

    // Auto-Next on Return foreground relay (uses persisted delay)
    DisposableEffect(lifecycleOwner, autoRelayActive, autoNextOnReturn, effectiveItems, relayedIndices, brokerSettings.autoNextDelayMs) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && autoRelayActive && autoNextOnReturn && waitingForExternalReturn) {
                waitingForExternalReturn = false
                val nextIdx = effectiveItems.indices.firstOrNull { !relayedIndices.contains(it) }
                if (nextIdx == null) {
                    autoRelayActive = false
                    autoAdvanceWaiting = false
                    statusBanner = "All ${effectiveItems.size} releases relayed!"
                } else {
                    autoAdvanceJob?.cancel()
                    autoAdvanceWaiting = true
                    val delayMs = brokerSettings.autoNextDelayMs
                    statusBanner = "Returned — sending #${nextIdx + 1}/${effectiveItems.size}…"
                    autoAdvanceJob = scope.launch {
                        delay(delayMs)
                        autoAdvanceWaiting = false
                        if (autoRelayActive && autoNextOnReturn && !relayedIndices.contains(nextIdx)) {
                            dispatchOneItem(nextIdx, effectiveItems[nextIdx], false)
                        }
                    }
                }
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                autoAdvanceJob?.cancel()
                autoAdvanceWaiting = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            autoAdvanceJob?.cancel()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val nextPendingIdx = effectiveItems.indices.firstOrNull { !relayedIndices.contains(it) } ?: 0
    val supportsMultiTorrent = effectiveItems.size > 1 && hasHttpTorrents &&
        (selectedApp?.handlesMultiTorrent == true || selectedAppPackage == SYSTEM_PICKER_PACKAGE)

    val filteredQueueEntries = remember(transferState.items, queueFilter, queueSearchQuery) {
        val q = queueSearchQuery.trim()
        transferState.items.filter { entry ->
            val matchesFilter = when (queueFilter) {
                QueueFilter.ALL -> true
                QueueFilter.READY -> entry.status is BatchItemStatus.Verified || entry.status is BatchItemStatus.MagnetReady
                QueueFilter.FAILED -> entry.status is BatchItemStatus.Failed || entry.status is BatchItemStatus.Cancelled
                QueueFilter.SENT -> entry.relayed
                QueueFilter.PENDING -> !entry.relayed && !entry.status.isTerminal
            }
            val matchesQuery = q.isEmpty() || entry.item.title.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            autoAdvanceJob?.cancel()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = colors.background,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.border)
            )
        },
        modifier = modifier.fillMaxHeight(0.92f)
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // 1. Compact Hero Header
            item(key = "dispatch_header") {
                Surface(
                    color = colors.heroSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = if (colors.isDark) null else BorderStroke(1.dp, colors.primary.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val sizeText = BidiFormatter.isolateLtr(UiFormatters.formatBytes(payloadMetrics.utf8Bytes.toLong()))
                            Text(
                                text = "${relayItems.size} • $sizeText" + if (safeChunks.size > 1) " • ${safeChunks.size} chunks" else "",
                                color = colors.heroOnSurface.copy(alpha = 0.80f),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.4.sp
                            )
                            Text(
                                text = stringResource(R.string.relay_modal_title),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.heroOnSurface
                            )
                            Text(
                                text = batchTitle,
                                fontSize = 11.5.sp,
                                color = colors.heroOnSurface.copy(alpha = 0.80f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = {
                                autoAdvanceJob?.cancel()
                                onDismiss()
                            },
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colors.heroOnSurface.copy(alpha = 0.12f))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.heroOnSurface)
                        }
                    }
                }
            }

            // 2. Installed External Apps Row
            item(key = "dispatch_apps") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${stringResource(R.string.relay_target_header)} (${installedApps.size})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        if (effectiveTargetPackage != null) {
                            val isPinned = effectiveTargetPackage == brokerSettings.preferredClientPackage
                            Surface(
                                color = if (isPinned) colors.primarySubtle else colors.surfaceVariant,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, if (isPinned) colors.primary else colors.border),
                                modifier = Modifier.clickable {
                                    prefs.setPreferredClientPackage(if (isPinned) "" else effectiveTargetPackage)
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = null,
                                        tint = if (isPinned) colors.primary else colors.textSecondary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (isPinned) "Default" else "Pin",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isPinned) colors.primary else colors.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(installedApps, key = { it.packageName }) { app ->
                            val isSelected = selectedAppPackage == app.packageName
                            val appIconBitmap = remember(app.packageName) {
                                runCatching {
                                    context.packageManager
                                        .getApplicationIcon(app.packageName)
                                        .toBitmap(64, 64)
                                        .asImageBitmap()
                                }.getOrNull()
                            }
                            Surface(
                                color = if (isSelected) colors.primary else colors.surfaceVariant,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, if (isSelected) colors.primary else colors.border),
                                modifier = Modifier.clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    autoAdvanceJob?.cancel()
                                    autoRelayActive = false
                                    selectedAppPackage = app.packageName
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    if (appIconBitmap != null) {
                                        Image(
                                            bitmap = appIconBitmap,
                                            contentDescription = app.displayName,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.Download,
                                            contentDescription = null,
                                            tint = if (isSelected) colors.onPrimary else colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(7.dp))
                                    Column {
                                        Text(
                                            text = app.displayName,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) colors.onPrimary else colors.textPrimary
                                        )
                                        val capText = when {
                                            TorrentClientBridge.is1dmPackage(app.packageName) -> "1DM Batch API"
                                            app.isClipboardBatchDownloader -> "Batch + Clipboard"
                                            app.handlesMultiTorrent -> "Multi-.torrent"
                                            app.handlesMagnet && app.handlesTorrentFile -> "Auto-Relay Ready"
                                            app.handlesMagnet -> "Magnet Relay"
                                            else -> ".torrent Only"
                                        }
                                        Text(
                                            text = capText,
                                            fontSize = 9.sp,
                                            color = if (isSelected) colors.onPrimary.copy(alpha = 0.85f) else colors.primary
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "any_app_picker") {
                            val isSelected = selectedAppPackage == SYSTEM_PICKER_PACKAGE
                            Surface(
                                color = if (isSelected) colors.primary else colors.surfaceVariant,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, if (isSelected) colors.primary else colors.border),
                                modifier = Modifier.clickable {
                                    autoAdvanceJob?.cancel()
                                    autoRelayActive = false
                                    selectedAppPackage = SYSTEM_PICKER_PACKAGE
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Apps,
                                        contentDescription = null,
                                        tint = if (isSelected) colors.onPrimary else colors.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Column {
                                        Text(
                                            text = stringResource(R.string.relay_any_app),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) colors.onPrimary else colors.textPrimary
                                        )
                                        Text(
                                            text = stringResource(R.string.relay_system_picker),
                                            fontSize = 9.sp,
                                            color = if (isSelected) colors.onPrimary.copy(alpha = 0.85f) else colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. 1DM Remote Quick Controls Bar (Start All / Pause All)
            if (is1dmSelected && !effectiveTargetPackage.isNullOrBlank()) {
                item(key = "dispatch_1dm_remote") {
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.relay_1dm_controls_title),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    color = colors.success.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.clickable {
                                        TorrentClientBridge.trigger1dmStartAll(context, effectiveTargetPackage)
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = colors.success, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            text = stringResource(R.string.relay_1dm_start_all),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.success
                                        )
                                    }
                                }
                                Surface(
                                    color = colors.warning.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.clickable {
                                        TorrentClientBridge.trigger1dmPauseAll(context, effectiveTargetPackage)
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Icon(Icons.Default.Pause, contentDescription = null, tint = colors.warning, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            text = stringResource(R.string.relay_1dm_pause_all),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.warning
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Live Verification Telemetry Card
            if (transferState.items.isNotEmpty() && (transferState.items.size > 1 || transferState.phase == BatchTransferPhase.RUNNING || transferState.failedCount > 0)) {
                item(key = "dispatch_telemetry") {
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            when (transferState.phase) {
                                BatchTransferPhase.PAUSED -> colors.warning.copy(alpha = 0.65f)
                                BatchTransferPhase.CANCELLED -> colors.error.copy(alpha = 0.5f)
                                BatchTransferPhase.RUNNING -> colors.primary.copy(alpha = 0.55f)
                                else -> colors.border
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val pct = (transferState.progressFraction * 100f).toInt()
                                Text(
                                    text = when (transferState.phase) {
                                        BatchTransferPhase.RUNNING -> "Preparing Pool (${transferState.maxConcurrency}×) • $pct%"
                                        BatchTransferPhase.PAUSED -> "Paused • ${transferState.completedCount}/${transferState.totalCount}"
                                        BatchTransferPhase.CANCELLED -> "Cancelled • ${transferState.verifiedCount} ready"
                                        BatchTransferPhase.COMPLETED -> "Ready • ${transferState.verifiedCount}/${transferState.totalCount} verified"
                                        BatchTransferPhase.IDLE -> "Idle"
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                val speedLabel = if (transferState.phase == BatchTransferPhase.RUNNING && transferState.estimatedBytesPerSec > 0L) {
                                    BidiFormatter.isolateLtr("${UiFormatters.formatBytes(transferState.estimatedBytesPerSec)}/s")
                                } else if (transferState.bytesTransferred > 0L) {
                                    BidiFormatter.isolateLtr(UiFormatters.formatBytes(transferState.bytesTransferred))
                                } else ""
                                if (speedLabel.isNotBlank()) {
                                    Text(
                                        text = speedLabel,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primary
                                    )
                                }
                            }

                            LinearProgressIndicator(
                                progress = { transferState.progressFraction },
                                color = when (transferState.phase) {
                                    BatchTransferPhase.PAUSED -> colors.warning
                                    BatchTransferPhase.CANCELLED -> colors.error
                                    BatchTransferPhase.COMPLETED -> if (transferState.failedCount == 0) colors.success else colors.primary
                                    else -> colors.primary
                                },
                                trackColor = colors.surfaceVariant,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )

                            if (transferState.removedDuplicates > 0 || transferState.rejectedInvalid > 0) {
                                Text(
                                    text = buildString {
                                        if (transferState.removedDuplicates > 0) append("${transferState.removedDuplicates} duplicate(s) removed")
                                        if (transferState.removedDuplicates > 0 && transferState.rejectedInvalid > 0) append(" • ")
                                        if (transferState.rejectedInvalid > 0) append("${transferState.rejectedInvalid} invalid skipped")
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.warning
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (transferState.phase == BatchTransferPhase.RUNNING) {
                                    OutlinedButton(
                                        onClick = { transferEngine.pause() },
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.pause_action), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    OutlinedButton(
                                        onClick = { transferEngine.cancel() },
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.cancel_action), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                } else if (transferState.phase == BatchTransferPhase.PAUSED) {
                                    Button(
                                        onClick = { transferEngine.resume() },
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.resume_action), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { transferEngine.cancel() },
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.cancel_action), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                if (transferState.failedCount > 0 && transferState.phase != BatchTransferPhase.RUNNING) {
                                    OutlinedButton(
                                        onClick = { transferEngine.retryFailed(context) },
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, colors.primary),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, tint = colors.primary, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.relay_retry_failed, transferState.failedCount),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Mode Switcher (Direct Auto-Relay vs Safe Batch / 1DM)
            if (effectiveItems.size > 1) {
                item(key = "dispatch_tabs") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf(
                            0 to stringResource(R.string.relay_tab_direct),
                            1 to stringResource(R.string.relay_tab_batch)
                        ).forEach { (tabIdx, tabLabel) ->
                            val active = selectedBatchTab == tabIdx
                            Surface(
                                color = if (active) colors.primarySubtle else colors.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (active) colors.primary else colors.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedBatchTab = tabIdx }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = tabLabel,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) colors.primary else colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. Primary Action Section (Tab 0 Direct Auto-Relay vs Tab 1 Safe Chunked Batch / 1DM)
            item(key = "dispatch_actions") {
                if (effectiveItems.size == 1 || selectedBatchTab == 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (supportsMultiTorrent) {
                            val sendCount = torrentDispatchItems.size.coerceAtMost(BatchDispatchPlanner.MAX_MULTI_TORRENT_URIS)
                            Button(
                                enabled = !isWorking,
                                onClick = {
                                    isWorking = true
                                    statusBanner = "Sending $sendCount verified .torrents together…"
                                    scope.launch {
                                        val batch = ensureBatchPrepared()
                                        val launchedMulti = if (batch.contentUris.isNotEmpty()) {
                                            TorrentClientBridge.dispatchPreparedTorrentsToClient(
                                                context = context,
                                                uris = batch.contentUris,
                                                targetPackage = effectiveTargetPackage
                                            )
                                        } else false
                                        isWorking = false
                                        progressRatio = 1f
                                        if (launchedMulti) {
                                            transferEngine.markAllRelayed()
                                            AppActivityLogStore.getInstance(context).record(
                                                ActivityCategory.RELAY,
                                                batchTitle,
                                                "Sent $sendCount .torrent files to ${selectedApp?.displayName ?: "Multi-.torrent"}"
                                            )
                                            onRelayed(selectedApp?.displayName ?: "Multi-.torrent", sendCount)
                                            statusBanner = "Sent $sendCount/${effectiveItems.size} .torrent files!"
                                        } else {
                                            statusBanner = "Client rejected bundle — use Auto-Relay or .zip below."
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (torrentDispatchItems.size > BatchDispatchPlanner.MAX_MULTI_TORRENT_URIS) {
                                        "Send First $sendCount .torrents (Safe Cap)"
                                    } else {
                                        "Send All $sendCount .torrents Together"
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                        }

                        if (effectiveItems.size > 1) {
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, if (autoRelayActive) colors.primary else colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = colors.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = stringResource(R.string.relay_auto_next_return),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = stringResource(R.string.relay_auto_next_desc, selectedApp?.displayName ?: "app"),
                                                fontSize = 10.sp,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                    if (autoAdvanceWaiting) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    autoAdvanceJob?.cancel()
                                                    autoAdvanceWaiting = false
                                                    val skipIdx = effectiveItems.indices.firstOrNull { !relayedIndices.contains(it) }
                                                    if (skipIdx != null) {
                                                        transferEngine.markRelayed(skipIdx)
                                                        statusBanner = "Skipped #${skipIdx + 1}"
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.height(30.dp)
                                            ) { Text("Skip", fontSize = 10.5.sp) }
                                            OutlinedButton(
                                                onClick = {
                                                    autoAdvanceJob?.cancel()
                                                    autoRelayActive = false
                                                    autoAdvanceWaiting = false
                                                    waitingForExternalReturn = false
                                                    statusBanner = "Auto-relay paused at ${relayedIndices.size}/${effectiveItems.size}"
                                                },
                                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(13.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text(stringResource(R.string.pause_action), fontSize = 10.5.sp)
                                            }
                                        }
                                    } else {
                                        Switch(
                                            checked = autoNextOnReturn,
                                            onCheckedChange = {
                                                autoNextOnReturn = it
                                                if (!it) {
                                                    autoAdvanceJob?.cancel()
                                                    autoRelayActive = false
                                                }
                                            },
                                            colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                        )
                                    }
                                }
                            }
                        }

                        Button(
                            enabled = effectiveItems.isNotEmpty(),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (effectiveItems.size == 1) {
                                    dispatchOneItem(0, effectiveItems.first(), true)
                                } else if (relayedIndices.size < effectiveItems.size) {
                                    autoRelayActive = autoNextOnReturn
                                    dispatchOneItem(nextPendingIdx, effectiveItems[nextPendingIdx], false)
                                } else {
                                    statusBanner = "All ${effectiveItems.size} releases already relayed."
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (supportsMultiTorrent) colors.primarySubtle else colors.primary,
                                contentColor = if (supportsMultiTorrent) colors.primary else colors.onPrimary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    effectiveItems.size > 1 -> {
                                        val sentCount = relayedIndices.size
                                        if (sentCount >= effectiveItems.size) "All ${effectiveItems.size} Relayed ✓"
                                        else if (autoNextOnReturn) "Start Auto-Relay (${sentCount + 1}/${effectiveItems.size}) ⚡"
                                        else "Send Next (${sentCount + 1}/${effectiveItems.size})"
                                    }
                                    selectedApp != null -> "Open in ${selectedApp.displayName}"
                                    else -> "Choose App (System Picker)"
                                },
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    // TAB 1: Safe Chunked Batch Dispatch (1DM / 1DM+ / 1DM Lite / ADM / FDM / PikPak)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        // Warning banner when raw payload is huge
                        AnimatedVisibility(visible = payloadMetrics.exceedsIntentSafeLimit || payloadMetrics.recommendsTxtExport) {
                            Surface(
                                color = colors.warning.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = colors.warning, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.relay_payload_warning,
                                            UiFormatters.formatBytes(payloadMetrics.utf8Bytes.toLong())
                                        ),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }

                        // Compact Magnets + Chunk Size Card
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Compress, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = stringResource(R.string.relay_compact_magnets),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = stringResource(R.string.relay_compact_magnets_desc),
                                                fontSize = 9.5.sp,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = compactOverride,
                                        onCheckedChange = {
                                            compactOverride = it
                                            sentChunkIndices = emptySet()
                                            prefs.setCompactMagnetsForBatch(it)
                                        },
                                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = stringResource(R.string.relay_chunk_size_label),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textSecondary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        listOf(15, 25, 40, 0).forEach { cap ->
                                            val active = chunkSizeOverride == cap
                                            Surface(
                                                color = if (active) colors.primary else colors.surfaceVariant,
                                                shape = RoundedCornerShape(50),
                                                border = if (active) null else BorderStroke(1.dp, colors.border),
                                                modifier = Modifier.clickable {
                                                    chunkSizeOverride = cap
                                                    sentChunkIndices = emptySet()
                                                    prefs.setBatchChunkSize(cap)
                                                }
                                            ) {
                                                Text(
                                                    text = if (cap == 0) stringResource(R.string.relay_chunk_all) else "$cap",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (active) colors.onPrimary else colors.textPrimary,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Multi-chunk selector strip when batch exceeds safe single-intent size
                        if (safeChunks.size > 1) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(safeChunks, key = { "chunk_${it.index}" }) { chunk ->
                                    val done = chunk.index in sentChunkIndices
                                    val isNext = !done && chunk.index == nextChunkIndex
                                    Surface(
                                        color = when {
                                            done -> colors.success.copy(alpha = 0.16f)
                                            isNext -> colors.primarySubtle
                                            else -> colors.surfaceVariant
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            when {
                                                done -> colors.success.copy(alpha = 0.55f)
                                                isNext -> colors.primary
                                                else -> colors.border
                                            }
                                        ),
                                        modifier = Modifier.clickable { dispatchChunk(chunk.index) }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            if (done) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.success, modifier = Modifier.size(12.dp))
                                                Spacer(Modifier.width(4.dp))
                                            }
                                            Text(
                                                text = "#${chunk.displayNumber}: ${chunk.rangeLabel} (${UiFormatters.formatBytes(chunk.utf8Bytes.toLong())})",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = when {
                                                    done -> colors.success
                                                    isNext -> colors.primary
                                                    else -> colors.textPrimary
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Primary Batch / Chunk Send Button
                        Button(
                            enabled = !isWorking && effectiveItems.isNotEmpty(),
                            onClick = {
                                if (safeChunks.size > 1) {
                                    isWorking = true
                                    scope.launch {
                                        val needSynth = effectiveItems.any { it.magnetUrl.isNullOrBlank() && !it.torrentUrl.isNullOrBlank() }
                                        if (needSynth) ensureBatchPrepared()
                                        isWorking = false
                                        progressRatio = 1f
                                        dispatchChunk(nextChunkIndex)
                                    }
                                } else {
                                    isWorking = true
                                    statusBanner = "Validating & optimizing ${effectiveItems.size} links…"
                                    scope.launch {
                                        val needSynth = effectiveItems.any { it.magnetUrl.isNullOrBlank() && !it.torrentUrl.isNullOrBlank() }
                                        val enriched = if (needSynth) {
                                            resolveWithPrepared(ensureBatchPrepared())
                                        } else {
                                            resolveWithPrepared(transferEngine.buildPreparedBatch())
                                        }
                                        val outcome = ExternalLinkDispatcher.dispatchBatchLinks(
                                            context = context,
                                            items = enriched,
                                            targetPackage = effectiveTargetPackage,
                                            batchTitle = batchTitle,
                                            compactMode = compactOverride
                                        )
                                        isWorking = false
                                        progressRatio = 1f
                                        val relayedCount = when (outcome) {
                                            is DispatchOutcome.SentDirect -> outcome.count
                                            is DispatchOutcome.OpenedChooser -> outcome.count
                                            else -> 0
                                        }
                                        if (relayedCount > 0) {
                                            transferEngine.markAllRelayed()
                                            onRelayed(selectedApp?.displayName ?: "External App", relayedCount)
                                        }
                                        statusBanner = when (outcome) {
                                            is DispatchOutcome.SentDirect ->
                                                "Sent ${outcome.count} links → ${selectedApp?.displayName ?: outcome.targetName} (${outcome.channel})"
                                            is DispatchOutcome.OpenedChooser ->
                                                "Opened picker with ${outcome.count} links"
                                            is DispatchOutcome.CopiedFallback -> outcome.instruction
                                            is DispatchOutcome.ValidationFailed -> outcome.reason
                                            is DispatchOutcome.OpenedBrowser -> "Opened ${outcome.url}"
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            val targetLabel = selectedApp?.displayName ?: "App"
                            Text(
                                text = if (safeChunks.size > 1) {
                                    val chunk = safeChunks[nextChunkIndex]
                                    stringResource(R.string.relay_send_chunk_btn, chunk.displayNumber, safeChunks.size, chunk.rangeLabel)
                                } else {
                                    stringResource(R.string.relay_send_all_1dm, effectiveItems.size, targetLabel)
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Copy Chunk + Export Unlimited .txt
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (safeChunks.size > 1) {
                                OutlinedButton(
                                    onClick = {
                                        val chunk = safeChunks[nextChunkIndex]
                                        val text = chunk.items.joinToString("\n") { it.uri }
                                        TorrentClientBridge.copyToClipboardSafe(
                                            context = context,
                                            text = text,
                                            label = "NyaaFlow_Chunk_${chunk.displayNumber}",
                                            toastMessage = "Copied chunk ${chunk.displayNumber}/${safeChunks.size} (${chunk.rangeLabel})"
                                        )
                                        statusBanner = "Copied chunk ${chunk.displayNumber}/${safeChunks.size} — paste in ${selectedApp?.displayName ?: "app"}"
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(0.85f).height(44.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(stringResource(R.string.relay_copy_chunk_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                            OutlinedButton(
                                enabled = !isWorking,
                                onClick = {
                                    isWorking = true
                                    statusBanner = "Exporting clean .txt list…"
                                    scope.launch {
                                        val needSynth = effectiveItems.any { it.magnetUrl.isNullOrBlank() && !it.torrentUrl.isNullOrBlank() }
                                        val enriched = if (needSynth) {
                                            resolveWithPrepared(ensureBatchPrepared())
                                        } else {
                                            resolveWithPrepared(transferEngine.buildPreparedBatch())
                                        }
                                        val file = TorrentClientBridge.saveAndShareCleanBatchTextFile(
                                            context = context,
                                            batchTitle = batchTitle,
                                            items = enriched,
                                            targetPackage = effectiveTargetPackage,
                                            compactMode = compactOverride
                                        )
                                        isWorking = false
                                        progressRatio = 1f
                                        statusBanner = if (file != null) {
                                            "Exported ${file.name} (${enriched.size} links — 1 per line)"
                                        } else {
                                            "Failed exporting .txt list"
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1.15f).height(44.dp)
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.relay_export_txt_unlimited),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (hasHttpTorrents) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    enabled = !isWorking,
                                    onClick = {
                                        isWorking = true
                                        statusBanner = "Saving verified .torrents to Watch Folder…"
                                        scope.launch {
                                            val batch = ensureBatchPrepared()
                                            val saved = TorrentClientBridge.savePreparedTorrentsToDownloads(
                                                context = context,
                                                batch = batch,
                                                subFolderName = batchTitle.take(40)
                                            )
                                            isWorking = false
                                            progressRatio = 1f
                                            statusBanner = "Saved $saved verified .torrent file(s) to Downloads/NyaaFlow"
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Watch Folder", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    enabled = !isWorking,
                                    onClick = {
                                        isWorking = true
                                        statusBanner = "Packaging .zip torrent pack…"
                                        scope.launch {
                                            val batch = ensureBatchPrepared()
                                            val zip = TorrentClientBridge.exportBatchTorrentsAsZip(context, batch, batchTitle)
                                            isWorking = false
                                            progressRatio = 1f
                                            statusBanner = if (zip != null) "Shared ${zip.name}" else "No .torrents available to ZIP"
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Share .zip", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 7. Status Banner & Progress Bar
            if (isWorking || statusBanner != null) {
                item(key = "dispatch_status") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (isWorking) {
                            LinearProgressIndicator(
                                progress = { progressRatio.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = colors.primary,
                                trackColor = colors.surfaceVariant,
                                strokeCap = StrokeCap.Round
                            )
                        }
                        statusBanner?.let { msg ->
                            Text(
                                text = msg,
                                fontSize = 11.sp,
                                color = if (transferState.verifiedCount > 0 && !isWorking) colors.success else colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 8. Remote Server Relay (Aria2 / qBittorrent / Transmission) + Free Storage Preflight
            if (freeStorageBytes > 0L) {
                item(key = "dispatch_free_storage") {
                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(
                                com.aniflow.core.ui.R.string.relay_free_storage,
                                com.aniflow.core.ui.util.UiFormatters.formatBytes(freeStorageBytes)
                            ),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            if (hasAria2 || hasQbit || hasTransmission) {
                item(key = "dispatch_servers") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (hasAria2) {
                            OutlinedButton(
                                enabled = !isWorking,
                                onClick = {
                                    isWorking = true
                                    statusBanner = "Verifying & pushing ${items.size} items to Aria2…"
                                    scope.launch {
                                        val batch = if (hasHttpTorrents) ensureBatchPrepared() else null
                                        val res = RemoteServerRelay.pushToAria2(
                                            rpcUrl = brokerSettings.aria2RpcUrl,
                                            secret = brokerSettings.aria2RpcSecret,
                                            items = items,
                                            torrentPayloads = batch?.torrentBytesByUrl.orEmpty()
                                        )
                                        isWorking = false
                                        progressRatio = 1f
                                        statusBanner = if (res.isSuccess) {
                                            transferEngine.markAllRelayed()
                                            onRelayed("Aria2 Server", res.acceptedCount)
                                            "Aria2 accepted ${res.acceptedCount} item(s)"
                                        } else {
                                            "Aria2 error: ${res.errorMessage}"
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.success.copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = colors.success, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Aria2 RPC", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                            }
                        }
                        if (hasQbit) {
                            OutlinedButton(
                                enabled = !isWorking,
                                onClick = {
                                    isWorking = true
                                    statusBanner = "Verifying & pushing ${items.size} items to qBittorrent…"
                                    scope.launch {
                                        val batch = if (hasHttpTorrents) ensureBatchPrepared() else null
                                        val res = RemoteServerRelay.pushToQbittorrent(
                                            settings = brokerSettings,
                                            items = items,
                                            torrentPayloads = batch?.torrentBytesByUrl.orEmpty()
                                        )
                                        isWorking = false
                                        progressRatio = 1f
                                        statusBanner = if (res.isSuccess) {
                                            transferEngine.markAllRelayed()
                                            onRelayed("qBittorrent Server", res.acceptedCount)
                                            "qBittorrent queued ${res.acceptedCount} item(s)"
                                        } else {
                                            "qBittorrent error: ${res.errorMessage}"
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = colors.primary, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("qBittorrent", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                            }
                        }
                        if (hasTransmission) {
                            OutlinedButton(
                                enabled = !isWorking,
                                onClick = {
                                    isWorking = true
                                    statusBanner = "Pushing ${items.size} items to Transmission…"
                                    scope.launch {
                                        val res = RemoteServerRelay.pushToTransmission(
                                            settings = brokerSettings,
                                            items = items
                                        )
                                        isWorking = false
                                        progressRatio = 1f
                                        statusBanner = if (res.isSuccess) {
                                            transferEngine.markAllRelayed()
                                            onRelayed("Transmission Server", res.acceptedCount)
                                            "Transmission queued ${res.acceptedCount} item(s)"
                                        } else {
                                            "Transmission error: ${res.errorMessage}"
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = colors.warning, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Transmission", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // 9. Universal 4-Button Export Bar
            item(key = "dispatch_export_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val prepared = transferEngine.buildPreparedBatch()
                            val linksToCopy = effectiveItems.mapIndexed { idx, item ->
                                item.magnetUrl?.takeIf { it.isNotBlank() }
                                    ?: prepared.synthesizedMagnetsByIndex[idx]
                                    ?: prepared.synthesizedMagnetsByTitle[item.title]
                                    ?: item.preferredUri
                            }
                            TorrentClientBridge.copyBatchMagnets(context, linksToCopy, compactMode = compactOverride)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Copy", fontSize = 10.5.sp, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            val prepared = transferEngine.buildPreparedBatch()
                            val exportItems = effectiveItems.mapIndexed { idx, item ->
                                val best = item.magnetUrl?.takeIf { it.isNotBlank() }
                                    ?: prepared.synthesizedMagnetsByIndex[idx]
                                    ?: prepared.synthesizedMagnetsByTitle[item.title]
                                    ?: item.preferredUri
                                item.title to best
                            }
                            TorrentClientBridge.exportBatchMagnetsToTextFile(context, batchTitle, exportItems)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(".txt", fontSize = 10.5.sp, maxLines = 1)
                    }

                    if (hasHttpTorrents) {
                        OutlinedButton(
                            enabled = !isWorking,
                            onClick = {
                                isWorking = true
                                statusBanner = "Saving verified .torrents to Downloads/NyaaFlow…"
                                scope.launch {
                                    val batch = ensureBatchPrepared()
                                    val saved = TorrentClientBridge.savePreparedTorrentsToDownloads(
                                        context = context,
                                        batch = batch,
                                        subFolderName = batchTitle.take(40)
                                    )
                                    isWorking = false
                                    progressRatio = 1f
                                    statusBanner = "Saved $saved verified .torrent file(s) to Watch Folder"
                                }
                            },
                            modifier = Modifier.weight(1.05f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (transferState.verifiedCount > 0) Icons.Default.Verified else Icons.Default.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text("Save", fontSize = 10.5.sp, maxLines = 1)
                        }

                        OutlinedButton(
                            enabled = !isWorking,
                            onClick = {
                                isWorking = true
                                statusBanner = "Packaging verified .torrent files into .zip…"
                                scope.launch {
                                    val batch = ensureBatchPrepared()
                                    val zip = TorrentClientBridge.exportBatchTorrentsAsZip(context, batch, batchTitle)
                                    isWorking = false
                                    progressRatio = 1f
                                    statusBanner = if (zip != null) "Shared ${zip.name}" else "No .torrents available to ZIP"
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(".zip", fontSize = 10.5.sp, maxLines = 1)
                        }
                    }
                }
            }

            // 10. Queue Header + Status Filter Pills + Search (smooth LazyColumn for 100-500+ items!)
            if (effectiveItems.size > 1) {
                item(key = "dispatch_queue_controls") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.relay_individual_queue, relayedIndices.size, effectiveItems.size),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textSecondary
                            )
                            if (relayedIndices.isNotEmpty() || sentChunkIndices.isNotEmpty()) {
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.clickable {
                                        autoAdvanceJob?.cancel()
                                        autoRelayActive = false
                                        waitingForExternalReturn = false
                                        sentChunkIndices = emptySet()
                                        transferEngine.resetRelayed()
                                        statusBanner = "Queue reset — ready to re-send all ${effectiveItems.size}"
                                    }
                                ) {
                                    Text(
                                        text = stringResource(R.string.relay_queue_reset),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primary,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        val filterChips = listOf(
                            QueueFilter.ALL to "${stringResource(R.string.relay_filter_all)} (${transferState.items.size})",
                            QueueFilter.READY to "${stringResource(R.string.relay_filter_ready)} (${transferState.verifiedCount})",
                            QueueFilter.SENT to "${stringResource(R.string.relay_filter_sent)} (${relayedIndices.size})",
                            QueueFilter.FAILED to "${stringResource(R.string.relay_filter_failed)} (${transferState.failedCount})",
                            QueueFilter.PENDING to stringResource(R.string.relay_filter_pending)
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(filterChips, key = { it.first.name }) { (filter, label) ->
                                val active = queueFilter == filter
                                Surface(
                                    color = if (active) colors.primarySubtle else colors.surfaceVariant,
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, if (active) colors.primary else colors.border),
                                    modifier = Modifier.clickable { queueFilter = filter }
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) colors.primary else colors.textSecondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (transferState.items.size > 8) {
                            OutlinedTextField(
                                value = queueSearchQuery,
                                onValueChange = { queueSearchQuery = it },
                                placeholder = { Text(stringResource(R.string.relay_queue_search_hint), fontSize = 11.5.sp, color = colors.textMuted) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp)) },
                                trailingIcon = {
                                    if (queueSearchQuery.isNotEmpty()) {
                                        IconButton(onClick = { queueSearchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = colors.textMuted, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.primary,
                                    unfocusedBorderColor = colors.border,
                                    focusedContainerColor = colors.surface,
                                    unfocusedContainerColor = colors.surface
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                items(filteredQueueEntries, key = { it.id }) { entry ->
                    val idx = entry.index
                    val item = entry.item
                    val wasSent = entry.relayed
                    val isNext = !wasSent && idx == nextPendingIdx
                    val status = entry.status
                    val isFailed = status is BatchItemStatus.Failed || status is BatchItemStatus.Cancelled
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isNext) colors.primary.copy(alpha = 0.08f) else colors.surface)
                            .border(
                                width = if (isNext) 1.5.dp else 1.dp,
                                color = when {
                                    wasSent -> colors.success.copy(alpha = 0.55f)
                                    isFailed -> colors.error.copy(alpha = 0.6f)
                                    isNext -> colors.primary
                                    else -> colors.border
                                },
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${idx + 1}. ${item.title}",
                                fontSize = 11.sp,
                                fontWeight = if (isNext) FontWeight.Bold else FontWeight.Medium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val (tag, tagColor) = when (status) {
                                is BatchItemStatus.Verified ->
                                    "✓ Verified (${BidiFormatter.isolateLtr(UiFormatters.formatBytes(status.fileSizeBytes))} • ${status.filesInsideCount}f)" to colors.success
                                BatchItemStatus.MagnetReady -> "Magnet ready" to colors.primary
                                BatchItemStatus.Fetching -> "Fetching across mirrors…" to colors.primary
                                is BatchItemStatus.Retrying -> "Retry ${status.attempt}/${status.maxAttempts} (${status.delayMs}ms backoff)" to colors.warning
                                is BatchItemStatus.Failed -> "Failed: ${status.reason}" to colors.error
                                BatchItemStatus.Cancelled -> "Cancelled" to colors.textMuted
                                BatchItemStatus.Queued -> "Queued" to colors.textMuted
                            }
                            Text(
                                text = tag,
                                fontSize = 9.5.sp,
                                color = tagColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        if (isFailed) {
                            Surface(
                                color = colors.error.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable {
                                    transferEngine.retryItem(context, entry.id)
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.retry_action),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.error,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        Surface(
                            color = if (wasSent) colors.success.copy(alpha = 0.18f) else colors.primarySubtle,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable(enabled = !isWorking) {
                                autoRelayActive = autoNextOnReturn
                                dispatchOneItem(idx, item, false)
                            }
                        ) {
                            Text(
                                text = if (wasSent) "✓ Sent" else "Send",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (wasSent) colors.success else colors.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            item(key = "dispatch_bottom_spacer") {
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}
