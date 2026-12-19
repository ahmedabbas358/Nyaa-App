package com.aniflow.core.ui.components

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.PreparedTorrentBatch
import com.aniflow.core.ui.util.RelayDispatchItem
import com.aniflow.core.ui.util.RemoteServerRelay
import com.aniflow.core.ui.util.TorrentClientBridge
import kotlinx.coroutines.launch

/**
 * Advanced Multi-Download Broker & External Client Relay Modal.
 *
 * Engineered for reliable, zero-drop external transfer across Android 10–16:
 * - Parallel `.torrent` verification + SHA-256 disk cache (`prepareAllTorrentsForBatch`)
 * - Automatic bencode -> enriched magnet synthesis when `.torrent` files are pre-fetched
 * - Native `ACTION_SEND_MULTIPLE` bundle dispatch for compatible clients
 * - Smart clipboard + intent launch for batch managers (`1DM+`, `ADM`, `FDM`)
 * - 0ms Interactive Foreground Queue Stepper (`Flud`, `LibreTorrent`, `BiglyBT`, `μTorrent`)
 * - Verified `.torrent` / Magnet push to self-hosted `Aria2 JSON-RPC` & `qBittorrent WebUI`
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorrentClientDispatchModal(
    batchTitle: String,
    items: List<Pair<String, String>>, // title to (magnet or torrentUrl)
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    torrentFallbackItems: List<Pair<String, String>> = emptyList(), // optional explicit .torrent URLs
    onRelayed: (clientName: String, count: Int) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val prefs = remember { AppBrokerPreferences.getInstance(context) }
    val brokerSettings by prefs.state.collectAsState()
    val installedApps = remember(brokerSettings.preferredClientPackage) {
        TorrentClientBridge.getInstalledTorrentClients(context)
    }

    val relayItems = remember(items, torrentFallbackItems) {
        val fallbackMap = torrentFallbackItems.toMap()
        items.map { (title, uri) ->
            val clean = uri.trim()
            val isMagnet = clean.startsWith("magnet:?", ignoreCase = true)
            RelayDispatchItem(
                title = title,
                magnetUrl = if (isMagnet) clean else null,
                torrentUrl = fallbackMap[title] ?: if (!isMagnet) clean else null
            )
        }
    }

    var selectedAppPackage by remember(installedApps) {
        mutableStateOf(
            installedApps.firstOrNull { it.packageName == brokerSettings.preferredClientPackage }?.packageName
                ?: installedApps.firstOrNull()?.packageName
        )
    }
    var isWorking by remember { mutableStateOf(false) }
    var progressRatio by remember { mutableFloatStateOf(0f) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var preparedBatch by remember(items, torrentFallbackItems) {
        mutableStateOf<PreparedTorrentBatch?>(null)
    }
    val relayedIndices = remember(items) { mutableStateListOf<Int>() }
    val colors = AniFlowTheme.colors

    val torrentDispatchItems = remember(relayItems) {
        relayItems.mapNotNull { item ->
            item.torrentUrl?.takeIf { it.isNotBlank() }?.let { item.title to it }
        }
    }
    val hasHttpTorrents = torrentDispatchItems.isNotEmpty()
    val hasAria2 = brokerSettings.aria2RpcUrl.isNotBlank()
    val hasQbit = brokerSettings.qbittorrentUrl.isNotBlank()
    val selectedApp = installedApps.find { it.packageName == selectedAppPackage }

    val ensureBatchPrepared: suspend () -> PreparedTorrentBatch = {
        preparedBatch ?: TorrentClientBridge.prepareAllTorrentsForBatch(
            context = context,
            items = relayItems,
            maxConcurrency = brokerSettings.maxConcurrentRelays
        ) { done, count, currentTitle ->
            progressRatio = if (count > 0) done.toFloat() / count.toFloat() else 1f
            statusBanner = "Verifying $done / $count: $currentTitle"
        }.also { preparedBatch = it }
    }

    val dispatchOneItem: (index: Int, item: RelayDispatchItem, dismissOnSingleSuccess: Boolean) -> Unit =
        dispatch@{ idx, item, dismissOnSingleSuccess ->
            val pkg = selectedAppPackage
            val app = installedApps.find { it.packageName == pkg }
            val cachedFile = preparedBatch?.filesByTitle?.get(item.title)
            val effectiveMagnet = item.magnetUrl?.takeIf { it.isNotBlank() }
                ?: preparedBatch?.synthesizedMagnetsByTitle?.get(item.title)
            val magnetAllowed = app == null || app.handlesMagnet

            // 1. Instant 0ms local cached .torrent file launch if client handles files or prefers it
            if (cachedFile != null && cachedFile.exists() && (app == null || app.handlesTorrentFile)) {
                val ok = TorrentClientBridge.openTorrentFileInExternalApp(context, cachedFile, pkg)
                if (ok) {
                    if (!relayedIndices.contains(idx)) relayedIndices.add(idx)
                    statusBanner = "Relayed ${relayedIndices.size}/${relayItems.size}: ${item.title}"
                    if (dismissOnSingleSuccess && relayItems.size == 1) {
                        onRelayed(app?.displayName ?: "External Client", 1)
                        onDismiss()
                    } else if (relayedIndices.size == relayItems.size) {
                        onRelayed(app?.displayName ?: "External Client", relayItems.size)
                    }
                    return@dispatch
                }
            }

            // 2. Instant magnet handoff if available & supported
            if (!effectiveMagnet.isNullOrBlank() && magnetAllowed) {
                val ok = TorrentClientBridge.openMagnetInApp(context, effectiveMagnet, pkg, item.title)
                if (ok) {
                    if (!relayedIndices.contains(idx)) relayedIndices.add(idx)
                    statusBanner = "Relayed ${relayedIndices.size}/${relayItems.size}: ${item.title}"
                    if (dismissOnSingleSuccess && relayItems.size == 1) {
                        onRelayed(app?.displayName ?: "External Client", 1)
                        onDismiss()
                    } else if (relayedIndices.size == relayItems.size) {
                        onRelayed(app?.displayName ?: "External Client", relayItems.size)
                    }
                    return@dispatch
                }
            }

            // 3. Verified HTTP .torrent fetch + foreground launch
            val tUrl = item.torrentUrl?.takeIf { it.isNotBlank() }
            if (tUrl != null) {
                isWorking = true
                progressRatio = 0.35f
                statusBanner = "Fetching & verifying .torrent: ${item.title}…"
                scope.launch {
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
                        if (!relayedIndices.contains(idx)) relayedIndices.add(idx)
                        if (dismissOnSingleSuccess && relayItems.size == 1) {
                            onRelayed(app?.displayName ?: "External Client", 1)
                            onDismiss()
                        } else if (relayedIndices.size == relayItems.size) {
                            onRelayed(app?.displayName ?: "External Client", relayItems.size)
                        }
                    }
                }
                return@dispatch
            }

            // 4. System Chooser fallback
            val launched = TorrentClientBridge.openSystemChooserForLink(
                context = context,
                magnetUri = effectiveMagnet,
                torrentUrl = null,
                title = item.title
            )
            if (launched) {
                if (!relayedIndices.contains(idx)) relayedIndices.add(idx)
                if (dismissOnSingleSuccess && relayItems.size == 1) {
                    onRelayed("System Chooser", 1)
                    onDismiss()
                }
            } else {
                statusBanner = "${app?.displayName ?: "Selected app"} cannot open this link — copied to clipboard."
            }
        }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
        modifier = modifier.fillMaxHeight(0.90f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Bento Hero Header Card
            Surface(
                color = colors.heroSurface,
                shape = RoundedCornerShape(22.dp),
                border = if (colors.isDark) null else BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Surface(
                            color = colors.heroOnSurface,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.padding(bottom = 6.dp)
                        ) {
                            Text(
                                text = "${relayItems.size} RELEASE${if (relayItems.size != 1) "S" else ""} • HIGH-SPEED RELAY",
                                color = colors.heroSurface,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = "Multi-Download Broker",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.heroOnSurface
                        )
                        Text(
                            text = batchTitle,
                            fontSize = 12.sp,
                            color = colors.heroOnSurface.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.heroOnSurface.copy(alpha = 0.1f))
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.heroOnSurface)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Installed External Download Apps
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (installedApps.isNotEmpty()) "Target Downloader App" else "No external torrent app detected",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                if (selectedAppPackage != null) {
                    val isPinned = selectedAppPackage == brokerSettings.preferredClientPackage
                    Surface(
                        color = if (isPinned) colors.primarySubtle else colors.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, if (isPinned) colors.primary else colors.border),
                        modifier = Modifier.clickable {
                            prefs.setPreferredClientPackage(if (isPinned) "" else selectedAppPackage.orEmpty())
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = null,
                                tint = if (isPinned) colors.primary else colors.textSecondary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isPinned) "Pinned Default" else "Set Default",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isPinned) colors.primary else colors.textSecondary
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            if (installedApps.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(installedApps) { app ->
                        val isSelected = selectedAppPackage == app.packageName
                        Surface(
                            color = if (isSelected) colors.primary else colors.surfaceVariant,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) colors.primary else colors.border
                            ),
                            modifier = Modifier.clickable { selectedAppPackage = app.packageName }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.Download,
                                    contentDescription = null,
                                    tint = if (isSelected) colors.onPrimary else colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = app.displayName,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) colors.onPrimary else colors.textPrimary
                                    )
                                    val capText = when {
                                        app.isClipboardBatchDownloader -> "Batch + Clipboard"
                                        app.handlesMultiTorrent -> "Multi-.torrent"
                                        app.handlesMagnet && app.handlesTorrentFile -> "Magnet + .torrent"
                                        app.handlesMagnet -> "Magnet Queue"
                                        app.handlesTorrentFile -> ".torrent Only"
                                        else -> null
                                    }
                                    if (capText != null) {
                                        Text(
                                            text = capText,
                                            fontSize = 9.sp,
                                            color = if (isSelected) colors.onPrimary.copy(alpha = 0.85f) else colors.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Install 1DM+, LibreTorrent, Flud, or FDM to receive torrents directly — or copy, export, or push to Aria2/qBittorrent below.",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            val nextPendingIdx = relayItems.indices.firstOrNull { !relayedIndices.contains(it) } ?: 0
            val isBatchBundleMode = relayItems.size > 1 && hasHttpTorrents &&
                (selectedApp == null || selectedApp.handlesMultiTorrent)
            val isClipboardBatchMode = relayItems.size > 1 && selectedApp?.isClipboardBatchDownloader == true
            val isForegroundStepperMode = relayItems.size > 1 && !isBatchBundleMode && !isClipboardBatchMode

            // Preview Banner for Foreground Stepper Mode
            if (isForegroundStepperMode) {
                val allDone = relayedIndices.size >= relayItems.size
                val currentItem = relayItems[nextPendingIdx]
                val cachedReady = preparedBatch?.filesByTitle?.containsKey(currentItem.title) == true ||
                    !currentItem.magnetUrl.isNullOrBlank()
                Surface(
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (allDone) "ALL ${relayItems.size} RELEASES RELAYED" else "NEXT IN FOREGROUND QUEUE (${relayedIndices.size + 1}/${relayItems.size})",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (allDone) colors.success else colors.primary
                            )
                            Text(
                                text = currentItem.title,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (cachedReady) {
                            Surface(color = colors.success.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
                                Text(
                                    text = "0ms READY",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.success,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Primary Launch Button (Capability-Aware & Zero OS BAL silent drops)
            Button(
                enabled = !isWorking && relayItems.isNotEmpty(),
                onClick = {
                    when {
                        relayItems.size == 1 -> {
                            dispatchOneItem(0, relayItems.first(), true)
                        }
                        isBatchBundleMode -> {
                            isWorking = true
                            statusBanner = "Parallel verifying ${torrentDispatchItems.size} .torrent files…"
                            scope.launch {
                                val batch = ensureBatchPrepared()
                                val launchedMulti = if (batch.contentUris.isNotEmpty()) {
                                    TorrentClientBridge.dispatchPreparedTorrentsToClient(
                                        context = context,
                                        uris = batch.contentUris,
                                        targetPackage = selectedAppPackage
                                    )
                                } else {
                                    false
                                }
                                isWorking = false
                                progressRatio = 1f
                                if (launchedMulti) {
                                    for (i in relayItems.indices) {
                                        if (!relayedIndices.contains(i)) relayedIndices.add(i)
                                    }
                                    onRelayed(selectedApp?.displayName ?: "Verified .torrent Bundle", batch.contentUris.size)
                                    statusBanner = "Sent ${batch.contentUris.size}/${relayItems.size} verified .torrent files!"
                                } else {
                                    statusBanner = if (batch.contentUris.isNotEmpty()) {
                                        "${selectedApp?.displayName ?: "Client"} only accepts 1 file at a time — ${batch.contentUris.size} cached! Use 1-Tap Relay below."
                                    } else {
                                        "Could not fetch .torrent files — try Individual 1-Tap Relay below."
                                    }
                                }
                            }
                        }
                        isClipboardBatchMode -> {
                            isWorking = true
                            statusBanner = "Preparing ${relayItems.size} enriched links for ${selectedApp?.displayName}…"
                            scope.launch {
                                val needSynthesis = relayItems.any { it.magnetUrl.isNullOrBlank() && !it.torrentUrl.isNullOrBlank() }
                                val batch = if (needSynthesis) ensureBatchPrepared() else preparedBatch
                                val enrichedDispatch = relayItems.map { item ->
                                    val synth = batch?.synthesizedMagnetsByTitle?.get(item.title)
                                    item.copy(magnetUrl = item.magnetUrl ?: synth)
                                }
                                val sent = TorrentClientBridge.launchTargetAppClipboardBatch(
                                    context = context,
                                    items = enrichedDispatch,
                                    targetPackage = selectedAppPackage,
                                    batchTitle = batchTitle
                                )
                                isWorking = false
                                progressRatio = 1f
                                if (sent) {
                                    for (i in relayItems.indices) {
                                        if (!relayedIndices.contains(i)) relayedIndices.add(i)
                                    }
                                    onRelayed(selectedApp?.displayName ?: "Batch Client", relayItems.size)
                                    statusBanner = "Copied ${relayItems.size} enriched links & opened ${selectedApp?.displayName}."
                                } else {
                                    statusBanner = "Copied ${relayItems.size} enriched links — paste in ${selectedApp?.displayName} or tap Send below."
                                }
                            }
                        }
                        else -> {
                            // Foreground 1-Tap Stepper: 100% immune to Android 10–16 BAL drops
                            dispatchOneItem(nextPendingIdx, relayItems[nextPendingIdx], false)
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.Default.Launch, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        isForegroundStepperMode -> {
                            val sentCount = relayedIndices.size
                            if (sentCount >= relayItems.size) "All ${relayItems.size} Relayed ✓"
                            else "Send Next (${sentCount + 1} / ${relayItems.size}) ⚡"
                        }
                        isClipboardBatchMode && selectedApp != null -> "Send ${relayItems.size} Links to ${selectedApp.displayName}"
                        selectedApp != null && isBatchBundleMode -> "Send ${torrentDispatchItems.size} .torrents to ${selectedApp.displayName}"
                        selectedApp != null -> "Open in ${selectedApp.displayName}"
                        relayItems.size > 1 -> "Verify & Bundle ${relayItems.size} .torrents"
                        else -> "Open in Torrent Client"
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (relayItems.size == 1) {
                val single = relayItems.first()
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    enabled = !isWorking,
                    onClick = {
                        TorrentClientBridge.openSystemChooserForLink(
                            context = context,
                            magnetUri = single.magnetUrl,
                            torrentUrl = single.torrentUrl,
                            title = single.title
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Icon(Icons.Default.Launch, contentDescription = null, tint = colors.primary, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Choose Other App (System)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
            }

            // Secondary High-Speed Parallel Prefetch / Verified .torrent Bundle
            if (hasHttpTorrents) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    enabled = !isWorking,
                    onClick = {
                        isWorking = true
                        statusBanner = if (relayItems.size > 1) {
                            "Parallel caching & verifying ${torrentDispatchItems.size} .torrent files…"
                        } else {
                            "Downloading & verifying .torrent…"
                        }
                        scope.launch {
                            val batch = ensureBatchPrepared()
                            val launched = if (batch.contentUris.isNotEmpty()) {
                                TorrentClientBridge.dispatchPreparedTorrentsToClient(
                                    context = context,
                                    uris = batch.contentUris,
                                    targetPackage = selectedAppPackage
                                )
                            } else false
                            isWorking = false
                            progressRatio = 1f
                            if (launched) {
                                for (i in relayItems.indices) {
                                    if (!relayedIndices.contains(i)) relayedIndices.add(i)
                                }
                                onRelayed(selectedApp?.displayName ?: "Verified .torrent Bundle", batch.contentUris.size)
                                statusBanner = "Dispatched ${batch.contentUris.size}/${torrentDispatchItems.size} verified .torrent files!"
                            } else if (batch.contentUris.isNotEmpty()) {
                                statusBanner = "Cached ${batch.contentUris.size}/${torrentDispatchItems.size} .torrents locally (0ms ready for Send Next below!)"
                            } else {
                                statusBanner = "Failed to verify .torrent files — try switching Nyaa mirror in Home."
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Icon(
                        imageVector = if (preparedBatch != null) Icons.Default.Verified else Icons.Default.Bolt,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            preparedBatch != null && relayItems.size > 1 -> "Cached ${preparedBatch!!.successCount}/${relayItems.size} ✓ — Share .torrent Bundle"
                            relayItems.size > 1 -> "Pre-fetch & Send ${torrentDispatchItems.size} .torrents (0ms)"
                            else -> "Download Verified .torrent & Open"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Live Progress & Status Feedback
            AnimatedVisibility(visible = isWorking || statusBanner != null) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    if (isWorking) {
                        LinearProgressIndicator(
                            progress = { progressRatio.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = colors.primary,
                            trackColor = colors.surfaceVariant,
                            strokeCap = StrokeCap.Round
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    statusBanner?.let { msg ->
                        Text(
                            text = msg,
                            fontSize = 11.sp,
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Self-Hosted Remote Server Relay (Aria2 / qBittorrent) with verified .torrent payload upload
            if (hasAria2 || hasQbit) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasAria2) {
                        OutlinedButton(
                            enabled = !isWorking,
                            onClick = {
                                isWorking = true
                                statusBanner = "Sending ${items.size} items to Aria2 RPC…"
                                scope.launch {
                                    val payloads = preparedBatch?.torrentBytesByUrl.orEmpty()
                                    val res = RemoteServerRelay.pushToAria2(
                                        rpcUrl = brokerSettings.aria2RpcUrl,
                                        secret = brokerSettings.aria2RpcSecret,
                                        items = items,
                                        torrentPayloads = payloads
                                    )
                                    isWorking = false
                                    progressRatio = 1f
                                    statusBanner = if (res.isSuccess) {
                                        for (i in relayItems.indices) {
                                            if (!relayedIndices.contains(i)) relayedIndices.add(i)
                                        }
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
                                statusBanner = "Sending ${items.size} items to qBittorrent WebUI…"
                                scope.launch {
                                    val payloads = preparedBatch?.torrentBytesByUrl.orEmpty()
                                    val res = RemoteServerRelay.pushToQbittorrent(
                                        settings = brokerSettings,
                                        items = items,
                                        torrentPayloads = payloads
                                    )
                                    isWorking = false
                                    progressRatio = 1f
                                    statusBanner = if (res.isSuccess) {
                                        for (i in relayItems.indices) {
                                            if (!relayedIndices.contains(i)) relayedIndices.add(i)
                                        }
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
                }
                Spacer(Modifier.height(10.dp))
            }

            // Quick Utility Bar: Copy Magnets / Save Batch .txt / Save .torrents / Share
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val linksToCopy = relayItems.map { item ->
                            item.magnetUrl?.takeIf { it.isNotBlank() }
                                ?: preparedBatch?.synthesizedMagnetsByTitle?.get(item.title)
                                ?: item.preferredUri
                        }
                        TorrentClientBridge.copyBatchMagnets(context, linksToCopy)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy", fontSize = 11.sp)
                }

                OutlinedButton(
                    onClick = {
                        val exportItems = relayItems.map { item ->
                            val best = item.magnetUrl?.takeIf { it.isNotBlank() }
                                ?: preparedBatch?.synthesizedMagnetsByTitle?.get(item.title)
                                ?: item.preferredUri
                            item.title to best
                        }
                        TorrentClientBridge.exportBatchMagnetsToTextFile(context, batchTitle, exportItems)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save .txt", fontSize = 11.sp)
                }

                if (hasHttpTorrents) {
                    OutlinedButton(
                        onClick = {
                            TorrentClientBridge.batchDownloadTorrentFiles(
                                context = context,
                                items = torrentDispatchItems,
                                destinationSubFolder = batchTitle.take(40)
                            )
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(".torrent", fontSize = 11.sp)
                    }
                }

                OutlinedButton(
                    onClick = {
                        val sharePayload = relayItems.joinToString("\n") { item ->
                            item.magnetUrl?.takeIf { it.isNotBlank() }
                                ?: preparedBatch?.synthesizedMagnetsByTitle?.get(item.title)
                                ?: item.preferredUri
                        }
                        TorrentClientBridge.shareText(context, batchTitle, sharePayload)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share", fontSize = 11.sp)
                }
            }

            Spacer(Modifier.height(12.dp))

            if (relayItems.size > 1) {
                Text(
                    text = "Individual 1-Tap Relay (${relayedIndices.size}/${relayItems.size} sent)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(8.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    relayItems.forEachIndexed { idx, item ->
                        val wasSent = relayedIndices.contains(idx)
                        val isNext = !wasSent && idx == nextPendingIdx
                        val isCached = preparedBatch?.filesByTitle?.containsKey(item.title) == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        isNext -> colors.primary.copy(alpha = 0.08f)
                                        else -> colors.surface
                                    }
                                )
                                .border(
                                    width = if (isNext) 1.5.dp else 1.dp,
                                    color = when {
                                        wasSent -> colors.success.copy(alpha = 0.55f)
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
                                    text = item.title,
                                    fontSize = 11.sp,
                                    fontWeight = if (isNext) FontWeight.Bold else FontWeight.Medium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val tag = when {
                                    isCached -> "Verified .torrent ready (0ms)"
                                    !item.magnetUrl.isNullOrBlank() && !item.torrentUrl.isNullOrBlank() -> "Magnet + .torrent"
                                    !item.magnetUrl.isNullOrBlank() -> "Magnet link"
                                    else -> ".torrent link"
                                }
                                Text(
                                    text = tag,
                                    fontSize = 9.5.sp,
                                    color = if (isCached) colors.success else colors.textMuted
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = if (wasSent) colors.success.copy(alpha = 0.18f) else colors.primarySubtle,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable(enabled = !isWorking) {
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
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
