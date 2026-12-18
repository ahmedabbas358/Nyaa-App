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
import com.aniflow.core.ui.theme.AcidLime
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.InkOnAccent
import com.aniflow.core.ui.theme.SoftLavender
import com.aniflow.core.ui.theme.SuccessGreen
import com.aniflow.core.ui.theme.VibrantLavender
import com.aniflow.core.ui.util.RemoteServerRelay
import com.aniflow.core.ui.util.TorrentClientBridge
import kotlinx.coroutines.launch

/**
 * Advanced Multi-Download Broker & External Client Relay Modal.
 * Dispatches single releases or multi-episode Nyaa batches to:
 * - Installed Android clients (1DM/1DM+, ADM, FDM, LibreTorrent, Flud, BiglyBT, μTorrent, TorrSE)
 * - Verified multi-`.torrent` `ACTION_SEND_MULTIPLE` bundle
 * - Self-hosted Aria2 JSON-RPC & qBittorrent WebUI servers
 * - Batch enriched magnet `.txt` & clipboard export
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

    var selectedAppPackage by remember(installedApps) {
        mutableStateOf(
            installedApps.firstOrNull { it.packageName == brokerSettings.preferredClientPackage }?.packageName
                ?: installedApps.firstOrNull()?.packageName
        )
    }
    var isWorking by remember { mutableStateOf(false) }
    var progressRatio by remember { mutableFloatStateOf(0f) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    val relayedIndices = remember(items) { mutableStateListOf<Int>() }
    val colors = AniFlowTheme.colors
    val torrentDispatchItems = if (torrentFallbackItems.isNotEmpty()) torrentFallbackItems else items
    val hasHttpTorrents = torrentDispatchItems.any {
        it.second.startsWith("http", ignoreCase = true) || it.second.all(Char::isDigit)
    }
    val hasAria2 = brokerSettings.aria2RpcUrl.isNotBlank()
    val hasQbit = brokerSettings.qbittorrentUrl.isNotBlank()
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
        modifier = modifier.fillMaxHeight(0.88f)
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
                                text = "${items.size} RELEASE${if (items.size != 1) "S" else ""} • MULTI-RELAY",
                                color = colors.heroSurface,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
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
                            color = colors.heroOnSurface.copy(alpha = 0.78f),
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
                                        app.handlesMultiTorrent -> "Multi-.torrent"
                                        app.supportsMultiLinkImport && app.handlesMagnet -> "Magnet + Batch"
                                        app.handlesMagnet && app.handlesTorrentFile -> "Magnet + .torrent"
                                        app.handlesMagnet -> "Magnet"
                                        app.handlesTorrentFile -> ".torrent Only"
                                        else -> null
                                    }
                                    if (capText != null) {
                                        Text(
                                            text = capText,
                                            fontSize = 9.sp,
                                            color = if (isSelected) colors.onPrimary.copy(alpha = 0.8f) else colors.primary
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
                        text = "Install 1DM+, LibreTorrent, Flud, or FDM to receive torrents directly — or copy/export/push to Aria2/qBittorrent below.",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Primary Launch Button (Capability-Aware & Zero OS BAL silent drops)
            val selectedApp = installedApps.find { it.packageName == selectedAppPackage }
            val fallbackUrlMap = remember(torrentFallbackItems) { torrentFallbackItems.toMap() }
            val nextPendingIdx = items.indices.firstOrNull { !relayedIndices.contains(it) } ?: 0
            val useForegroundStepper = items.size > 1 &&
                !(hasHttpTorrents && (selectedApp == null || selectedApp.handlesMultiTorrent)) &&
                !(selectedApp?.supportsMultiLinkImport == true)

            Button(
                enabled = !isWorking && items.isNotEmpty(),
                onClick = {
                    if (items.size == 1) {
                        val (title, uri) = items.first()
                        val isMagnet = uri.startsWith("magnet:?", ignoreCase = true)
                        val explicitTorrent = fallbackUrlMap[title]
                            ?: if (!isMagnet) uri else null
                        val magnetAllowed = selectedApp == null || selectedApp.handlesMagnet

                        if (isMagnet && magnetAllowed) {
                            val launched = TorrentClientBridge.openMagnetInApp(
                                context = context,
                                magnetUri = uri,
                                targetPackage = selectedAppPackage,
                                title = title
                            )
                            if (launched) {
                                if (!relayedIndices.contains(0)) relayedIndices.add(0)
                                onRelayed(selectedApp?.displayName ?: "External Client", 1)
                                onDismiss()
                            } else {
                                statusBanner = "Client could not open magnet — try Choose Other App or .torrent below."
                            }
                        } else if (explicitTorrent != null) {
                            isWorking = true
                            progressRatio = 0.35f
                            statusBanner = "Downloading & verifying .torrent for ${selectedApp?.displayName ?: "client"}…"
                            scope.launch {
                                val (ok, msg) = TorrentClientBridge.fetchVerifyAndOpenTorrent(
                                    context = context,
                                    torrentUrl = explicitTorrent,
                                    title = title,
                                    targetPackage = selectedAppPackage
                                )
                                isWorking = false
                                progressRatio = 1f
                                statusBanner = msg
                                if (ok) {
                                    if (!relayedIndices.contains(0)) relayedIndices.add(0)
                                    onRelayed(selectedApp?.displayName ?: "External Client", 1)
                                    onDismiss()
                                }
                            }
                        } else {
                            val launched = TorrentClientBridge.openSystemChooserForLink(
                                context = context,
                                magnetUri = if (isMagnet) uri else null,
                                torrentUrl = null,
                                title = title
                            )
                            if (launched) {
                                if (!relayedIndices.contains(0)) relayedIndices.add(0)
                                onRelayed("System Chooser", 1)
                                onDismiss()
                            } else {
                                statusBanner = "${selectedApp?.displayName ?: "App"} requires a .torrent URL — copied magnet to clipboard."
                            }
                        }
                    } else if (hasHttpTorrents && (selectedApp == null || selectedApp.handlesMultiTorrent)) {
                        isWorking = true
                        statusBanner = "Fetching & verifying ${torrentDispatchItems.size} .torrent files…"
                        scope.launch {
                            val (relayed, total) = TorrentClientBridge.dispatchBatchViaTorrentFiles(
                                context = context,
                                items = torrentDispatchItems,
                                targetPackage = selectedAppPackage
                            ) { done, count, currentTitle ->
                                progressRatio = if (count > 0) done.toFloat() / count.toFloat() else 1f
                                statusBanner = "Preparing $done / $count: $currentTitle"
                            }
                            isWorking = false
                            if (relayed > 0) {
                                for (i in items.indices) {
                                    if (!relayedIndices.contains(i)) relayedIndices.add(i)
                                }
                                onRelayed(selectedApp?.displayName ?: "Verified .torrent Bundle", relayed)
                                statusBanner = "Dispatched $relayed / $total verified .torrent files!"
                            } else {
                                statusBanner = "Could not fetch .torrent files — try Individual 1-Tap Relay below."
                            }
                        }
                    } else if (selectedApp?.supportsMultiLinkImport == true) {
                        val sent = TorrentClientBridge.dispatchBatchTextToDownloader(
                            context = context,
                            items = items,
                            targetPackage = selectedAppPackage,
                            batchTitle = batchTitle
                        )
                        if (sent) {
                            for (i in items.indices) {
                                if (!relayedIndices.contains(i)) relayedIndices.add(i)
                            }
                            onRelayed(selectedApp.displayName, items.size)
                            statusBanner = "Sent ${items.size} enriched links to ${selectedApp.displayName} (copied to clipboard)."
                        } else {
                            statusBanner = "Copied ${items.size} enriched links — use Individual 1-Tap Relay below."
                        }
                    } else {
                        // Foreground 1-Tap Stepper: 100% immune to Android 10-16 background launch drops
                        val (epTitle, epUri) = items[nextPendingIdx]
                        val ok = if (epUri.startsWith("magnet:", ignoreCase = true)) {
                            TorrentClientBridge.openMagnetInApp(context, epUri, selectedAppPackage, epTitle)
                        } else {
                            TorrentClientBridge.openInExternalTorrentClient(
                                context = context,
                                magnetUri = null,
                                torrentUrl = epUri,
                                targetPackage = selectedAppPackage,
                                title = epTitle
                            )
                        }
                        if (ok) {
                            if (!relayedIndices.contains(nextPendingIdx)) relayedIndices.add(nextPendingIdx)
                            statusBanner = "Relayed ${relayedIndices.size}/${items.size}: $epTitle"
                            if (relayedIndices.size == items.size) {
                                onRelayed(selectedApp?.displayName ?: "External Client", items.size)
                            }
                        } else {
                            statusBanner = "Tap Choose Other App or use Send buttons below."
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
                        useForegroundStepper -> {
                            val sentCount = relayedIndices.size
                            if (sentCount >= items.size) "All ${items.size} Relayed ✓"
                            else "Send Next (${sentCount + 1} / ${items.size})"
                        }
                        selectedApp != null && items.size > 1 && hasHttpTorrents -> "Send ${torrentDispatchItems.size} .torrents to ${selectedApp.displayName}"
                        selectedApp != null && items.size > 1 -> "Send ${items.size} Links to ${selectedApp.displayName}"
                        selectedApp != null -> "Open in ${selectedApp.displayName}"
                        items.size > 1 -> "Relay All ${items.size} Releases"
                        else -> "Open in Torrent Client"
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (items.size == 1) {
                val (singleTitle, singleUri) = items.first()
                val singleFallback = fallbackUrlMap[singleTitle]
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    enabled = !isWorking,
                    onClick = {
                        TorrentClientBridge.openSystemChooserForLink(
                            context = context,
                            magnetUri = if (singleUri.startsWith("magnet:", ignoreCase = true)) singleUri else null,
                            torrentUrl = singleFallback ?: if (!singleUri.startsWith("magnet:", ignoreCase = true)) singleUri else null,
                            title = singleTitle
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Icon(Icons.Default.Launch, contentDescription = null, tint = SoftLavender, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Choose Other App (System)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
            }

            // Secondary Multi-.torrent File Relay (verified bencode + ACTION_SEND_MULTIPLE)
            if (hasHttpTorrents) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    enabled = !isWorking,
                    onClick = {
                        isWorking = true
                        statusBanner = "Verifying ${torrentDispatchItems.size} .torrent files…"
                        scope.launch {
                            val (relayed, total) = TorrentClientBridge.dispatchBatchViaTorrentFiles(
                                context = context,
                                items = torrentDispatchItems,
                                targetPackage = selectedAppPackage
                            ) { done, count, currentTitle ->
                                progressRatio = if (count > 0) done.toFloat() / count.toFloat() else 1f
                                statusBanner = "Verifying $done / $count: $currentTitle"
                            }
                            onRelayed("Verified .torrent Bundle", relayed)
                            statusBanner = "Dispatched $relayed / $total verified .torrent files"
                            isWorking = false
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SoftLavender.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Icon(Icons.Default.Verified, contentDescription = null, tint = SoftLavender, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (items.size > 1) "Verify & Send ${torrentDispatchItems.size} .torrent Files" else "Download Verified .torrent & Open",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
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

            // Self-Hosted Remote Server Relay (Aria2 / qBittorrent)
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
                                    val res = RemoteServerRelay.pushToAria2(
                                        rpcUrl = brokerSettings.aria2RpcUrl,
                                        secret = brokerSettings.aria2RpcSecret,
                                        items = items
                                    )
                                    isWorking = false
                                    statusBanner = if (res.isSuccess) {
                                        onRelayed("Aria2 Server", res.acceptedCount)
                                        "Aria2 accepted ${res.acceptedCount} item(s)"
                                    } else {
                                        "Aria2 error: ${res.errorMessage}"
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(15.dp))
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
                                    val res = RemoteServerRelay.pushToQbittorrent(brokerSettings, items)
                                    isWorking = false
                                    statusBanner = if (res.isSuccess) {
                                        onRelayed("qBittorrent Server", res.acceptedCount)
                                        "qBittorrent queued ${res.acceptedCount} item(s)"
                                    } else {
                                        "qBittorrent error: ${res.errorMessage}"
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, VibrantLavender.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, tint = VibrantLavender, modifier = Modifier.size(15.dp))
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
                        TorrentClientBridge.copyBatchMagnets(context, items.map { it.second })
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
                        TorrentClientBridge.exportBatchMagnetsToTextFile(context, batchTitle, items)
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
                        TorrentClientBridge.shareText(context, batchTitle, items.joinToString("\n") { it.second })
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

            if (items.size > 1) {
                Text(
                    text = "Individual 1-Tap Relay (${items.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(8.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items.forEachIndexed { idx, (epTitle, epUri) ->
                        val wasSent = relayedIndices.contains(idx)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surface)
                                .border(1.dp, if (wasSent) SuccessGreen.copy(alpha = 0.55f) else colors.border, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = epTitle,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = if (wasSent) SuccessGreen.copy(alpha = 0.18f) else colors.primarySubtle,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable {
                                    val launched = if (epUri.startsWith("magnet:", ignoreCase = true)) {
                                        TorrentClientBridge.openMagnetInApp(
                                            context = context,
                                            magnetUri = epUri,
                                            targetPackage = selectedAppPackage,
                                            title = epTitle
                                        )
                                    } else {
                                        TorrentClientBridge.openInExternalTorrentClient(
                                            context = context,
                                            magnetUri = null,
                                            torrentUrl = epUri,
                                            targetPackage = selectedAppPackage,
                                            title = epTitle
                                        )
                                    }
                                    if (launched && !relayedIndices.contains(idx)) {
                                        relayedIndices.add(idx)
                                    }
                                }
                            ) {
                                Text(
                                    text = if (wasSent) "✓ Sent" else "Send",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (wasSent) SuccessGreen else colors.primary,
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
