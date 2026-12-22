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
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInBrowser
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

enum class BatchSortMode(val labelEn: String, val labelAr: String) {
    BEST_MATCH("Best Match", "أفضل تطابق"),
    SMALLEST_SIZE("Smallest", "الأصغر حجمًا"),
    BEST_QUALITY("Best Quality", "أعلى جودة"),
    MOST_SEEDERS("Seeders", "الأكثر بذورًا"),
    TRUSTED_FIRST("Trusted", "الموثوق أولًا")
}

data class ReleaseGroupStat(
    val name: String,
    val count: Int,
    val minSizeBytes: Long? = null
)

data class RankedInlineNyaaRelease(
    val item: InlineNyaaReleaseItem,
    val match: MatchedReleaseResult
)

data class MissingEpisodesPlanResult(
    val bestBatch: RankedInlineNyaaRelease?,
    val perEpisode: Map<Int, RankedInlineNyaaRelease>,
    val matchingBatches: List<RankedInlineNyaaRelease> = emptyList()
)

val POPULAR_NYAA_GROUPS: List<String> = listOf("Judas", "SubsPlease", "Erai-raws", "EMBER", "ASW")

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

internal fun extractReleaseGroups(ranked: List<RankedInlineNyaaRelease>): List<ReleaseGroupStat> {
    val buckets = linkedMapOf<String, MutableList<Long?>>()
    val canonicalNames = linkedMapOf<String, String>()
    ranked.forEach { entry ->
        val grp = entry.match.metadata.releaseGroup?.trim()?.takeIf { it.length in 2..28 } ?: return@forEach
        val key = grp.lowercase(Locale.ROOT)
        canonicalNames.putIfAbsent(key, grp)
        buckets.getOrPut(key) { mutableListOf() }.add(entry.item.sizeBytes?.takeIf { it > 0L })
    }
    return buckets.entries.map { (key, sizes) ->
        ReleaseGroupStat(
            name = canonicalNames[key] ?: key,
            count = sizes.size,
            minSizeBytes = sizes.filterNotNull().minOrNull()
        )
    }.sortedWith(compareByDescending<ReleaseGroupStat> { it.count }.thenBy { it.name.lowercase(Locale.ROOT) })
}

internal fun matchesQualityFilter(entry: RankedInlineNyaaRelease, qualityFilter: String): Boolean {
    val title = entry.item.title
    val res = (entry.item.resolution ?: entry.match.metadata.resolution).orEmpty()
    val codec = entry.match.metadata.videoCodec.orEmpty()
    return when (qualityFilter) {
        "trusted" -> entry.item.isTrusted
        "2160p" -> res.contains("2160") || title.contains("2160p", true) || title.contains("4k", true)
        "1080p" -> res.contains("1080") || title.contains("1080p", true)
        "720p" -> res.contains("720") || title.contains("720p", true)
        "480p" -> res.contains("480") || title.contains("480p", true)
        "hevc" -> codec.equals("HEVC", true) || codec.equals("x265", true) || codec.equals("AV1", true) ||
            title.contains("x265", true) || title.contains("hevc", true) || title.contains("av1", true)
        "dual" -> entry.match.metadata.isDualAudio || title.contains("dual audio", true) || title.contains("dual-audio", true)
        "batch" -> entry.item.isBatch || entry.match.metadata.isBatch ||
            title.contains("batch", true) || title.contains("complete", true)
        else -> true
    }
}

internal fun matchesGroupFilter(entry: RankedInlineNyaaRelease, groupFilter: String?): Boolean {
    val target = groupFilter?.trim()?.takeIf { it.isNotBlank() } ?: return true
    val parsedGrp = entry.match.metadata.releaseGroup
    return parsedGrp.equals(target, ignoreCase = true) ||
        entry.item.title.contains("[$target]", ignoreCase = true) ||
        entry.item.title.contains(target, ignoreCase = true)
}

