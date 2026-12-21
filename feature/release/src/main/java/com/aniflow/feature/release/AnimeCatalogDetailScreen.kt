package com.aniflow.feature.release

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.aniflow.core.common.anime.AnimeFullDetail
import com.aniflow.core.common.anime.AnimeListStatus
import com.aniflow.core.ui.R
import com.aniflow.core.ui.anime.AnimeCatalogRepository
import com.aniflow.core.ui.anime.UserAnimeLibraryStore
import com.aniflow.core.ui.components.AnimeHorizontalSection
import com.aniflow.core.ui.components.PlatformErrorBanner
import com.aniflow.core.ui.components.formatAiringCountdown
import com.aniflow.core.ui.dispatch.ExternalLinkDispatcher
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.NyaaFlowImageLoader
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Full Anime Platform Details Screen (Section 6 & 8):
 * - Banner backdrop + poster + EN/Romaji/JP titles
 * - Expandable synopsis, stats/metadata grid, Genres & Tags
 * - Official Trailer, Share, Find Releases on Nyaa, Play Video (local/authorized stream)
 * - Track Status Sheet, Favorite, Notify Bell, Personal Score 1-10, Rewatch +1, Notes, Custom Lists
 * - Episodes List with thumbnails & watched checkboxes
 * - Characters carousel, Relations (sequels/prequels/movies), Similar Anime recommendations
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimeCatalogDetailScreen(
    anilistId: Int,
    onBack: () -> Unit,
    onAnimeClick: (Int) -> Unit,
    onGenreClick: (String) -> Unit,
    onFindReleases: (String) -> Unit,
    onPlayVideo: (anilistId: Int, title: String, episodeNumber: Int, coverUrl: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AniFlowTheme.colors
    val store = remember { UserAnimeLibraryStore.getInstance(context) }
    val libState by store.state.collectAsState()

    var detail by remember(anilistId) { mutableStateOf<AnimeFullDetail?>(null) }
    var isLoading by remember(anilistId) { mutableStateOf(true) }
    var errorMessage by remember(anilistId) { mutableStateOf<String?>(null) }
    var synopsisExpanded by remember { mutableStateOf(false) }
    var showStatusSheet by remember { mutableStateOf(false) }
    var showListDialog by remember { mutableStateOf(false) }
    var notesDraft by remember(anilistId) { mutableStateOf("") }
    var notesInitialized by remember(anilistId) { mutableStateOf(false) }

    val loadDetail: (Boolean) -> Unit = { force ->
        scope.launch {
            isLoading = detail == null
            errorMessage = null
            val res = AnimeCatalogRepository.fetchAnimeDetail(anilistId, forceRefresh = force)
            if (res.isSuccess) detail = res.getOrNull()
            else errorMessage = res.exceptionOrNull()?.message ?: "Failed to load anime"
            isLoading = false
        }
    }

    LaunchedEffect(anilistId) { loadDetail(false) }

    val trackedEntry = libState.entries[anilistId]
    LaunchedEffect(trackedEntry?.notes) {
        if (!notesInitialized && trackedEntry != null) {
            notesDraft = trackedEntry.notes
            notesInitialized = true
        }
    }
    val trackedStatuses = remember(libState.entries) { libState.entries.mapValues { it.value.status } }
    val favoriteIds = remember(libState.entries) { libState.favoriteEntries.map { it.anilistId }.toSet() }

    Scaffold(containerColor = colors.background, modifier = modifier.fillMaxSize()) { padding ->
        if (isLoading && detail == null) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(padding)) {
                CircularProgressIndicator(color = colors.primary)
            }
            return@Scaffold
        }
        val d = detail
        if (d == null) {
            Column(modifier = Modifier.fillMaxSize().padding(padding).statusBarsPadding()) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary) }
                PlatformErrorBanner(message = errorMessage ?: "Anime not found", onRetry = { loadDetail(true) })
            }
            return@Scaffold
        }

        val item = d.item
        val episodeNumbers = remember(d.streamingEpisodes, item.episodes) {
            val epCount = item.episodes
            when {
                d.streamingEpisodes.isNotEmpty() -> d.streamingEpisodes.map { it.number }
                epCount != null && epCount > 0 -> (1..epCount.coerceAtMost(150)).toList()
                else -> emptyList()
            }
        }
        val epMetaByNum = remember(d.streamingEpisodes) { d.streamingEpisodes.associateBy { it.number } }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Hero Banner + Back + Share + Poster Overlay
            item(key = "hero") {
                Box(modifier = Modifier.fillMaxWidth().height(310.dp)) {
                    val backdrop = item.bannerUrl ?: item.coverUrl
                    if (!backdrop.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(backdrop).crossfade(true).build(),
                            imageLoader = NyaaFlowImageLoader.get(context),
                            contentDescription = item.displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(235.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(235.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent, colors.background)
                                )
                            )
                    )
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.50f))
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        IconButton(
                            onClick = {
                                ExternalLinkDispatcher.shareTextSafely(
                                    context,
                                    item.displayTitle,
                                    "${item.displayTitle}\nhttps://anilist.co/anime/${item.anilistId}"
                                )
                            },
                            modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.50f))
                        ) {
                            Icon(Icons.Default.Share, contentDescription = stringResource(R.string.detail_share), tint = Color.White)
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(item.coverUrl).crossfade(true).build(),
                            imageLoader = NyaaFlowImageLoader.get(context),
                            contentDescription = item.displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(108.dp)
                                .height(156.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surfaceVariant)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f).padding(bottom = 4.dp)) {
                            Text(item.displayTitle, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            item.titleNative?.let { jp ->
                                Text(jp, fontSize = 11.5.sp, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                item.scoreOutOf10?.let { sc ->
                                    Surface(color = Color(0xFFFFC107).copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                                            Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(12.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text(String.format(Locale.US, "%.1f", sc), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                        }
                                    }
                                }
                                Text(item.format.displayLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.primary)
                                Text(item.status.displayLabel, fontSize = 11.sp, color = colors.textSecondary)
                            }
                            if (item.nextAiringEpisode != null && item.nextAiringAtEpochSec != null) {
                                Text(
                                    text = "EP ${item.nextAiringEpisode} in ${formatAiringCountdown(item.nextAiringAtEpochSec!!)}",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.success
                                )
                            }
                        }
                    }
                }
            }

            // 2. Primary Action Buttons
            item(key = "actions") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onPlayVideo(item.anilistId, item.displayTitle, (trackedEntry?.watchedEpisodes ?: 0) + 1, item.bannerUrl ?: item.coverUrl) },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(stringResource(R.string.detail_play_video), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        OutlinedButton(
                            onClick = { onFindReleases(item.titleRomaji.ifBlank { item.displayTitle }) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.primary),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = colors.primary, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(stringResource(R.string.detail_find_releases), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showStatusSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1.3f).height(38.dp)
                        ) {
                            Icon(
                                if (trackedEntry != null) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(trackedEntry?.status?.displayLabel ?: stringResource(R.string.platform_track_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        IconButton(
                            onClick = {
                                val fav = store.toggleFavorite(item)
                                Toast.makeText(context, if (fav) "Added to Favorites" else "Removed from Favorites", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(
                                if (trackedEntry?.isFavorite == true) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (trackedEntry?.isFavorite == true) Color(0xFFFF5252) else colors.textSecondary
                            )
                        }
                        IconButton(
                            onClick = {
                                val on = store.toggleNotifyEpisodes(item)
                                Toast.makeText(context, if (on) "Episode alerts ON" else "Episode alerts OFF", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(
                                if (trackedEntry?.notifyNewEpisodes == true) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                                contentDescription = "Notify",
                                tint = if (trackedEntry?.notifyNewEpisodes == true) colors.primary else colors.textSecondary
                            )
                        }
                        IconButton(onClick = { showListDialog = true }) {
                            Icon(Icons.Default.PlaylistAdd, contentDescription = stringResource(R.string.detail_add_to_list), tint = colors.textSecondary)
                        }
                        d.trailer?.watchUrl?.let { url ->
                            IconButton(onClick = { ExternalLinkDispatcher.openExternalUrl(context, url, "${item.displayTitle} Trailer") }) {
                                Icon(Icons.Default.VideoLibrary, contentDescription = stringResource(R.string.detail_official_trailer), tint = colors.primary)
                            }
                        }
                    }
                }
            }

            // 3. Genres
            if (item.genres.isNotEmpty()) {
                item(key = "genres") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        items(item.genres, key = { it }) { g ->
                            Surface(
                                color = colors.primarySubtle,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.clickable { onGenreClick(g) }
                            ) {
                                Text(g, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.primary, modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
            }

            // 4. Metadata Grid
            item(key = "metadata") {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(14.dp)) {
                        MetaRow("Episodes", item.episodes?.toString() ?: "?")
                        MetaRow("Duration", item.durationMinutes?.let { "$it min" } ?: "?")
                        MetaRow("Season", listOfNotNull(item.season?.displayLabel, item.seasonYear?.toString()).joinToString(" ").ifBlank { "?" })
                        MetaRow("Studio", item.studios.joinToString(", ").ifBlank { "?" })
                        d.startDateFormatted?.let { MetaRow("Aired", it + (d.endDateFormatted?.let { e -> " → $e" } ?: "")) }
                        d.sourceMaterial?.let { MetaRow("Source", it) }
                        MetaRow("Popularity", "#${item.popularity}")
                    }
                }
            }

            // 5. Synopsis
            item.synopsis?.let { syn ->
                item(key = "synopsis") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(stringResource(R.string.detail_synopsis), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                        Text(
                            text = syn,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            color = colors.textSecondary,
                            maxLines = if (synopsisExpanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { synopsisExpanded = !synopsisExpanded }
                        )
                    }
                }
            }

            // 6. Personal Score, Rewatch & Notes
            item(key = "personal_tracker") {
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.detail_personal_score), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            if (trackedEntry != null) {
                                OutlinedButton(
                                    onClick = { store.incrementRewatch(anilistId) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("${stringResource(R.string.detail_rewatch)} (${trackedEntry.rewatchCount})", fontSize = 10.sp)
                                }
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items((1..10).toList(), key = { it }) { sc ->
                                val active = trackedEntry?.personalScore == sc
                                FilterChip(
                                    selected = active,
                                    onClick = { store.setPersonalScore(item, if (active) null else sc) },
                                    label = { Text("$sc", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary),
                                    shape = CircleShape
                                )
                            }
                        }
                        OutlinedTextField(
                            value = notesDraft,
                            onValueChange = { notesDraft = it },
                            label = { Text(stringResource(R.string.detail_personal_notes), fontSize = 11.5.sp) },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                store.setNotes(item, notesDraft)
                                Toast.makeText(context, "Notes saved", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primarySubtle, contentColor = colors.primary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.align(Alignment.End)
                        ) { Text(stringResource(R.string.detail_save_notes), fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }

            // 7. Interactive Episodes List
            if (episodeNumbers.isNotEmpty()) {
                item(key = "episodes_header") {
                    Text(
                        text = "${stringResource(R.string.detail_episodes)} (${trackedEntry?.watchedEpisodes ?: 0}/${episodeNumbers.size})",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                items(episodeNumbers, key = { "ep_$it" }) { epNum ->
                    val meta = epMetaByNum[epNum]
                    val watched = trackedEntry?.watchedEpisodeNumbers?.contains(epNum) == true
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (watched) colors.success.copy(alpha = 0.5f) else colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clickable { onPlayVideo(item.anilistId, item.displayTitle, epNum, meta?.thumbnailUrl ?: item.coverUrl) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            if (!meta?.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(meta?.thumbnailUrl).crossfade(true).build(),
                                    imageLoader = NyaaFlowImageLoader.get(context),
                                    contentDescription = "EP $epNum",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.width(68.dp).height(42.dp).clip(RoundedCornerShape(8.dp))
                                )
                            } else {
                                Surface(color = colors.primarySubtle, shape = RoundedCornerShape(8.dp)) {
                                    Text("$epNum", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary, modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(meta?.title ?: "Episode $epNum", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                meta?.siteName?.let { Text(it, fontSize = 9.5.sp, color = colors.textMuted) }
                            }
                            IconButton(onClick = { store.toggleEpisodeWatched(item, epNum) }) {
                                Icon(
                                    imageVector = if (watched) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = "Watched",
                                    tint = if (watched) colors.success else colors.textMuted
                                )
                            }
                        }
                    }
                }
            }

            // 8. Characters
            if (d.characters.isNotEmpty()) {
                item(key = "characters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.detail_characters), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary, modifier = Modifier.padding(horizontal = 16.dp))
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(d.characters, key = { it.id }) { ch ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(80.dp)) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(ch.imageUrl).crossfade(true).build(),
                                        imageLoader = NyaaFlowImageLoader.get(context),
                                        contentDescription = ch.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(68.dp).clip(CircleShape).background(colors.surfaceVariant)
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(ch.name, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(ch.role, fontSize = 9.sp, color = colors.textMuted, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // 9. Relations (Sequels / Prequels / Movies)
            if (d.relations.isNotEmpty()) {
                item(key = "relations") {
                    val relationLabelById = remember(d.relations) { d.relations.associate { it.item.anilistId to it.relationType } }
                    AnimeHorizontalSection(
                        title = stringResource(R.string.detail_relations),
                        items = d.relations.map { it.item }.distinctBy { it.anilistId },
                        trackedStatuses = trackedStatuses,
                        favoriteIds = favoriteIds,
                        onAnimeClick = onAnimeClick,
                        badgeProvider = { relationLabelById[it.anilistId] }
                    )
                }
            }

            // 10. Similar Anime
            if (d.recommendations.isNotEmpty()) {
                item(key = "recommendations") {
                    AnimeHorizontalSection(
                        title = stringResource(R.string.detail_similar),
                        items = d.recommendations,
                        trackedStatuses = trackedStatuses,
                        favoriteIds = favoriteIds,
                        onAnimeClick = onAnimeClick
                    )
                }
            }
        }
    }

    if (showStatusSheet && detail != null) {
        ModalBottomSheet(onDismissRequest = { showStatusSheet = false }, containerColor = colors.background) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text(stringResource(R.string.platform_track_btn), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                AnimeListStatus.entries.forEach { st ->
                    val active = trackedEntry?.status == st
                    Surface(
                        color = if (active) colors.primarySubtle else colors.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (active) colors.primary else colors.border),
                        modifier = Modifier.fillMaxWidth().clickable {
                            store.setStatus(detail!!.item, st)
                            showStatusSheet = false
                        }
                    ) {
                        Text(st.displayLabel, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (active) colors.primary else colors.textPrimary, modifier = Modifier.padding(14.dp))
                    }
                }
                if (trackedEntry != null) {
                    TextButton(
                        onClick = { store.removeEntry(anilistId); showStatusSheet = false },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) { Text("Remove from list", color = colors.error) }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showListDialog && detail != null) {
        AlertDialog(
            onDismissRequest = { showListDialog = false },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.detail_add_to_list), color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                if (libState.customLists.isEmpty()) {
                    Text("Create a custom list in My Anime first.", color = colors.textSecondary, fontSize = 12.5.sp)
                } else {
                    Column {
                        libState.customLists.forEach { list ->
                            val inList = anilistId in list.animeIds
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    if (store.getEntry(anilistId) == null) store.setStatus(detail!!.item, AnimeListStatus.PLAN_TO_WATCH)
                                    store.toggleAnimeInCustomList(list.id, anilistId)
                                }
                            ) {
                                Checkbox(checked = inList, onCheckedChange = {
                                    if (store.getEntry(anilistId) == null) store.setStatus(detail!!.item, AnimeListStatus.PLAN_TO_WATCH)
                                    store.toggleAnimeInCustomList(list.id, anilistId)
                                })
                                Text(list.name, color = colors.textPrimary, fontSize = 13.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showListDialog = false }) { Text("Done") } }
        )
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    val colors = AniFlowTheme.colors
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontSize = 11.5.sp, color = colors.textMuted)
        Text(value, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
