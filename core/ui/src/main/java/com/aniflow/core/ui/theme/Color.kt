package com.aniflow.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * NyaaFlow Multi-Palette Bento Theme System — Obsidian + Daylight Modes with 5 Curated Accents.
 */

// Curated Theme Accent Presets
enum class ThemeAccent(
    val displayName: String,
    val darkAccentHex: String,
    val lightAccentHex: String,
    val darkSwatch: Color,
    val lightSwatch: Color,
    val secondarySwatch: Color
) {
    ObsidianLime(
        displayName = "Obsidian Lime",
        darkAccentHex = "#D5EE64",
        lightAccentHex = "#4D7C0F",
        darkSwatch = Color(0xFFD5EE64),
        lightSwatch = Color(0xFF4D7C0F),
        secondarySwatch = Color(0xFFA99DF5)
    ),
    MidnightIndigo(
        displayName = "Midnight Indigo",
        darkAccentHex = "#818CF8",
        lightAccentHex = "#4F46E5",
        darkSwatch = Color(0xFF818CF8),
        lightSwatch = Color(0xFF4F46E5),
        secondarySwatch = Color(0xFF38BDF8)
    ),
    SakuraRose(
        displayName = "Sakura Rose",
        darkAccentHex = "#FB7185",
        lightAccentHex = "#E11D48",
        darkSwatch = Color(0xFFFB7185),
        lightSwatch = Color(0xFFE11D48),
        secondarySwatch = Color(0xFFE879F9)
    ),
    EmeraldMint(
        displayName = "Emerald Mint",
        darkAccentHex = "#34D399",
        lightAccentHex = "#059669",
        darkSwatch = Color(0xFF34D399),
        lightSwatch = Color(0xFF059669),
        secondarySwatch = Color(0xFF2DD4BF)
    ),
    CrimsonCyber(
        displayName = "Cyber Amber",
        darkAccentHex = "#FBBF24",
        lightAccentHex = "#D97706",
        darkSwatch = Color(0xFFFBBF24),
        lightSwatch = Color(0xFFD97706),
        secondarySwatch = Color(0xFFFB7185)
    )
}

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
val DockContainerDark = Color(0xFF171923)       // Frosted dark obsidian dock surface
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

// Dark Theme Surfaces — Refined Deep OLED Obsidian Cinema Canvas
val DarkBackground = Color(0xFF080A10)          // Deep Obsidian Cinema canvas
val DarkSurface = Color(0xFF111521)             // Surface container / cards
val DarkSurfaceElevated = Color(0xFF181E30)     // Elevated bottom sheet, chrome & menus
val DarkSurfaceVariant = Color(0xFF1F263B)      // Chips, inputs, nested tiles
val DarkCardBorder = Color(0xFF2E3854)          // Crisp hairline card stroke
val DarkCardBorderSubtle = Color(0xFF1A2134)

// Light Theme Surfaces — Crisp Daylight Alabaster Canvas
val LightBackground = Color(0xFFF4F6FA)         // Cool alabaster canvas
val LightSurface = Color(0xFFFFFFFF)            // Crisp elevated white card
val LightSurfaceElevated = Color(0xFFEDF2F9)    // Header/footer chrome
val LightSurfaceVariant = Color(0xFFE3EAF4)     // Tonal pill & input surface
val LightCardBorder = Color(0xFFCBD5E4)         // Crisp light border
val LightCardBorderSubtle = Color(0xFFE2E9F3)

// Nyaa Semantic Status Colors
val SuccessGreen = Color(0xFF10B981)            // Trusted Nyaa / Healthy seeds (high contrast on both dark & light)
val WarningAmber = Color(0xFFF59E0B)            // Queue pending / Warning
val ErrorRose = Color(0xFFEF4444)               // Remake / Zero seeders / Failed
val InfoBlue = Color(0xFF3B82F6)                // Info / Magnet link

// Quality Badges
val Badge1080p = AcidLime
val Badge720p = Color(0xFF60A5FA)
val Badge4K = VibrantLavender
val BadgeHevc = Color(0xFF34D399)
val BadgeAv1 = Color(0xFF38BDF8)
val BadgeTrusted = Color(0xFF34D399)
val BadgeRemake = Color(0xFFF97316)

