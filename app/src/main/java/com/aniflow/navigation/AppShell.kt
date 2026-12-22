package com.aniflow.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import com.aniflow.core.ui.R
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppZIndex
import com.aniflow.core.ui.theme.LocalBottomBarPadding

enum class WindowWidthSize {
    Compact,   // Phones (< 600dp)
    Medium,    // Small Tablets / Foldables (600dp - 840dp)
    Expanded   // Tablets / Desktop (> 840dp)
}

/**
 * NyaaFlow AppShell v3.0:
 * Uses a real docked bottom navigation bar inside Scaffold.bottomBar so:
 * - Zero content or WebView footers/pagination ever hide behind the bottom bar.
 * - Multi-select action bars dock seamlessly at the bottom of each screen with zero collision.
 * - Compact Arabic & English labels fit cleanly without clipping.
 * - Live staged count badge lives cleanly on the Relay tab icon.
 */
@Composable
fun AppShell(
    navController: NavHostController,
    currentRoute: String?,
    windowWidthSize: WindowWidthSize? = null,
    forceHideBottomDock: Boolean = false,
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

    val isTopLevelRoute = mainBottomNavDestinations.any { dest ->
        currentRoute == dest.route.route ||
            (dest.route == ScreenRoute.Explore && currentRoute?.startsWith("explore") == true) ||
            (dest.route == ScreenRoute.NyaaPortal && currentRoute?.startsWith("nyaa_portal") == true)
    }
    val dockVisible = isTopLevelRoute && !isImeVisible && !forceHideBottomDock
    val showStagedPill = stagedCount > 0 &&
        dockVisible &&
        currentRoute != ScreenRoute.Downloads.route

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
        val targetRoute = when (dest.route) {
            ScreenRoute.NyaaPortal -> ScreenRoute.NyaaPortal.createRoute(null)
            ScreenRoute.Explore -> ScreenRoute.Explore.createRoute()
            else -> dest.route.route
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
            bottomBar = {
                if (dockVisible) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AnimatedVisibility(visible = showStagedPill) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.background)
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                StagedRelayPill(
                                    stagedCount = stagedCount,
                                    previewTitle = activeDownloadTitle,
                                    onClick = {
                                        mainBottomNavDestinations.firstOrNull { it.route == ScreenRoute.Downloads }
                                            ?.let(navigateTopLevel)
                                            ?: navController.navigate(ScreenRoute.Downloads.route) { launchSingleTop = true }
                                    }
                                )
                            }
                        }
                        PrecisionDockedBottomBar(
                            destinations = mainBottomNavDestinations,
                            currentRoute = currentRoute,
                            stagedCount = stagedCount,
                            onSelect = navigateTopLevel
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .then(keyModifier)
        ) { innerPadding ->
            // innerPadding reserves the exact docked bar + navBar inset height.
            // Content therefore fills cleanly above the dock with ZERO overlap or wasted gap.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .padding(innerPadding)
            ) {
                CompositionLocalProvider(LocalBottomBarPadding provides 0.dp) {
                    content(Modifier.fillMaxSize())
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
                    containerColor = colors.dockContainer,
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
                            icon = { Icon(if (selected) dest.icon else dest.unselectedIcon, contentDescription = title) },
                            label = {
                                Text(
                                    text = title,
                                    style = AniFlowTheme.typography.caption,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            selected = selected,
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = colors.dockActiveContent,
                                selectedTextColor = colors.primary,
                                indicatorColor = colors.dockActiveContainer,
                                unselectedIconColor = colors.dockInactiveIcon,
                                unselectedTextColor = colors.dockInactiveIcon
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
                    CompositionLocalProvider(LocalBottomBarPadding provides 0.dp) {
                        content(Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

@Composable
private fun PrecisionDockedBottomBar(
    destinations: List<BottomNavDestination>,
    currentRoute: String?,
    stagedCount: Int,
    onSelect: (BottomNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Surface(
        color = colors.dockContainer,
        shadowElevation = if (colors.isDark) 0.dp else 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .zIndex(AppZIndex.BottomBar)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = colors.dockBorder, thickness = 1.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(66.dp)
                    .padding(horizontal = 6.dp)
            ) {
                destinations.forEach { dest ->
                    val selected = currentRoute == dest.route.route ||
                        (dest.route == ScreenRoute.NyaaPortal && currentRoute?.startsWith("nyaa_portal") == true)
                    val title = stringResource(dest.titleRes)

                    val pillBg by animateColorAsState(
                        targetValue = if (selected) colors.dockActiveContainer else Color.Transparent,
                        animationSpec = tween(220),
                        label = "dockIndicatorBg"
                    )
                    val pillWidth by animateDpAsState(
                        targetValue = if (selected) 58.dp else 0.dp,
                        animationSpec = tween(220),
                        label = "dockIndicatorWidth"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1.0f,
                        animationSpec = tween(180),
                        label = "dockIconScale"
                    )
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) colors.dockActiveContent else colors.dockInactiveIcon,
                        animationSpec = tween(180),
                        label = "dockIconTint"
                    )
                    val labelColor by animateColorAsState(
                        targetValue = if (selected) colors.primary else colors.dockInactiveIcon,
                        animationSpec = tween(180),
                        label = "dockLabelColor"
                    )
                    val interactionSource = remember { MutableInteractionSource() }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    if (!selected) {
                                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelect(dest)
                                }
                            )
                            .semantics { contentDescription = title }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(58.dp)
                                .height(32.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(pillWidth)
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(pillBg)
                            )
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = if (selected) dest.icon else dest.unselectedIcon,
                                    contentDescription = title,
                                    tint = iconTint,
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp)
                                        .size(21.dp)
                                        .graphicsLayer(
                                            scaleX = iconScale,
                                            scaleY = iconScale
                                        )
                                )
                                if (dest.route == ScreenRoute.Downloads && stagedCount > 0) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .offset(x = 8.dp, y = (-5).dp)
                                            .height(16.dp)
                                            .clip(CircleShape)
                                            .background(colors.primary)
                                            .padding(horizontal = if (stagedCount > 9) 4.dp else 0.dp)
                                            .then(if (stagedCount <= 9) Modifier.width(16.dp) else Modifier)
                                    ) {
                                        Text(
                                            text = if (stagedCount > 99) "99+" else stagedCount.toString(),
                                            color = colors.onPrimary,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = title,
                            color = labelColor,
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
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
        shadowElevation = 6.dp,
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
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Launch,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(12.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (!previewTitle.isNullOrBlank()) {
                    "$stagedCount staged • ${previewTitle.take(26)}"
                } else {
                    "$stagedCount staged in Relay Queue"
                },
                color = colors.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
