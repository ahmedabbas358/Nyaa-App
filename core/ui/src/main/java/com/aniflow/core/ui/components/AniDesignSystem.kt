package com.aniflow.core.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.theme.AcidLime
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppSemanticColors
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.theme.DarkBackground
import com.aniflow.core.ui.theme.DarkCardBorder
import com.aniflow.core.ui.theme.DarkSurface
import com.aniflow.core.ui.theme.DarkSurfaceVariant
import com.aniflow.core.ui.theme.ErrorRose
import com.aniflow.core.ui.theme.InkOnAccent
import com.aniflow.core.ui.theme.PillActiveWhite
import com.aniflow.core.ui.theme.PrimaryIndigo
import com.aniflow.core.ui.theme.SoftLavender
import com.aniflow.core.ui.theme.SuccessGreen
import com.aniflow.core.ui.theme.TextMuted
import com.aniflow.core.ui.theme.TextPrimary
import com.aniflow.core.ui.theme.VibrantLavender
import com.aniflow.core.ui.model.ReleaseUiModel
import com.aniflow.core.ui.theme.TextSecondary

/**
 * Standard AniFlow App Bar (Section 122).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AniAppBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    TopAppBar(
        title = {
            Column {
                Text(
                    text = title,
                    style = AppTypography.headline,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                subtitle?.let {
                    Text(
                        text = it,
                        style = AppTypography.caption,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Navigate back",
                        tint = colors.textPrimary
                    )
                }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = colors.background,
            titleContentColor = colors.textPrimary
        ),
        modifier = modifier
    )
}

/**
 * Standard AniFlow Search Bar (Section 13, 122).
 */
@Composable
fun AniSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    placeholder: String = "Search anime, episodes, releases...",
    onFilterClick: (() -> Unit)? = null,
    activeFilterCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder, style = AppTypography.body, color = colors.textMuted) },
        leadingIcon = {
            Icon(Icons.Default.Search, contentDescription = "Search", tint = colors.textSecondary)
        },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search", tint = colors.textSecondary)
                    }
                }
                if (onFilterClick != null) {
                    IconButton(onClick = onFilterClick) {
                        Box {
                            Icon(
                                Icons.Default.FilterList,
                                contentDescription = "Filter options",
                                tint = if (activeFilterCount > 0) colors.primary else colors.textSecondary
                            )
                            if (activeFilterCount > 0) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .align(Alignment.TopEnd)
                                        .background(colors.primary, shape = CircleShape)
                                ) {
                                    Text(
                                        text = "$activeFilterCount",
                                        style = AppTypography.caption.copy(fontSize = 9.sp),
                                        color = colors.onPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surface,
            unfocusedContainerColor = colors.surface,
            focusedBorderColor = colors.primary,
            unfocusedBorderColor = colors.border,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary,
            cursorColor = colors.primary
        ),
        shape = AppShapes.medium,
        modifier = modifier.fillMaxWidth()
    )
}

/**
 * Editorial 2:3 Aspect Ratio Anime Poster (Section 10, 122).
 */
@Composable
fun AniPoster(
    title: String,
    progressFraction: Float? = null,
    badgeText: String? = null,
    badgeColor: Color = PrimaryIndigo,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = AppShapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        modifier = modifier
            .aspectRatio(2f / 3f)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AnimePosterImage(
                rawTitle = title,
                showScoreBadge = false,
                cornerRadius = 10.dp,
                modifier = Modifier.fillMaxSize()
            )

            // Top Badge
            if (badgeText != null) {
                Box(
                    modifier = Modifier
                        .padding(AppSpacing.xs)
                        .background(badgeColor, shape = AppShapes.small)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = AppTypography.caption.copy(fontSize = 10.sp),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Bottom Progress Bar for Continue Watching
            if (progressFraction != null && progressFraction > 0f) {
                LinearProgressIndicator(
                    progress = { progressFraction },
                    color = colors.primary,
                    trackColor = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter)
                )
            }
        }
    }
}

