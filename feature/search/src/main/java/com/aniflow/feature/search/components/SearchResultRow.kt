package com.aniflow.feature.search.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.R
import com.aniflow.core.ui.components.AnimePosterImage
import com.aniflow.core.ui.components.NyaaTrustBadge
import com.aniflow.core.ui.components.SwarmMetricPill
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppSemanticColors
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.domain.search.model.SearchResultItem
import com.aniflow.domain.search.model.SearchSource

/**
 * SearchResultRow (Section 16, 21, 30).
 * Polymorphic card rendering for Anime, Episode, Release, Library, and Download results.
 */
@Composable
fun SearchResultRow(
    item: SearchResultItem,
    isSelectedForCompare: Boolean = false,
    showCompareCheckbox: Boolean = false,
    onToggleCompare: (Boolean) -> Unit = {},
    isSelectedForBatch: Boolean = isSelectedForCompare,
    showBatchCheckbox: Boolean = showCompareCheckbox,
    onToggleBatch: (Boolean) -> Unit = onToggleCompare,
    onQuickRelay: ((SearchResultItem.ReleaseResult) -> Unit)? = null,
    onQuickStage: ((SearchResultItem.ReleaseResult) -> Unit)? = null,
    isStaged: Boolean = false,
    isFavorite: Boolean = false,
    onToggleFavorite: ((SearchResultItem.ReleaseResult) -> Unit)? = null,
    compactMode: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (item is SearchResultItem.GroupedAnimeResult) {
        GroupedAnimeCard(
            item = item,
            onClick = onClick,
            modifier = modifier
        )
        return
    }

    val colors = AniFlowTheme.colors
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelectedForBatch) colors.primary.copy(alpha = 0.08f) else colors.surface
        ),
        shape = RoundedCornerShape(if (compactMode) 16.dp else 20.dp),
        border = androidx.compose.foundation.BorderStroke(
            if (isSelectedForBatch) 1.5.dp else 1.dp,
            if (isSelectedForBatch) colors.primary else colors.border
        )
    ) {
        Column(modifier = Modifier.padding(if (compactMode) 10.dp else 13.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if ((showBatchCheckbox || showCompareCheckbox) && item is SearchResultItem.ReleaseResult) {
                    Checkbox(
                        checked = isSelectedForBatch,
                        onCheckedChange = onToggleBatch,
                        colors = CheckboxDefaults.colors(
                            checkedColor = colors.primary,
                            checkmarkColor = colors.onPrimary
                        ),
                        modifier = Modifier.size(22.dp)
                    )
                }

                if (item is SearchResultItem.ReleaseResult || item is SearchResultItem.AnimeResult) {
                    val artworkTitle = when (item) {
                        is SearchResultItem.ReleaseResult -> item.animeTitle?.takeIf { it.isNotBlank() } ?: item.title
                        else -> item.title
                    }
                    AnimePosterImage(
                        rawTitle = artworkTitle,
                        cornerRadius = if (compactMode) 10.dp else 12.dp,
                        showScoreBadge = !compactMode,
                        allowTapToZoom = !compactMode,
                        modifier = if (compactMode) {
                            Modifier.width(44.dp).aspectRatio(2f / 3f)
                        } else {
                            Modifier.width(64.dp).aspectRatio(2f / 3f)
                        }
                    )
                } else {
                    val icon = when (item) {
                        is SearchResultItem.EpisodeResult -> Icons.Default.PlayCircle
                        is SearchResultItem.LibraryResult -> Icons.Default.Folder
                        is SearchResultItem.DownloadResult -> Icons.Default.Speed
                        else -> Icons.Default.Movie
                    }
                    Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (item is SearchResultItem.ReleaseResult && !compactMode) {
                                NyaaTrustBadge(
                                    isTrusted = item.isTrusted,
                                    isRemake = item.isRemake,
                                    isBatch = item.isBatch,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                            }
                            if (isStaged && item is SearchResultItem.ReleaseResult) {
                                Surface(
                                    color = colors.success.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = stringResource(R.string.home_staged_badge),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = colors.success,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (item is SearchResultItem.ReleaseResult && onToggleFavorite != null) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                                    tint = if (isFavorite) colors.error else colors.textMuted,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { onToggleFavorite(item) }
                                )
                            }
                            SearchSourceBadge(item.source)
                        }
                    }
                    Text(
                        text = item.title,
                        style = AppTypography.body.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compactMode) 12.5.sp else 13.5.sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    ItemSubtitle(item)
                }
            }

            if (!compactMode && item.matchedReasons.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    item.matchedReasons.take(2).forEach { reason ->
                        ReasonChip(reason)
                    }
                }
            }

            if (!compactMode && item is SearchResultItem.ReleaseResult && (onQuickRelay != null || onQuickStage != null)) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onQuickRelay != null) {
                        Button(
                            onClick = { onQuickRelay(item) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary
                            ),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(stringResource(R.string.home_action_relay), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = colors.onPrimary)
                        }
                    }
                    if (onQuickStage != null) {
                        OutlinedButton(
                            onClick = { onQuickStage(item) },
                            shape = RoundedCornerShape(50),
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .height(34.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = colors.primary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(stringResource(R.string.home_action_stage), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchPosterGridItem(
    item: SearchResultItem.ReleaseResult,
    isSelectedForBatch: Boolean,
    onToggleBatch: (Boolean) -> Unit,
    onQuickRelay: (SearchResultItem.ReleaseResult) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(
            if (isSelectedForBatch) 2.dp else 1.dp,
            if (isSelectedForBatch) colors.primary else colors.border
        ),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
            ) {
                AnimePosterImage(
                    rawTitle = item.animeTitle?.takeIf { it.isNotBlank() } ?: item.title,
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))
                        )
                )
                Checkbox(
                    checked = isSelectedForBatch,
                    onCheckedChange = onToggleBatch,
                    colors = CheckboxDefaults.colors(
                        checkedColor = colors.primary,
                        checkmarkColor = colors.onPrimary
                    ),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(20.dp)
                )
                Text(
                    text = com.aniflow.core.ui.util.BidiFormatter.isolateLtr("▲${item.seeders} • ${item.sizeFormatted}"),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = item.title,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(34.dp)
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = colors.primary,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onQuickRelay(item) }
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = "Relay", tint = colors.onPrimary, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Relay", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = colors.onPrimary)
                    }
                }
            }
        }
    }
}

