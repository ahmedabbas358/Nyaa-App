package com.aniflow.feature.search.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.aniflow.core.ui.components.AnimePosterImage
import com.aniflow.core.ui.components.TorrentClientDispatchModal
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.AnimeArtworkMetadata
import com.aniflow.core.ui.util.TorrentClientBridge
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.theme.AppSemanticColors
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.domain.search.model.SearchResultItem

/**
 * Episode Selection & Multi-Download Bottom Sheet.
 *
 * Enables users to:
 * - Filter by uploader (SubsPlease, Erai-raws, EMBER, Judas)
 * - Select specific episodes from a unified checklist
 * - Bulk selection: Select All, Deselect, and Range
 * - View total size estimate and seeder health
 * - Download via: Internal queue, .torrent files, magnet export, or open in external apps
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeBatchSelectionSheet(
    groupedAnime: SearchResultItem.GroupedAnimeResult,
    onQueueBatchDownload: (List<SearchResultItem.ReleaseResult>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val colors = AniFlowTheme.colors

    // Distinct uploaders present in this group
    val availableUploaders = remember(groupedAnime) {
        val list = groupedAnime.releases
            .map { it.uploader.ifBlank { "Unknown" } }
            .distinct()
            .sorted()
        if (list.isEmpty()) listOf("All") else listOf("All") + list
    }

    var selectedUploader by remember { mutableStateOf("All") }
    var selectedResolution by remember { mutableStateOf("All") }

    val availableResolutions = remember(groupedAnime) {
        val list = groupedAnime.releases
            .map { it.resolution }
            .filter { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }
            .distinct()
            .sorted()
        if (list.isEmpty()) listOf("All") else listOf("All") + list
    }

    // Filter releases by selected uploader + resolution
    val filteredReleases = remember(selectedUploader, selectedResolution, groupedAnime) {
        groupedAnime.releases.filter { rel ->
            val matchesUploader = selectedUploader == "All" || rel.uploader.equals(selectedUploader, ignoreCase = true)
            val matchesRes = selectedResolution == "All" || rel.resolution.equals(selectedResolution, ignoreCase = true)
            matchesUploader && matchesRes
        }
    }

    // Selection map: releaseId -> isSelected
    val selectionMap = remember(groupedAnime) {
        val map = mutableStateMapOf<String, Boolean>()
        // Default: select all releases initially for maximum convenience
        groupedAnime.releases.forEach { rel ->
            map[rel.id] = true
        }
        map
    }

    val selectedCount by remember {
        derivedStateOf {
            selectionMap.values.count { it }
        }
    }

    val selectedReleases by remember {
        derivedStateOf {
            groupedAnime.releases.filter { selectionMap[it.id] == true }
        }
    }

    val selectedEstimatedSize by remember {
        derivedStateOf {
            AnimeReleaseGrouper.estimateTotalSize(selectedReleases)
        }
    }

    val targetFolder = remember(groupedAnime) {
        val safeTitle = groupedAnime.title.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
        "Anime/$safeTitle/Season ${groupedAnime.seasonNumber}"
    }

    var isAscending by remember { mutableStateOf(true) }
    var showRangeDialog by remember { mutableStateOf(false) }
    var showClientDispatchModal by remember { mutableStateOf(false) }
    var rangeStartText by remember { mutableStateOf("1") }
    var rangeEndText by remember { mutableStateOf("12") }
    var malMetadata by remember(groupedAnime.title) { mutableStateOf<AnimeArtworkMetadata?>(null) }

    val sortedReleases = remember(filteredReleases, isAscending) {
        filteredReleases.sortedWith(
            Comparator { a, b ->
                val epA = AnimeReleaseGrouper.extractEpisodeNumber(a.title) ?: 0
                val epB = AnimeReleaseGrouper.extractEpisodeNumber(b.title) ?: 0
                if (isAscending) epA.compareTo(epB) else epB.compareTo(epA)
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.border)
            )
        },
        modifier = modifier.fillMaxHeight(0.92f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
        ) {
            // Header: Poster + Title + Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AnimePosterImage(
                        rawTitle = groupedAnime.title,
                        cornerRadius = 10.dp,
                        showScoreBadge = true,
                        allowTapToZoom = true,
                        onMetadataLoaded = { malMetadata = it },
                        modifier = Modifier
                            .width(50.dp)
                            .height(70.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = groupedAnime.title,
                            style = AppTypography.Title.copy(fontSize = 16.sp),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.primarySubtle)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Season ${groupedAnime.seasonNumber}",
                                    style = AppTypography.Caption.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.primary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${groupedAnime.releases.size} releases",
                                style = AppTypography.Caption,
                                color = colors.textMuted
                            )
                        }
                    }
                }

                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
                }
            }

            // Compact MAL / AniList Rating, Episodes, Genres & Synopsis Strip
            malMetadata?.let { mal ->
                val facts = listOfNotNull(
                    mal.score?.let { "★ %.1f".format(java.util.Locale.US, it) },
                    mal.episodes?.let { "$it ep" },
                    mal.year?.toString(),
                    mal.genres.take(2).joinToString(" • ").takeIf { it.isNotBlank() }
                ).joinToString("  •  ")
                if (facts.isNotBlank() || !mal.synopsis.isNullOrBlank()) {
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            if (facts.isNotBlank()) {
                                Text(
                                    text = facts,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            mal.synopsis?.takeIf { it.isNotBlank() }?.let { syn ->
                                Text(
                                    text = syn,
                                    fontSize = 10.5.sp,
                                    lineHeight = 14.sp,
                                    color = colors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Storage path indicator
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Folder, contentDescription = null, tint = colors.primary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = targetFolder,
                    style = AppTypography.Caption.copy(fontSize = 10.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Uploader + Resolution Filter Chips
            LazyRow(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(availableUploaders) { uploader ->
                    val isSelected = selectedUploader == uploader
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedUploader = uploader
                            if (uploader != "All") {
                                groupedAnime.releases.forEach { rel ->
                                    selectionMap[rel.id] = rel.uploader.equals(uploader, ignoreCase = true)
                                }
                            }
                        },
                        label = {
                            Text(
                                text = uploader,
                                style = AppTypography.Caption.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colors.surface,
                            labelColor = colors.textSecondary,
                            selectedContainerColor = colors.primarySubtle,
                            selectedLabelColor = colors.primary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = colors.border,
                            selectedBorderColor = colors.primary
                        ),
                        shape = RoundedCornerShape(50)
                    )
                }
                if (availableResolutions.size > 2) {
                    items(availableResolutions.drop(1)) { res ->
                        val isResSelected = selectedResolution == res
                        FilterChip(
                            selected = isResSelected,
                            onClick = {
                                selectedResolution = if (isResSelected) "All" else res
                            },
                            label = { Text(res, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = colors.surface,
                                labelColor = colors.textSecondary,
                                selectedContainerColor = colors.primary,
                                selectedLabelColor = colors.onPrimary
                            ),
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
            }

            // Selection Actions Bar (scrollable so chips never overflow on compact phones or RTL Arabic)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    item(key = "sel_all") {
                        SelectionActionChip("All") {
                            filteredReleases.forEach { rel -> selectionMap[rel.id] = true }
                        }
                    }
                    item(key = "sel_none") {
                        SelectionActionChip("None") {
                            filteredReleases.forEach { rel -> selectionMap[rel.id] = false }
                        }
                    }
                    item(key = "sel_invert") {
                        SelectionActionChip("Invert") {
                            filteredReleases.forEach { rel -> selectionMap[rel.id] = !(selectionMap[rel.id] ?: false) }
                        }
                    }
                    item(key = "sel_best") {
                        SelectionActionChip("Best/Ep") {
                            val bestIds = filteredReleases
                                .groupBy { AnimeReleaseGrouper.extractEpisodeNumber(it.title) ?: it.id.hashCode() }
                                .values
                                .mapNotNull { group ->
                                    group.maxByOrNull { (if (it.isTrusted) 1_000_000 else 0) + it.seeders }?.id
                                }
                                .toSet()
                            groupedAnime.releases.forEach { rel ->
                                selectionMap[rel.id] = rel.id in bestIds
                            }
                        }
                    }
                    item(key = "sel_range") {
                        SelectionActionChip("Range…") {
                            showRangeDialog = true
                        }
                    }
                    item(key = "sel_sort") {
                        IconButton(
                            onClick = { isAscending = !isAscending },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Default.SwapVert,
                                contentDescription = "Sort",
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "$selectedCount sel",
                    style = AppTypography.Caption.copy(fontWeight = FontWeight.Bold),
                    color = if (selectedCount > 0) colors.primary else colors.textMuted,
                    maxLines = 1
                )
            }

            // Episode Release Checklist
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(sortedReleases, key = { it.id }) { release ->
                    val isChecked = selectionMap[release.id] == true
                    EpisodeItemRow(
                        release = release,
                        isChecked = isChecked,
                        onToggle = { selectionMap[release.id] = it }
                    )
                }
            }

            // Bottom Action Bar — multi-destination download
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (selectedCount > 0) "$selectedCount episodes · ~$selectedEstimatedSize" else "No episodes selected",
                            style = AppTypography.BodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { showClientDispatchModal = true },
                            enabled = selectedCount > 0,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary,
                                disabledContainerColor = colors.surfaceVariant
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1.35f)
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Relay ($selectedCount)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.onPrimary,
                                maxLines = 1
                            )
                        }

                        // 2. Stage to Queue
                        OutlinedButton(
                            onClick = {
                                if (selectedReleases.isNotEmpty()) {
                                    onQueueBatchDownload(selectedReleases)
                                }
                            },
                            enabled = selectedCount > 0,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(0.95f)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stage", fontSize = 10.sp, maxLines = 1)
                        }

                        // 3. Save .torrent files
                        OutlinedButton(
                            onClick = {
                                val items = selectedReleases.mapNotNull {
                                    val cleanId = it.id.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
                                    val fallbackUrl = cleanId.takeIf { id -> id.isNotEmpty() && id.all(Char::isDigit) }
                                        ?.let { id -> TorrentClientBridge.buildTorrentUrlForId(context, id) }
                                    val url = it.torrentUrl?.takeIf { u -> u.isNotBlank() } ?: fallbackUrl ?: return@mapNotNull null
                                    it.title to url
                                }
                                if (items.isNotEmpty()) {
                                    val safeTitle = groupedAnime.title.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
                                    TorrentClientBridge.batchDownloadTorrentFiles(
                                        context = context,
                                        items = items,
                                        destinationSubFolder = "$safeTitle/Season_${groupedAnime.seasonNumber}"
                                    )
                                }
                            },
                            enabled = selectedCount > 0,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(0.95f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(".torrent", fontSize = 10.sp, maxLines = 1)
                        }

                        // 4. Copy magnets (Binder/clipboard-safe with compact mode for large seasons)
                        OutlinedButton(
                            onClick = {
                                val magnetLinks = selectedReleases.mapNotNull { rel ->
                                    val cleanId = rel.id.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
                                    val fallbackUrl = cleanId.takeIf { id -> id.isNotEmpty() && id.all(Char::isDigit) }
                                        ?.let { id -> TorrentClientBridge.buildTorrentUrlForId(context, id) }
                                    rel.magnetUri?.takeIf { it.isNotBlank() }
                                        ?: rel.torrentUrl?.takeIf { it.isNotBlank() }
                                        ?: fallbackUrl
                                }
                                if (magnetLinks.isNotEmpty()) {
                                    TorrentClientBridge.copyBatchMagnets(
                                        context = context,
                                        magnets = magnetLinks,
                                        compactMode = magnetLinks.size > 12
                                    )
                                }
                            },
                            enabled = selectedCount > 0,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(0.85f)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy", fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
            }
        }

        if (showRangeDialog) {
            AlertDialog(
                onDismissRequest = { showRangeDialog = false },
                title = { Text("Episode Range", style = AppTypography.Title, color = colors.textPrimary) },
                text = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = rangeStartText,
                            onValueChange = { rangeStartText = it },
                            label = { Text("From") },
                            modifier = Modifier.weight(1f)
                        )
                        Text("—", color = colors.textSecondary)
                        OutlinedTextField(
                            value = rangeEndText,
                            onValueChange = { rangeEndText = it },
                            label = { Text("To") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val start = rangeStartText.toIntOrNull() ?: 1
                            val end = rangeEndText.toIntOrNull() ?: 12
                            val range = minOf(start, end)..maxOf(start, end)
                            filteredReleases.forEach { rel ->
                                val ep = AnimeReleaseGrouper.extractEpisodeNumber(rel.title)
                                selectionMap[rel.id] = ep != null && ep in range
                            }
                            showRangeDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        )
                    ) {
                        Text("Apply", fontWeight = FontWeight.Bold, color = colors.onPrimary)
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

        if (showClientDispatchModal) {
            val items = selectedReleases.mapNotNull { rel ->
                val cleanId = rel.id.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
                val fallbackUrl = cleanId.takeIf { id -> id.isNotEmpty() && id.all(Char::isDigit) }
                    ?.let { id -> TorrentClientBridge.buildTorrentUrlForId(context, id) }
                val uri = rel.magnetUri?.takeIf { it.isNotBlank() }
                    ?: rel.torrentUrl?.takeIf { it.isNotBlank() }
                    ?: fallbackUrl
                    ?: return@mapNotNull null
                rel.title to uri
            }
            val torrentFallbacks = selectedReleases.mapNotNull { rel ->
                val cleanId = rel.id.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
                val fallbackUrl = cleanId.takeIf { id -> id.isNotEmpty() && id.all(Char::isDigit) }
                    ?.let { id -> TorrentClientBridge.buildTorrentUrlForId(context, id) }
                val tUrl = rel.torrentUrl?.takeIf { it.isNotBlank() } ?: fallbackUrl ?: return@mapNotNull null
                rel.title to tUrl
            }
            TorrentClientDispatchModal(
                batchTitle = "${groupedAnime.title} Season ${groupedAnime.seasonNumber}",
                items = items,
                torrentFallbackItems = torrentFallbacks,
                onDismiss = { showClientDispatchModal = false }
            )
        }
    }
}

/**
 * Small action chip for selection controls.
 */