internal fun resolutionRankScore(entry: RankedInlineNyaaRelease): Int {
    val r = (entry.item.resolution ?: entry.match.metadata.resolution).orEmpty()
    val t = entry.item.title
    return when {
        r.contains("2160") || t.contains("2160p", true) || t.contains("4k", true) -> 4
        r.contains("1080") || t.contains("1080p", true) -> 3
        r.contains("720") || t.contains("720p", true) -> 2
        r.contains("480") || t.contains("480p", true) -> 1
        else -> 0
    }
}

internal fun sortRankedReleases(
    list: List<RankedInlineNyaaRelease>,
    sortMode: BatchSortMode
): List<RankedInlineNyaaRelease> = when (sortMode) {
    BatchSortMode.BEST_MATCH -> list.sortedWith(
        compareByDescending<RankedInlineNyaaRelease> { it.match.confidence.rank }
            .thenByDescending { it.match.qualityScore }
            .thenByDescending { it.item.seeders }
    )
    BatchSortMode.SMALLEST_SIZE -> list.sortedWith(
        compareBy<RankedInlineNyaaRelease> { it.item.sizeBytes?.takeIf { sz -> sz > 0L } ?: Long.MAX_VALUE }
            .thenByDescending { it.item.seeders }
    )
    BatchSortMode.BEST_QUALITY -> list.sortedWith(
        compareByDescending<RankedInlineNyaaRelease> { resolutionRankScore(it) }
            .thenByDescending { it.item.isTrusted }
            .thenByDescending { it.item.sizeBytes ?: 0L }
            .thenByDescending { it.item.seeders }
    )
    BatchSortMode.MOST_SEEDERS -> list.sortedWith(
        compareByDescending<RankedInlineNyaaRelease> { it.item.seeders }
            .thenByDescending { it.match.qualityScore }
    )
    BatchSortMode.TRUSTED_FIRST -> list.sortedWith(
        compareByDescending<RankedInlineNyaaRelease> { it.item.isTrusted }
            .thenByDescending { it.match.qualityScore }
            .thenByDescending { it.item.seeders }
    )
}

internal fun estimateTotalSizeBytes(items: List<InlineNyaaReleaseItem>): Long =
    items.sumOf { it.sizeBytes?.takeIf { sz -> sz > 0L } ?: 0L }

internal fun formatCompactBytes(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var idx = 0
    while (value >= 1024.0 && idx < units.lastIndex) {
        value /= 1024.0
        idx++
    }
    return if (value >= 100.0 || idx == 0) "${value.toInt()} ${units[idx]}"
    else String.format(Locale.US, "%.1f %s", value, units[idx])
}

internal fun selectMissingEpisodeMatches(
    anime: AnimeCatalogItem,
    missingEpisodes: List<Int>,
    pool: List<InlineNyaaReleaseItem>,
    hideRemakes: Boolean = false,
    trustedOnly: Boolean = false,
    qualityFilter: String = "all",
    groupFilter: String? = null,
    sortMode: BatchSortMode = BatchSortMode.BEST_MATCH
): MissingEpisodesPlanResult {
    val baseRanked = rankInlineReleasesForAnime(
        anime = anime,
        releases = pool,
        targetEpisode = null,
        hideRemakes = hideRemakes,
        trustedOnly = trustedOnly || qualityFilter == "trusted"
    )
    val filteredRanked = sortRankedReleases(
        baseRanked.filter {
            matchesQualityFilter(it, qualityFilter) && matchesGroupFilter(it, groupFilter)
        },
        sortMode
    )
    val batches = filteredRanked.filter {
        it.item.isBatch || it.match.metadata.isBatch ||
            it.item.title.contains("batch", ignoreCase = true) ||
            it.item.title.contains("complete", ignoreCase = true)
    }
    val bestBatch = batches.firstOrNull()

    val perEp = linkedMapOf<Int, RankedInlineNyaaRelease>()
    missingEpisodes.forEach { epNum ->
        val epRanked = rankInlineReleasesForAnime(
            anime = anime,
            releases = pool,
            targetEpisode = epNum,
            hideRemakes = hideRemakes,
            trustedOnly = trustedOnly || qualityFilter == "trusted"
        )
        val filteredSingles = sortRankedReleases(
            epRanked.filter { ranked ->
                val meta = ranked.match.metadata
                !meta.isBatch &&
                    (ranked.match.mappedMalEpisode == epNum || meta.episodeNumber == epNum) &&
                    matchesQualityFilter(ranked, qualityFilter) &&
                    matchesGroupFilter(ranked, groupFilter)
            },
            sortMode
        )
        filteredSingles.firstOrNull()?.let { perEp[epNum] = it }
    }
    return MissingEpisodesPlanResult(bestBatch = bestBatch, perEpisode = perEp, matchingBatches = batches.take(6))
}

