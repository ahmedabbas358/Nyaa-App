package com.aniflow.feature.search.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.components.ReleaseCardDensity
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppSemanticColors
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography

/**
 * Top Search Header with dynamic action icons and IME integration.
 */
@Composable
fun SearchHeaderBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onClearQuery: () -> Unit,
    density: ReleaseCardDensity,
    onToggleDensity: () -> Unit,
    onOpenFilterSheet: () -> Unit,
    onOpenSortSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search releases, anime, or uploader...", color = colors.textMuted) },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = "Search", tint = colors.primary)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = onClearQuery) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear search", tint = colors.textMuted)
                    }
                }
            },
            singleLine = true,
            shape = AppShapes.roundedMedium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.border,
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() })
        )

        Spacer(modifier = Modifier.height(AppSpacing.xs))

        // Quick filter and mode toggles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                modifier = Modifier.weight(1f)
            ) {
                item {
                    IconButton(onClick = onOpenFilterSheet) {
                        Icon(Icons.Default.FilterList, contentDescription = "Filters", tint = colors.textSecondary)
                    }
                }
                item {
                    IconButton(onClick = onOpenSortSheet) {
                        Icon(Icons.Default.Sort, contentDescription = "Sort", tint = colors.textSecondary)
                    }
                }
            }

            IconButton(onClick = onToggleDensity) {
                Icon(
                    imageVector = if (density == ReleaseCardDensity.Comfortable) Icons.Default.ViewList else Icons.Default.GridView,
                    contentDescription = "Toggle view density",
                    tint = colors.textSecondary
                )
            }
        }
    }
}

/**
 * Banner notifying if data is cached or offline (Section 60, 61).
 */
@Composable
fun FreshnessBanner(
    isFromCache: Boolean,
    freshnessText: String?,
    modifier: Modifier = Modifier
) {
    if (freshnessText != null || isFromCache) {
        val colors = AniFlowTheme.colors
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
            color = if (isFromCache) AppSemanticColors.warning.copy(alpha = 0.15f) else colors.primarySubtle,
            shape = RoundedCornerShape(8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Info,
                    contentDescription = null,
                    tint = if (isFromCache) AppSemanticColors.warning else colors.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = freshnessText ?: if (isFromCache) "Displaying cached offline results" else "Updated",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/**
 * Filter Bottom Sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchFiltersSheet(
    isTrustedOnly: Boolean,
    selectedResolution: String?,
    onToggleTrusted: (Boolean) -> Unit,
    onSelectResolution: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = AniFlowTheme.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Search Filters", style = AppTypography.headingMedium, color = colors.textPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))

            Text("Uploader Trust Level", style = AppTypography.bodySmall, color = colors.textSecondary)
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            FilterChip(
                selected = isTrustedOnly,
                onClick = { onToggleTrusted(!isTrustedOnly) },
                label = { Text("Trusted Uploaders Only") },
                leadingIcon = if (isTrustedOnly) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.primary,
                    selectedLabelColor = colors.onPrimary
                )
            )

            Spacer(modifier = Modifier.height(AppSpacing.md))

            Text("Resolution", style = AppTypography.bodySmall, color = colors.textSecondary)
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                listOf("1080p", "720p", "4k").forEach { res ->
                    FilterChip(
                        selected = selectedResolution == res,
                        onClick = { onSelectResolution(res) },
                        label = { Text(res) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primary,
                            selectedLabelColor = colors.onPrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xl))

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary
                )
            ) {
                Text("Apply Filters", color = colors.onPrimary)
            }
        }
    }
}

/**
 * Sort Bottom Sheet (Section 81).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchSortSheet(
    currentSort: String,
    onSelectSort: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = AniFlowTheme.colors
    val sortOptions = listOf(
        "Date" to "Release Date (Chronological)",
        "Seeds" to "Seeders (Healthiest Swarm)",
        "Downloads" to "Downloads (Most Popular)",
        "Size" to "File Size",
        "Comments" to "Comments Count"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sort Releases", style = AppTypography.headingMedium, color = colors.textPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))

            sortOptions.forEach { (key, label) ->
                val isSelected = currentSort.equals(key, ignoreCase = true)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable {
                            onSelectSort(key)
                            onDismiss()
                        },
                    color = if (isSelected) colors.primarySubtle else Color.Transparent,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) colors.primary else colors.textPrimary,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                        if (isSelected) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = colors.primary)
                        }
                    }
                }
            }
        }
    }
}
