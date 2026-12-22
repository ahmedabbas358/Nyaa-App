package com.aniflow.feature.release

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.common.anime.AnimeCatalogItem
import com.aniflow.core.common.anime.AnimeReleaseMatcher
import com.aniflow.core.common.anime.MatchConfidence
import com.aniflow.core.common.anime.MatchedReleaseResult
import com.aniflow.core.common.anime.UnifiedAnimeIdentity
import com.aniflow.core.common.platform.IndexerReleaseSummary
import com.aniflow.core.ui.R
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.TorrentClientBridge
import java.util.Locale

data class RankedInlineNyaaRelease(
    val item: InlineNyaaReleaseItem,
    val match: MatchedReleaseResult
)

data class MissingEpisodesPlanResult(
    val bestBatch: RankedInlineNyaaRelease?,
    val perEpisode: Map<Int, RankedInlineNyaaRelease>
)

internal fun buildUnifiedIdentity(item: AnimeCatalogItem): UnifiedAnimeIdentity =
    UnifiedAnimeIdentity(
        internalId = "al_${item.anilistId}",
        malId = item.malId,
        anilistId = item.anilistId.takeIf { it > 0 },
        mainTitle = item.titleRomaji.ifBlank { item.displayTitle },
        englishTitle = item.titleEnglish,
        japaneseTitle = item.titleNative,
        alternativeTitles = item.synonyms,
        seasonYear = item.seasonYear,
        format = item.format,
        totalEpisodes = item.episodes
    )

internal fun rankInlineReleasesForAnime(
    anime: AnimeCatalogItem,
    releases: List<InlineNyaaReleaseItem>,
    targetEpisode: Int? = null,
    hideRemakes: Boolean = false,
    trustedOnly: Boolean = false
): List<RankedInlineNyaaRelease> {
    if (releases.isEmpty()) return emptyList()
    val byId = releases.associateBy { it.id }
    val summaries = releases
        .filter { !(trustedOnly && !it.isTrusted) }
        .map { rel ->
            IndexerReleaseSummary(
                releaseId = rel.id,
                providerId = "nyaa",
                title = rel.title,
                categoryCode = "1_2",
                infoHash = rel.infoHash,
                sizeBytes = rel.sizeBytes,
                seeders = rel.seeders,
                leechers = rel.leechers,
                isTrusted = rel.isTrusted,
                isRemake = rel.isRemake,
                magnetUri = rel.magnetUrl,
                torrentUrl = rel.torrentUrl
            )
        }
    val identity = buildUnifiedIdentity(anime)
    val ranked = AnimeReleaseMatcher.matchAndRankReleases(
        identity = identity,
        releases = summaries,
        targetEpisode = targetEpisode,
        minConfidence = MatchConfidence.UNVERIFIED_MATCH,
        hideRemakes = hideRemakes
    )
    return ranked.mapNotNull { matched ->
        val orig = byId[matched.release.releaseId] ?: return@mapNotNull null
        RankedInlineNyaaRelease(item = orig, match = matched)
    }
}

internal fun selectMissingEpisodeMatches(
    anime: AnimeCatalogItem,
    missingEpisodes: List<Int>,
    pool: List<InlineNyaaReleaseItem>,
    hideRemakes: Boolean = false,
    trustedOnly: Boolean = false
): MissingEpisodesPlanResult {
    val rankedAll = rankInlineReleasesForAnime(
        anime = anime,
        releases = pool,
        targetEpisode = null,
        hideRemakes = hideRemakes,
        trustedOnly = trustedOnly
    )
    val bestBatch = rankedAll.firstOrNull {
        it.item.isBatch || it.match.metadata.isBatch ||
            it.item.title.contains("batch", ignoreCase = true) ||
            it.item.title.contains("complete", ignoreCase = true)
    }
    val perEp = linkedMapOf<Int, RankedInlineNyaaRelease>()
    missingEpisodes.forEach { epNum ->
        val epRanked = rankInlineReleasesForAnime(
            anime = anime,
            releases = pool,
            targetEpisode = epNum,
            hideRemakes = hideRemakes,
            trustedOnly = trustedOnly
        )
        val bestSingle = epRanked.firstOrNull { ranked ->
            val meta = ranked.match.metadata
            !meta.isBatch &&
                (ranked.match.mappedMalEpisode == epNum || meta.episodeNumber == epNum)
        }
        if (bestSingle != null) {
            perEp[epNum] = bestSingle
        }
    }
    return MissingEpisodesPlanResult(bestBatch = bestBatch, perEpisode = perEp)
}