/**
 * 16:9 Landscape Media Card for Episodes and Player Thumbnails (Section 10, 123).
 */
@Composable
fun AniLandscapeMediaCard(
    title: String,
    subtitle: String? = null,
    durationText: String? = null,
    progressFraction: Float? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = AppShapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(colors.surfaceVariant)
            ) {
                // Duration overlay badge
                if (durationText != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(AppSpacing.xs)
                            .background(Color.Black.copy(alpha = 0.75f), shape = AppShapes.small)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = durationText,
                            style = AppTypography.caption.copy(fontSize = 11.sp),
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Progress Indicator
                if (progressFraction != null && progressFraction > 0f) {
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        color = colors.primary,
                        trackColor = colors.border,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.BottomCenter)
                    )
                }
            }

            Column(modifier = Modifier.padding(AppSpacing.sm)) {
                Text(
                    text = title,
                    style = AppTypography.subheadline,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                subtitle?.let {
                    Text(
                        text = it,
                        style = AppTypography.caption,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Semantic Status Badge (Section 124).
 */
@Composable
fun AniStatusBadge(
    label: String,
    color: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    val resolvedColor = if (color == Color.Unspecified) AniFlowTheme.colors.primary else color
    Surface(
        color = resolvedColor.copy(alpha = 0.16f),
        shape = AppShapes.small,
        border = androidx.compose.foundation.BorderStroke(1.dp, resolvedColor.copy(alpha = 0.38f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            color = resolvedColor,
            style = AppTypography.caption.copy(fontSize = 11.sp),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/**
 * Compact Two-Column Metadata Row (Section 39, 125, 133).
 */
@Composable
fun AniMetadataRow(
    property: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Text(
            text = property,
            style = AppTypography.caption,
            color = colors.textMuted
        )
        Text(
            text = value,
            style = AppTypography.bodySmall,
            color = colors.textPrimary,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Standardized Section Header (Section 129).
 */
@Composable
fun AniSectionHeader(
    title: String,
    subtitle: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.xs)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = AppTypography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            subtitle?.let {
                Text(
                    text = it,
                    style = AppTypography.caption,
                    color = colors.textMuted
                )
            }
        }
        if (actionText != null && onActionClick != null) {
            TextButton(
                onClick = onActionClick,
                contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 0.dp)
            ) {
                Text(
                    text = actionText,
                    style = AppTypography.bodySmall,
                    color = colors.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * Content-First Empty State Component (Section 102, 122).
 */
@Composable
fun AniEmptyState(
    title: String,
    message: String = "",
    icon: ImageVector = Icons.Default.Info,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    description: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = AniFlowTheme.colors
    val actualMessage = if (message.isNotBlank()) message else description.orEmpty()
    val actualActionText = actionText ?: actionLabel
    val actualOnAction = onActionClick ?: onAction

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(AppSpacing.xl)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .background(colors.surface, shape = CircleShape)
                .border(1.dp, colors.border, shape = CircleShape)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(AppSpacing.md))
        Text(
            text = title,
            style = AppTypography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        Text(
            text = actualMessage,
            style = AppTypography.bodySmall,
            color = colors.textMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = AppSpacing.md)
        )
        if (actualActionText != null && actualOnAction != null) {
            Spacer(modifier = Modifier.height(AppSpacing.md))
            Button(
                onClick = actualOnAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary
                ),
                shape = AppShapes.pill
            ) {
                Text(text = actualActionText, fontWeight = FontWeight.Bold, color = colors.onPrimary)
            }
        }
    }
}

/**
 * Explanatory Error State Component (Section 101, 122).
 * Formulated with "What happened? Why? What can I do?"
 */
@Composable
fun AniErrorState(
    title: String,
    reason: String = "",
    onRetry: () -> Unit = {},
    retryText: String = "Retry Operation",
    secondaryActionText: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    message: String? = null
) {
    val colors = AniFlowTheme.colors
    val actualReason = if (reason.isNotBlank()) reason else message.orEmpty()

    Card(
        colors = CardDefaults.cardColors(containerColor = AppSemanticColors.Error.copy(alpha = 0.1f)),
        shape = AppShapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, AppSemanticColors.Error.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(AppSpacing.md)
    ) {
        Column(modifier = Modifier.padding(AppSpacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = AppSemanticColors.Error,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Text(
                    text = title,
                    style = AppTypography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppSemanticColors.Error
                )
            }
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Text(
                text = actualReason,
                style = AppTypography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(AppSpacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = AppSemanticColors.Error),
                    shape = AppShapes.pill
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(retryText, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                if (secondaryActionText != null && onSecondaryAction != null) {
                    OutlinedButton(
                        onClick = onSecondaryAction,
                        shape = AppShapes.pill
                    ) {
                        Text(secondaryActionText, color = colors.textPrimary)
                    }
                }
            }
        }
    }
}

/**
 * Professional Settings Row Component (Section 128).
 */
@Composable
fun AniSettingRow(
    title: String,
    description: String? = null,
    currentValue: String? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = AppSpacing.sm, horizontal = AppSpacing.md)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            if (icon != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.primarySubtle)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm))
            }
            Column {
                Text(
                    text = title,
                    style = AppTypography.body,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
                if (description != null) {
                    Text(
                        text = description,
                        style = AppTypography.caption,
                        color = colors.textMuted
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (currentValue != null) {
                Text(
                    text = currentValue,
                    style = AppTypography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(end = AppSpacing.xs)
                )
            }
            if (trailingContent != null) {
                trailingContent()
            } else if (onClick != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Standardized Primary Button (Section 122).
 */
@Composable
fun AniPrimaryButton(
    text: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            disabledContainerColor = colors.surfaceVariant,
            disabledContentColor = colors.textMuted
        ),
        shape = AppShapes.pill,
        modifier = modifier.height(44.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(AppSpacing.xs))
        }
        Text(text = text, fontWeight = FontWeight.Bold, color = colors.onPrimary)
    }
}

/**
 * Standardized Secondary Button (Section 122).
 */
@Composable
fun AniSecondaryButton(
    text: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = AppShapes.pill,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        modifier = modifier.height(44.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(AppSpacing.xs))
        }
        Text(text = text, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
    }
}

/**
 * Standardized Icon Button (Section 122).
 */
@Composable
fun AniIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    val resolvedTint = if (tint == Color.Unspecified) AniFlowTheme.colors.textSecondary else tint
    IconButton(
        onClick = onClick,
        modifier = modifier.size(40.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = resolvedTint,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Standardized Filter Chip Component (Section 28, 122).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AniFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null,
    count: Int? = null,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    style = AppTypography.caption.copy(fontSize = 12.sp),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
                if (count != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "($count)",
                        style = AppTypography.caption.copy(fontSize = 11.sp),
                        color = if (selected) colors.onPrimary else colors.textMuted
                    )
                }
            }
        },
        trailingIcon = if (selected && onRemove != null) {
            {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove $label filter",
                    modifier = Modifier
                        .size(14.dp)
                        .clickable(onClick = onRemove)
                )
            }
        } else null,
        shape = AppShapes.pill,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surface,
            labelColor = colors.textSecondary,
            selectedContainerColor = colors.primary,
            selectedLabelColor = colors.onPrimary
        ),
        border = FilterChipDefaults.filterChipBorder(
            borderColor = colors.border,
            selectedBorderColor = colors.primary,
            enabled = true,
            selected = selected
        ),
        modifier = modifier
    )
}

/**
 * Centralized Download & Playback Progress Bar (Section 126, 127).
 */
@Composable
fun AniProgressBar(
    progress: Float,
    speedFormatted: String? = null,
    etaFormatted: String? = null,
    statusText: String? = null,
    statusColor: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    val resolvedStatusColor = if (statusColor == Color.Unspecified) colors.primary else statusColor
    Column(modifier = modifier.fillMaxWidth()) {
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = resolvedStatusColor,
            trackColor = colors.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(AppShapes.pill)
        )
        if (speedFormatted != null || etaFormatted != null || statusText != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (statusText != null) {
                        Text(
                            text = statusText,
                            style = AppTypography.caption,
                            color = resolvedStatusColor,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                    }
                    Text(
                        text = "${(progress.coerceIn(0f, 1f) * 100).toInt()}%",
                        style = AppTypography.numericSpeed.copy(fontSize = 11.sp),
                        color = colors.textPrimary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (speedFormatted != null) {
                        Text(
                            text = speedFormatted,
                            style = AppTypography.numericSpeed.copy(fontSize = 11.sp),
                            color = colors.textSecondary
                        )
                    }
                    if (etaFormatted != null) {
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text(
                            text = "ETA: $etaFormatted",
                            style = AppTypography.numericEta.copy(fontSize = 11.sp),
                            color = colors.textMuted
                        )
                    }
                }
            }
        }
    }
}

/**
 * Standard Confirmation Dialog for destructive or sensitive operations (Section 99).
 */
@Composable
fun AniConfirmationDialog(
    title: String,
    message: String,
    impactWarning: String? = null,
    confirmText: String = "Confirm",
    dismissText: String = "Cancel",
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AniFlowTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = AppTypography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (isDestructive) AppSemanticColors.Error else colors.textPrimary
            )
        },
        text = {
            Column {
                Text(
                    text = message,
                    style = AppTypography.body,
                    color = colors.textSecondary
                )
                if (impactWarning != null) {
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (isDestructive) AppSemanticColors.Error else AppSemanticColors.Warning,
                            modifier = Modifier.size(16.dp).padding(top = 2.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = impactWarning,
                            style = AppTypography.caption,
                            color = if (isDestructive) AppSemanticColors.Error else AppSemanticColors.Warning,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDestructive) AppSemanticColors.Error else colors.primary,
                    contentColor = if (isDestructive) Color.White else colors.onPrimary
                ),
                shape = AppShapes.pill
            ) {
                Text(
                    text = confirmText,
                    fontWeight = FontWeight.Bold,
                    color = if (isDestructive) Color.White else colors.onPrimary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = dismissText, color = colors.textSecondary)
            }
        },
        containerColor = colors.surfaceElevated,
        shape = AppShapes.large
    )
}

