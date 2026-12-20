package com.aniflow.feature.release

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.components.AniEmptyState
import com.aniflow.core.ui.components.TorrentClientDispatchModal
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppSemanticColors
import com.aniflow.core.ui.util.TorrentClientBridge

/**
 * Step 20 — Advanced Batch Release Controller.
 * Supports granular episode selection, multi-client dispatching (1DM, Flud, LibreTorrent),
 * direct .torrent saving, and magnet clipboard export.
 */
data class BatchEpisodeCoverageItem(
    val episodeNumber: Int,
    val isCovered: Boolean
)

data class BatchDetailUiState(
    val releaseId: String = "",
    val batchTitle: String = "",
    val size: String = "",
    val uploader: String? = null,
    val releaseGroup: String? = null,
    val seeders: Int = 0,
    val resolution: String? = null,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val subtitleSummary: String? = null,
    val isCoverageInferred: Boolean = false,
    val coveredEpisodes: List<BatchEpisodeCoverageItem> = emptyList(),
    val magnetUri: String? = null,
    val torrentUrl: String? = null
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchDetailScreen(
    uiState: BatchDetailUiState,
    onBackClick: () -> Unit,
    onDownloadBatchClick: (releaseId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AniFlowTheme.colors
    val cleanId = uiState.releaseId.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
    val effectiveMagnet = uiState.magnetUri
    val effectiveTorrentUrl = TorrentClientBridge.resolveTorrentUrlOrNull(context, uiState.torrentUrl)
        ?: cleanId.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            ?.let { TorrentClientBridge.buildTorrentUrlForId(context, it) }
        ?: ""
    val nyaaWebUrl = cleanId.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        ?.let { TorrentClientBridge.resolveActiveMirrorUrl(context, "/view/$it") }
        ?: TorrentClientBridge.resolveActiveMirrorUrl(context, "/")

    // Episode selection tracking
    val selectionMap = remember(uiState.coveredEpisodes) {
        val map = mutableStateMapOf<Int, Boolean>()
        uiState.coveredEpisodes.forEach { ep ->
            map[ep.episodeNumber] = ep.isCovered
        }
        map
    }

    val selectedEpisodesCount by remember {
        derivedStateOf { selectionMap.values.count { it } }
    }

    var showRangeDialog by remember { mutableStateOf(false) }
    var showClientDispatchModal by remember { mutableStateOf(false) }
    var rangeStart by remember { mutableStateOf("1") }
    var rangeEnd by remember { mutableStateOf("${uiState.coveredEpisodes.size.coerceAtLeast(1)}") }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Batch Release Details",
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        TorrentClientBridge.openWebPage(context, nyaaWebUrl)
                    }) {
                        Icon(
                            imageVector = Icons.Default.OpenInBrowser,
                            contentDescription = "Open on Nyaa",
                            tint = colors.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surface)
            )
        },
        bottomBar = {
            if (uiState.releaseId.isNotBlank()) {
                Surface(
                    color = colors.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Quick Action Buttons Row: External App + Save .torrent + Copy Magnet
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showClientDispatchModal = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("1DM / Torrent App", fontSize = 11.sp, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    TorrentClientBridge.downloadTorrentFileDirectly(
                                        context,
                                        effectiveTorrentUrl,
                                        uiState.batchTitle,
                                        openAfterDownload = false
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save .torrent", fontSize = 11.sp, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    if (!effectiveMagnet.isNullOrBlank()) {
                                        TorrentClientBridge.copyToClipboard(context, effectiveMagnet)
                                    } else {
                                        TorrentClientBridge.copyToClipboard(context, nyaaWebUrl, toastMessage = "Page URL copied")
                                    }
                                },
                                modifier = Modifier.weight(0.8f),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Magnet", fontSize = 11.sp)
                            }
                        }

                        // Main Actions: Relay Batch to External App + Stage Batch to Queue
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showClientDispatchModal = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primary,
                                    contentColor = colors.onPrimary
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(46.dp)
                            ) {
                                Text(
                                    text = "Relay Batch ($selectedEpisodesCount/${uiState.coveredEpisodes.size})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.onPrimary
                                )
                            }
                            Button(
                                onClick = { onDownloadBatchClick(uiState.releaseId) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primarySubtle,
                                    contentColor = colors.primary
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(46.dp)
                            ) {
                                Text(
                                    text = "Stage Queue",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (uiState.batchTitle.isBlank() && uiState.releaseId.isBlank()) {
            AniEmptyState(
                title = "Batch release not found",
                description = "The requested batch release metadata is not available.",
                icon = Icons.Default.FolderZip,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header Info Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Inventory2, contentDescription = null, tint = colors.primary)
                                Text(text = "Complete Season Batch", color = colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }

                            Text(
                                text = uiState.batchTitle,
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = uiState.size.ifBlank { "Unknown size" }, color = colors.textMuted, fontSize = 13.sp)
                                Text(text = "•", color = colors.textMuted, fontSize = 13.sp)
                                Text(text = "${uiState.seeders} seeders", color = AppSemanticColors.Success, fontSize = 13.sp)
                                if (uiState.uploader != null) {
                                    Text(text = "•", color = colors.textMuted, fontSize = 13.sp)
                                    Text(text = uiState.uploader, color = colors.textSecondary, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                // Granular Episode Selection & Matrix
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Select Episodes to Download",
                                    color = colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Text(
                                    text = "$selectedEpisodesCount / ${uiState.coveredEpisodes.size} selected",
                                    color = colors.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Quick selection chips (Select All, Deselect All, Range)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        uiState.coveredEpisodes.forEach { selectionMap[it.episodeNumber] = true }
                                    },
                                    shape = RoundedCornerShape(6.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Select All", fontSize = 11.sp)
                                }

                                OutlinedButton(
                                    onClick = {
                                        uiState.coveredEpisodes.forEach { selectionMap[it.episodeNumber] = false }
                                    },
                                    shape = RoundedCornerShape(6.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Deselect", fontSize = 11.sp)
                                }

                                OutlinedButton(
                                    onClick = { showRangeDialog = true },
                                    shape = RoundedCornerShape(6.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Range…", fontSize = 11.sp)
                                }
                            }

                            // Flow Row of Interactive Episode Chips
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                uiState.coveredEpisodes.forEach { ep ->
                                    val isSelected = selectionMap[ep.episodeNumber] == true
                                    Surface(
                                        color = if (isSelected) colors.primarySubtle else colors.surfaceVariant,
                                        shape = RoundedCornerShape(8.dp),
                                        border = androidx.compose.foundation.BorderStroke(
                                            1.dp,
                                            if (isSelected) colors.primary else colors.border
                                        ),
                                        modifier = Modifier.clickable {
                                            selectionMap[ep.episodeNumber] = !isSelected
                                        }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = colors.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            }
                                            Text(
                                                text = String.format("EP %02d", ep.episodeNumber),
                                                color = if (isSelected) colors.textPrimary else colors.textMuted,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Technical Metadata
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(text = "Release Specifications", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)

                            TechnicalRow("Resolution", uiState.resolution ?: "1080p")
                            TechnicalRow("Video Codec", uiState.videoCodec ?: "HEVC")
                            TechnicalRow("Audio", uiState.audioCodec ?: "AAC")
                            TechnicalRow("Subtitles", uiState.subtitleSummary ?: "Embedded")
                            TechnicalRow("Uploader", uiState.uploader ?: "Anonymous")
                            TechnicalRow("Release Group", uiState.releaseGroup ?: "None")
                        }
                    }
                }
            }
        }
    }

    if (showRangeDialog) {
        AlertDialog(
            onDismissRequest = { showRangeDialog = false },
            title = { Text("Select Episode Range", style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = colors.textPrimary) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = rangeStart,
                        onValueChange = { rangeStart = it },
                        label = { Text("From EP") },
                        modifier = Modifier.weight(1f)
                    )
                    Text("to", color = colors.textSecondary)
                    OutlinedTextField(
                        value = rangeEnd,
                        onValueChange = { rangeEnd = it },
                        label = { Text("To EP") },
                        modifier = Modifier.weight(1f)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val start = rangeStart.toIntOrNull() ?: 1
                        val end = rangeEnd.toIntOrNull() ?: uiState.coveredEpisodes.size
                        val range = minOf(start, end)..maxOf(start, end)
                        uiState.coveredEpisodes.forEach { ep ->
                            selectionMap[ep.episodeNumber] = ep.episodeNumber in range
                        }
                        showRangeDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary
                    )
                ) {
                    Text("Apply Range", fontWeight = FontWeight.Bold, color = colors.onPrimary)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showRangeDialog = false }) {
                    Text("Cancel")
                }
            },
            containerColor = colors.surfaceElevated
        )
    }

    if (showClientDispatchModal && uiState.releaseId.isNotBlank()) {
        val selectedEpisodes = uiState.coveredEpisodes.filter { selectionMap[it.episodeNumber] == true }
        val items = if (selectedEpisodes.isNotEmpty()) {
            selectedEpisodes.map { ep ->
                val epTitle = "${uiState.batchTitle} - EP ${String.format("%02d", ep.episodeNumber)}"
                val uri = effectiveMagnet ?: effectiveTorrentUrl
                epTitle to uri
            }
        } else {
            listOf(uiState.batchTitle to (effectiveMagnet ?: effectiveTorrentUrl))
        }
        TorrentClientDispatchModal(
            batchTitle = uiState.batchTitle,
            items = items,
            onDismiss = { showClientDispatchModal = false }
        )
    }
}

@Composable
private fun TechnicalRow(label: String, value: String) {
    val colors = AniFlowTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = colors.textMuted, fontSize = 13.sp)
        Text(text = value, color = colors.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
