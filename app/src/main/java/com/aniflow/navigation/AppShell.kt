package com.aniflow.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import com.aniflow.core.ui.R
import com.aniflow.core.ui.theme.AcidLime
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.DockContainer
import com.aniflow.core.ui.theme.DockInactiveIcon
import com.aniflow.core.ui.theme.DockItemSurface
import com.aniflow.core.ui.theme.InkOnAccent
import com.aniflow.core.ui.theme.LocalBottomBarPadding
import com.aniflow.core.ui.theme.VibrantLavender

enum class WindowWidthSize {
    Compact,   // Phones (< 600dp)
    Medium,    // Small Tablets / Foldables (600dp - 840dp)
    Expanded   // Tablets / Desktop (> 840dp)
}

/**
 * NyaaFlow AppShell featuring the signature Floating White Capsule Bottom Navigation Dock
 * with Vibrant Periwinkle active circles, plus a truthful Staged Relay Pill above the dock.
 */
@Composable
fun AppShell(
    navController: NavHostController,
    currentRoute: String?,
    windowWidthSize: WindowWidthSize? = null,
    onQuickImportClick: () -> Unit = {},
    stagedCount: Int = 0,
    activeDownloadTitle: String? = null,
    @Suppress("UNUSED_PARAMETER") activeDownloadSpeed: String? = null,
    @Suppress("UNUSED_PARAMETER") activeDownloadProgress: Float = 0f,
    @Suppress("UNUSED_PARAMETER") isDownloadActive: Boolean = false,
    @Suppress("UNUSED_PARAMETER") onTogglePauseResume: () -> Unit = {},
    content: @Composable (Modifier) -> Unit
) {
    val configuration = LocalConfiguration.current
    val effectiveWindowSize = windowWidthSize ?: when {
        configuration.screenWidthDp < 600 -> WindowWidthSize.Compact
        configuration.screenWidthDp < 840 -> WindowWidthSize.Medium
        else -> WindowWidthSize.Expanded
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val colors = AniFlowTheme.colors
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val isTopLevelRoute = mainBottomNavDestinations.any { dest ->
        currentRoute == dest.route.route ||
            (dest.route == ScreenRoute.NyaaPortal && currentRoute?.startsWith("nyaa_portal") == true)
    }
    val dockVisible = isTopLevelRoute && !isImeVisible
    val showStagedPill = stagedCount > 0 && currentRoute != ScreenRoute.Downloads.route
    val dockClearance = if (!dockVisible) 0.dp else navBarBottom + (if (showStagedPill) 132.dp else 78.dp)

    val keyModifier = Modifier.onKeyEvent { keyEvent ->
        if (keyEvent.isCtrlPressed && keyEvent.key == Key.K) {
            navController.navigate(ScreenRoute.Search.route) {
                launchSingleTop = true
            }
            true
        } else {
            false
        }
    }

    val navigateTopLevel: (BottomNavDestination) -> Unit = { dest ->
        val targetRoute = if (dest.route == ScreenRoute.NyaaPortal) {
            ScreenRoute.NyaaPortal.createRoute(null)
        } else {
            dest.route.route
        }
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (effectiveWindowSize == WindowWidthSize.Compact) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = colors.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            modifier = Modifier
                .fillMaxSize()
                .then(keyModifier)
        ) { _ ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
            ) {
                CompositionLocalProvider(LocalBottomBarPadding provides dockClearance) {
                    content(Modifier.fillMaxSize())
                }

                // Floating Staged Relay Pill + Floating White Capsule Bottom Dock
                if (dockVisible) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(dockClearance + 24.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        colors.background.copy(alpha = 0.88f),
                                        colors.background
                                    )
                                )
                            )
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        AnimatedVisibility(visible = showStagedPill) {
                            StagedRelayPill(
                                stagedCount = stagedCount,
                                previewTitle = activeDownloadTitle,
                                onClick = {
                                    navController.navigate(ScreenRoute.Downloads.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }

                        FloatingCapsuleBottomDock(
                            destinations = mainBottomNavDestinations,
                            currentRoute = currentRoute,
                            stagedCount = stagedCount,
                            onSelect = navigateTopLevel
                        )
                    }
                }
            }
        }
    } else {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = colors.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            modifier = Modifier
                .fillMaxSize()
                .then(keyModifier)
        ) { paddingValues ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .background(colors.background)
            ) {
                NavigationRail(
                    containerColor = colors.surface,
                    header = {
                        FloatingActionButton(
                            onClick = onQuickImportClick,
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                            modifier = Modifier.padding(vertical = 16.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = stringResource(R.string.cd_quick_import)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxHeight()
                ) {
                    mainBottomNavDestinations.forEach { dest ->
                        val selected = currentRoute == dest.route.route ||
                            (dest.route == ScreenRoute.NyaaPortal && currentRoute?.startsWith("nyaa_portal") == true)
                        val title = stringResource(dest.titleRes)

                        NavigationRailItem(
                            icon = { Icon(dest.icon, contentDescription = title) },
                            label = { Text(title, style = AniFlowTheme.typography.caption) },
                            selected = selected,
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = colors.dockActiveContent,
                                selectedTextColor = colors.primary,
                                indicatorColor = colors.dockActiveContainer,
                                unselectedIconColor = colors.textSecondary,
                                unselectedTextColor = colors.textSecondary
                            ),
                            onClick = { navigateTopLevel(dest) }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(colors.background)
                ) {
                    content(Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun FloatingCapsuleBottomDock(
    destinations: List<BottomNavDestination>,
    currentRoute: String?,
    stagedCount: Int,
    onSelect: (BottomNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Surface(
        color = colors.dockContainer,
        shape = RoundedCornerShape(32.dp),
        shadowElevation = if (colors.isDark) 14.dp else 18.dp,
        border = BorderStroke(1.dp, colors.dockBorder),
        modifier = modifier.animateContentSize()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
        ) {
            destinations.forEach { dest ->
                val selected = currentRoute == dest.route.route ||
                    (dest.route == ScreenRoute.NyaaPortal && currentRoute?.startsWith("nyaa_portal") == true)
                val title = stringResource(dest.titleRes)
                val pillBg by animateColorAsState(
                    targetValue = if (selected) colors.dockActiveContainer else colors.dockItemSurface,
                    label = "dockPillBg"
                )
                val pillContent by animateColorAsState(
                    targetValue = if (selected) colors.dockActiveContent else colors.dockInactiveIcon,
                    label = "dockPillContent"
                )

                Box(contentAlignment = Alignment.TopEnd) {
                    if (selected) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .height(42.dp)
                                .clip(RoundedCornerShape(50))
                                .background(pillBg)
                                .clickable { onSelect(dest) }
                                .padding(horizontal = 14.dp)
                                .semantics { contentDescription = title }
                        ) {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = title,
                                tint = pillContent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = title,
                                color = pillContent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(pillBg)
                                .clickable { onSelect(dest) }
                                .semantics { contentDescription = title }
                        ) {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = title,
                                tint = pillContent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    if (dest.route == ScreenRoute.Downloads && stagedCount > 0) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .offset(x = (-1).dp, y = (-1).dp)
                                .size(17.dp)
                                .clip(CircleShape)
                                .background(colors.primary)
                        ) {
                            Text(
                                text = if (stagedCount > 9) "9+" else stagedCount.toString(),
                                color = colors.onPrimary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StagedRelayPill(
    stagedCount: Int,
    previewTitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    Surface(
        color = colors.surfaceElevated,
        shape = RoundedCornerShape(50),
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f)),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
            ) {
                Icon(
                    imageVector = Icons.Default.Launch,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(13.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (!previewTitle.isNullOrBlank()) {
                    "$stagedCount staged • ${previewTitle.take(28)}"
                } else {
                    "$stagedCount staged in Relay Queue"
                },
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
