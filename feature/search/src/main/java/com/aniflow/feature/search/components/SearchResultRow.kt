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
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PlaylistAdd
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.components.NyaaTrustBadge
import com.aniflow.core.ui.components.SwarmMetricPill
import com.aniflow.core.ui.theme.AcidLime
import com.aniflow.core.ui.theme.AppSemanticColors
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.theme.DarkCardBorder
import com.aniflow.core.ui.theme.DarkSurface
import com.aniflow.core.ui.theme.DarkSurfaceVariant
import com.aniflow.core.ui.theme.InkOnAccent
import com.aniflow.core.ui.theme.PillActiveWhite
import com.aniflow.core.ui.theme.PrimaryIndigo
import com.aniflow.core.ui.theme.SoftLavender
import com.aniflow.core.ui.theme.TextMuted
import com.aniflow.core.ui.theme.TextPrimary
import com.aniflow.core.ui.theme.TextSecondary
import com.aniflow.core.ui.theme.VibrantLavender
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

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelectedForBatch) AcidLime.copy(alpha = 0.08f) else DarkSurface
        ),
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(
            if (isSelectedForBatch) 1.5.dp else 1.dp,
            if (isSelectedForBatch) AcidLime else DarkCardBorder
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if ((showBatchCheckbox || showCompareCheckbox) && item is SearchResultItem.ReleaseResult) {
                        Checkbox(
                            checked = isSelectedForBatch,
                            onCheckedChange = onToggleBatch,
                            colors = CheckboxDefaults.colors(
                                checkedColor = AcidLime,
                                checkmarkColor = InkOnAccent
                            ),
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }

                    // Entity Icon
                    val icon = when (item) {
                        is SearchResultItem.AnimeResult -> Icons.Default.Movie
                        is SearchResultItem.EpisodeResult -> Icons.Default.PlayCircle
                        is SearchResultItem.ReleaseResult -> Icons.Default.Launch
                        is SearchResultItem.LibraryResult -> Icons.Default.Folder
                        is SearchResultItem.DownloadResult -> Icons.Default.Speed
                        else -> Icons.Default.Movie
                    }
                    Icon(icon, contentDescription = null, tint = AcidLime, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(AppSpacing.sm))

                    Column {
                        if (item is SearchResultItem.ReleaseResult) {
                            NyaaTrustBadge(
                                isTrusted = item.isTrusted,
                                isRemake = item.isRemake,
                                isBatch = item.isBatch,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        Text(
                            text = item.title,
                            style = AppTypography.body.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                            color = TextPrimary,
                            maxLines = 2
                        )
                        Spacer(Modifier.height(4.dp))
                        ItemSubtitle(item)
                    }
                }

                Spacer(Modifier.width(6.dp))
                SearchSourceBadge(item.source)
            }

            // Explainability reasons snippet (Section 21)
            if (item.matchedReasons.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    item.matchedReasons.take(2).forEach { reason ->
                        ReasonChip(reason)
                    }
                }
            }

            // Instant 1-Tap Relay & Stage Actions for Direct Nyaa Release Cards
            if (item is SearchResultItem.ReleaseResult && (onQuickRelay != null || onQuickStage != null)) {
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
                                containerColor = AcidLime,
                                contentColor = InkOnAccent
                            ),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                        ) {
                            Icon(Icons.Default.Launch, contentDescription = null, tint = InkOnAccent, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Relay", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = InkOnAccent)
                        }
                    }
                    if (onQuickStage != null) {
                        OutlinedButton(
                            onClick = { onQuickStage(item) },
                            shape = RoundedCornerShape(50),
                            border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .height(34.dp)
                        ) {
                            Icon(Icons.Default.PlaylistAdd, contentDescription = null, tint = SoftLavender, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Stage", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Bento Obsidian Anime & Season group card with Pastel/White EP pill and Acid-Lime CTA.
 */
@Composable
fun GroupedAnimeCard(
    item: SearchResultItem.GroupedAnimeResult,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(24.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = VibrantLavender,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "S${item.seasonNumber}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = InkOnAccent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = PillActiveWhite,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "${item.totalEpisodes} EP",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = InkOnAccent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = item.formattedSize,
                    style = AppTypography.numericSize.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = TextSecondary
                )
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = item.title,
                style = AppTypography.body.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    letterSpacing = (-0.2).sp
                ),
                color = TextPrimary,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${item.releases.size} releases",
                    style = AppTypography.caption.copy(fontSize = 11.sp),
                    color = TextMuted
                )

                Spacer(Modifier.weight(1f))

                if (item.availableUploaders.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        item.availableUploaders.take(2).forEach { uploader ->
                            Surface(
                                color = DarkSurfaceVariant,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = uploader,
                                    style = AppTypography.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                    color = SoftLavender,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (item.availableUploaders.size > 2) {
                            Text(
                                text = "+${item.availableUploaders.size - 2}",
                                style = AppTypography.caption.copy(fontSize = 10.sp),
                                color = TextMuted
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            androidx.compose.material3.Button(
                onClick = onClick,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = AcidLime,
                    contentColor = InkOnAccent
                ),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
                Icon(
                    Icons.Default.Launch,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = InkOnAccent
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Batch Select & Relay (${item.totalEpisodes})",
                    fontWeight = FontWeight.ExtraBold,
                    color = InkOnAccent,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun ItemSubtitle(item: SearchResultItem) {
    when (item) {
        is SearchResultItem.AnimeResult -> {
            Text(
                text = "${item.coveredEpisodes}/${item.totalEpisodes} episodes available",
                style = AppTypography.caption,
                color = TextSecondary
            )
        }
        is SearchResultItem.EpisodeResult -> {
            Text(
                text = "Episode ${item.episodeNumber} • ${if (item.isInLibrary) "In Library" else "Missing"}",
                style = AppTypography.caption,
                color = if (item.isInLibrary) AppSemanticColors.Success else TextMuted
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
                    color = TextMuted
                )
            }
        }
        is SearchResultItem.LibraryResult -> {
            Text(
                text = "File: ${item.filePath}",
                style = AppTypography.caption,
                color = AppSemanticColors.Success,
                maxLines = 1
            )
        }
        is SearchResultItem.DownloadResult -> {
            Text(
                text = "${item.taskState} (${item.progressPercent}%)",
                style = AppTypography.caption,
                color = AppSemanticColors.Info
            )
        }
        else -> Unit
    }
}

@Composable
private fun SearchSourceBadge(source: SearchSource) {
    val (label, color) = when (source) {
        SearchSource.Local -> "Local" to AppSemanticColors.Success
        SearchSource.Provider -> "Nyaa" to PrimaryIndigo
        SearchSource.Hybrid -> "Synced" to AppSemanticColors.Info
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
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(2.dp))
            .background(DarkCardBorder)
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text(reason, style = AppTypography.caption.copy(fontSize = 9.sp), color = TextMuted)
    }
}