/**
 * Standard Two-Column Technical Property/Value Row (Section 133).
 */
@Composable
fun AniDataRow(
    property: String,
    value: String,
    isHighlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp, horizontal = AppSpacing.sm)
    ) {
        Text(
            text = property,
            style = AppTypography.caption,
            color = colors.textMuted
        )
        Text(
            text = value,
            style = AppTypography.Metadata,
            color = if (isHighlighted) colors.primary else colors.textPrimary,
            fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Normal
        )
    }
}

/**
 * Standard AniReleaseRow (Section 39, 125, 132).
 */
@Composable
fun AniReleaseRow(
    title: String = "",
    resolution: String = "",
    codec: String = "",
    source: String = "",
    sizeFormatted: String = "",
    seeds: Int = 0,
    peers: Int = 0,
    uploader: String = "",
    isPreferred: Boolean = false,
    onClick: () -> Unit = {},
    onDownloadClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    release: ReleaseUiModel? = null
) {
    val colors = AniFlowTheme.colors
    val actualTitle = release?.title ?: title
    val actualResolution = release?.resolution ?: resolution
    val actualCodec = release?.codec ?: codec
    val actualSource = release?.releaseGroup ?: source
    val actualSizeFormatted = release?.sizeFormatted ?: sizeFormatted
    val actualSeeds = release?.seeders ?: seeds
    val actualPeers = release?.leechers ?: peers
    val actualUploader = release?.uploader ?: uploader
    val actualIsPreferred = release?.isPreferred ?: isPreferred

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (actualIsPreferred) colors.primary.copy(alpha = 0.08f) else colors.surface
        ),
        shape = AppShapes.medium,
        border = androidx.compose.foundation.BorderStroke(
            if (actualIsPreferred) 1.5.dp else 1.dp,
            if (actualIsPreferred) colors.primary else colors.border
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(AppSpacing.md)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (actualIsPreferred) {
                        AniStatusBadge(
                            label = "SMART PREFERRED",
                            color = AppSemanticColors.Warning,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    Text(
                        text = actualTitle,
                        style = AppTypography.Title.copy(fontSize = 15.sp),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDownloadClick) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Download release",
                        tint = colors.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xs))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                AniStatusBadge(label = actualResolution, color = colors.primary)
                AniStatusBadge(label = actualCodec, color = AppSemanticColors.Success)
                AniStatusBadge(label = actualSource, color = AppSemanticColors.Info)
                Text(
                    text = "• $actualUploader",
                    style = AppTypography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.xs))

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = actualSizeFormatted,
                    style = AppTypography.numericSize,
                    color = colors.textPrimary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Seeders",
                            tint = AppSemanticColors.Success,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "$actualSeeds",
                            style = AppTypography.numericSpeed,
                            color = AppSemanticColors.Success
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = "Peers",
                            tint = AppSemanticColors.Info,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "$actualPeers",
                            style = AppTypography.numericSpeed,
                            color = AppSemanticColors.Info
                        )
                    }
                }
            }
        }
    }
}

