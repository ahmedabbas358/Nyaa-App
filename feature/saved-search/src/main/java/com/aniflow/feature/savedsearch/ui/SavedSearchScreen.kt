package com.aniflow.feature.savedsearch.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.components.AniAppBar
import com.aniflow.core.ui.components.AniEmptyState
import com.aniflow.core.ui.settings.PersistedSavedSearch
import com.aniflow.core.ui.settings.UserCollectionsStore
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.domain.identity.SavedSearchId
import com.aniflow.domain.savedsearch.model.ProviderScope
import com.aniflow.domain.savedsearch.model.SavedSearch
import com.aniflow.domain.savedsearch.model.SavedSearchRun
import com.aniflow.domain.savedsearch.model.SearchExpression
import com.aniflow.domain.savedsearch.model.SearchFilters
import com.aniflow.domain.savedsearch.model.SearchSort

/**
 * SavedSearchScreen — Fully theme-reactive & wired live to UserCollectionsStore.
 * Tapping Run jumps directly into SearchScreen and executes the saved query + filters!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedSearchScreen(
    initialSearches: List<SavedSearch> = emptyList(),
    @Suppress("UNUSED_PARAMETER") initialRuns: List<SavedSearchRun> = emptyList(),
    onBack: () -> Unit = {},
    onAutomate: (SavedSearch) -> Unit = {},
    onRunQuery: (query: String, categoryCode: String, filterMode: String) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val store = remember { UserCollectionsStore.getInstance(context) }
    val storeState by store.state.collectAsState()
    val colors = AniFlowTheme.colors

    val persisted = storeState.savedSearches
    val hasAny = persisted.isNotEmpty() || initialSearches.isNotEmpty()

    Scaffold(
        topBar = {
            AniAppBar(
                title = "Saved Searches",
                subtitle = "Bookmark queries from Search to re-run anytime",
                onBack = onBack
            )
        },
        containerColor = colors.background
    ) { padding ->
        if (!hasAny) {
            AniEmptyState(
                title = "No saved searches",
                description = "Tap the Bookmark icon inside the Search bar to save any anime query, category, and trust filter here.",
                icon = Icons.Default.Search,
                modifier = modifier
                    .fillMaxSize()
                    .padding(padding)
            )
        } else {
            LazyColumn(
                modifier = modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(persisted, key = { it.id }) { entry ->
                    PersistedSavedSearchCard(
                        item = entry,
                        onRun = { onRunQuery(entry.query, entry.categoryCode, entry.filterMode) },
                        onAutomate = {
                            onAutomate(
                                SavedSearch(
                                    id = SavedSearchId(entry.id),
                                    name = entry.name,
                                    query = SearchExpression(rawText = entry.query),
                                    filters = SearchFilters(),
                                    sort = SearchSort(),
                                    providerScope = ProviderScope()
                                )
                            )
                        },
                        onDelete = { store.removeSavedSearch(entry.id) }
                    )
                }

                items(initialSearches, key = { "init_${it.id.value}" }) { legacy ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Column(modifier = Modifier.padding(AppSpacing.md)) {
                            Text(legacy.name, style = AppTypography.title, color = colors.textPrimary)
                            Text("Query: ${legacy.query.rawText}", style = AppTypography.caption, color = colors.primary)
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { onRunQuery(legacy.query.rawText, "0_0", "0") },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                shape = AppShapes.pill
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Run Search")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersistedSavedSearchCard(
    item: PersistedSavedSearch,
    onRun: () -> Unit,
    onAutomate: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = AniFlowTheme.colors
    val filterLabel = when (item.filterMode) {
        "2" -> "Trusted Only"
        "1" -> "No Remakes"
        else -> "All"
    }
    val categoryLabel = when (item.categoryCode) {
        "1_2" -> "Anime Eng"
        "1_0" -> "All Anime"
        "1_4" -> "Raw"
        "2_0" -> "Audio"
        "3_0" -> "Literature"
        "4_0" -> "Live Action"
        "5_0" -> "Pictures"
        "6_0" -> "Software"
        else -> "All Categories"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "\"${item.query}\"",
                        style = AppTypography.caption,
                        color = colors.primary
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = colors.textMuted)
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SearchBadgeChip(label = categoryLabel, color = colors.primary)
                SearchBadgeChip(label = filterLabel, color = colors.success)
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRun,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Run Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onAutomate,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp), tint = colors.primary)
                    Spacer(Modifier.width(4.dp))
                    Text("Automate", fontSize = 12.sp, color = colors.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun SearchBadgeChip(label: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(label, style = AppTypography.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold), color = color)
    }
}