// Text Colors - Dark (WCAG AA compliant >= 4.5:1 on surfaces)
val TextPrimary = Color(0xFFF6F8FD)
val TextSecondary = Color(0xFFB3BAD0)
val TextMuted = Color(0xFF939BB8)

// Text Colors - Light (WCAG AA compliant >= 4.5:1 on surfaces)
val TextPrimaryLight = Color(0xFF0F172A)
val TextSecondaryLight = Color(0xFF3D4B61)
val TextMutedLight = Color(0xFF526075)

/**
 * Immutable Color Scheme for AniFlow's Bento Design System.
 */
@Immutable
data class AniFlowColorScheme(
    val primary: Color,
    val onPrimary: Color,
    val primaryVariant: Color,
    val primarySubtle: Color,
    val secondary: Color,
    val onSecondary: Color,
    val tertiary: Color,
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
    val accentHex: String = "#D5EE64",
    val heroSurface: Color = AcidLime,
    val heroGradientEnd: Color = Color(0xFFB5DC38),
    val heroOnSurface: Color = InkOnAccent,
    val heroPillSurface: Color = Color(0xFF171923),
    val dockContainer: Color = DockContainerDark,
    val dockBorder: Color = Color(0xFF2D334A),
    val dockItemSurface: Color = Color(0xFF202433),
    val dockInactiveIcon: Color = Color(0xFF949AB2),
    val dockActiveContainer: Color = AcidLime,
    val dockActiveContent: Color = InkOnAccent,
    val acidLime: Color = AcidLime,
    val inkOnAccent: Color = InkOnAccent,
    val softLavender: Color = SoftLavender,
    val vibrantLavender: Color = VibrantLavender,
    val softOrchid: Color = SoftOrchid,
    val pillActiveWhite: Color = PillActiveWhite,
    // v3.0 Semantic Surface & High-Contrast Container Tokens
    val surfaceContainer: Color = DarkSurface,
    val surfaceHigh: Color = DarkSurfaceElevated,
    val surfaceMuted: Color = DarkSurfaceVariant,
    val trustedContainer: Color = Color(0xFF0F261D),
    val onTrustedContainer: Color = Color(0xFF6EE7B7),
    val remakeContainer: Color = Color(0xFF2B1419),
    val onRemakeContainer: Color = Color(0xFFFCA5A5),
    val pastelCardA: Color = Color(0xFF221F38),
    val onPastelCardA: Color = Color(0xFFEDE9FE),
    val pastelCardB: Color = Color(0xFF2D1E36),
    val onPastelCardB: Color = Color(0xFFF5D0FE)
)