/**
 * Standard AniEpisodeRow (Section 36, 122).
 */
@Composable
fun AniEpisodeRow(
    episodeNumber: Int,
    title: String,
    durationFormatted: String? = null,
    statusBadge: String? = null,
    statusColor: Color = PrimaryIndigo,
    progressFraction: Float? = null,
    onClick: () -> Unit,
    onActionClick: (() -> Unit)? = null,
    actionIcon: ImageVector = Icons.Default.PlayArrow,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = AppShapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.md)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .background(colors.primarySubtle, shape = CircleShape)
                ) {
                    Text(
                        text = "$episodeNumber",
                        style = AppTypography.numericSpeed.copy(fontSize = 14.sp),
                        color = colors.primary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(AppSpacing.md))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = AppTypography.Title.copy(fontSize = 15.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        if (durationFormatted != null) {
                            Text(
                                text = durationFormatted,
                                style = AppTypography.caption,
                                color = colors.textMuted
                            )
                        }
                        if (statusBadge != null) {
                            AniStatusBadge(label = statusBadge, color = statusColor)
                        }
                    }
                }

                if (onActionClick != null) {
                    IconButton(onClick = onActionClick) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = "Episode action",
                            tint = colors.primary
                        )
                    }
                }
            }

            if (progressFraction != null && progressFraction > 0f) {
                LinearProgressIndicator(
                    progress = { progressFraction.coerceIn(0f, 1f) },
                    color = colors.primary,
                    trackColor = colors.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }
        }
    }
}