/**
 * In-place direct Nyaa release picker for a single episode right inside AnimeCatalogDetailScreen.
 * Automatically ranks results using AnimeReleaseMatcher and provides 1-tap Download (Relay to 1DM/FDM),
 * + Queue, Save .torrent, Stream (if TorrServe is configured), and direct Nyaa Portal link.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeNyaaPickerSheet(
    anime: AnimeCatalogItem,
    episodeNumber: Int,
    releases: List<InlineNyaaReleaseItem>,
    isLoading: Boolean,
    errorText: String?,
    hideRemakes: Boolean,
    showTorrServeStream: Boolean,
    portalUrl: String,
    onRetry: () -> Unit,
    onOpenFullSearch: () -> Unit,
    onOpenNyaaPortal: (String) -> Unit,
    onOpenReleaseDetails: (String) -> Unit,
    onRelayRelease: (InlineNyaaReleaseItem) -> Unit,
    onStageRelease: (InlineNyaaReleaseItem) -> Unit,
    onStreamRelease: (InlineNyaaReleaseItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = AniFlowTheme.colors
    val isArabic = remember { Locale.getDefault().language == "ar" }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filterChip by remember(episodeNumber) { mutableStateOf("all") }

    val ranked = remember(anime, releases, episodeNumber, hideRemakes, filterChip) {
        rankInlineReleasesForAnime(
            anime = anime,
            releases = releases,
            targetEpisode = episodeNumber,
            hideRemakes = hideRemakes,
            trustedOnly = filterChip == "trusted"
        ).filter { entry ->
            when (filterChip) {
                "1080p" -> entry.item.resolution?.contains("1080") == true || entry.item.title.contains("1080p", true)
                "720p" -> entry.item.resolution?.contains("720") == true || entry.item.title.contains("720p", true)
                "batch" -> entry.item.isBatch || entry.match.metadata.isBatch || entry.item.title.contains("batch", true)
                else -> true
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.detail_ep_picker_title, episodeNumber),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = anime.displayTitle,
                        fontSize = 11.5.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onRetry, enabled = !isLoading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.primary, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = { onOpenNyaaPortal(portalUrl) }) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = "Nyaa", tint = colors.primary, modifier = Modifier.size(19.dp))
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(
                    listOf("all" to "All", "trusted" to "Trusted", "1080p" to "1080p", "720p" to "720p", "batch" to "Batch"),
                    key = { it.first }
                ) { (key, label) ->
                    FilterChip(
                        selected = filterChip == key,
                        onClick = { filterChip = key },
                        label = { Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primary,
                            selectedLabelColor = colors.onPrimary
                        ),
                        shape = RoundedCornerShape(50)
                    )
                }
            }

            when {
                isLoading && releases.isEmpty() -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(28.dp))
                            Text(stringResource(R.string.detail_ep_searching_nyaa, episodeNumber), fontSize = 12.sp, color = colors.textSecondary)
                        }
                    }
                }
                ranked.isEmpty() -> {
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            Text(
                                text = errorText ?: stringResource(R.string.detail_ep_no_releases),
                                fontSize = 12.5.sp,
                                color = colors.textSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onOpenNyaaPortal(portalUrl) },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Nyaa ↗", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(onClick = onOpenFullSearch, shape = RoundedCornerShape(50)) {
                                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(stringResource(R.string.nav_search), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)
                    ) {
                        itemsIndexed(ranked.take(20), key = { _, e -> e.item.id }) { idx, entry ->
                            val rel = entry.item
                            val isBest = idx == 0 && entry.match.confidence.rank >= MatchConfidence.POSSIBLE_MATCH.rank
                            Surface(
                                color = if (isBest) colors.primarySubtle.copy(alpha = 0.45f) else colors.surface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        isBest -> colors.primary
                                        rel.isTrusted -> colors.success.copy(alpha = 0.5f)
                                        else -> colors.border
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenReleaseDetails(rel.id) }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(11.dp)) {
                                    if (isBest || rel.isTrusted || rel.isBatch) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            if (isBest) {
                                                Surface(color = colors.primary, shape = RoundedCornerShape(6.dp)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Icon(Icons.Default.Star, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(10.dp))
                                                        Spacer(Modifier.width(3.dp))
                                                        Text(
                                                            stringResource(R.string.detail_best_match),
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = colors.onPrimary
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = if (isArabic) entry.match.confidence.labelAr else entry.match.confidence.labelEn,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (entry.match.confidence.canAutoLink) colors.success else colors.textMuted
                                            )
                                            if (rel.isTrusted) {
                                                Text("✓ Trusted", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = colors.success)
                                            }
                                            if (rel.isBatch || entry.match.metadata.isBatch) {
                                                Text("BATCH", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary)
                                            }
                                        }
                                    }
                                    Text(
                                        text = rel.title,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("▲ ${rel.seeders}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.success)
                                        Text("▼ ${rel.leechers}", fontSize = 10.sp, color = colors.textMuted)
                                        Text(rel.sizeFormatted, fontSize = 10.sp, color = colors.textSecondary)
                                        rel.resolution?.let { Text(it, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.primary) }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            onClick = { onRelayRelease(rel) },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.detail_ep_download_btn), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onStageRelease(rel)
                                                Toast.makeText(context, "Staged in Relay Queue", Toast.LENGTH_SHORT).show()
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Icon(Icons.Default.PlaylistAdd, contentDescription = null, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("+ Queue", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                        if (!rel.torrentUrl.isNullOrBlank()) {
                                            OutlinedButton(
                                                onClick = {
                                                    TorrentClientBridge.downloadTorrentFileDirectly(context, rel.torrentUrl, rel.title)
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Text(".torrent", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        if (showTorrServeStream && (!rel.magnetUrl.isNullOrBlank() || !rel.torrentUrl.isNullOrBlank())) {
                                            OutlinedButton(
                                                onClick = { onStreamRelease(rel) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Text("Stream", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.success)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            ) {
                TextButton(onClick = onOpenFullSearch) {
                    Text(stringResource(R.string.detail_open_full_search), fontSize = 11.5.sp, color = colors.primary, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", fontSize = 11.5.sp, color = colors.textSecondary)
                }
            }
        }
    }
}

/**
 * Smart Missing Episodes Batch Sheet:
 * Suggests the best complete season Batch AND individual matched releases for every unwatched episode,
 * letting users relay all selected items to 1DM/FDM/Flud or stage them all in one tap.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissingEpisodesBatchSheet(
    anime: AnimeCatalogItem,
    missingEpisodes: List<Int>,
    pool: List<InlineNyaaReleaseItem>,
    isLoading: Boolean,
    hideRemakes: Boolean,
    trustedOnly: Boolean,
    portalUrl: String,
    onOpenNyaaPortal: (String) -> Unit,
    onOpenFullSearch: () -> Unit,
    onRelaySingle: (InlineNyaaReleaseItem) -> Unit,
    onRelayBatch: (title: String, items: List<InlineNyaaReleaseItem>) -> Unit,
    onStageMultiple: (List<InlineNyaaReleaseItem>) -> Unit,
    onPickEpisode: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = AniFlowTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val plan = remember(anime, missingEpisodes, pool, hideRemakes, trustedOnly) {
        selectMissingEpisodeMatches(
            anime = anime,
            missingEpisodes = missingEpisodes,
            pool = pool,
            hideRemakes = hideRemakes,
            trustedOnly = trustedOnly
        )
    }

    val selectedEps = remember(plan.perEpisode.keys.toList()) {
        mutableStateListOf<Int>().apply { addAll(plan.perEpisode.keys) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.detail_missing_sheet_title, missingEpisodes.size),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    Text(anime.displayTitle, fontSize = 11.5.sp, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { onOpenNyaaPortal(portalUrl) }) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = "Nyaa", tint = colors.primary)
                }
            }

            if (isLoading && pool.isEmpty()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)) {
                    CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(28.dp))
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)
                ) {
                    plan.bestBatch?.let { batch ->
                        item(key = "best_batch") {
                            Surface(
                                color = colors.primarySubtle.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.primary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.primary, modifier = Modifier.size(15.dp))
                                        Text(
                                            text = stringResource(R.string.detail_recommended_batch),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = colors.primary
                                        )
                                    }
                                    Text(batch.item.title, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("▲ ${batch.item.seeders}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.success)
                                        Text(batch.item.sizeFormatted, fontSize = 10.sp, color = colors.textSecondary)
                                        if (batch.item.isTrusted) Text("✓ Trusted", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.success)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(
                                            onClick = { onRelaySingle(batch.item) },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.detail_ep_download_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onStageMultiple(listOf(batch.item))
                                                Toast.makeText(context, "Batch staged in Relay Queue", Toast.LENGTH_SHORT).show()
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.height(32.dp)
                                        ) { Text("+ Queue", fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
                                    }
                                }
                            }
                        }
                    }

                    if (plan.perEpisode.isNotEmpty()) {
                        item(key = "ep_matches_header") {
                            HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                text = stringResource(R.string.detail_matched_episodes, plan.perEpisode.size, missingEpisodes.size),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textSecondary
                            )
                        }
                        items(missingEpisodes, key = { "m_$it" }) { epNum ->
                            val matched = plan.perEpisode[epNum]
                            val checked = epNum in selectedEps
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (checked && matched != null) colors.primary.copy(alpha = 0.5f) else colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (matched != null) {
                                            if (checked) selectedEps.remove(epNum) else selectedEps.add(epNum)
                                        } else {
                                            onPickEpisode(epNum)
                                        }
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    if (matched != null) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { isChk ->
                                                if (isChk) {
                                                    if (epNum !in selectedEps) selectedEps.add(epNum)
                                                } else {
                                                    selectedEps.remove(epNum)
                                                }
                                            },
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Surface(color = colors.primarySubtle, shape = RoundedCornerShape(6.dp)) {
                                        Text("EP $epNum", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = matched?.item?.title ?: stringResource(R.string.detail_tap_to_search_ep),
                                            fontSize = 11.sp,
                                            color = if (matched != null) colors.textPrimary else colors.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (matched != null) {
                                            Text("▲ ${matched.item.seeders} • ${matched.item.sizeFormatted}", fontSize = 9.5.sp, color = colors.textMuted)
                                        }
                                    }
                                    TextButton(onClick = { onPickEpisode(epNum) }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                                        Text(if (matched != null) "Swap" else "Find", fontSize = 10.sp, color = colors.primary, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else if (plan.bestBatch == null) {
                        item(key = "no_batch_match") {
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Text(stringResource(R.string.detail_ep_no_releases), fontSize = 12.sp, color = colors.textSecondary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onOpenNyaaPortal(portalUrl) },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                            shape = RoundedCornerShape(50)
                                        ) { Text("Nyaa ↗", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                                        OutlinedButton(onClick = onOpenFullSearch, shape = RoundedCornerShape(50)) {
                                            Text(stringResource(R.string.detail_open_full_search), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (selectedEps.isNotEmpty()) {
                val chosenItems = selectedEps.sorted().mapNotNull { plan.perEpisode[it]?.item }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            onRelayBatch("${anime.displayTitle} (${chosenItems.size} EPs)", chosenItems)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.detail_relay_selected, chosenItems.size), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            onStageMultiple(chosenItems)
                            Toast.makeText(context, "Staged ${chosenItems.size} episodes", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("+ Queue All", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Close", color = colors.textSecondary)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