fun createAniFlowColorScheme(
    isDark: Boolean,
    accent: ThemeAccent = ThemeAccent.ObsidianLime
): AniFlowColorScheme {
    if (isDark) {
        val primary = accent.darkSwatch
        val subtle = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFF222912)
            ThemeAccent.MidnightIndigo -> Color(0xFF1D2246)
            ThemeAccent.SakuraRose -> Color(0xFF361824)
            ThemeAccent.EmeraldMint -> Color(0xFF122C24)
            ThemeAccent.CrimsonCyber -> Color(0xFF322510)
        }
        val heroSurface = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFF1C2314)
            ThemeAccent.MidnightIndigo -> Color(0xFF1A1F38)
            ThemeAccent.SakuraRose -> Color(0xFF2B1522)
            ThemeAccent.EmeraldMint -> Color(0xFF102620)
            ThemeAccent.CrimsonCyber -> Color(0xFF291F11)
        }
        val heroEnd = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFF12170D)
            ThemeAccent.MidnightIndigo -> Color(0xFF121628)
            ThemeAccent.SakuraRose -> Color(0xFF1A0F17)
            ThemeAccent.EmeraldMint -> Color(0xFF0C1A16)
            ThemeAccent.CrimsonCyber -> Color(0xFF1A150C)
        }
        val secondary = accent.secondarySwatch
        val tertiary = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFFEBC6FF)
            ThemeAccent.MidnightIndigo -> Color(0xFFC4B5FD)
            ThemeAccent.SakuraRose -> Color(0xFFFDE68A)
            ThemeAccent.EmeraldMint -> Color(0xFFA7F3D0)
            ThemeAccent.CrimsonCyber -> Color(0xFFFDA4AF)
        }
        val pastelA = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFF211E38)
            ThemeAccent.MidnightIndigo -> Color(0xFF19243A)
            ThemeAccent.SakuraRose -> Color(0xFF2F1B2B)
            ThemeAccent.EmeraldMint -> Color(0xFF132929)
            ThemeAccent.CrimsonCyber -> Color(0xFF2E2218)
        }
        val onPastelA = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFFE4DEFF)
            ThemeAccent.MidnightIndigo -> Color(0xFFD8ECFF)
            ThemeAccent.SakuraRose -> Color(0xFFFFD8E8)
            ThemeAccent.EmeraldMint -> Color(0xFFCCFBF1)
            ThemeAccent.CrimsonCyber -> Color(0xFFFEF3C7)
        }
        val pastelB = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFF262A16)
            ThemeAccent.MidnightIndigo -> Color(0xFF221E3D)
            ThemeAccent.SakuraRose -> Color(0xFF2A1D35)
            ThemeAccent.EmeraldMint -> Color(0xFF132A22)
            ThemeAccent.CrimsonCyber -> Color(0xFF331B20)
        }
        val onPastelB = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFFECF8B6)
            ThemeAccent.MidnightIndigo -> Color(0xFFE4DEFF)
            ThemeAccent.SakuraRose -> Color(0xFFF3E8FF)
            ThemeAccent.EmeraldMint -> Color(0xFFD1FAE5)
            ThemeAccent.CrimsonCyber -> Color(0xFFFFE4E6)
        }
        return AniFlowColorScheme(
            primary = primary,
            onPrimary = InkOnAccent,
            primaryVariant = secondary,
            primarySubtle = subtle,
            secondary = secondary,
            onSecondary = InkOnAccent,
            tertiary = tertiary,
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
            accentHex = accent.darkAccentHex,
            heroSurface = heroSurface,
            heroGradientEnd = heroEnd,
            heroOnSurface = TextPrimary,
            heroPillSurface = primary.copy(alpha = 0.22f),
            dockContainer = Color(0xFF0E111B),
            dockBorder = Color(0xFF20263B),
            dockItemSurface = Color(0x00000000),
            dockInactiveIcon = Color(0xFF8B93AE),
            dockActiveContainer = primary.copy(alpha = 0.20f),
            dockActiveContent = primary,
            acidLime = primary,
            inkOnAccent = InkOnAccent,
            softLavender = secondary,
            vibrantLavender = secondary,
            softOrchid = tertiary,
            pillActiveWhite = primary,
            surfaceContainer = DarkSurface,
            surfaceHigh = DarkSurfaceElevated,
            surfaceMuted = DarkSurfaceVariant,
            trustedContainer = Color(0xFF0F261D),
            onTrustedContainer = Color(0xFF6EE7B7),
            remakeContainer = Color(0xFF2B1419),
            onRemakeContainer = Color(0xFFFCA5A5),
            pastelCardA = pastelA,
            onPastelCardA = onPastelA,
            pastelCardB = pastelB,
            onPastelCardB = onPastelB
        )
    } else {
        val primary = accent.lightSwatch
        val subtle = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFFECF8CC)
            ThemeAccent.MidnightIndigo -> Color(0xFFE4E7FF)
            ThemeAccent.SakuraRose -> Color(0xFFFFE4EA)
            ThemeAccent.EmeraldMint -> Color(0xFFD7FAED)
            ThemeAccent.CrimsonCyber -> Color(0xFFFEF0CE)
        }
        val heroBg = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFFDDF592)
            ThemeAccent.MidnightIndigo -> Color(0xFFDCE4FF)
            ThemeAccent.SakuraRose -> Color(0xFFFFDCE5)
            ThemeAccent.EmeraldMint -> Color(0xFFCBF8E5)
            ThemeAccent.CrimsonCyber -> Color(0xFFFDEAB7)
        }
        val heroEnd = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFFC2EA62)
            ThemeAccent.MidnightIndigo -> Color(0xFFC7D2FE)
            ThemeAccent.SakuraRose -> Color(0xFFFECDD3)
            ThemeAccent.EmeraldMint -> Color(0xFFA7F3D0)
            ThemeAccent.CrimsonCyber -> Color(0xFFFDE68A)
        }
        val heroInk = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFF182A04)
            ThemeAccent.MidnightIndigo -> Color(0xFF1E1B4B)
            ThemeAccent.SakuraRose -> Color(0xFF4C0519)
            ThemeAccent.EmeraldMint -> Color(0xFF064E3B)
            ThemeAccent.CrimsonCyber -> Color(0xFF451A03)
        }
        val secondaryBg = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFFEDE9FE)
            ThemeAccent.MidnightIndigo -> Color(0xFFE0F2FE)
            ThemeAccent.SakuraRose -> Color(0xFFFAE8FF)
            ThemeAccent.EmeraldMint -> Color(0xFFCCFBF1)
            ThemeAccent.CrimsonCyber -> Color(0xFFFFE4E6)
        }
        val secondaryInk = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFF2E1065)
            ThemeAccent.MidnightIndigo -> Color(0xFF0C4A6E)
            ThemeAccent.SakuraRose -> Color(0xFF581C87)
            ThemeAccent.EmeraldMint -> Color(0xFF134E4A)
            ThemeAccent.CrimsonCyber -> Color(0xFF881337)
        }
        val tertiaryBg = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFFECF8CC)
            ThemeAccent.MidnightIndigo -> Color(0xFFF3E8FF)
            ThemeAccent.SakuraRose -> Color(0xFFFEF3C7)
            ThemeAccent.EmeraldMint -> Color(0xFFD1FAE5)
            ThemeAccent.CrimsonCyber -> Color(0xFFFEF0CE)
        }
        val tertiaryInk = when (accent) {
            ThemeAccent.ObsidianLime -> Color(0xFF1F3806)
            ThemeAccent.MidnightIndigo -> Color(0xFF3B0764)
            ThemeAccent.SakuraRose -> Color(0xFF78350F)
            ThemeAccent.EmeraldMint -> Color(0xFF064E3B)
            ThemeAccent.CrimsonCyber -> Color(0xFF78350F)
        }
        return AniFlowColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryVariant = accent.secondarySwatch,
            primarySubtle = subtle,
            secondary = accent.secondarySwatch,
            onSecondary = InkOnAccent,
            tertiary = tertiaryBg,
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
            accentHex = accent.lightAccentHex,
            heroSurface = heroBg,
            heroGradientEnd = heroEnd,
            heroOnSurface = heroInk,
            heroPillSurface = Color.White,
            dockContainer = Color(0xFFFFFFFF),
            dockBorder = Color(0xFFD4DDEA),
            dockItemSurface = Color(0x00000000),
            dockInactiveIcon = Color(0xFF64748B),
            dockActiveContainer = primary.copy(alpha = 0.14f),
            dockActiveContent = primary,
            acidLime = primary,
            inkOnAccent = Color.White,
            softLavender = secondaryBg,
            vibrantLavender = accent.secondarySwatch,
            softOrchid = tertiaryBg,
            pillActiveWhite = primary,
            surfaceContainer = LightSurface,
            surfaceHigh = LightSurfaceElevated,
            surfaceMuted = LightSurfaceVariant,
            trustedContainer = Color(0xFFECFDF5),
            onTrustedContainer = Color(0xFF065F46),
            remakeContainer = Color(0xFFFEF2F2),
            onRemakeContainer = Color(0xFF991B1B),
            pastelCardA = secondaryBg,
            onPastelCardA = secondaryInk,
            pastelCardB = tertiaryBg,
            onPastelCardB = tertiaryInk
        )
    }
}

val DarkAniFlowColorScheme = createAniFlowColorScheme(isDark = true, accent = ThemeAccent.ObsidianLime)
val LightAniFlowColorScheme = createAniFlowColorScheme(isDark = false, accent = ThemeAccent.ObsidianLime)
