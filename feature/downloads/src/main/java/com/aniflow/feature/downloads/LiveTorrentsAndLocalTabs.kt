package com.aniflow.feature.downloads

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.common.torrent.RemoteFilePriority
import com.aniflow.core.common.torrent.RemoteServerType
import com.aniflow.core.common.torrent.RemoteTorrentFile
import com.aniflow.core.common.torrent.RemoteTorrentItem
import com.aniflow.core.common.torrent.RemoteTorrentStatus
import com.aniflow.core.common.torrent.TorrServeUrlBuilder
import com.aniflow.core.common.torrent.TorrentFileEpisodeMatcher
import com.aniflow.core.ui.R
import com.aniflow.core.ui.media.LocalMediaFile
import com.aniflow.core.ui.media.LocalMediaResolver
import com.aniflow.core.ui.settings.BrokerSettingsSnapshot
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.LocalBottomBarPadding
import com.aniflow.core.ui.util.RemoteServerRelay
import com.aniflow.core.ui.util.UiFormatters
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveTorrentsPanel(
    brokerSettings: BrokerSettingsSnapshot,
    onOpenSettings: () -> Unit,
    onPlayStreamUrl: (url: String, title: String, episodeNumber: Int, subtitleUri: String?) -> Unit,
    onBackToQueue: () -> Unit = {},
    onOpenPortal: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AniFlowTheme.colors
    val bottomDockPadding = LocalBottomBarPadding.current
    val isArabic = remember { Locale.getDefault().language == "ar" }

    val hasQbit = brokerSettings.qbittorrentUrl.isNotBlank()
    val hasAria2 = brokerSettings.aria2RpcUrl.isNotBlank()
    val hasTransmission = brokerSettings.transmissionUrl.isNotBlank()

    var torrents by remember { mutableStateOf<List<RemoteTorrentItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(hasQbit || hasAria2 || hasTransmission) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var inspectTarget by remember { mutableStateOf<RemoteTorrentItem?>(null) }
    var inspectFiles by remember { mutableStateOf<List<RemoteTorrentFile>>(emptyList()) }
    var filesLoading by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<RemoteTorrentItem?>(null) }

    val refreshNow: suspend (Boolean) -> Unit = { showSpinner ->
        if (!hasQbit && !hasAria2 && !hasTransmission) {
            isLoading = false
        } else {
            if (showSpinner) isLoading = true
            val merged = mutableListOf<RemoteTorrentItem>()
            var lastErr: String? = null
            if (hasQbit) {
                val qRes = RemoteServerRelay.fetchQbittorrentTorrents(brokerSettings)
                qRes.onSuccess { merged += it }.onFailure { lastErr = it.message }
            }
            if (hasAria2) {
                val aRes = RemoteServerRelay.fetchAria2Torrents(brokerSettings.aria2RpcUrl, brokerSettings.aria2RpcSecret)
                aRes.onSuccess { merged += it }.onFailure { lastErr = lastErr ?: it.message }
            }
            if (hasTransmission) {
                val tRes = RemoteServerRelay.fetchTransmissionTorrents(brokerSettings)
                tRes.onSuccess { merged += it }.onFailure { lastErr = lastErr ?: it.message }
            }
            torrents = merged
            errorMsg = if (merged.isEmpty()) lastErr else null
            isLoading = false
        }
    }

    LaunchedEffect(brokerSettings.qbittorrentUrl, brokerSettings.aria2RpcUrl, brokerSettings.aria2RpcSecret, brokerSettings.transmissionUrl) {
        if (!hasQbit && !hasAria2 && !hasTransmission) {
            isLoading = false
            return@LaunchedEffect
        }
        refreshNow(true)
        while (true) {
            delay(3500L)
            refreshNow(false)
        }
    }

    if (!hasQbit && !hasAria2 && !hasTransmission) {
        Box(contentAlignment = Alignment.Center, modifier = modifier.fillMaxSize().padding(24.dp)) {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(22.dp)
                ) {
                    Icon(Icons.Default.Verified, contentDescription = null, tint = colors.success, modifier = Modifier.size(34.dp))
                    Text(stringResource(R.string.live_torrents_direct_title), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                    Text(stringResource(R.string.live_torrents_unconfigured), fontSize = 12.sp, color = colors.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onBackToQueue,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.downloads_tab_relay_queue), fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1) }
                        OutlinedButton(
                            onClick = onOpenPortal,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.nav_portal), fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1) }
                    }
                    TextButton(onClick = onOpenSettings) {
                        Text(stringResource(R.string.live_torrents_optional_server), fontSize = 11.sp, color = colors.textMuted)
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(start = AppSpacing.md, end = AppSpacing.md, top = 8.dp, bottom = bottomDockPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "live_header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                val dlTotal = torrents.sumOf { it.downloadSpeedBps }
                val ulTotal = torrents.sumOf { it.uploadSpeedBps }
                Column {
                    Text(
                        "${torrents.size} torrent${if (torrents.size == 1) "" else "s"}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    Text(
                        "↓ ${UiFormatters.formatBytes(dlTotal)}/s • ↑ ${UiFormatters.formatBytes(ulTotal)}/s",
                        fontSize = 11.sp,
                        color = colors.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = { scope.launch { refreshNow(true) } }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.primary)
                }
            }
        }

        if (isLoading && torrents.isEmpty()) {
            item {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)) {
                    CircularProgressIndicator(color = colors.primary)
                }
            }
        } else if (errorMsg != null) {
            item {
                Surface(
                    color = colors.error.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(errorMsg.orEmpty(), color = colors.error, fontSize = 12.sp, modifier = Modifier.padding(14.dp))
                }
            }
        } else if (torrents.isEmpty()) {
            item {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.live_torrents_empty), color = colors.textMuted, fontSize = 12.5.sp, modifier = Modifier.padding(20.dp))
                }
            }
        } else {
            items(torrents, key = { "${it.serverType}_${it.id}" }) { item ->
                val isPaused = item.status == RemoteTorrentStatus.PAUSED
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, if (item.status == RemoteTorrentStatus.DOWNLOADING) colors.primary.copy(alpha = 0.5f) else colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Surface(color = colors.primarySubtle, shape = RoundedCornerShape(6.dp)) {
                                Text(item.serverType.label, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                            Text(
                                text = if (isArabic) item.status.labelAr else item.status.labelEn,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = when (item.status) {
                                    RemoteTorrentStatus.DOWNLOADING -> colors.primary
                                    RemoteTorrentStatus.COMPLETED, RemoteTorrentStatus.SEEDING -> colors.success
                                    RemoteTorrentStatus.ERROR -> colors.error
                                    else -> colors.textMuted
                                }
                            )
                        }
                        Text(item.name, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        LinearProgressIndicator(
                            progress = { item.progress },
                            color = if (item.progress >= 1f) colors.success else colors.primary,
                            trackColor = colors.surfaceVariant,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                        )
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "${(item.progress * 100).toInt()}% • ${UiFormatters.formatBytes(item.downloadedBytes)} / ${UiFormatters.formatBytes(item.sizeBytes)}",
                                fontSize = 10.sp,
                                color = colors.textSecondary
                            )
                            Text(
                                "↓ ${UiFormatters.formatBytes(item.downloadSpeedBps)}/s • S:${item.seeders} L:${item.leechers}",
                                fontSize = 10.sp,
                                color = colors.textMuted
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        when (item.serverType) {
                                            RemoteServerType.QBITTORRENT -> RemoteServerRelay.controlQbittorrentAction(brokerSettings, listOf(item.id), if (isPaused) "resume" else "pause")
                                            RemoteServerType.TRANSMISSION -> RemoteServerRelay.controlTransmissionAction(brokerSettings, item.id, if (isPaused) "torrent-start" else "torrent-stop")
                                            else -> RemoteServerRelay.controlAria2Action(
                                                brokerSettings.aria2RpcUrl, brokerSettings.aria2RpcSecret,
                                                if (isPaused) "aria2.unpause" else "aria2.pause", item.id
                                            )
                                        }
                                        delay(300L)
                                        refreshNow(false)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Icon(if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(if (isPaused) "Resume" else "Pause", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            if (item.serverType == RemoteServerType.QBITTORRENT) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            RemoteServerRelay.controlQbittorrentAction(brokerSettings, listOf(item.id), "toggleSequentialDownload")
                                            delay(250L)
                                            refreshNow(false)
                                            Toast.makeText(context, "Toggled Sequential Download", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text(
                                        stringResource(R.string.live_torrents_sequential) + if (item.isSequential) " ✓" else "",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (item.isSequential) colors.success else colors.textSecondary
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    inspectTarget = item
                                    filesLoading = true
                                    scope.launch {
                                        val res = if (item.serverType == RemoteServerType.QBITTORRENT) {
                                            RemoteServerRelay.fetchQbittorrentFiles(brokerSettings, item.id)
                                        } else {
                                            RemoteServerRelay.fetchAria2Files(brokerSettings.aria2RpcUrl, brokerSettings.aria2RpcSecret, item.id)
                                        }
                                        inspectFiles = res.getOrDefault(emptyList())
                                        filesLoading = false
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.height(30.dp)
                            ) { Text(stringResource(R.string.live_torrents_files), fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                            Spacer(Modifier.weight(1f))
                            if (item.serverType == RemoteServerType.QBITTORRENT) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            RemoteServerRelay.controlQbittorrentAction(brokerSettings, listOf(item.id), "recheck")
                                            refreshNow(false)
                                        }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) { Icon(Icons.Default.Verified, contentDescription = stringResource(R.string.live_torrents_recheck), tint = colors.textMuted, modifier = Modifier.size(16.dp)) }
                            }
                            IconButton(onClick = { deleteTarget = item }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.live_torrents_delete), tint = colors.error, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete confirm dialog
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.live_torrents_delete), color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(target.name, color = colors.textSecondary, fontSize = 12.sp) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        scope.launch {
                            when (target.serverType) {
                                RemoteServerType.QBITTORRENT -> RemoteServerRelay.deleteQbittorrentTorrent(brokerSettings, listOf(target.id), deleteFiles = false)
                                RemoteServerType.TRANSMISSION -> RemoteServerRelay.controlTransmissionAction(brokerSettings, target.id, "torrent-remove")
                                else -> RemoteServerRelay.controlAria2Action(brokerSettings.aria2RpcUrl, brokerSettings.aria2RpcSecret, "aria2.remove", target.id)
                            }
                            delay(250L)
                            refreshNow(false)
                        }
                    }
                ) { Text("Remove Only", color = colors.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                if (target.serverType == RemoteServerType.QBITTORRENT) {
                    TextButton(
                        onClick = {
                            deleteTarget = null
                            scope.launch {
                                RemoteServerRelay.deleteQbittorrentTorrent(brokerSettings, listOf(target.id), deleteFiles = true)
                                delay(250L)
                                refreshNow(false)
                            }
                        }
                    ) { Text("Delete + Files", color = colors.error, fontWeight = FontWeight.Bold) }
                } else {
                    TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
                }
            }
        )
    }

    // File Priority & Direct Stream Sheet
    inspectTarget?.let { torrent ->
        ModalBottomSheet(
            onDismissRequest = { inspectTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.background
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).navigationBarsPadding()
            ) {
                Text(torrent.name, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (filesLoading) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(100.dp)) {
                        CircularProgressIndicator(color = colors.primary)
                    }
                } else if (inspectFiles.isEmpty()) {
                    Text("No files available yet (fetching metadata).", color = colors.textMuted, fontSize = 12.sp)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                        items(inspectFiles, key = { it.index }) { f ->
                            val epNum = TorrentFileEpisodeMatcher.parseFilename(f.fileName).episodeNumber ?: 1
                            val streamUrl = if (f.isVideo && brokerSettings.remoteMediaBaseUrl.isNotBlank()) {
                                TorrServeUrlBuilder.buildHttpMediaUrl(brokerSettings.remoteMediaBaseUrl, f.path)
                            } else null
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(10.dp)) {
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                        Text(f.fileName, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Text("${(f.progress * 100).toInt()}%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                                    }
                                    LinearProgressIndicator(
                                        progress = { f.progress },
                                        color = if (f.progress >= 1f) colors.success else colors.primary,
                                        trackColor = colors.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                        if (torrent.serverType == RemoteServerType.QBITTORRENT) {
                                            listOf(RemoteFilePriority.SKIP, RemoteFilePriority.NORMAL, RemoteFilePriority.HIGH, RemoteFilePriority.MAXIMAL).forEach { prio ->
                                                val sel = f.priority == prio
                                                FilterChip(
                                                    selected = sel,
                                                    onClick = {
                                                        scope.launch {
                                                            RemoteServerRelay.setQbittorrentFilePriority(brokerSettings, torrent.id, listOf(f.index), prio)
                                                            inspectFiles = inspectFiles.map { if (it.index == f.index) it.copy(priority = prio) else it }
                                                        }
                                                    },
                                                    label = { Text(if (isArabic) prio.labelAr else prio.labelEn, fontSize = 9.5.sp) },
                                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary),
                                                    shape = RoundedCornerShape(50)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.weight(1f))
                                        if (streamUrl != null) {
                                            Button(
                                                onClick = {
                                                    inspectTarget = null
                                                    onPlayStreamUrl(streamUrl, f.fileName, epNum, null)
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = colors.success, contentColor = colors.onPrimary),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.height(28.dp)
                                            ) { Text(stringResource(R.string.live_torrents_play), fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
fun LocalFilesPanel(
    onPlayLocalVideo: (uri: String, title: String, episodeNumber: Int, subtitleUri: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AniFlowTheme.colors
    val bottomDockPadding = LocalBottomBarPadding.current

    var hasPermission by remember { mutableStateOf(LocalMediaResolver.hasVideoPermission(context)) }
    var files by remember { mutableStateOf<List<LocalMediaFile>>(emptyList()) }
    var isScanning by remember { mutableStateOf(true) }

    val scan: () -> Unit = {
        scope.launch {
            isScanning = true
            files = LocalMediaResolver.scanAllVideos(context)
            isScanning = false
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted || LocalMediaResolver.hasVideoPermission(context)
        scan()
    }

    LaunchedEffect(Unit) { scan() }

    LazyColumn(
        contentPadding = PaddingValues(start = AppSpacing.md, end = AppSpacing.md, top = 8.dp, bottom = bottomDockPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxSize()
    ) {
        if (!hasPermission) {
            item(key = "perm_card") {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = colors.primary)
                            Text(stringResource(R.string.local_files_permission_title), fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                        }
                        Text(stringResource(R.string.local_files_permission_desc), fontSize = 11.5.sp, color = colors.textSecondary)
                        Button(
                            onClick = {
                                val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    Manifest.permission.READ_MEDIA_VIDEO
                                } else {
                                    Manifest.permission.READ_EXTERNAL_STORAGE
                                }
                                permLauncher.launch(perm)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            shape = RoundedCornerShape(50)
                        ) { Text(stringResource(R.string.local_files_permission_title), fontWeight = FontWeight.Bold, fontSize = 11.5.sp) }
                    }
                }
            }
        }

        item(key = "local_hdr") {
            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("${files.size} video${if (files.size == 1) "" else "s"}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                TextButton(onClick = scan) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.local_files_rescan), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (isScanning) {
            item {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp)) {
                    CircularProgressIndicator(color = colors.primary)
                }
            }
        } else if (files.isEmpty()) {
            item {
                Surface(color = colors.surface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, colors.border), modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.local_files_empty), color = colors.textMuted, fontSize = 12.sp, modifier = Modifier.padding(20.dp))
                }
            }
        } else {
            items(files, key = { it.uriString }) { file ->
                val ep = file.parsed.episodeNumber ?: 1
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onPlayLocalVideo(file.uriString, file.parsed.cleanTitle.ifBlank { file.displayName }, ep, file.subtitleUriString)
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(Icons.Default.VideoFile, contentDescription = null, tint = colors.primary, modifier = Modifier.size(28.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(file.displayName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("EP ${ep.toString().padStart(2, '0')}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                                file.parsed.resolution?.let { Text(it, fontSize = 10.sp, color = colors.success, fontWeight = FontWeight.Bold) }
                                Text(UiFormatters.formatBytes(file.sizeBytes), fontSize = 10.sp, color = colors.textMuted)
                                if (file.subtitleUriString != null) {
                                    Icon(Icons.Default.Subtitles, contentDescription = "Subtitle attached", tint = colors.success, modifier = Modifier.size(13.dp))
                                }
                            }
                            val canonicalName = remember(file.displayName, file.parsed) {
                                val ext = file.displayName.substringAfterLast('.', "mkv")
                                com.aniflow.core.common.anime.CanonicalAnimeFilenameFormatter.formatCanonicalName(
                                    rawTitle = file.parsed.cleanTitle.ifBlank { file.displayName.substringBeforeLast('.') },
                                    seasonNumber = file.parsed.seasonNumber,
                                    episodeNumber = file.parsed.episodeNumber,
                                    extension = ext
                                )
                            }
                            if (!canonicalName.equals(file.displayName, ignoreCase = true)) {
                                Text(
                                    text = stringResource(R.string.local_canonical_hint, canonicalName),
                                    fontSize = 9.5.sp,
                                    color = colors.primary.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable {
                                        com.aniflow.core.ui.util.TorrentClientBridge.copyToClipboard(
                                            context = context,
                                            text = canonicalName,
                                            label = "Clean Filename",
                                            toastMessage = context.getString(R.string.local_canonical_copied)
                                        )
                                    }
                                )
                            }
                        }
                        Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = colors.primary, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}