/**
 * Standard AniDownloadCard (Section 57, 131).
 */
@Composable
fun AniDownloadCard(
    title: String,
    statusText: String,
    statusColor: Color,
    progressFraction: Float,
    speedFormatted: String? = null,
    etaFormatted: String? = null,
    isPaused: Boolean = false,
    onPauseResume: () -> Unit,
    onCancel: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = AppShapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(AppSpacing.md)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = AppTypography.Title.copy(fontSize = 15.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AniStatusBadge(
                        label = statusText,
                        color = statusColor,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPauseResume) {
                        Icon(
                            imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (isPaused) "Resume download" else "Pause download",
                            tint = colors.primary
                        )
                    }
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cancel download",
                            tint = colors.textMuted
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            AniProgressBar(
                progress = progressFraction,
                speedFormatted = speedFormatted,
                etaFormatted = etaFormatted,
                statusColor = statusColor
            )
        }
    }
}

/**
 * Standard AniLoadingState (Section 103, 122).
 */
@Composable
fun AniLoadingState(
    message: String = "Loading...",
    subtext: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(AppSpacing.xxl)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(
                color = colors.primary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(AppSpacing.md))
            Text(
                text = message,
                style = AppTypography.Subtitle,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            if (subtext != null) {
                Spacer(modifier = Modifier.height(AppSpacing.xxs))
                Text(
                    text = subtext,
                    style = AppTypography.Caption,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Standard AniChip (Section 122).
 */
@Composable
fun AniChip(
    label: String,
    isSelected: Boolean = false,
    leadingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    val backgroundColor = if (isSelected) colors.primarySubtle else colors.surface
    val borderColor = if (isSelected) colors.primary else colors.border
    val contentColor = if (isSelected) colors.primary else colors.textSecondary

    Surface(
        color = backgroundColor,
        shape = AppShapes.small,
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .size(12.dp)
                        .padding(end = 4.dp)
                )
            }
            Text(
                text = label,
                style = AppTypography.Caption.copy(fontWeight = FontWeight.Medium),
                color = contentColor
            )
        }
    }
}

/**
 * Standard AniStat (Section 122).
 */
@Composable
fun AniStat(
    label: String,
    value: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    accentColor: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    val resolvedAccent = if (accentColor == Color.Unspecified) colors.primary else accentColor
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = AppShapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(AppSpacing.md)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = label,
                    style = AppTypography.Overline,
                    color = colors.textMuted
                )
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = resolvedAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Text(
                text = value,
                style = AppTypography.Title.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(AppSpacing.xxs))
                Text(
                    text = subtitle,
                    style = AppTypography.Caption,
                    color = colors.textSecondary
                )
            }
        }
    }
}

