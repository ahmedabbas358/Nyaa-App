package com.aniflow.feature.downloads.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.aniflow.core.ui.components.AnimePosterImage
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppSemanticColors
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.theme.ErrorRose
import com.aniflow.core.ui.theme.SuccessGreen
import com.aniflow.core.ui.util.TorrentClientBridge
import com.aniflow.feature.downloads.model.DownloadPriorityUi
import com.aniflow.feature.downloads.model.DownloadStateUi
import com.aniflow.feature.downloads.model.DownloadTaskUiModel

/**
 * DownloadTaskCard — Multi-Download Relay Broker Item Card.
 * Honest Staged / Relayed states with instant 1-tap Relay, Save .torrent, Copy Magnet, and Delete.
 */
@Composable
fun DownloadTaskCard(
    task: DownloadTaskUiModel,
    isSelectionMode: Boolean = false,
    onClick: () -> Unit,
    onToggleSelect: (Boolean) -> Unit = {},
    onRelay: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onPause: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onResume: () -> Unit = {},
    onCancel: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onRetry: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onOpen: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onOpenFolder: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onMoveUp: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onMoveDown: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onChangePriority: (DownloadPriorityUi) -> Unit = {},
    onRemoveHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AniFlowTheme.colors
    var showOverflowMenu by remember { mutableStateOf(false) }

    val isRelayed = task.state == DownloadStateUi.Completed
    val isFailed = task.state == DownloadStateUi.Failed
    val statusLabel = when {
        isRelayed -> "RELAYED"
        isFailed -> "FAILED"
        else -> "STAGED"
    }
    val statusColor = when {
        isRelayed -> colors.success
        isFailed -> colors.error
        else -> colors.primary
    }

    val torrentUrl = remember(task.torrentUrl, task.sourceUrlOrMagnet, context) {
        TorrentClientBridge.resolveTorrentUrlOrNull(context, task.torrentUrl ?: task.sourceUrlOrMagnet)
    }
    val primaryLink = task.sourceUrlOrMagnet ?: torrentUrl
    val accessibilityDesc = "${task.title}, $statusLabel"

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics { contentDescription = accessibilityDesc },
        colors = CardDefaults.cardColors(
            containerColor = if (task.isSelectedForBulk) colors.primary.copy(alpha = 0.08f) else colors.surface
        ),
        shape = RoundedCornerShape(22.dp),
        border = androidx.compose.foundation.BorderStroke(
            if (task.isSelectedForBulk) 1.5.dp else 1.dp,
            if (task.isSelectedForBulk) colors.primary else colors.border
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Checkbox(
                        checked = task.isSelectedForBulk,
                        onCheckedChange = onToggleSelect,
                        colors = CheckboxDefaults.colors(
                            checkedColor = colors.primary,
                            checkmarkColor = colors.onPrimary,
                            uncheckedColor = colors.textMuted
                        ),
                        modifier = Modifier
                            .size(24.dp)
                            .padding(end = 4.dp)
                    )
                    Spacer(Modifier.width(6.dp))

                    Surface(
                        color = statusColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        border = androidx.compose.foundation.BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    isRelayed -> Icons.Default.CheckCircle
                                    isFailed -> Icons.Default.ErrorOutline
                                    else -> Icons.Default.Schedule
                                },
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = statusLabel,
                                color = statusColor,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = task.animeTitle,
                        fontSize = 11.sp,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Box {
                    IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More Actions", tint = colors.textMuted)
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        modifier = Modifier.background(colors.surfaceElevated)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Inspect Details") },
                            onClick = {
                                showOverflowMenu = false
                                onClick()
                            }
                        )
                        if (primaryLink != null) {
                            DropdownMenuItem(
                                text = { Text("Send to External Client") },
                                onClick = {
                                    showOverflowMenu = false
                                    onRelay()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Copy Link / Magnet") },
                                onClick = {
                                    showOverflowMenu = false
                                    TorrentClientBridge.copyToClipboard(context, primaryLink, label = task.title, toastMessage = "Copied link")
                                }
                            )
                        }
                        if (torrentUrl != null) {
                            DropdownMenuItem(
                                text = { Text("Save .torrent File") },
                                onClick = {
                                    showOverflowMenu = false
                                    TorrentClientBridge.downloadTorrentFileDirectly(context, torrentUrl, task.title)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Remove from Queue", color = AppSemanticColors.Error) },
                            onClick = {
                                showOverflowMenu = false
                                if (isRelayed) onRemoveHistory() else onCancel()
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                AnimePosterImage(
                    rawTitle = task.animeTitle.ifBlank { task.title },
                    cornerRadius = 10.dp,
                    showScoreBadge = false,
                    modifier = Modifier
                        .width(48.dp)
                        .aspectRatio(2f / 3f)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = AppTypography.body.copy(fontWeight = FontWeight.Bold, fontSize = 13.5.sp),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    task.errorMessage?.takeIf { isFailed && it.isNotBlank() }?.let { err ->
                        Spacer(Modifier.height(3.dp))
                        Text(text = err, fontSize = 11.sp, color = colors.error, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Broker Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (primaryLink != null) {
                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable {
                            TorrentClientBridge.copyToClipboard(context, primaryLink, label = task.title, toastMessage = "Copied link")
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = colors.textPrimary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                        }
                    }
                }

                if (torrentUrl != null) {
                    Surface(
                        color = colors.primarySubtle,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable {
                            TorrentClientBridge.downloadTorrentFileDirectly(context, torrentUrl, task.title)
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Save .torrent", tint = colors.primary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(".torrent", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.primary)
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                IconButton(
                    onClick = { if (isRelayed) onRemoveHistory() else onCancel() },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = colors.textMuted, modifier = Modifier.size(16.dp))
                }

                Surface(
                    color = colors.primary,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.clickable {
                        if (primaryLink != null) {
                            onRelay()
                        } else {
                            onClick()
                        }
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = "Relay", tint = colors.onPrimary, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isRelayed) "Re-send" else "Relay",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.onPrimary
                        )
                    }
                }
            }
        }
    }
}
