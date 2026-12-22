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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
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
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableStateListOf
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
import com.aniflow.core.common.anime.AnimeWatchOrderBuilder
import com.aniflow.core.common.anime.CatalogSource
import com.aniflow.core.common.anime.EpisodeGuideEntry
import com.aniflow.core.common.anime.ExternalAnimeLink
import com.aniflow.core.common.anime.ExternalAnimeSiteRegistry
import com.aniflow.core.common.anime.ExternalSiteCategory
import com.aniflow.core.common.anime.SeaDexReleasePick
import com.aniflow.core.ui.R
import com.aniflow.core.ui.anime.AnimeCatalogRepository
import com.aniflow.core.ui.anime.ExternalIntegrationsRepository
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
    var nyaaFilterChip by remember(anilistId) { mutableStateOf("all") } // all, 1080p, 720p, 480p, hevc, dual, batch, trusted
    var nyaaGroupFilter by remember(anilistId) { mutableStateOf<String?>(null) }
    var nyaaSortMode by remember(anilistId) { mutableStateOf(BatchSortMode.BEST_MATCH) }
    val selectedInlineIds = remember(anilistId) { mutableStateListOf<String>() }
    var relayTarget by remember { mutableStateOf<InlineNyaaReleaseItem?>(null) }
    var batchRelayTarget by remember { mutableStateOf<Pair<String, List<InlineNyaaReleaseItem>>?>(null) }
    var torrServeTarget by remember { mutableStateOf<InlineNyaaReleaseItem?>(null) }
    var episodePickerTarget by remember(anilistId) { mutableStateOf<Int?>(null) }
    var episodeReleasesCache by remember(anilistId) { mutableStateOf<Map<Int, List<InlineNyaaReleaseItem>>>(emptyMap()) }
    var episodePickerLoading by remember { mutableStateOf(false) }
    var episodePickerError by remember { mutableStateOf<String?>(null) }
    var showMissingBatchSheet by remember(anilistId) { mutableStateOf(false) }
    var missingBatchLoading by remember { mutableStateOf(false) }
    var seadexPicks by remember(anilistId) { mutableStateOf<List<SeaDexReleasePick>>(emptyList()) }
    var episodeGuide by remember(anilistId) { mutableStateOf<Map<Int, EpisodeGuideEntry>>(emptyMap()) }
    var hideFillers by remember(brokerSettings.hideFillerEpisodesDefault) { mutableStateOf(brokerSettings.hideFillerEpisodesDefault) }
    var showExternalSitesSheet by remember { mutableStateOf(false) }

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

    LaunchedEffect(anilistId) {
        loadDetail(false)
        if (anilistId > 0) {
            seadexPicks = ExternalIntegrationsRepository.fetchSeaDexBestReleases(anilistId)
        }
    }

    // Load live MAL stats + Jikan episode guide + scan local downloaded video files once detail loads
    LaunchedEffect(detail?.item?.anilistId, detail?.item?.malId, detail?.source) {
        val loaded = detail ?: return@LaunchedEffect
        val item = loaded.item
        val mid = item.malId
        if (mid != null && mid > 0) {
            store.updateEntryMalId(item.anilistId, mid)
            // Avoid redundant Jikan request when detail itself came live from Jikan/MAL or cache
            if (anilistId > 0 && loaded.source == CatalogSource.ANILIST_LIVE) {
                malStats = com.aniflow.core.ui.anime.MalIntegrationRepository.fetchMalLiveStats(mid)
            }
            episodeGuide = ExternalIntegrationsRepository.fetchJikanEpisodeGuide(mid)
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

    val searchGroupOnNyaa: (String, Int?) -> Unit = { groupName, epNum ->
        val item = detail?.item
        val searcher = onSearchNyaaReleases
        val cleanGroup = groupName.trim()
        if (item != null && searcher != null && cleanGroup.isNotBlank()) {
            val basePlan = com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaSearchPlan(
                item = item,
                episodeNumber = epNum
            )
            val baseQuery = basePlan.primaryQuery
            val groupQuery = "$cleanGroup $baseQuery".trim()
            scope.launch {
                if (epNum != null) episodePickerLoading = true else {
                    nyaaLoading = true
                    missingBatchLoading = true
                }
                val fetched = runCatching { searcher(groupQuery, basePlan.categoryCode, "0") }.getOrDefault(emptyList())
                val mergedSeries = (fetched + nyaaReleases).distinctBy { it.infoHash?.takeIf(String::isNotBlank)?.lowercase(Locale.ROOT) ?: it.id }
                nyaaReleases = mergedSeries
                nyaaLoaded = true
                if (epNum != null) {
                    val prev = episodeReleasesCache[epNum].orEmpty()
                    val mergedEp = (fetched + prev).distinctBy { it.infoHash?.takeIf(String::isNotBlank)?.lowercase(Locale.ROOT) ?: it.id }
                    episodeReleasesCache = episodeReleasesCache + (epNum to mergedEp)
                    episodePickerLoading = false
                } else {
                    nyaaLoading = false
                    missingBatchLoading = false
                }
                if (fetched.isEmpty()) {
                    Toast.makeText(context, "No $cleanGroup releases found on page 1 — tap Nyaa ↗ for full search", Toast.LENGTH_SHORT).show()
                }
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
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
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

            if (d.source != CatalogSource.ANILIST_LIVE) {
                val isLiveMal = d.source == CatalogSource.JIKAN_MAL_LIVE
                item(key = "detail_source_banner") {
                    Surface(
                        color = if (isLiveMal) colors.success.copy(alpha = 0.12f) else colors.warning.copy(alpha = 0.14f),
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
                                Icon(
                                    imageVector = if (isLiveMal) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                    contentDescription = null,
                                    tint = if (isLiveMal) colors.success else colors.warning,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(
                                        if (isLiveMal) R.string.platform_live_mal_banner else R.string.platform_offline_banner
                                    ),
                                    fontSize = 11.sp,
                                    fontWeight = if (isLiveMal) FontWeight.SemiBold else FontWeight.Normal,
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
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = stringResource(R.string.detail_add_to_list), tint = colors.textSecondary)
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

            // 4b. External Sites & Subtitles Hub (Trackers, AR/EN Subtitles, Indexers, Themes)
            item(key = "external_sites_hub") {
                val externalLinks = remember(item, brokerSettings.nyaaMirrorUrl) {
                    ExternalAnimeSiteRegistry.buildLinksForAnime(item, brokerSettings.nyaaMirrorUrl)
                }
                val featuredLinks = remember(externalLinks) {
                    externalLinks.filter { it.id in setOf("subdl", "opensubtitles", "animetosho", "seadex", "livechart", "animethemes", "anidb", "kitsu") }
                }
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 12.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.detail_external_hub), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                                Text(stringResource(R.string.detail_external_hub_sub), fontSize = 10.5.sp, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            TextButton(
                                onClick = { showExternalSitesSheet = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(stringResource(R.string.home_see_all), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                            }
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(featuredLinks, key = { it.id }) { link ->
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, if (link.supportsInAppPortal) colors.primary.copy(alpha = 0.45f) else colors.border),
                                    modifier = Modifier.clickable {
                                        if (link.supportsInAppPortal) onOpenNyaaPortal(link.url)
                                        else ExternalLinkDispatcher.openExternalUrl(context, link.url, link.name)
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Surface(color = colors.primarySubtle, shape = RoundedCornerShape(4.dp)) {
                                            Text(
                                                link.badge,
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = colors.primary,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                        Text(link.name, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1)
                                    }
                                }
                            }
                        }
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

            // 7. Interactive Episodes List (Local Downloaded badge + Jikan Filler Guide + Direct Nyaa Download)
            if (episodeNumbers.isNotEmpty()) {
                val watchedSet = trackedEntry?.watchedEpisodeNumbers ?: emptySet()
                val fillerCount = episodeNumbers.count { episodeGuide[it]?.isFiller == true }
                val visibleEpisodes = if (hideFillers) episodeNumbers.filter { episodeGuide[it]?.isFiller != true } else episodeNumbers
                val missingEpisodes = visibleEpisodes.filter { it !in watchedSet }
                item(key = "episodes_header") {
                    val watchedCount = (trackedEntry?.watchedEpisodes ?: 0).coerceIn(0, episodeNumbers.size)
                    val progressFraction = if (episodeNumbers.isNotEmpty()) watchedCount.toFloat() / episodeNumbers.size.toFloat() else 0f
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${stringResource(R.string.detail_episodes)} ($watchedCount/${episodeNumbers.size})",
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
                        if (fillerCount > 0) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(
                                    selected = hideFillers,
                                    onClick = { hideFillers = !hideFillers },
                                    label = { Text(stringResource(R.string.detail_hide_fillers, fillerCount), fontSize = 10.5.sp, fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.warning.copy(alpha = 0.22f), selectedLabelColor = colors.warning),
                                    shape = RoundedCornerShape(50)
                                )
                                if (hideFillers) {
                                    Text(
                                        text = stringResource(R.string.detail_fillers_hidden_count, fillerCount),
                                        fontSize = 10.5.sp,
                                        color = colors.textMuted
                                    )
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            color = if (progressFraction >= 1f) colors.success else colors.primary,
                            trackColor = colors.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }
                items(visibleEpisodes, key = { "ep_$it" }) { epNum ->
                    val meta = epMetaByNum[epNum]
                    val guide = episodeGuide[epNum]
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
                                guide?.isFiller == true -> colors.warning.copy(alpha = 0.45f)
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
                                Text(
                                    guide?.title ?: meta?.title ?: "Episode $epNum",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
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
                                    if (guide?.isFiller == true) {
                                        Surface(color = colors.warning.copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp)) {
                                            Text(
                                                stringResource(R.string.detail_filler_badge),
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = colors.warning,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    } else if (guide?.isRecap == true) {
                                        Surface(color = colors.surfaceVariant, shape = RoundedCornerShape(4.dp)) {
                                            Text(
                                                stringResource(R.string.detail_recap_badge),
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textMuted,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    guide?.airedDate?.let { Text(it, fontSize = 9.5.sp, color = colors.textMuted) }
                                        ?: meta?.siteName?.let { Text(it, fontSize = 9.5.sp, color = colors.textMuted) }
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

            // 7b. Embedded Live Nyaa Torrents Section (Quality + Group Source + Sort + Multi-Select Batch)
            if (onSearchNyaaReleases != null) {
                item(key = "embedded_nyaa_section") {
                    val basePlan = remember(item) {
                        com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaSearchPlan(item)
                    }
                    val isArabic = remember { Locale.getDefault().language == "ar" }
                    val rankedPool = remember(item, nyaaReleases, brokerSettings.nyaaHideRemakes) {
                        rankInlineReleasesForAnime(
                            anime = item,
                            releases = nyaaReleases,
                            hideRemakes = brokerSettings.nyaaHideRemakes
                        )
                    }
                    val detectedGroups = remember(rankedPool) { extractReleaseGroups(rankedPool) }
                    val groupChipOptions = remember(detectedGroups) {
                        val existingKeys = detectedGroups.map { it.name.lowercase(Locale.ROOT) }.toSet()
                        val presets = POPULAR_NYAA_GROUPS
                            .filter { it.lowercase(Locale.ROOT) !in existingKeys }
                            .map { ReleaseGroupStat(name = it, count = 0, minSizeBytes = null) }
                        (detectedGroups + presets).take(10)
                    }
                    val filteredReleases = remember(rankedPool, nyaaFilterChip, nyaaGroupFilter, nyaaSortMode) {
                        sortRankedReleases(
                            rankedPool.filter {
                                matchesQualityFilter(it, nyaaFilterChip) &&
                                    matchesGroupFilter(it, nyaaGroupFilter)
                            },
                            nyaaSortMode
                        ).take(20)
                    }
                    val selectedEntries = remember(filteredReleases, selectedInlineIds.toList()) {
                        val idSet = selectedInlineIds.toSet()
                        filteredReleases.filter { it.item.id in idSet }
                    }
                    val selectedTotalBytes = remember(selectedEntries) {
                        estimateTotalSizeBytes(selectedEntries.map { it.item })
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
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(stringResource(R.string.detail_nyaa_torrents), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                                    if (nyaaReleases.isNotEmpty()) {
                                        Surface(color = colors.primarySubtle, shape = RoundedCornerShape(50)) {
                                            Text(
                                                text = "${filteredReleases.size}/${rankedPool.size}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.primary,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (nyaaLoaded) {
                                        IconButton(onClick = { loadNyaaForAnime(nyaaFilterChip == "batch") }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.primary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            val portalUrl = com.aniflow.core.common.anime.UnifiedCategoryBridge.buildNyaaPortalUrl(
                                                baseMirror = brokerSettings.nyaaMirrorUrl,
                                                query = listOfNotNull(nyaaGroupFilter, basePlan.primaryQuery).joinToString(" ").trim(),
                                                categoryCode = basePlan.categoryCode
                                            )
                                            onOpenNyaaPortal(portalUrl)
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text("Nyaa ↗", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                                    }
                                }
                            }

                            // SeaDex Curated Best Release Pill
                            val topSeaDex = seadexPicks.firstOrNull { it.isBest } ?: seadexPicks.firstOrNull()
                            if (topSeaDex != null) {
                                val dualSuffix = if (topSeaDex.isDualAudio) " • Dual Audio" else ""
                                Surface(
                                    color = Color(0xFFFFC107).copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFFFFC107).copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            nyaaGroupFilter = topSeaDex.releaseGroup
                                            searchGroupOnNyaa(topSeaDex.releaseGroup, null)
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.detail_seadex_search_pick, topSeaDex.releaseGroup) + dualSuffix,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFFD49B00),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text("Nyaa ⌕", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                                    }
                                }
                            }

                            // Quality Filter Chips
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(
                                    listOf(
                                        "all" to if (isArabic) "الكل" else "All",
                                        "1080p" to "1080p",
                                        "720p" to "720p",
                                        "480p" to "480p",
                                        "2160p" to "4K",
                                        "hevc" to "HEVC/x265",
                                        "dual" to "Dual Audio",
                                        "batch" to if (isArabic) "حزمة" else "Batch",
                                        "trusted" to if (isArabic) "موثوق" else "Trusted"
                                    ),
                                    key = { "q_${it.first}" }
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

                            // Dynamic Release Group / Uploader Source Filter Row (e.g., Judas, SubsPlease, EMBER)
                            if (nyaaLoaded || groupChipOptions.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item(key = "grp_all") {
                                        FilterChip(
                                            selected = nyaaGroupFilter == null,
                                            onClick = { nyaaGroupFilter = null },
                                            label = { Text(stringResource(R.string.detail_group_all), fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primarySubtle, selectedLabelColor = colors.primary),
                                            shape = RoundedCornerShape(50)
                                        )
                                    }
                                    items(groupChipOptions, key = { "grp_${it.name.lowercase(Locale.ROOT)}" }) { stat ->
                                        val active = nyaaGroupFilter.equals(stat.name, ignoreCase = true)
                                        val chipLabel = when {
                                            stat.count > 0 && stat.minSizeBytes != null -> "${stat.name} (${stat.count} • ${formatCompactBytes(stat.minSizeBytes)})"
                                            stat.count > 0 -> "${stat.name} (${stat.count})"
                                            else -> "${stat.name} ⌕"
                                        }
                                        FilterChip(
                                            selected = active,
                                            onClick = {
                                                if (active) {
                                                    nyaaGroupFilter = null
                                                } else {
                                                    nyaaGroupFilter = stat.name
                                                    if (stat.count == 0) {
                                                        searchGroupOnNyaa(stat.name, null)
                                                    }
                                                }
                                            },
                                            label = { Text(chipLabel, fontSize = 10.sp, fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold) },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primarySubtle, selectedLabelColor = colors.primary),
                                            shape = RoundedCornerShape(50)
                                        )
                                    }
                                }
                            }

                            // Sort Mode Chips + Select All / Clear controls
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(BatchSortMode.entries, key = { "sort_${it.name}" }) { mode ->
                                        val active = nyaaSortMode == mode
                                        Surface(
                                            color = if (active) colors.primary.copy(alpha = 0.16f) else colors.surfaceVariant.copy(alpha = 0.6f),
                                            shape = RoundedCornerShape(50),
                                            border = if (active) BorderStroke(1.dp, colors.primary) else null,
                                            modifier = Modifier.clickable { nyaaSortMode = mode }
                                        ) {
                                            Text(
                                                text = if (isArabic) mode.labelAr else mode.labelEn,
                                                fontSize = 10.sp,
                                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                                color = if (active) colors.primary else colors.textSecondary,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                                if (filteredReleases.isNotEmpty()) {
                                    val allSelected = filteredReleases.all { it.item.id in selectedInlineIds }
                                    TextButton(
                                        onClick = {
                                            if (allSelected) {
                                                selectedInlineIds.clear()
                                            } else {
                                                selectedInlineIds.clear()
                                                selectedInlineIds.addAll(filteredReleases.map { it.item.id })
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text(
                                            text = if (allSelected) (if (isArabic) "إلغاء" else "Clear") else (if (isArabic) "تحديد الكل" else "All"),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primary
                                        )
                                    }
                                }
                            }

                            // Inline Multi-Select Batch Action Bar
                            if (selectedEntries.isNotEmpty()) {
                                Surface(
                                    color = colors.primarySubtle,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            val sizeLabel = if (selectedTotalBytes > 0L) " • ~${formatCompactBytes(selectedTotalBytes)}" else ""
                                            Text(
                                                text = if (isArabic) "${selectedEntries.size} محدد$sizeLabel" else "${selectedEntries.size} selected$sizeLabel",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = colors.primary
                                            )
                                            Text(
                                                text = if (isArabic) "مسح" else "Clear",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textSecondary,
                                                modifier = Modifier.clickable { selectedInlineIds.clear() }
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                            Button(
                                                onClick = {
                                                    val itemsToRelay = selectedEntries.map { it.item }
                                                    batchRelayTarget = "${item.displayTitle} (${itemsToRelay.size})" to itemsToRelay
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.weight(1.3f).height(32.dp)
                                            ) {
                                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(stringResource(R.string.detail_relay_selected, selectedEntries.size), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    selectedEntries.forEach { entry ->
                                                        val link = entry.item.magnetUrl ?: entry.item.torrentUrl.orEmpty()
                                                        if (link.isNotBlank()) onStageRelease(entry.item.title, link)
                                                    }
                                                    Toast.makeText(context, "Staged ${selectedEntries.size} releases in Relay Queue", Toast.LENGTH_SHORT).show()
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.weight(0.9f).height(32.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(13.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text("+ Queue", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                            val torrentPairs = selectedEntries.mapNotNull { entry ->
                                                val url = entry.item.torrentUrl?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                                                entry.item.title to url
                                            }
                                            if (torrentPairs.isNotEmpty()) {
                                                OutlinedButton(
                                                    onClick = {
                                                        com.aniflow.core.ui.util.TorrentClientBridge.batchDownloadTorrentFiles(
                                                            context = context,
                                                            items = torrentPairs,
                                                            subfolderName = item.displayTitle
                                                        )
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    shape = RoundedCornerShape(50),
                                                    modifier = Modifier.height(32.dp)
                                                ) {
                                                    Text(".torrents", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                }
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
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = if (isArabic) "لا توجد إصدارات مطابقة لهذا الفلتر." else "No releases matched this filter.",
                                            fontSize = 12.sp,
                                            color = colors.textMuted
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            val grp = nyaaGroupFilter
                                            if (grp != null) {
                                                Button(
                                                    onClick = { searchGroupOnNyaa(grp, null) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                                    shape = RoundedCornerShape(50),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                    modifier = Modifier.height(30.dp)
                                                ) {
                                                    Text(if (isArabic) "ابحث عن $grp في Nyaa" else "Search $grp on Nyaa", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            TextButton(onClick = { nyaaFilterChip = "all"; nyaaGroupFilter = null; loadNyaaForAnime(false) }) {
                                                Text(if (isArabic) "إعادة التعيين" else "Reset", color = colors.primary, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    filteredReleases.forEachIndexed { idx, entry ->
                                        val rel = entry.item
                                        val isSelected = rel.id in selectedInlineIds
                                        Surface(
                                            color = if (isSelected) colors.primarySubtle.copy(alpha = 0.65f) else colors.surfaceVariant.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = when {
                                                    isSelected -> colors.primary
                                                    rel.isTrusted -> colors.success.copy(alpha = 0.45f)
                                                    else -> colors.border
                                                }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenReleaseDetails(rel.id) }
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(10.dp)) {
                                                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Checkbox(
                                                        checked = isSelected,
                                                        onCheckedChange = { checked ->
                                                            if (checked) {
                                                                if (rel.id !in selectedInlineIds) selectedInlineIds.add(rel.id)
                                                            } else {
                                                                selectedInlineIds.remove(rel.id)
                                                            }
                                                        },
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                    Text(
                                                        rel.title,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.textPrimary,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f).padding(top = 2.dp)
                                                    )
                                                }
                                                val isSeaDexMatch = seadexPicks.any { pick ->
                                                    (!pick.infoHash.isNullOrBlank() && pick.infoHash.equals(rel.infoHash, ignoreCase = true)) ||
                                                        rel.title.trimStart().startsWith("[${pick.releaseGroup}]", ignoreCase = true)
                                                }
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    if (isSeaDexMatch) {
                                                        Surface(
                                                            color = Color(0xFFFFC107).copy(alpha = 0.2f),
                                                            shape = RoundedCornerShape(6.dp),
                                                            border = BorderStroke(0.5.dp, Color(0xFFFFC107))
                                                        ) {
                                                            Text(
                                                                text = stringResource(R.string.detail_seadex_pick),
                                                                fontSize = 9.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = Color(0xFFD49B00),
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                    StructuredReleaseBadgesRow(entry = entry, isBest = idx == 0)
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Text("▲ ${rel.seeders}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.success)
                                                    Text("▼ ${rel.leechers}", fontSize = 10.sp, color = colors.textMuted)
                                                    Text(rel.sizeFormatted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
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

            // 9. Watch-Order Sorted Relations (sequels/prequels/side stories/movies)
            if (d.relations.isNotEmpty()) {
                item(key = "relations") {
                    val isArabic = remember { Locale.getDefault().language == "ar" }
                    val ordered = remember(d.relations) { AnimeWatchOrderBuilder.orderRelations(d.relations) }
                    val relationLabelById = remember(ordered, isArabic) {
                        ordered.associate { it.relation.item.anilistId to if (isArabic) it.badgeAr else it.badgeEn }
                    }
                    AnimeHorizontalSection(
                        title = stringResource(R.string.detail_watch_order),
                        items = ordered.map { it.relation.item },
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
                onSearchGroup = { grp -> searchGroupOnNyaa(grp, epNum) },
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
        val missingEps = remember(allEpNums, trackedEntry?.watchedEpisodeNumbers, episodeGuide, hideFillers) {
            val watchedSet = trackedEntry?.watchedEpisodeNumbers ?: emptySet()
            allEpNums.filter { ep ->
                ep !in watchedSet && (!hideFillers || episodeGuide[ep]?.isFiller != true)
            }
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
            onSearchGroup = { grp -> searchGroupOnNyaa(grp, null) },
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

    if (showExternalSitesSheet && currentDetailForSheets != null) {
        val allLinks = remember(currentDetailForSheets.item, brokerSettings.nyaaMirrorUrl) {
            ExternalAnimeSiteRegistry.buildLinksForAnime(currentDetailForSheets.item, brokerSettings.nyaaMirrorUrl)
        }
        val grouped = remember(allLinks) { allLinks.groupBy { it.category } }
        ModalBottomSheet(
            onDismissRequest = { showExternalSitesSheet = false },
            containerColor = colors.background
        ) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    Text(
                        text = stringResource(R.string.detail_external_hub),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                }
                ExternalSiteCategory.entries.forEach { cat ->
                    val catLinks = grouped[cat].orEmpty()
                    if (catLinks.isNotEmpty()) {
                        val catTitleRes = when (cat) {
                            ExternalSiteCategory.TRACKERS -> R.string.detail_site_cat_trackers
                            ExternalSiteCategory.SUBTITLES -> R.string.detail_site_cat_subtitles
                            ExternalSiteCategory.RELEASES -> R.string.detail_site_cat_releases
                            ExternalSiteCategory.THEMES_INFO -> R.string.detail_site_cat_themes
                        }
                        item(key = "ext_cat_${cat.name}") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(stringResource(catTitleRes), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                                catLinks.forEach { link: ExternalAnimeLink ->
                                    Surface(
                                        color = colors.surface,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            showExternalSitesSheet = false
                                            if (link.supportsInAppPortal) onOpenNyaaPortal(link.url)
                                            else ExternalLinkDispatcher.openExternalUrl(context, link.url, link.name)
                                        }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Surface(color = colors.primarySubtle, shape = RoundedCornerShape(6.dp)) {
                                                    Text(link.badge, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                                }
                                                Text(link.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                            }
                                            Icon(
                                                imageVector = if (link.supportsInAppPortal) Icons.Default.Public else Icons.Default.OpenInBrowser,
                                                contentDescription = null,
                                                tint = colors.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(14.dp)) }
            }
        }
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