/**
 * Standard AniMediaCard (Section 122, 123).
 */
@Composable
fun AniMediaCard(
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    badgeColor: Color = PrimaryIndigo,
    isLandscape: Boolean = false,
    progressFraction: Float? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    val aspectRatio = if (isLandscape) 16f / 9f else 2f / 3f

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = AppShapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspectRatio)
                    .background(colors.surfaceVariant)
            ) {
                AnimePosterImage(
                    rawTitle = title,
                    showScoreBadge = false,
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxSize()
                )
                if (badgeText != null) {
                    AniStatusBadge(
                        label = badgeText,
                        color = badgeColor,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(AppSpacing.xs)
                    )
                }
                if (progressFraction != null && progressFraction > 0f) {
                    LinearProgressIndicator(
                        progress = { progressFraction.coerceIn(0f, 1f) },
                        color = colors.primary,
                        trackColor = Color.Black.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.BottomCenter)
                    )
                }
            }
            Column(modifier = Modifier.padding(AppSpacing.sm)) {
                Text(
                    text = title,
                    style = AppTypography.Subtitle.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = AppTypography.Caption,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Standard AniFilterSection (Section 27, 122).
 */
@Composable
fun AniFilterSection(
    title: String,
    onReset: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = AniFlowTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.xs)
        ) {
            Text(
                text = title,
                style = AppTypography.SectionTitle,
                color = colors.textPrimary
            )
            if (onReset != null) {
                TextButton(
                    onClick = onReset,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = "Reset",
                        style = AppTypography.Caption,
                        color = colors.primary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(AppSpacing.xs))
        content()
    }
}

/**
 * Standard AniTimeline (Section 49, 122).
 * Timeline node for execution logs, automation history, or rule audits.
 */
@Composable
fun AniTimelineItem(
    title: String,
    timestampFormatted: String,
    description: String? = null,
    statusColor: Color = Color.Unspecified,
    isLast: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    val resolvedStatus = if (statusColor == Color.Unspecified) colors.primary else statusColor
    Row(modifier = modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(resolvedStatus)
            )
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .weight(1f)
                        .background(colors.border)
                )
            }
        }
        Spacer(modifier = Modifier.width(AppSpacing.sm))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) 0.dp else AppSpacing.md)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = AppTypography.Subtitle.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary
                )
                Text(
                    text = timestampFormatted,
                    style = AppTypography.Caption,
                    color = colors.textMuted
                )
            }
            if (description != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = AppTypography.BodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}