@Composable
private fun SelectionActionChip(
    label: String,
    onClick: () -> Unit
) {
    val colors = AniFlowTheme.colors
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(6.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
    ) {
        Text(
            text = label,
            style = AppTypography.Caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun EpisodeItemRow(
    release: SearchResultItem.ReleaseResult,
    isChecked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val colors = AniFlowTheme.colors
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!isChecked) },
        colors = CardDefaults.cardColors(
            containerColor = if (isChecked) colors.surfaceVariant else colors.surface
        ),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isChecked) colors.primary.copy(alpha = 0.45f) else colors.border
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isChecked,
                onCheckedChange = onToggle,
                colors = CheckboxDefaults.colors(
                    checkedColor = colors.primary,
                    checkmarkColor = colors.onPrimary,
                    uncheckedColor = colors.textMuted
                ),
                modifier = Modifier.size(22.dp)
            )

            Spacer(Modifier.width(8.dp))

            val epNum = remember(release.title) {
                AnimeReleaseGrouper.extractEpisodeNumber(release.title)
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (epNum != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(colors.primarySubtle)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "%02d".format(epNum),
                                style = AppTypography.Caption.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.primary
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = release.title,
                        style = AppTypography.BodySmall.copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = release.uploader.ifBlank { "Nyaa" },
                        style = AppTypography.Caption.copy(fontSize = 9.sp, fontWeight = FontWeight.Medium),
                        color = colors.textMuted
                    )

                    Text("·", style = AppTypography.Caption, color = colors.textMuted)

                    Text(
                        text = release.resolution,
                        style = AppTypography.Caption.copy(fontSize = 9.sp),
                        color = colors.primary
                    )

                    Text("·", style = AppTypography.Caption, color = colors.textMuted)

                    Text(
                        text = release.sizeFormatted,
                        style = AppTypography.Caption.copy(fontSize = 9.sp),
                        color = colors.textMuted
                    )

                    Text("·", style = AppTypography.Caption, color = colors.textMuted)

                    Text(
                        text = "${release.seeders}S",
                        style = AppTypography.Caption.copy(fontSize = 9.sp),
                        color = AppSemanticColors.Success
                    )
                }
            }
        }
    }
}
