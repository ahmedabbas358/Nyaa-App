package com.aniflow.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode {
    System,
    Light,
    Dark
}

val LocalBottomBarPadding = compositionLocalOf { 0.dp }

private val LocalAniFlowColorScheme = staticCompositionLocalOf { DarkAniFlowColorScheme }

/**
 * Central theme provider for AniFlow / NyaaFlow.
 * Supports System, Light (Daylight), and Dark modes paired with 5 curated ThemeAccent palettes.
 */
@Composable
fun AniFlowTheme(
    themeMode: ThemeMode = ThemeMode.System,
    themeAccent: ThemeAccent = ThemeAccent.ObsidianLime,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
    }

    val aniColors = remember(isDark, themeAccent) {
        createAniFlowColorScheme(isDark = isDark, accent = themeAccent)
    }
    val materialColors = remember(aniColors) {
        if (isDark) {
            darkColorScheme(
                primary = aniColors.primary,
                onPrimary = aniColors.onPrimary,
                primaryContainer = aniColors.primarySubtle,
                onPrimaryContainer = aniColors.primary,
                secondary = aniColors.secondary,
                onSecondary = aniColors.onSecondary,
                background = aniColors.background,
                onBackground = aniColors.textPrimary,
                surface = aniColors.surface,
                onSurface = aniColors.textPrimary,
                surfaceVariant = aniColors.surfaceVariant,
                onSurfaceVariant = aniColors.textSecondary,
                outline = aniColors.border,
                error = aniColors.error,
                onError = Color.White
            )
        } else {
            lightColorScheme(
                primary = aniColors.primary,
                onPrimary = aniColors.onPrimary,
                primaryContainer = aniColors.primarySubtle,
                onPrimaryContainer = aniColors.textPrimary,
                secondary = aniColors.secondary,
                onSecondary = aniColors.onSecondary,
                background = aniColors.background,
                onBackground = aniColors.textPrimary,
                surface = aniColors.surface,
                onSurface = aniColors.textPrimary,
                surfaceVariant = aniColors.surfaceVariant,
                onSurfaceVariant = aniColors.textSecondary,
                outline = aniColors.border,
                error = aniColors.error,
                onError = Color.White
            )
        }
    }

    CompositionLocalProvider(
        LocalAniFlowColorScheme provides aniColors
    ) {
        MaterialTheme(
            colorScheme = materialColors,
            content = content
        )
    }
}

@Composable
fun AniFlowTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    AniFlowTheme(
        themeMode = if (darkTheme) ThemeMode.Dark else ThemeMode.Light,
        themeAccent = ThemeAccent.ObsidianLime,
        content = content
    )
}

/**
 * Global accessor for AniFlow design system tokens.
 */
object AniFlowTheme {
    val colors: AniFlowColorScheme
        @Composable
        @ReadOnlyComposable
        get() = LocalAniFlowColorScheme.current

    val typography: AppTypography
        get() = AppTypography

    val spacing: AppSpacing
        get() = AppSpacing

    val shapes: AppShapes
        get() = AppShapes

    val elevation: AppElevation
        get() = AppElevation

    val motion: AppMotion
        get() = AppMotion
}