@Composable
internal fun StructuredReleaseBadgesRow(
    entry: RankedInlineNyaaRelease,
    isBest: Boolean = false
) {
    val colors = AniFlowTheme.colors
    val meta = entry.match.metadata
    val rel = entry.item
    val isArabic = remember { Locale.getDefault().language == "ar" }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (isBest) {
            item("best") {
                Surface(color = colors.primary, shape = RoundedCornerShape(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(10.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(stringResource(R.string.detail_best_match), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = colors.onPrimary)
                    }
                }
            }
        }
        meta.releaseGroup?.takeIf { it.isNotBlank() }?.let { grp ->
            item("grp") {
                Surface(color = colors.primarySubtle, shape = RoundedCornerShape(6.dp)) {
                    Text(grp, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        }
        (rel.resolution ?: meta.resolution)?.takeIf { it.isNotBlank() }?.let { res ->
            item("res") {
                Surface(color = colors.surfaceVariant, shape = RoundedCornerShape(6.dp)) {
                    Text(res, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                }
            }
        }
        meta.videoCodec?.takeIf { it.isNotBlank() }?.let { codec ->
            item("codec") {
                Surface(color = colors.surfaceVariant, shape = RoundedCornerShape(6.dp)) {
                    Text(codec, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                }
            }
        }
        if (meta.isDualAudio) {
            item("dual") {
                Surface(color = colors.success.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                    Text("Dual Audio", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = colors.success, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                }
            }
        }
        if (rel.isTrusted) {
            item("trusted") {
                Surface(color = colors.success.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                    Text("✓ Trusted", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = colors.success, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                }
            }
        }
        if (rel.isBatch || meta.isBatch) {
            item("batch") {
                Surface(color = colors.primarySubtle, shape = RoundedCornerShape(6.dp)) {
                    Text("BATCH", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                }
            }
        }
        item("conf") {
            Text(
                text = if (isArabic) entry.match.confidence.labelAr else entry.match.confidence.labelEn,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (entry.match.confidence.canAutoLink) colors.success else colors.textMuted,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

/**
 * In-place direct Nyaa release picker for a single episode right inside AnimeCatalogDetailScreen.
 * Supports Quality + Release Group (Judas, SubsPlease, EMBER, dynamic groups) + Sort by Size/Quality/Seeders.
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
    onSearchGroup: (String) -> Unit = {},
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
    var qualityChip by remember(episodeNumber) { mutableStateOf("all") }
    var groupChip by remember(episodeNumber) { mutableStateOf<String?>(null) }
    var sortMode by remember(episodeNumber) { mutableStateOf(BatchSortMode.BEST_MATCH) }

    val allRanked = remember(anime, releases, episodeNumber, hideRemakes) {
        rankInlineReleasesForAnime(
            anime = anime,
            releases = releases,
            targetEpisode = episodeNumber,
            hideRemakes = hideRemakes,
            trustedOnly = false
        )
    }
    val detectedGroups = remember(allRanked) { extractReleaseGroups(allRanked) }
    val ranked = remember(allRanked, qualityChip, groupChip, sortMode) {
        sortRankedReleases(
            allRanked.filter { matchesQualityFilter(it, qualityChip) && matchesGroupFilter(it, groupChip) },
            sortMode
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
                    Text(anime.displayTitle, fontSize = 11.5.sp, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

            // Quality Filter Row
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(
                    listOf("all" to "All", "1080p" to "1080p", "720p" to "720p", "480p" to "480p", "2160p" to "4K", "hevc" to "HEVC/x265", "dual" to "Dual", "batch" to "Batch", "trusted" to "Trusted"),
                    key = { it.first }
                ) { (key, label) ->
                    FilterChip(
                        selected = qualityChip == key,
                        onClick = { qualityChip = key },
                        label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary),
                        shape = RoundedCornerShape(50)
                    )
                }
            }

            // Release Group / Source Filter Row (Dynamic + Popular presets like Judas)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item("grp_all") {
                    FilterChip(
                        selected = groupChip == null,
                        onClick = { groupChip = null },
                        label = { Text(stringResource(R.string.detail_group_all), fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primarySubtle, selectedLabelColor = colors.primary),
                        shape = RoundedCornerShape(50)
                    )
                }
                val combinedGroups = (detectedGroups.map { it.name to it.count } +
                    POPULAR_NYAA_GROUPS.filter { p -> detectedGroups.none { it.name.equals(p, ignoreCase = true) } }.map { it to 0 })
                    .take(10)
                items(combinedGroups, key = { "g_${it.first.lowercase(Locale.ROOT)}" }) { (grp, count) ->
                    val selected = groupChip.equals(grp, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (selected) {
                                groupChip = null
                            } else {
                                groupChip = grp
                                if (count == 0) onSearchGroup(grp)
                            }
                        },
                        label = {
                            Text(
                                text = if (count > 0) "$grp ($count)" else "$grp ↻",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary),
                        shape = RoundedCornerShape(50)
                    )
                }
            }

            // Sort Row (Size / Best Match / Quality / Seeders / Trusted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(BatchSortMode.entries, key = { it.name }) { mode ->
                    val active = sortMode == mode
                    FilterChip(
                        selected = active,
                        onClick = { sortMode = mode },
                        label = { Text(if (isArabic) mode.labelAr else mode.labelEn, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceElevated, selectedLabelColor = colors.primary),
                        shape = RoundedCornerShape(50)
                    )
                }
            }

            when {
                isLoading && releases.isEmpty() -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)) {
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
                                groupChip?.let { g ->
                                    Button(
                                        onClick = { onSearchGroup(g) },
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                        shape = RoundedCornerShape(50)
                                    ) { Text("Search $g", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                                }
                                OutlinedButton(onClick = { onOpenNyaaPortal(portalUrl) }, shape = RoundedCornerShape(50)) {
                                    Text("Nyaa ↗", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(onClick = onOpenFullSearch, shape = RoundedCornerShape(50)) {
                                    Text(stringResource(R.string.nav_search), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (isLoading) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Text("Updating live from Nyaa…", fontSize = 10.5.sp, color = colors.textMuted)
                        }
                    }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 390.dp)
                    ) {
                        itemsIndexed(ranked.take(25), key = { _, e -> e.item.id }) { idx, entry ->
                            val rel = entry.item
                            val isBest = idx == 0 && entry.match.confidence.rank >= MatchConfidence.POSSIBLE_MATCH.rank
                            Surface(
                                color = if (isBest) colors.primarySubtle.copy(alpha = 0.42f) else colors.surface,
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
                                    StructuredReleaseBadgesRow(entry = entry, isBest = isBest)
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
                                        Text(rel.sizeFormatted, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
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
                                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(13.dp))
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
                                            ) { Text(".torrent", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                                        }
                                        if (showTorrServeStream && (!rel.magnetUrl.isNullOrBlank() || !rel.torrentUrl.isNullOrBlank())) {
                                            OutlinedButton(
                                                onClick = { onStreamRelease(rel) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.height(30.dp)
                                            ) { Text("Stream", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.success) }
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
 * Advanced Pre-Download Batch Configurator Sheet:
 * Before downloading multiple episodes or a season pack, users choose:
 * 1. Quality (1080p / 720p / 480p / 4K / HEVC / Dual Audio / Trusted)
 * 2. Release Group / Uploader source directly from Nyaa (e.g. Judas, SubsPlease, EMBER, Erai-raws, dynamic!)
 * 3. Sort Mode (Best Match / Smallest Size / Best Quality / Seeders / Trusted)
 * Live estimated total batch size updates instantaneously with Select All / None, Save .torrents & Relay to 1DM/FDM.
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
    onSearchGroup: (String) -> Unit = {},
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
    val isArabic = remember { Locale.getDefault().language == "ar" }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var qualityChip by remember { mutableStateOf("all") }
    var groupChip by remember { mutableStateOf<String?>(null) }
    var sortMode by remember { mutableStateOf(BatchSortMode.BEST_MATCH) }

    val allRanked = remember(anime, pool, hideRemakes, trustedOnly) {
        rankInlineReleasesForAnime(
            anime = anime,
            releases = pool,
            targetEpisode = null,
            hideRemakes = hideRemakes,
            trustedOnly = trustedOnly
        )
    }
    val detectedGroups = remember(allRanked) { extractReleaseGroups(allRanked) }

    val plan = remember(anime, missingEpisodes, pool, hideRemakes, trustedOnly, qualityChip, groupChip, sortMode) {
        selectMissingEpisodeMatches(
            anime = anime,
            missingEpisodes = missingEpisodes,
            pool = pool,
            hideRemakes = hideRemakes,
            trustedOnly = trustedOnly,
            qualityFilter = qualityChip,
            groupFilter = groupChip,
            sortMode = sortMode
        )
    }

    val selectedEps = remember(plan.perEpisode.keys.toList()) {
        mutableStateListOf<Int>().apply { addAll(plan.perEpisode.keys) }
    }
    val chosenItems = selectedEps.sorted().mapNotNull { plan.perEpisode[it]?.item }
    val totalSelectedBytes = remember(chosenItems) { estimateTotalSizeBytes(chosenItems) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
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

            // Pre-Download Quality Picker
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(
                    listOf("all" to "All", "1080p" to "1080p", "720p" to "720p", "480p" to "480p", "hevc" to "HEVC/x265", "dual" to "Dual", "trusted" to "Trusted"),
                    key = { it.first }
                ) { (key, label) ->
                    FilterChip(
                        selected = qualityChip == key,
                        onClick = { qualityChip = key },
                        label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary),
                        shape = RoundedCornerShape(50)
                    )
                }
            }

            // Pre-Download Release Group / Source Picker (e.g. Judas, SubsPlease, EMBER, dynamic!)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item("bg_all") {
                    FilterChip(
                        selected = groupChip == null,
                        onClick = { groupChip = null },
                        label = { Text(stringResource(R.string.detail_group_all), fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primarySubtle, selectedLabelColor = colors.primary),
                        shape = RoundedCornerShape(50)
                    )
                }
                val combinedGroups = (detectedGroups.map { Triple(it.name, it.count, it.minSizeBytes) } +
                    POPULAR_NYAA_GROUPS
                        .filter { p -> detectedGroups.none { it.name.equals(p, ignoreCase = true) } }
                        .map { Triple(it, 0, null) })
                    .take(12)
                items(combinedGroups, key = { "bg_${it.first.lowercase(Locale.ROOT)}" }) { (grp, count, minSz) ->
                    val selected = groupChip.equals(grp, ignoreCase = true)
                    val label = when {
                        count > 0 && minSz != null -> "$grp ($count • ${formatCompactBytes(minSz)})"
                        count > 0 -> "$grp ($count)"
                        else -> "$grp ↻"
                    }
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (selected) {
                                groupChip = null
                            } else {
                                groupChip = grp
                                if (count == 0) onSearchGroup(grp)
                            }
                        },
                        label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary),
                        shape = RoundedCornerShape(50)
                    )
                }
            }

            // Pre-Download Sort Mode (Smallest Size, Best Quality, Best Match, Seeders, Trusted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(BatchSortMode.entries, key = { it.name }) { mode ->
                    FilterChip(
                        selected = sortMode == mode,
                        onClick = { sortMode = mode },
                        label = { Text(if (isArabic) mode.labelAr else mode.labelEn, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceElevated, selectedLabelColor = colors.primary),
                        shape = RoundedCornerShape(50)
                    )
                }
            }

            if (isLoading && pool.isEmpty()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)) {
                    CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(28.dp))
                }
            } else {
                if (isLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text("Fetching live releases from Nyaa…", fontSize = 10.5.sp, color = colors.textMuted)
                    }
                }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)
                ) {
                    // Season Batches matching current Quality / Group / Sort
                    plan.matchingBatches.forEachIndexed { idx, batch ->
                        item(key = "batch_${batch.item.id}") {
                            Surface(
                                color = if (idx == 0) colors.primarySubtle.copy(alpha = 0.55f) else colors.surface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, if (idx == 0) colors.primary else colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = if (idx == 0) colors.primary else colors.success, modifier = Modifier.size(15.dp))
                                        Text(
                                            text = if (idx == 0) stringResource(R.string.detail_recommended_batch) else "Batch Pack",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (idx == 0) colors.primary else colors.textSecondary
                                        )
                                    }
                                    StructuredReleaseBadgesRow(entry = batch, isBest = idx == 0)
                                    Text(batch.item.title, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("▲ ${batch.item.seeders}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.success)
                                        Text(batch.item.sizeFormatted, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(
                                            onClick = { onRelaySingle(batch.item) },
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.detail_ep_download_btn), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onStageMultiple(listOf(batch.item))
                                                Toast.makeText(context, "Batch staged in Relay Queue", Toast.LENGTH_SHORT).show()
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.height(30.dp)
                                        ) { Text("+ Queue", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                                        if (!batch.item.torrentUrl.isNullOrBlank()) {
                                            OutlinedButton(
                                                onClick = {
                                                    TorrentClientBridge.downloadTorrentFileDirectly(context, batch.item.torrentUrl, batch.item.title)
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.height(30.dp)
                                            ) { Text(".torrent", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (plan.perEpisode.isNotEmpty()) {
                        item(key = "ep_matches_header") {
                            HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.detail_matched_episodes, plan.perEpisode.size, missingEpisodes.size),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    TextButton(
                                        onClick = {
                                            selectedEps.clear()
                                            selectedEps.addAll(plan.perEpisode.keys)
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) { Text("All", fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
                                    TextButton(
                                        onClick = { selectedEps.clear() },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) { Text("None", fontSize = 10.5.sp, color = colors.textMuted) }
                                }
                            }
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
                                            val grp = matched.match.metadata.releaseGroup?.let { "[$it] • " }.orEmpty()
                                            val res = matched.item.resolution?.let { "$it • " }.orEmpty()
                                            Text("$grp$res▲ ${matched.item.seeders} • ${matched.item.sizeFormatted}", fontSize = 9.5.sp, color = colors.textMuted)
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
                                        groupChip?.let { g ->
                                            Button(
                                                onClick = { onSearchGroup(g) },
                                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                                shape = RoundedCornerShape(50)
                                            ) { Text("Search $g", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        }
                                        OutlinedButton(onClick = { onOpenNyaaPortal(portalUrl) }, shape = RoundedCornerShape(50)) {
                                            Text("Nyaa ↗", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(onClick = onOpenFullSearch, shape = RoundedCornerShape(50)) {
                                            Text(stringResource(R.string.detail_open_full_search), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (chosenItems.isNotEmpty()) {
                val totalLabel = if (totalSelectedBytes > 0L) " • ~${formatCompactBytes(totalSelectedBytes)}" else ""
                Text(
                    text = "${chosenItems.size} selected$totalLabel",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onRelayBatch("${anime.displayTitle} (${chosenItems.size} EPs$totalLabel)", chosenItems) },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.detail_relay_selected, chosenItems.size), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            onStageMultiple(chosenItems)
                            Toast.makeText(context, "Staged ${chosenItems.size} episodes", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(50)
                    ) { Text("+ Queue", fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
                    val torrentItems = chosenItems.mapNotNull { rel ->
                        val url = rel.torrentUrl
                        if (!url.isNullOrBlank()) rel.title to url else null
                    }
                    if (torrentItems.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                TorrentClientBridge.batchDownloadTorrentFiles(context, torrentItems, subfolderName = "NyaaFlow_Batch")
                            },
                            shape = RoundedCornerShape(50)
                        ) { Text(".torrent", fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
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
