package com.aniflow.feature.home

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.aniflow.core.common.anime.AnimeListStatus
import com.aniflow.core.ui.R
import com.aniflow.core.ui.anime.TrackedAnimeEntry
import com.aniflow.core.ui.anime.UserAnimeLibraryStore
import com.aniflow.core.ui.components.AniEmptyState
import com.aniflow.core.ui.components.AniScreenHeader
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.NyaaFlowImageLoader

/**
 * Personal Anime Tracker ("My Anime", Section 9):
 * - Status tabs: All, Watching, Completed, Plan to Watch, On Hold, Dropped, Rewatching, Favorites
 * - Instant +1 EP progress tracking with auto-complete & streak logging
 * - Custom user-creatable lists
 * - Quick bridges to Profile Stats and Downloads / 1DM Relay
 */
@Composable
fun MyAnimeScreen(
    onAnimeClick: (Int) -> Unit,
    onOpenProfileStats: () -> Unit,
    onOpenDownloads: () -> Unit,
    onSearchNyaa: (String) -> Unit = {},
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AniFlowTheme.colors
    val store = remember { UserAnimeLibraryStore.getInstance(context) }
    val libState by store.state.collectAsState()
    val brokerSettings by remember { com.aniflow.core.ui.settings.AppBrokerPreferences.getInstance(context) }.state.collectAsState()

    var selectedKey by remember { mutableStateOf("all") }
    var selectedCustomListId by remember { mutableStateOf<String?>(null) }
    var showCreateListDialog by remember { mutableStateOf(false) }
    var showMalSyncSheet by remember { mutableStateOf(false) }
    var newListName by remember { mutableStateOf("") }

    val stats = remember(libState.entries, libState.watchEvents) { libState.statsSummary() }
    val malDirtyCount = remember(libState.entries) {
        libState.entries.values.count { it.malDirty && (it.malId ?: 0) > 0 }
    }

    val displayedEntries = remember(libState.entries, libState.customLists, selectedKey, selectedCustomListId) {
        val customList = selectedCustomListId?.let { id -> libState.customLists.firstOrNull { it.id == id } }
        when {
            customList != null -> customList.animeIds.mapNotNull { libState.entries[it] }
            selectedKey == "all" -> libState.allEntriesSorted
            selectedKey == "favorites" -> libState.favoriteEntries
            else -> {
                val st = AnimeListStatus.fromKey(selectedKey)
                libState.allEntriesSorted.filter { it.status == st }
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = colors.background,
        topBar = {
            val isMalDirect = brokerSettings.malUsername.isNotBlank()
            val subtitleText = "${stats.totalTracked} anime • ${stats.totalEpisodesWatched} ep • ${stats.currentStreakDays}d streak" +
                (if (brokerSettings.isAniListConnected) " • AniList ✓" else "") +
                when {
                    malDirtyCount > 0 && brokerSettings.isMalOAuthConnected -> " • $malDirtyCount MAL pending"
                    brokerSettings.isMalOAuthConnected -> " • MAL ✓"
                    isMalDirect -> " • @${brokerSettings.malUsername}"
                    else -> ""
                }
            val isMalLinkedIcon = brokerSettings.isMalOAuthConnected || brokerSettings.malUsername.isNotBlank()
            AniScreenHeader(
                title = stringResource(R.string.my_anime_title),
                subtitle = subtitleText,
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showMalSyncSheet = true }) {
                        Icon(
                            Icons.Default.Sync,
                            contentDescription = stringResource(R.string.mal_sync_title),
                            tint = if (malDirtyCount > 0 && brokerSettings.isMalOAuthConnected) colors.warning else if (isMalLinkedIcon) colors.success else colors.primary
                        )
                    }
                    IconButton(onClick = onOpenDownloads) {
                        Icon(Icons.Default.Download, contentDescription = "Downloads", tint = colors.textSecondary)
                    }
                    IconButton(onClick = onOpenProfileStats) {
                        Icon(Icons.Default.Person, contentDescription = "Profile & Stats", tint = colors.primary)
                    }
                    IconButton(onClick = { showCreateListDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.my_anime_new_list), tint = colors.primary)
                    }
                },
                bottomContent = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        // Status Filter Tabs
                        val tabs = buildList {
                            add("all" to "All (${libState.entries.size})")
                            add("favorites" to "♥ (${libState.favoriteEntries.size})")
                            AnimeListStatus.entries.forEach { st ->
                                val count = stats.countsByStatus[st] ?: 0
                                add(st.storageKey to "${st.displayLabel} ($count)")
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(tabs, key = { it.first }) { (key, label) ->
                                val active = selectedCustomListId == null && selectedKey == key
                                FilterChip(
                                    selected = active,
                                    onClick = { selectedCustomListId = null; selectedKey = key },
                                    label = { Text(label, fontSize = 11.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary),
                                    shape = RoundedCornerShape(50)
                                )
                            }
                        }

                        // Custom Lists strip
                        if (libState.customLists.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(libState.customLists, key = { it.id }) { list ->
                                    val active = selectedCustomListId == list.id
                                    Surface(
                                        color = if (active) colors.primarySubtle else colors.surfaceVariant,
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, if (active) colors.primary else colors.border),
                                        modifier = Modifier.clickable {
                                            selectedCustomListId = if (active) null else list.id
                                        }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Text("${list.name} (${list.animeIds.size})", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (active) colors.primary else colors.textPrimary)
                                            if (active) {
                                                Spacer(Modifier.width(4.dp))
                                                Icon(
                                                    Icons.Default.DeleteOutline,
                                                    contentDescription = "Delete list",
                                                    tint = colors.error,
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clickable {
                                                            store.deleteCustomList(list.id)
                                                            selectedCustomListId = null
                                                        }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            )
        },
        modifier = modifier
    ) { padding ->
        if (displayedEntries.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                AniEmptyState(
                    title = stringResource(R.string.my_anime_empty_title),
                    description = stringResource(R.string.my_anime_empty_desc),
                    icon = Icons.Default.Bookmark
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding()
            ) {
                val missingRadarItems = libState.allEntriesSorted.filter { entry ->
                    val total = entry.totalEpisodes
                    (entry.status == AnimeListStatus.WATCHING || entry.status == AnimeListStatus.REWATCHING) &&
                        total != null && entry.watchedEpisodes < total
                }
                if (missingRadarItems.isNotEmpty() && selectedKey in setOf("all", "watching")) {
                    item(key = "global_missing_radar") {
                        Surface(
                            color = colors.primarySubtle.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = stringResource(R.string.radar_missing_title, missingRadarItems.size),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.primary
                                )
                                Text(
                                    text = stringResource(R.string.radar_missing_sub),
                                    fontSize = 10.5.sp,
                                    color = colors.textSecondary
                                )
                                missingRadarItems.take(4).forEach { m ->
                                    val rem = (m.totalEpisodes ?: 0) - m.watchedEpisodes
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "${m.title} (−$rem EP)",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = { onSearchNyaa(m.title) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Text(
                                                stringResource(R.string.radar_missing_find),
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
                items(displayedEntries, key = { it.anilistId }) { entry ->
                    MyAnimeRowCard(
                        entry = entry,
                        onClick = { onAnimeClick(entry.anilistId) },
                        onIncrementEpisode = {
                            store.incrementEpisode(entry.anilistId)
                            Toast.makeText(context, "+1 EP: ${entry.title}", Toast.LENGTH_SHORT).show()
                        },
                        onFindMissing = { onSearchNyaa(entry.title) },
                        onRemove = { store.removeEntry(entry.anilistId) }
                    )
                }
            }
        }
    }

    if (showMalSyncSheet) {
        com.aniflow.core.ui.components.MalSyncSheet(
            onDismiss = { showMalSyncSheet = false }
        )
    }

    if (showCreateListDialog) {
        AlertDialog(
            onDismissRequest = { showCreateListDialog = false },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.my_anime_new_list), color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newListName,
                    onValueChange = { newListName = it },
                    placeholder = { Text("e.g. Best of 2026") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        store.createCustomList(newListName)
                        newListName = ""
                        showCreateListDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateListDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MyAnimeRowCard(
    entry: TrackedAnimeEntry,
    onClick: () -> Unit,
    onIncrementEpisode: () -> Unit,
    onFindMissing: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = AniFlowTheme.colors
    val context = LocalContext.current
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(10.dp)
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(entry.coverUrl).crossfade(true).build(),
                imageLoader = NyaaFlowImageLoader.get(context),
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(56.dp)
                    .height(80.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceVariant)
            )
            Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = entry.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (entry.isFavorite) {
                        Icon(Icons.Default.Favorite, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(13.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${entry.status.displayLabel} • ${entry.watchedEpisodes}/${entry.totalEpisodes ?: "?"} ep",
                        fontSize = 10.5.sp,
                        color = colors.textSecondary
                    )
                    entry.personalScore?.let { sc ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(11.dp))
                            Text(" $sc/10", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        }
                    }
                }
                if ((entry.malId ?: 0) > 0 || entry.malDirty) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        entry.malId?.takeIf { it > 0 }?.let { mid ->
                            Surface(
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "MAL #$mid",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (entry.malDirty) {
                            Surface(
                                color = colors.warning.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.mal_dirty_badge),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.warning,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { entry.progressFraction },
                    color = if (entry.status == AnimeListStatus.COMPLETED) colors.success else colors.primary,
                    trackColor = colors.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val totalEps = entry.totalEpisodes
                    val canIncrement = totalEps == null || entry.watchedEpisodes < totalEps
                    if (canIncrement) {
                        OutlinedButton(
                            onClick = onIncrementEpisode,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(stringResource(R.string.my_anime_plus_one), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                        }
                    }
                    val hasRemaining = entry.remainingEpisodes == null || entry.remainingEpisodes!! > 0
                    if (hasRemaining) {
                        Surface(
                            color = colors.primarySubtle,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .height(28.dp)
                                .clickable(onClick = onFindMissing)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = colors.primary, modifier = Modifier.size(12.dp))
                                Text(
                                    text = stringResource(R.string.explore_find_nyaa),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary
                                )
                            }
                        }
                    }
                    entry.remainingEpisodes?.takeIf { it > 0 }?.let { rem ->
                        Text("$rem left", fontSize = 9.5.sp, color = colors.textMuted)
                    }
                    Spacer(Modifier.weight(1f))
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "Remove",
                        tint = colors.textMuted,
                        modifier = Modifier.size(16.dp).clickable(onClick = onRemove)
                    )
                }
            }
        }
    }
}
