package com.aniflow.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * NyaaFlow / AniFlow Color Palette — Obsidian + Electric Acid Lime + Soft Lavender.
 */

// Core Brand Accents — Electric Acid Lime & Soft Lavender
val AcidLime = Color(0xFFD5EE64)                // Hero Electric Acid Lime bento surface
val AcidLimePressed = Color(0xFFC5E048)         // Pressed / subtle dark lime
val AcidLimeSubtle = Color(0xFF232814)          // Deep lime tint for dark badges
val AcidLimeSubtleLight = Color(0xFFF3F8D8)     // Light lime tint

val SoftLavender = Color(0xFFD8CBF9)            // Secondary Soft Lavender bento surface
val VibrantLavender = Color(0xFFA99DF5)         // Active bottom-dock pill & crisp accent
val SoftOrchid = Color(0xFFEBC6FF)              // Tertiary Soft Orchid bento surface
val PillActiveWhite = Color(0xFFFFFFFF)         // Active filter pill container
val LavenderSubtle = Color(0xFF242133)          // Deep lavender tint for dark badges
val LavenderSubtleLight = Color(0xFFF0ECFD)     // Light lavender tint

val InkOnAccent = Color(0xFF111113)             // Crisp matte obsidian ink on Lime/Lavender/White
val DockContainer = Color(0xFFF6F6FA)           // Floating light capsule dock container
val DockContainerDark = Color(0xFF1C1C23)       // Alternative dark dock surface
val DockInactiveIcon = Color(0xFF7D7E8A)        // Calm graphite for inactive dock icons
val DockItemSurface = Color(0xFFECECF2)         // Circular button resting fill inside dock

// Primary Accent Aliases (preserves backward compatibility across modules)
val AccentBlueViolet = AcidLime
val AccentBlueVioletHover = AcidLimePressed
val AccentBlueVioletSubtle = AcidLimeSubtle
val AccentBlueVioletLight = Color(0xFF6B5CE7)
val AccentBlueVioletSubtleLight = LavenderSubtleLight

val PrimaryIndigo = AcidLime
val PrimaryIndigoVariant = VibrantLavender
val SecondaryTeal = SoftLavender
val AccentCyan = VibrantLavender

// Dark Theme Surfaces — Deep Matte Obsidian Bento Canvas
val DarkBackground = Color(0xFF0E0E11)          // Matte Obsidian canvas
val DarkSurface = Color(0xFF17171C)             // Dark Bento card
val DarkSurfaceElevated = Color(0xFF1E1E25)     // Elevated bottom sheet & menus
val DarkSurfaceVariant = Color(0xFF25252E)      // Chips, inputs, nested tiles
val DarkCardBorder = Color(0xFF2D2D38)          // Crisp hairline card stroke
val DarkCardBorderSubtle = Color(0xFF22222B)

// Light Theme Surfaces — Cool Platinum Bento Canvas
val LightBackground = Color(0xFFF5F5F8)         // Clean platinum-ivory canvas
val LightSurface = Color(0xFFFFFFFF)            // Crisp white Bento card
val LightSurfaceElevated = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFECECF2)     // Light pill & input surface
val LightCardBorder = Color(0xFFE0E0EA)         // Crisp light border
val LightCardBorderSubtle = Color(0xFFEAEAF1)

// Nyaa Semantic Status Colors
val SuccessGreen = Color(0xFF34D399)            // Trusted Nyaa / Healthy seeds
val WarningAmber = Color(0xFFF59E0B)            // Queue pending / Warning
val ErrorRose = Color(0xFFEF4444)               // Remake / Zero seeders / Failed
val InfoBlue = Color(0xFF60A5FA)                // Info / Magnet link

// Quality Badges
val Badge1080p = AcidLime
val Badge720p = Color(0xFF60A5FA)
val Badge4K = VibrantLavender
val BadgeHevc = SuccessGreen
val BadgeAv1 = Color(0xFF38BDF8)
val BadgeTrusted = SuccessGreen
val BadgeRemake = Color(0xFFF97316)

// Text Colors - Dark
val TextPrimary = Color(0xFFF5F5F7)
val TextSecondary = Color(0xFFA0A0AE)
val TextMuted = Color(0xFF6E6E7D)

// Text Colors - Light
val TextPrimaryLight = Color(0xFF111113)
val TextSecondaryLight = Color(0xFF525260)
val TextMutedLight = Color(0xFF858594)

/**
 * Immutable Color Scheme for AniFlow's Design System.
 */
@Immutable
data class AniFlowColorScheme(
    val primary: Color,
    val primaryVariant: Color,
    val primarySubtle: Color,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceVariant: Color,
    val border: Color,
    val borderSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val success: Color = SuccessGreen,
    val warning: Color = WarningAmber,
    val error: Color = ErrorRose,
    val info: Color = InfoBlue,
    val isDark: Boolean = true,
    val acidLime: Color = AcidLime,
    val inkOnAccent: Color = InkOnAccent,
    val softLavender: Color = SoftLavender,
    val vibrantLavender: Color = VibrantLavender,
    val softOrchid: Color = SoftOrchid,
    val pillActiveWhite: Color = PillActiveWhite,
    val dockContainer: Color = DockContainer
)

val DarkAniFlowColorScheme = AniFlowColorScheme(
    primary = AcidLime,
    primaryVariant = VibrantLavender,
    primarySubtle = AcidLimeSubtle,
    background = DarkBackground,
    surface = DarkSurface,
    surfaceElevated = DarkSurfaceElevated,
    surfaceVariant = DarkSurfaceVariant,
    border = DarkCardBorder,
    borderSubtle = DarkCardBorderSubtle,
    textPrimary = TextPrimary,
    textSecondary = TextSecondary,
    textMuted = TextMuted,
    isDark = true,
    acidLime = AcidLime,
    inkOnAccent = InkOnAccent,
    softLavender = SoftLavender,
    vibrantLavender = VibrantLavender,
    softOrchid = SoftOrchid,
    pillActiveWhite = PillActiveWhite,
    dockContainer = DockContainer
)

val LightAniFlowColorScheme = AniFlowColorScheme(
    primary = AccentBlueVioletLight,
    primaryVariant = VibrantLavender,
    primarySubtle = LavenderSubtleLight,
    background = LightBackground,
    surface = LightSurface,
    surfaceElevated = LightSurfaceElevated,
    surfaceVariant = LightSurfaceVariant,
    border = LightCardBorder,
    borderSubtle = LightCardBorderSubtle,
    textPrimary = TextPrimaryLight,
    textSecondary = TextSecondaryLight,
    textMuted = TextMutedLight,
    isDark = false,
    acidLime = AcidLime,
    inkOnAccent = InkOnAccent,
    softLavender = SoftLavender,
    vibrantLavender = VibrantLavender,
    softOrchid = SoftOrchid,
    pillActiveWhite = PillActiveWhite,
    dockContainer = DockContainer
)
