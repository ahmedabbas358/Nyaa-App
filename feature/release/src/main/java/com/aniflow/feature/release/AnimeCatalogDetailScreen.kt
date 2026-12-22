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
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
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
import com.aniflow.core.ui.anime.AniListRequestGuard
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

data class InlineNyaaReleaseItem(
    val id: String,
    val title: String,
    val sizeFormatted: String,
    val seeders: Int,
    val leechers: Int,
    val resolution: String? = null,
    val isTrusted: Boolean = false,
    val isBatch: Boolean = false,
    val magnetUrl: String? = null,
    val torrentUrl: String? = null,
    val infoHash: String? = null,
    val sizeBytes: Long? = null,
    val isRemake: Boolean = false
)

/**
 * Full Anime Platform Details Screen (Section 6 & 8 + v6.1 Deep Nyaa/MAL/Watch Pipeline):
 * - Banner backdrop + poster + EN/Romaji/JP titles + Live MAL Score/Rank/Link
 * - Expandable synopsis, stats/metadata grid, Genres & Tags
 * - Official Trailer, Share, Find Releases on Nyaa, Play Video (auto-detects local downloaded files!)
 * - Track Status Sheet, Favorite, Notify Bell, Personal Score 1-10, Rewatch +1, Notes, Custom Lists
 * - Episodes List with thumbnails, local "Downloaded" badges, per-episode Nyaa search & watched checkboxes
 * - Embedded live Nyaa Torrents browser (Trusted/1080p/720p/Batch filters, Relay, Stage, TorrServe Stream)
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
    modifier: Modifier = Modifier,
    onFindReleasesWithCategory: ((query: String, categoryCode: String) -> Unit)? = null,
    onOpenReleaseDetails: (String) -> Unit = {},
    onOpenNyaaPortal: (String) -> Unit = {},
    onStageRelease: (title: String, link: String) -> Unit = { _, _ -> },
    onSearchNyaaReleases: (suspend (query: String, categoryCode: String, filterMode: String) -> List<InlineNyaaReleaseItem>)? = null,
    onPlayVideoWithSource: ((anilistId: Int, title: String, episodeNumber: Int, coverUrl: String?, sourceUri: String?, subtitleUri: String?) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AniFlowTheme.colors
    val store = remember { UserAnimeLibraryStore.getInstance(context) }
    val libState by store.state.collectAsState()
    val brokerSettings by remember { com.aniflow.core.ui.settings.AppBrokerPreferences.getInstance(context) }.state.collectAsState()

    var detail by remember(anilistId) { mutableStateOf<AnimeFullDetail?>(null) }
    var isLoading by remember(anilistId) { mutableStateOf(true) }
    var errorMessage by remember(anilistId) { mutableStateOf<String?>(null) }
    var synopsisExpanded by remember { mutableStateOf(false) }
    var showStatusSheet by remember { mutableStateOf(false) }
    var showListDialog by remember { mutableStateOf(false) }
    var notesDraft by remember(anilistId) { mutableStateOf("") }
    var notesInitialized by remember(anilistId) { mutableStateOf(false) }

    var malStats by remember(anilistId) { mutableStateOf<com.aniflow.core.ui.anime.MalLiveStats?>(null) }
    var localVideosByEp by remember(anilistId) { mutableStateOf<Map<Int, com.aniflow.core.ui.media.LocalMediaFile>>(emptyMap()) }
    var nyaaReleases by remember(anilistId) { mutableStateOf<List<InlineNyaaReleaseItem>>(emptyList()) }
    var nyaaLoaded by remember(anilistId) { mutableStateOf(false) }
    var nyaaLoading by remember(anilistId) { mutableStateOf(false) }
    var nyaaFilterChip by remember(anilistId) { mutableStateOf("all") } // all, trusted, 1080p, 720p, batch
    var relayTarget by remember { mutableStateOf<InlineNyaaReleaseItem?>(null) }
    var batchRelayTarget by remember { mutableStateOf<Pair<String, List<InlineNyaaReleaseItem>>?>(null) }
    var torrServeTarget by remember { mutableStateOf<InlineNyaaReleaseItem?>(null) }
    var episodePickerTarget by remember(anilistId) { mutableStateOf<Int?>(null) }
    var episodeReleasesCache by remember(anilistId) { mutableStateOf<Map<Int, List<InlineNyaaReleaseItem>>>(emptyMap()) }
    var episodePickerLoading by remember { mutableStateOf(false) }
    var episodePickerError by remember { mutableStateOf<String?>(null) }
    var showMissingBatchSheet by remember(anilistId) { mutableStateOf(false) }
    var missingBatchLoading by remember { mutableStateOf(false) }

    val loadDetail: (Boolean) -> Unit = { force ->
        scope.launch {
            isLoading = detail == null
            errorMessage = null
            val res = AnimeCatalogRepository.fetchAnimeDetail(anilistId, forceRefresh = force, context = context)
            if (res.isSuccess) detail = res.getOrNull()
            else errorMessage = res.exceptionOrNull()?.message ?: "Failed to load anime"
            isLoading = false
        }
    }

    LaunchedEffect(anilistId) { loadDetail(false) }

    // Load live MAL stats + scan local downloaded video files once detail loads
    LaunchedEffect(detail?.item?.anilistId, detail?.item?.malId, detail?.isFromCache) {
        val loaded = detail ?: return@LaunchedEffect
        val item = loaded.item
        val mid = item.malId
        if (mid != null && mid > 0) {
            store.updateEntryMalId(item.anilistId, mid)
            // Avoid redundant Jikan request when detail itself came from Jikan fallback or cache
            if (anilistId > 0 && !loaded.isFromCache) {
                malStats = com.aniflow.core.ui.anime.MalIntegrationRepository.fetchMalLiveStats(mid)
            }
        }
        val scanned = com.aniflow.core.ui.media.LocalMediaResolver.scanAllVideos(context)
        localVideosByEp = com.aniflow.core.ui.media.LocalMediaResolver.findVideosForAnime(scanned, item)
    }

    val loadNyaaForAnime: (Boolean) -> Unit = { forceBatch ->
        val item = detail?.item
        val searcher = onSearchNyaaReleases
        if (item != null && searcher != null) {
            val plan = com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaSearchPlan(
                item = item,
                preferBatch = forceBatch
            )
            scope.launch {
                nyaaLoading = true
                val filterMode = if (nyaaFilterChip == "trusted" || brokerSettings.nyaaTrustedOnly) "2" else "0"
                val primary = runCatching { searcher(plan.primaryQuery, plan.categoryCode, filterMode) }.getOrDefault(emptyList())
                val resolved = if (primary.isNotEmpty() || plan.alternativeQueries.isEmpty()) {
                    primary
                } else {
                    runCatching { searcher(plan.alternativeQueries.first(), plan.categoryCode, filterMode) }.getOrDefault(emptyList())
                }
                nyaaReleases = (resolved + nyaaReleases).distinctBy { it.infoHash?.lowercase(Locale.ROOT) ?: it.id }
                nyaaLoaded = true
                nyaaLoading = false
            }
        }
    }

    val loadNyaaForEpisode: (Int, Boolean) -> Unit = { epNum, force ->
        val item = detail?.item
        val searcher = onSearchNyaaReleases
        episodePickerTarget = epNum
        episodePickerError = null
        val cached = episodeReleasesCache[epNum]
        if (item != null && searcher != null && (force || cached == null)) {
            val epPlan = com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaSearchPlan(
                item = item,
                episodeNumber = epNum
            )
            scope.launch {
                episodePickerLoading = true
                val merged = mutableListOf<InlineNyaaReleaseItem>()
                val epFilter = if (brokerSettings.nyaaTrustedOnly) "2" else "0"
                val primary = runCatching { searcher(epPlan.primaryQuery, epPlan.categoryCode, epFilter) }.getOrElse {
                    episodePickerError = it.message
                    emptyList()
                }
                merged += primary
                // Try alternative title query if primary returned few results
                if (merged.size < 3) {
                    epPlan.alternativeQueries.take(2).forEach { altQ ->
                        if (merged.size < 5) {
                            merged += runCatching { searcher(altQ, epPlan.categoryCode, epFilter) }.getOrDefault(emptyList())
                        }
                    }
                }
                // Include already-loaded series/batch releases so batch packs covering this episode appear too
                merged += nyaaReleases
                val deduped = merged.distinctBy { it.infoHash?.takeIf(String::isNotBlank)?.lowercase(Locale.ROOT) ?: it.id }
                episodeReleasesCache = episodeReleasesCache + (epNum to deduped)
                if (deduped.isNotEmpty() && nyaaReleases.isEmpty()) {
                    nyaaReleases = deduped
                    nyaaLoaded = true
                }
                episodePickerLoading = false
            }
        }
    }

    val openMissingBatch: () -> Unit = {
        val item = detail?.item
        val searcher = onSearchNyaaReleases
        showMissingBatchSheet = true
        if (item != null && searcher != null && nyaaReleases.isEmpty()) {
            scope.launch {
                missingBatchLoading = true
                val normalPlan = com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaSearchPlan(item, preferBatch = false)
                val batchPlan = com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaSearchPlan(item, preferBatch = true)
                val filterMode = if (brokerSettings.nyaaTrustedOnly) "2" else "0"
                val normalRes = runCatching { searcher(normalPlan.primaryQuery, normalPlan.categoryCode, filterMode) }.getOrDefault(emptyList())
                val batchRes = runCatching { searcher(batchPlan.primaryQuery, batchPlan.categoryCode, filterMode) }.getOrDefault(emptyList())
                val combined = (batchRes + normalRes).distinctBy { it.infoHash?.takeIf(String::isNotBlank)?.lowercase(Locale.ROOT) ?: it.id }
                nyaaReleases = combined
                nyaaLoaded = true
                missingBatchLoading = false
            }
        }
    }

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
                                val shareUrl = if (item.anilistId > 0) {
                                    "https://anilist.co/anime/${item.anilistId}"
                                } else {
                                    "https://myanimelist.net/anime/${item.malId ?: -item.anilistId}"
                                }
                                ExternalLinkDispatcher.shareTextSafely(
                                    context,
                                    item.displayTitle,
                                    "${item.displayTitle}\n$shareUrl"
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

            if (d.isFromCache) {
                item(key = "detail_cache_banner") {
                    Surface(
                        color = colors.warning.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CloudOff, contentDescription = null, tint = colors.warning, modifier = Modifier.size(15.dp))
                                Text(
                                    text = stringResource(
                                        if (AniListRequestGuard.isAniListInCooldown() || AniListRequestGuard.lastAniListErrorCode == 429) {
                                            R.string.platform_ratelimit_banner
                                        } else {
                                            R.string.platform_offline_banner
                                        }
                                    ),
                                    fontSize = 11.sp,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "Refresh",
                                tint = colors.primary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { loadDetail(true) }
                            )
                        }
                    }
                }
            }

            // 2. Primary Action Buttons + Live MAL Strip
            item(key = "actions") {
                val nextEp = (trackedEntry?.watchedEpisodes ?: 0) + 1
                val localNext = localVideosByEp[nextEp] ?: localVideosByEp.entries.minByOrNull { it.key }?.value
                val nyaaPlan = remember(item) {
                    com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaSearchPlan(item)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val targetEp = localNext?.parsed?.episodeNumber ?: nextEp
                                if (onPlayVideoWithSource != null && localNext != null) {
                                    onPlayVideoWithSource(
                                        item.anilistId,
                                        item.displayTitle,
                                        targetEp,
                                        item.bannerUrl ?: item.coverUrl,
                                        localNext.uriString,
                                        localNext.subtitleUriString
                                    )
                                } else {
                                    onPlayVideo(item.anilistId, item.displayTitle, targetEp, item.bannerUrl ?: item.coverUrl)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (localNext != null) "Play EP ${localNext.parsed.episodeNumber ?: nextEp}" else stringResource(R.string.detail_play_video),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (onFindReleasesWithCategory != null) {
                                    onFindReleasesWithCategory(nyaaPlan.primaryQuery, nyaaPlan.categoryCode)
                                } else {
                                    onFindReleases(nyaaPlan.primaryQuery)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.primary),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = colors.primary, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(stringResource(R.string.detail_find_releases), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                        }
                    }

                    // Live MyAnimeList Badge Strip
                    val malId = item.malId
                    if (malId != null && malId > 0) {
                        val ms = malStats
                        Surface(
                            color = colors.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    ExternalLinkDispatcher.openExternalUrl(
                                        context,
                                        ms?.malUrl ?: com.aniflow.core.common.anime.UnifiedCategoryBridge.buildMalAnimeUrl(malId),
                                        "MyAnimeList"
                                    )
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(color = Color(0xFF2E51A2), shape = RoundedCornerShape(6.dp)) {
                                        Text("MAL", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                    val statsLabel = listOfNotNull(
                                        ms?.score?.let { stringResource(R.string.mal_score_label, String.format(Locale.US, "%.2f", it)) },
                                        ms?.rank?.let { stringResource(R.string.mal_rank_label, it) },
                                        "#$malId"
                                    ).joinToString(" • ")
                                    Text(statsLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                }
                                Text(stringResource(R.string.mal_open_page) + " ↗", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                            }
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

            // 7. Interactive Episodes List (Local Downloaded badge + Direct Nyaa Download + Search)
            if (episodeNumbers.isNotEmpty()) {
                val watchedSet = trackedEntry?.watchedEpisodeNumbers ?: emptySet()
                val missingEpisodes = episodeNumbers.filter { it !in watchedSet }
                item(key = "episodes_header") {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = "${stringResource(R.string.detail_episodes)} (${trackedEntry?.watchedEpisodes ?: 0}/${episodeNumbers.size})",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary
                        )
                        val missingPlan = remember(item, trackedEntry?.watchedEpisodes) {
                            com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaSearchPlan(item, preferBatch = true)
                        }
                        if (missingEpisodes.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (onSearchNyaaReleases != null) {
                                    Surface(
                                        color = colors.primary,
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.clickable { openMissingBatch() }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(13.dp))
                                            Text(
                                                text = stringResource(R.string.detail_download_missing),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.onPrimary
                                            )
                                        }
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        if (onFindReleasesWithCategory != null) {
                                            onFindReleasesWithCategory(missingPlan.primaryQuery, missingPlan.categoryCode)
                                        } else {
                                            onFindReleases(missingPlan.primaryQuery)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Text(stringResource(R.string.detail_missing_eps_nyaa), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                                }
                            }
                        }
                    }
                }
                items(episodeNumbers, key = { "ep_$it" }) { epNum ->
                    val meta = epMetaByNum[epNum]
                    val watched = trackedEntry?.watchedEpisodeNumbers?.contains(epNum) == true
                    val localFile = localVideosByEp[epNum]
                    val hasCachedMatch = episodeReleasesCache[epNum]?.isNotEmpty() == true
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            when {
                                localFile != null -> colors.primary.copy(alpha = 0.6f)
                                watched -> colors.success.copy(alpha = 0.5f)
                                else -> colors.border
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clickable {
                                if (onPlayVideoWithSource != null && localFile != null) {
                                    onPlayVideoWithSource(
                                        item.anilistId,
                                        item.displayTitle,
                                        epNum,
                                        meta?.thumbnailUrl ?: item.coverUrl,
                                        localFile.uriString,
                                        localFile.subtitleUriString
                                    )
                                } else {
                                    onPlayVideo(item.anilistId, item.displayTitle, epNum, meta?.thumbnailUrl ?: item.coverUrl)
                                }
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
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
                                Surface(color = if (localFile != null) colors.primary else colors.primarySubtle, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        "$epNum",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (localFile != null) colors.onPrimary else colors.primary,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(meta?.title ?: "Episode $epNum", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (localFile != null) {
                                        Surface(color = colors.success.copy(alpha = 0.16f), shape = RoundedCornerShape(4.dp)) {
                                            Text(
                                                stringResource(R.string.local_downloaded_badge),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = colors.success,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    } else if (hasCachedMatch) {
                                        Surface(color = colors.primarySubtle, shape = RoundedCornerShape(4.dp)) {
                                            Text(
                                                stringResource(R.string.detail_nyaa_ready_badge),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.primary,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    meta?.siteName?.let { Text(it, fontSize = 9.5.sp, color = colors.textMuted) }
                                }
                            }
                            // Direct in-place Nyaa Download button
                            if (onSearchNyaaReleases != null) {
                                IconButton(
                                    onClick = { loadNyaaForEpisode(epNum, false) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Download,
                                        contentDescription = stringResource(R.string.detail_ep_download_btn),
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    val epPlan = com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaSearchPlan(item, episodeNumber = epNum)
                                    if (onFindReleasesWithCategory != null) {
                                        onFindReleasesWithCategory(epPlan.primaryQuery, epPlan.categoryCode)
                                    } else {
                                        onFindReleases(epPlan.primaryQuery)
                                    }
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = stringResource(R.string.detail_search_ep_nyaa, epNum),
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(onClick = { store.toggleEpisodeWatched(item, epNum) }, modifier = Modifier.size(32.dp)) {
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

            // 7b. Embedded Live Nyaa Torrents Section
            if (onSearchNyaaReleases != null) {
                item(key = "embedded_nyaa_section") {
                    val basePlan = remember(item) {
                        com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaSearchPlan(item)
                    }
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
                                Text(stringResource(R.string.detail_nyaa_torrents), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                                TextButton(
                                    onClick = {
                                        val portalUrl = com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaPortalUrl(
                                            baseMirror = brokerSettings.nyaaMirrorUrl,
                                            query = basePlan.primaryQuery,
                                            categoryCode = basePlan.categoryCode
                                        )
                                        onOpenNyaaPortal(portalUrl)
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Text("Nyaa ↗", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(
                                    listOf("all" to "All", "trusted" to "Trusted", "1080p" to "1080p", "720p" to "720p", "batch" to "Batch"),
                                    key = { it.first }
                                ) { (chipKey, chipLabel) ->
                                    val active = nyaaFilterChip == chipKey
                                    FilterChip(
                                        selected = active,
                                        onClick = {
                                            nyaaFilterChip = chipKey
                                            if (chipKey == "trusted" || chipKey == "batch") {
                                                loadNyaaForAnime(chipKey == "batch")
                                            }
                                        },
                                        label = { Text(chipLabel, fontSize = 10.5.sp, fontWeight = FontWeight.Bold) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary),
                                        shape = RoundedCornerShape(50)
                                    )
                                }
                            }

                            val filteredReleases = remember(nyaaReleases, nyaaFilterChip) {
                                nyaaReleases.filter { rel ->
                                    when (nyaaFilterChip) {
                                        "trusted" -> rel.isTrusted
                                        "1080p" -> rel.resolution?.contains("1080") == true || rel.title.contains("1080p", true)
                                        "720p" -> rel.resolution?.contains("720") == true || rel.title.contains("720p", true)
                                        "batch" -> rel.isBatch || rel.title.contains("batch", true) || rel.title.contains("complete", true)
                                        else -> true
                                    }
                                }.take(12)
                            }

                            when {
                                nyaaLoading -> {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
                                        CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(24.dp))
                                    }
                                }
                                !nyaaLoaded -> {
                                    Button(
                                        onClick = { loadNyaaForAnime(false) },
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.primarySubtle, contentColor = colors.primary),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.detail_load_torrents), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                                filteredReleases.isEmpty() -> {
                                    Text("No releases matched this filter.", fontSize = 12.sp, color = colors.textMuted)
                                    TextButton(onClick = { loadNyaaForAnime(false) }) {
                                        Text("Retry", color = colors.primary, fontWeight = FontWeight.Bold)
                                    }
                                }
                                else -> {
                                    filteredReleases.forEach { rel ->
                                        Surface(
                                            color = colors.surfaceVariant.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, if (rel.isTrusted) colors.success.copy(alpha = 0.45f) else colors.border),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenReleaseDetails(rel.id) }
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(10.dp)) {
                                                Text(rel.title, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    if (rel.isTrusted) Text("✓ Trusted", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = colors.success)
                                                    Text("▲ ${rel.seeders}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.success)
                                                    Text("▼ ${rel.leechers}", fontSize = 10.sp, color = colors.textMuted)
                                                    Text(rel.sizeFormatted, fontSize = 10.sp, color = colors.textSecondary)
                                                    if (rel.isBatch) Text("BATCH", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary)
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                                    Button(
                                                        onClick = { relayTarget = rel },
                                                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                        shape = RoundedCornerShape(50),
                                                        modifier = Modifier.height(28.dp)
                                                    ) { Text(stringResource(R.string.detail_ep_download_btn), fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                                                    OutlinedButton(
                                                        onClick = {
                                                            val link = rel.magnetUrl ?: rel.torrentUrl.orEmpty()
                                                            if (link.isNotBlank()) {
                                                                onStageRelease(rel.title, link)
                                                                Toast.makeText(context, "Staged in Relay Queue", Toast.LENGTH_SHORT).show()
                                                            }
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                        shape = RoundedCornerShape(50),
                                                        modifier = Modifier.height(28.dp)
                                                    ) { Text("+ Queue", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                                                    if (!rel.torrentUrl.isNullOrBlank()) {
                                                        OutlinedButton(
                                                            onClick = {
                                                                com.aniflow.core.ui.util.TorrentClientBridge.downloadTorrentFileDirectly(
                                                                    context, rel.torrentUrl, rel.title
                                                                )
                                                            },
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                            shape = RoundedCornerShape(50),
                                                            modifier = Modifier.height(28.dp)
                                                        ) { Text(".torrent", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                                                    }
                                                    if (brokerSettings.torrServeUrl.isNotBlank() && (!rel.magnetUrl.isNullOrBlank() || !rel.torrentUrl.isNullOrBlank())) {
                                                        Button(
                                                            onClick = { torrServeTarget = rel },
                                                            colors = ButtonDefaults.buttonColors(containerColor = colors.success.copy(alpha = 0.16f), contentColor = colors.success),
                                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                            shape = RoundedCornerShape(50),
                                                            modifier = Modifier.height(28.dp)
                                                        ) { Text("Stream", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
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

    relayTarget?.let { rel ->
        val uri = rel.magnetUrl ?: rel.torrentUrl
        if (!uri.isNullOrBlank()) {
            com.aniflow.core.ui.components.TorrentClientDispatchModal(
                batchTitle = rel.title,
                items = listOf(rel.title to uri),
                torrentFallbackItems = rel.torrentUrl?.let { listOf(rel.title to it) } ?: emptyList(),
                onDismiss = { relayTarget = null }
            )
        } else {
            relayTarget = null
        }
    }

    torrServeTarget?.let { rel ->
        val uri = rel.magnetUrl ?: rel.torrentUrl
        if (!uri.isNullOrBlank() && brokerSettings.torrServeUrl.isNotBlank()) {
            com.aniflow.core.ui.components.TorrServeFilePickerSheet(
                torrServeBaseUrl = brokerSettings.torrServeUrl,
                magnetOrTorrentLink = uri,
                releaseTitle = rel.title,
                posterUrl = detail?.item?.coverUrl,
                onPlayStream = { streamUrl, streamTitle, ep ->
                    if (onPlayVideoWithSource != null) {
                        onPlayVideoWithSource(
                            anilistId,
                            streamTitle,
                            ep,
                            detail?.item?.coverUrl,
                            streamUrl,
                            null
                        )
                    } else {
                        onPlayVideo(anilistId, streamTitle, ep, detail?.item?.coverUrl)
                    }
                },
                onDismiss = { torrServeTarget = null }
            )
        } else {
            torrServeTarget = null
        }
    }

    batchRelayTarget?.let { (batchTitle, list) ->
        val pairs = list.mapNotNull { rel ->
            val uri = rel.magnetUrl ?: rel.torrentUrl
            if (!uri.isNullOrBlank()) rel.title to uri else null
        }
        val torrentPairs = list.mapNotNull { rel ->
            val url = rel.torrentUrl
            if (!url.isNullOrBlank()) rel.title to url else null
        }
        if (pairs.isNotEmpty()) {
            com.aniflow.core.ui.components.TorrentClientDispatchModal(
                batchTitle = batchTitle,
                items = pairs,
                torrentFallbackItems = torrentPairs,
                onDismiss = { batchRelayTarget = null }
            )
        } else {
            batchRelayTarget = null
        }
    }

    val currentDetailForSheets = detail
    episodePickerTarget?.let { epNum ->
        if (currentDetailForSheets != null) {
            val animeItem = currentDetailForSheets.item
            val epPlan = remember(animeItem, epNum) {
                com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaSearchPlan(animeItem, episodeNumber = epNum)
            }
            val portalUrl = remember(brokerSettings.nyaaMirrorUrl, epPlan) {
                com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaPortalUrl(
                    baseMirror = brokerSettings.nyaaMirrorUrl,
                    query = epPlan.primaryQuery,
                    categoryCode = epPlan.categoryCode
                )
            }
            EpisodeNyaaPickerSheet(
                anime = animeItem,
                episodeNumber = epNum,
                releases = episodeReleasesCache[epNum] ?: emptyList(),
                isLoading = episodePickerLoading,
                errorText = episodePickerError,
                hideRemakes = brokerSettings.nyaaHideRemakes,
                showTorrServeStream = brokerSettings.torrServeUrl.isNotBlank(),
                portalUrl = portalUrl,
                onRetry = { loadNyaaForEpisode(epNum, true) },
                onOpenFullSearch = {
                    episodePickerTarget = null
                    if (onFindReleasesWithCategory != null) {
                        onFindReleasesWithCategory(epPlan.primaryQuery, epPlan.categoryCode)
                    } else {
                        onFindReleases(epPlan.primaryQuery)
                    }
                },
                onOpenNyaaPortal = { url ->
                    episodePickerTarget = null
                    onOpenNyaaPortal(url)
                },
                onOpenReleaseDetails = { releaseId ->
                    episodePickerTarget = null
                    onOpenReleaseDetails(releaseId)
                },
                onRelayRelease = { rel ->
                    episodePickerTarget = null
                    relayTarget = rel
                },
                onStageRelease = { rel ->
                    val link = rel.magnetUrl ?: rel.torrentUrl.orEmpty()
                    if (link.isNotBlank()) onStageRelease(rel.title, link)
                },
                onStreamRelease = { rel ->
                    episodePickerTarget = null
                    torrServeTarget = rel
                },
                onDismiss = { episodePickerTarget = null }
            )
        } else {
            episodePickerTarget = null
        }
    }

    if (showMissingBatchSheet && currentDetailForSheets != null) {
        val animeItem = currentDetailForSheets.item
        val allEpNums = remember(currentDetailForSheets.streamingEpisodes, animeItem.episodes) {
            val epCount = animeItem.episodes
            when {
                currentDetailForSheets.streamingEpisodes.isNotEmpty() -> currentDetailForSheets.streamingEpisodes.map { it.number }
                epCount != null && epCount > 0 -> (1..epCount.coerceAtMost(150)).toList()
                else -> emptyList()
            }
        }
        val missingEps = remember(allEpNums, trackedEntry?.watchedEpisodeNumbers) {
            val watchedSet = trackedEntry?.watchedEpisodeNumbers ?: emptySet()
            allEpNums.filter { it !in watchedSet }
        }
        val batchPlan = remember(animeItem) {
            com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaSearchPlan(animeItem, preferBatch = true)
        }
        val portalUrl = remember(brokerSettings.nyaaMirrorUrl, batchPlan) {
            com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaPortalUrl(
                baseMirror = brokerSettings.nyaaMirrorUrl,
                query = batchPlan.primaryQuery,
                categoryCode = batchPlan.categoryCode
            )
        }
        MissingEpisodesBatchSheet(
            anime = animeItem,
            missingEpisodes = missingEps,
            pool = nyaaReleases,
            isLoading = missingBatchLoading,
            hideRemakes = brokerSettings.nyaaHideRemakes,
            trustedOnly = brokerSettings.nyaaTrustedOnly,
            portalUrl = portalUrl,
            onOpenNyaaPortal = { url ->
                showMissingBatchSheet = false
                onOpenNyaaPortal(url)
            },
            onOpenFullSearch = {
                showMissingBatchSheet = false
                if (onFindReleasesWithCategory != null) {
                    onFindReleasesWithCategory(batchPlan.primaryQuery, batchPlan.categoryCode)
                } else {
                    onFindReleases(batchPlan.primaryQuery)
                }
            },
            onRelaySingle = { rel ->
                showMissingBatchSheet = false
                relayTarget = rel
            },
            onRelayBatch = { title, items ->
                showMissingBatchSheet = false
                batchRelayTarget = title to items
            },
            onStageMultiple = { items ->
                items.forEach { rel ->
                    val link = rel.magnetUrl ?: rel.torrentUrl.orEmpty()
                    if (link.isNotBlank()) onStageRelease(rel.title, link)
                }
            },
            onPickEpisode = { epNum ->
                showMissingBatchSheet = false
                loadNyaaForEpisode(epNum, false)
            },
            onDismiss = { showMissingBatchSheet = false }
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