/**
 * Standard AniDialog (Section 98, 99, 122).
 */
@Composable
fun AniDialog(
    title: String,
    message: String,
    confirmText: String = "Confirm",
    dismissText: String = "Cancel",
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AniFlowTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = AppTypography.LargeTitle.copy(fontSize = 18.sp),
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = message,
                style = AppTypography.Body,
                color = colors.textSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDestructive) AppSemanticColors.Error else colors.primary,
                    contentColor = if (isDestructive) Color.White else colors.onPrimary
                ),
                shape = AppShapes.small
            ) {
                Text(
                    text = confirmText,
                    fontWeight = FontWeight.Bold,
                    color = if (isDestructive) Color.White else colors.onPrimary
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = AppShapes.small
            ) {
                Text(text = dismissText, color = colors.textMuted)
            }
        },
        containerColor = colors.surfaceElevated,
        shape = AppShapes.large
    )
}

// =============================================================================
// Unified Screen Header & Skeleton Loading Components (v3.0)
// =============================================================================

/**
 * Consistent single-inset header across Home, Search, Portal, Relay, and More.
 * Eliminates status-bar jumping, misaligned heights, and cramped RTL titles.
 */
@Composable
fun AniScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: (@Composable () -> Unit)? = null,
    showDivider: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Surface(
        color = colors.background,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 14.dp)
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary
                        )
                    }
                }
                if (leadingContent != null) {
                    leadingContent()
                }
                Column(
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = title,
                        style = AppTypography.LargeTitle.copy(
                            fontSize = 20.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitleContent != null) {
                        subtitleContent()
                    } else if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = AppTypography.Caption.copy(fontSize = 11.5.sp),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    content = actions
                )
            }
            if (bottomContent != null) {
                bottomContent()
            }
            if (showDivider) {
                HorizontalDivider(color = colors.borderSubtle, thickness = 1.dp)
            }
        }
    }
}

/**
 * Smooth shimmer skeleton card eliminating dead black loading flashes.
 */
@Composable
fun AniSkeletonCard(
    modifier: Modifier = Modifier,
    height: Dp = 108.dp,
    showPoster: Boolean = true
) {
    val colors = AniFlowTheme.colors
    val transition = rememberInfiniteTransition(label = "skeletonShimmer")
    val offset by transition.animateFloat(
        initialValue = -240f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Restart
        ),
        label = "skeletonOffset"
    )
    val shimmer = Brush.linearGradient(
        colors = listOf(
            colors.surfaceVariant.copy(alpha = 0.72f),
            colors.primary.copy(alpha = if (colors.isDark) 0.14f else 0.10f),
            colors.surfaceVariant.copy(alpha = 0.72f)
        ),
        start = Offset(offset, 0f),
        end = Offset(offset + 280f, 160f)
    )

    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {
            if (showPoster) {
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(82.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(shimmer)
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.36f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(50))
                        .background(shimmer)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(shimmer)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(shimmer)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.52f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(shimmer)
                )
            }
        }
    }
}

@Composable
fun AniSkeletonList(
    count: Int = 5,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        repeat(count) {
            AniSkeletonCard()
        }
    }
}

// =============================================================================
// Bento Design System Components (Multi-Palette Obsidian + Daylight)
// =============================================================================