/**
 * Bento Anime & Season group card with MAL poster art, Season/EP pills and primary CTA.
 */
@Composable
fun GroupedAnimeCard(
    item: SearchResultItem.GroupedAnimeResult,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(24.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
    ) {
        Column(modifier = Modifier.padding(13.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                AnimePosterImage(
                    rawTitle = item.title,
                    cornerRadius = 14.dp,
                    modifier = Modifier
                        .width(68.dp)
                        .aspectRatio(2f / 3f)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = colors.primarySubtle,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "S${item.seasonNumber}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "${item.totalEpisodes} EP",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = item.title,
                        style = AppTypography.body.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.5.sp,
                            letterSpacing = (-0.2).sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(4.dp))

                    Text(
                        text = "${item.releases.size} releases • ${item.formattedSize}",
                        style = AppTypography.caption.copy(fontSize = 11.sp),
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (item.availableUploaders.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            item.availableUploaders.take(2).forEach { uploader ->
                                Surface(
                                    color = colors.surfaceVariant,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = uploader,
                                        style = AppTypography.caption.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                                        color = colors.textSecondary,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary
                ),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 9.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Launch,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = colors.onPrimary
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Batch Select & Relay (${item.totalEpisodes})",
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.onPrimary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun ItemSubtitle(item: SearchResultItem) {
    val colors = AniFlowTheme.colors
    when (item) {
        is SearchResultItem.AnimeResult -> {
            Text(
                text = "${item.coveredEpisodes}/${item.totalEpisodes} episodes available",
                style = AppTypography.caption,
                color = colors.textSecondary
            )
        }
        is SearchResultItem.EpisodeResult -> {
            Text(
                text = "Episode ${item.episodeNumber} • ${if (item.isInLibrary) "In Library" else "Missing"}",
                style = AppTypography.caption,
                color = if (item.isInLibrary) colors.success else colors.textMuted
            )
        }
        is SearchResultItem.ReleaseResult -> {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SwarmMetricPill(
                    seeders = item.seeders,
                    leechers = item.leechers,
                    sizeFormatted = item.sizeFormatted
                )
                Text(
                    text = "${item.resolution} • ${item.codec} • By ${item.uploader}",
                    style = AppTypography.caption,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        is SearchResultItem.LibraryResult -> {
            Text(
                text = "File: ${item.filePath}",
                style = AppTypography.caption,
                color = colors.success,
                maxLines = 1
            )
        }
        is SearchResultItem.DownloadResult -> {
            Text(
                text = "${item.taskState} (${item.progressPercent}%)",
                style = AppTypography.caption,
                color = colors.info
            )
        }
        else -> Unit
    }
}

@Composable
private fun SearchSourceBadge(source: SearchSource) {
    val colors = AniFlowTheme.colors
    val (label, color) = when (source) {
        SearchSource.Local -> "Local" to colors.success
        SearchSource.Provider -> "Nyaa" to colors.primary
        SearchSource.Hybrid -> "Synced" to colors.info
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text(label, style = AppTypography.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = color)
    }
}

@Composable
private fun ReasonChip(reason: String) {
    val colors = AniFlowTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(colors.surfaceVariant)
            .padding(horizontal = 5.dp, vertical = 2.dp)
    ) {
        Text(reason, style = AppTypography.caption.copy(fontSize = 9.sp), color = colors.textMuted)
    }
}
