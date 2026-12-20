package com.aniflow.feature.settings

import android.os.Environment
import android.os.StatFs
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aniflow.core.ui.components.AniAppBar
import com.aniflow.core.ui.model.StorageUiModel
import com.aniflow.core.ui.settings.ActivityCategory
import com.aniflow.core.ui.settings.AppActivityLogStore
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppSemanticColors
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.util.BidiFormatter
import com.aniflow.core.ui.util.UiFormatters
import java.io.File

private fun dirBytesAndCount(dir: File): Pair<Long, Int> {
    if (!dir.exists()) return 0L to 0
    var bytes = 0L
    var count = 0
    dir.walkTopDown().filter { it.isFile }.forEach {
        bytes += it.length()
        count++
    }
    return bytes to count
}

/**
 * StorageScreen — Live device storage volumes, NyaaFlow cache & export directories,
 * rescan trigger, and one-tap cache cleanup.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageScreen(
    storages: List<StorageUiModel> = emptyList(),
    onBack: () -> Unit = {},
    onAddLocationClick: () -> Unit = {},
    onRescanClick: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AniFlowTheme.colors
    var scanNonce by remember { mutableIntStateOf(0) }

    val deviceVolumes = remember(storages, scanNonce) {
        if (storages.isNotEmpty()) {
            storages
        } else {
            runCatching {
                val stat = StatFs(Environment.getDataDirectory().path)
                val free = stat.availableBytes
                val total = stat.totalBytes.coerceAtLeast(1L)
                val freePct = ((free * 100L) / total).toInt().coerceIn(0, 100)
                listOf(
                    StorageUiModel(
                        locationId = "internal_primary",
                        displayName = "Internal Device Storage",
                        typeName = "Internal",
                        usedBytesFormatted = UiFormatters.formatBytes((total - free).coerceAtLeast(0L)),
                        freeBytesFormatted = UiFormatters.formatBytes(free),
                        totalBytesFormatted = UiFormatters.formatBytes(total),
                        freePercentage = freePct,
                        statusText = if (freePct < 10) "Low Space" else "Healthy",
                        statusColor = if (freePct < 10) AppSemanticColors.warning else AppSemanticColors.success
                    )
                )
            }.getOrDefault(emptyList())
        }
    }

    val appFolderBreakdown = remember(scanNonce) {
        val relayCacheDir = File(context.cacheDir, "relay_torrents")
        val imageCacheDir = File(context.cacheDir, "image_cache")
        val baseDownloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val torrentsDir = File(baseDownloads, "NyaaFlow/Torrents")
        val exportsDir = File(baseDownloads, "NyaaFlow/Torrents/Batch_Exports")
        listOf(
            Triple("Saved .torrent Watch Folder", torrentsDir, dirBytesAndCount(torrentsDir)),
            Triple("Batch Exports (.txt / .zip)", exportsDir, dirBytesAndCount(exportsDir)),
            Triple("Relay Pre-fetch Cache", relayCacheDir, dirBytesAndCount(relayCacheDir)),
            Triple("Artwork & Image Cache", imageCacheDir, dirBytesAndCount(imageCacheDir))
        )
    }

    Scaffold(
        topBar = {
            AniAppBar(
                title = "Storage Management",
                subtitle = "Live volumes, export folders & cache cleanup",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { scanNonce++ }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Rescan storage", tint = colors.textPrimary)
                    }
                    IconButton(onClick = onAddLocationClick) {
                        Icon(Icons.Default.Add, contentDescription = "Add Storage Location", tint = colors.primary)
                    }
                }
            )
        },
        containerColor = colors.background,
        modifier = modifier
    ) { paddingValues ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = AppSpacing.md,
                end = AppSpacing.md,
                bottom = AppSpacing.xxxl,
                top = AppSpacing.sm
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            items(deviceVolumes, key = { it.locationId }) { storage ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = AppShapes.medium,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(AppSpacing.md)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (storage.typeName == "SD Card") Icons.Default.SdCard else Icons.Default.Storage,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Column {
                                    Text(storage.displayName, style = AppTypography.title, color = colors.textPrimary)
                                    Text("${storage.typeName} • ${storage.statusText}", style = AppTypography.caption, color = storage.statusColor)
                                }
                            }

                            IconButton(
                                onClick = {
                                    scanNonce++
                                    onRescanClick(storage.locationId)
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Rescan", tint = colors.textSecondary)
                            }
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))

                        val usedFraction = ((100 - storage.freePercentage).toFloat() / 100f).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { usedFraction },
                            color = colors.primary,
                            trackColor = colors.surfaceVariant,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.xs))

                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                BidiFormatter.isolateLtr("${storage.freeBytesFormatted} free of ${storage.totalBytesFormatted}"),
                                style = AppTypography.caption,
                                color = colors.textSecondary
                            )
                            Text(
                                BidiFormatter.isolateLtr("${storage.freePercentage}% free"),
                                style = AppTypography.numericSize,
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "NyaaFlow Folders & Cache",
                    style = AppTypography.SectionTitle,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(top = AppSpacing.xs)
                )
            }

            items(appFolderBreakdown, key = { it.first }) { (label, dir, stats) ->
                val (bytes, fileCount) = stats
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = AppShapes.medium,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.md)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Folder, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(AppSpacing.sm))
                            Column {
                                Text(label, style = AppTypography.Subtitle, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                Text(
                                    BidiFormatter.isolateLtr("$fileCount file(s) • ${UiFormatters.formatBytes(bytes)}"),
                                    style = AppTypography.Caption,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = {
                        val relayDir = File(context.cacheDir, "relay_torrents")
                        val imgDir = File(context.cacheDir, "image_cache")
                        val freed = dirBytesAndCount(relayDir).first + dirBytesAndCount(imgDir).first
                        relayDir.deleteRecursively()
                        imgDir.deleteRecursively()
                        scanNonce++
                        AppActivityLogStore.getInstance(context).record(
                            ActivityCategory.SYSTEM,
                            "Cleared temporary caches",
                            "Freed ${UiFormatters.formatBytes(freed)}"
                        )
                        Toast.makeText(
                            context,
                            "Cleared cache (${UiFormatters.formatBytes(freed)} freed)",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    shape = AppShapes.medium,
                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Clear Relay & Image Cache", color = colors.error, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