@Composable
fun BentoHeroCard(
    eyebrow: String,
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    accentColor: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    extraContent: @Composable (() -> Unit)? = null
) {
    val colors = AniFlowTheme.colors
    val resolvedBg = if (accentColor == Color.Unspecified) colors.heroSurface else accentColor
    val resolvedEnd = if (accentColor == Color.Unspecified) colors.heroGradientEnd else accentColor.copy(alpha = 0.85f)
    val resolvedInk = if (accentColor == Color.Unspecified) colors.heroOnSurface else InkOnAccent
    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(22.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = colors.primary.copy(alpha = if (colors.isDark) 0.28f else 0.22f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(resolvedBg, resolvedEnd)))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (colors.isDark) colors.primary.copy(alpha = 0.16f) else resolvedInk.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = eyebrow,
                        color = if (colors.isDark) colors.primary else resolvedInk,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        color = colors.heroPillSurface,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = badgeText,
                            color = if (colors.isDark) colors.primary else resolvedInk,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                color = resolvedInk,
                fontSize = 18.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = resolvedInk.copy(alpha = 0.80f),
                    fontSize = 11.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (extraContent != null) {
                Spacer(modifier = Modifier.height(8.dp))
                extraContent()
            }
            if (!actionText.isNullOrBlank() && onActionClick != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = resolvedInk,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.clickable(onClick = onActionClick)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = actionText,
                            color = resolvedBg,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = resolvedBg,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BentoPastelCard(
    title: String,
    subtitle: String,
    metricBadge: String,
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    val resolvedBg = if (containerColor == Color.Unspecified) colors.pastelCardA else containerColor
    val cardInk = if (contentColor == Color.Unspecified) {
        if (containerColor == colors.pastelCardB) colors.onPastelCardB
        else if (containerColor == colors.pastelCardA || containerColor == Color.Unspecified) colors.onPastelCardA
        else InkOnAccent
    } else contentColor
    val badgeBg = if (contentColor == Color.Unspecified && containerColor != colors.pastelCardA && containerColor != colors.pastelCardB && containerColor != Color.Unspecified) {
        Color.White
    } else {
        cardInk.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
    }

    Surface(
        color = resolvedBg,
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (colors.isDark) colors.border else colors.border.copy(alpha = 0.7f)
        ),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = badgeBg,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = metricBadge,
                        color = if (badgeBg == Color.White) InkOnAccent else cardInk,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(cardInk.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = cardInk,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                color = cardInk,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = cardInk.copy(alpha = 0.78f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun BentoPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Surface(
        color = if (selected) colors.primary else colors.surface,
        shape = RoundedCornerShape(50),
        border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (selected) colors.onPrimary else colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun NyaaTrustBadge(
    isTrusted: Boolean,
    isRemake: Boolean,
    isBatch: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = modifier) {
        if (isTrusted) {
            Surface(
                color = colors.success.copy(alpha = 0.16f),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.success.copy(alpha = 0.4f))
            ) {
                Text(
                    text = "TRUSTED",
                    color = colors.success,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        if (isRemake) {
            Surface(
                color = colors.error.copy(alpha = 0.16f),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.error.copy(alpha = 0.4f))
            ) {
                Text(
                    text = "REMAKE",
                    color = colors.error,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        if (isBatch) {
            Surface(
                color = colors.primarySubtle,
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f))
            ) {
                Text(
                    text = "BATCH",
                    color = colors.primary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun SwarmMetricPill(
    seeders: Int,
    leechers: Int,
    sizeFormatted: String,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        Text(
            text = sizeFormatted,
            style = AppTypography.numericSize.copy(fontSize = 11.sp),
            color = colors.textPrimary,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "S:$seeders",
            style = AppTypography.numericSpeed.copy(fontSize = 11.sp),
            color = colors.success,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "L:$leechers",
            style = AppTypography.numericSpeed.copy(fontSize = 11.sp),
            color = colors.info,
            fontWeight = FontWeight.Medium
        )
    }
}

