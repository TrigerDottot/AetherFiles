package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

enum class AccentPreset(val label: String) {
    GLACIER_CYAN("Glacier Cyan"),
    AURORA_VIOLET("Aurora Violet"),
    EMERALD_MINT("Emerald Mint"),
    SOLAR_AMBER("Solar Amber"),
    DYNAMIC_SYSTEM("System Dynamic")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Obsidian Dark"),
    LIGHT("Glacier Light")
}

enum class GlassIntensity(val label: String, val fillAlpha: Float, val borderAlpha: Float) {
    SUBTLE("Subtle", 0.55f, 0.14f),
    FROSTED("Frosted", 0.72f, 0.24f),
    CRYSTAL("Crystal", 0.84f, 0.36f)
}

@Immutable
data class LiquidGlassTokens(
    val isDark: Boolean,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    val orbTertiary: Color,
    val intensity: GlassIntensity
)

val LocalLiquidGlass = staticCompositionLocalOf {
    LiquidGlassTokens(
        isDark = true,
        glassSurface = ObsidianSurface.copy(alpha = 0.72f),
        glassSurfaceElevated = ObsidianElevated.copy(alpha = 0.82f),
        glassBorderTop = Color.White.copy(alpha = 0.24f),
        glassBorderBottom = Color.White.copy(alpha = 0.06f),
        orbPrimary = CyanPrimaryDark.copy(alpha = 0.28f),
        orbSecondary = CyanSecondaryDark.copy(alpha = 0.22f),
        orbTertiary = CyanTertiaryDark.copy(alpha = 0.16f),
        intensity = GlassIntensity.FROSTED
    )
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AetherFilesTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPreset: AccentPreset = AccentPreset.GLACIER_CYAN,
    glassIntensity: GlassIntensity = GlassIntensity.FROSTED,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val context = LocalContext.current
    val colorScheme = when {
        accentPreset == AccentPreset.DYNAMIC_SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> when (accentPreset) {
            AccentPreset.GLACIER_CYAN, AccentPreset.DYNAMIC_SYSTEM -> darkColorScheme(
                primary = CyanPrimaryDark,
                onPrimary = ObsidianDeep,
                primaryContainer = Color(0xFF0C4A6E),
                onPrimaryContainer = Color(0xFFE0F2FE),
                secondary = CyanSecondaryDark,
                onSecondary = ObsidianDeep,
                secondaryContainer = Color(0xFF312E81),
                onSecondaryContainer = Color(0xFFE0E7FF),
                tertiary = CyanTertiaryDark,
                onTertiary = ObsidianDeep,
                background = ObsidianDeep,
                onBackground = Color(0xFFF1F5F9),
                surface = ObsidianSurface,
                onSurface = Color(0xFFF1F5F9),
                surfaceVariant = ObsidianElevated,
                onSurfaceVariant = Color(0xFF94A3B8),
                outline = Color(0xFF334155)
            )
            AccentPreset.AURORA_VIOLET -> darkColorScheme(
                primary = VioletPrimaryDark,
                onPrimary = ObsidianDeep,
                primaryContainer = Color(0xFF4C1D95),
                onPrimaryContainer = Color(0xFFEDE9FE),
                secondary = VioletSecondaryDark,
                onSecondary = ObsidianDeep,
                secondaryContainer = Color(0xFF0C4A6E),
                onSecondaryContainer = Color(0xFFE0F2FE),
                tertiary = VioletTertiaryDark,
                onTertiary = ObsidianDeep,
                background = ObsidianDeep,
                onBackground = Color(0xFFF1F5F9),
                surface = ObsidianSurface,
                onSurface = Color(0xFFF1F5F9),
                surfaceVariant = ObsidianElevated,
                onSurfaceVariant = Color(0xFF94A3B8),
                outline = Color(0xFF334155)
            )
            AccentPreset.EMERALD_MINT -> darkColorScheme(
                primary = EmeraldPrimaryDark,
                onPrimary = ObsidianDeep,
                primaryContainer = Color(0xFF064E3B),
                onPrimaryContainer = Color(0xFFD1FAE5),
                secondary = EmeraldSecondaryDark,
                onSecondary = ObsidianDeep,
                secondaryContainer = Color(0xFF0C4A6E),
                onSecondaryContainer = Color(0xFFE0F2FE),
                tertiary = EmeraldTertiaryDark,
                onTertiary = ObsidianDeep,
                background = ObsidianDeep,
                onBackground = Color(0xFFF1F5F9),
                surface = ObsidianSurface,
                onSurface = Color(0xFFF1F5F9),
                surfaceVariant = ObsidianElevated,
                onSurfaceVariant = Color(0xFF94A3B8),
                outline = Color(0xFF334155)
            )
            AccentPreset.SOLAR_AMBER -> darkColorScheme(
                primary = AmberPrimaryDark,
                onPrimary = ObsidianDeep,
                primaryContainer = Color(0xFF78350F),
                onPrimaryContainer = Color(0xFFFEF3C7),
                secondary = AmberSecondaryDark,
                onSecondary = ObsidianDeep,
                secondaryContainer = Color(0xFF7C2D12),
                onSecondaryContainer = Color(0xFFFFEDD5),
                tertiary = AmberTertiaryDark,
                onTertiary = ObsidianDeep,
                background = ObsidianDeep,
                onBackground = Color(0xFFF1F5F9),
                surface = ObsidianSurface,
                onSurface = Color(0xFFF1F5F9),
                surfaceVariant = ObsidianElevated,
                onSurfaceVariant = Color(0xFF94A3B8),
                outline = Color(0xFF334155)
            )
        }
        else -> when (accentPreset) {
            AccentPreset.GLACIER_CYAN, AccentPreset.DYNAMIC_SYSTEM -> lightColorScheme(
                primary = CyanPrimaryLight,
                onPrimary = Color.White,
                primaryContainer = Color(0xFFE0F2FE),
                onPrimaryContainer = Color(0xFF0C4A6E),
                secondary = CyanSecondaryLight,
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFE0E7FF),
                onSecondaryContainer = Color(0xFF1E1B4B),
                tertiary = CyanTertiaryLight,
                onTertiary = Color.White,
                background = GlacierLightBg,
                onBackground = Color(0xFF0F172A),
                surface = GlacierLightSurface,
                onSurface = Color(0xFF0F172A),
                surfaceVariant = GlacierLightElevated,
                onSurfaceVariant = Color(0xFF475569),
                outline = Color(0xFFCBD5E1)
            )
            AccentPreset.AURORA_VIOLET -> lightColorScheme(
                primary = VioletPrimaryLight,
                onPrimary = Color.White,
                primaryContainer = Color(0xFFEDE9FE),
                onPrimaryContainer = Color(0xFF4C1D95),
                secondary = VioletSecondaryLight,
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFE0F2FE),
                onSecondaryContainer = Color(0xFF0C4A6E),
                tertiary = VioletTertiaryLight,
                onTertiary = Color.White,
                background = GlacierLightBg,
                onBackground = Color(0xFF0F172A),
                surface = GlacierLightSurface,
                onSurface = Color(0xFF0F172A),
                surfaceVariant = GlacierLightElevated,
                onSurfaceVariant = Color(0xFF475569),
                outline = Color(0xFFCBD5E1)
            )
            AccentPreset.EMERALD_MINT -> lightColorScheme(
                primary = EmeraldPrimaryLight,
                onPrimary = Color.White,
                primaryContainer = Color(0xFFD1FAE5),
                onPrimaryContainer = Color(0xFF064E3B),
                secondary = EmeraldSecondaryLight,
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFE0F2FE),
                onSecondaryContainer = Color(0xFF0C4A6E),
                tertiary = EmeraldTertiaryLight,
                onTertiary = Color.White,
                background = GlacierLightBg,
                onBackground = Color(0xFF0F172A),
                surface = GlacierLightSurface,
                onSurface = Color(0xFF0F172A),
                surfaceVariant = GlacierLightElevated,
                onSurfaceVariant = Color(0xFF475569),
                outline = Color(0xFFCBD5E1)
            )
            AccentPreset.SOLAR_AMBER -> lightColorScheme(
                primary = AmberPrimaryLight,
                onPrimary = Color.White,
                primaryContainer = Color(0xFFFEF3C7),
                onPrimaryContainer = Color(0xFF78350F),
                secondary = AmberSecondaryLight,
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFFFEDD5),
                onSecondaryContainer = Color(0xFF7C2D12),
                tertiary = AmberTertiaryLight,
                onTertiary = Color.White,
                background = GlacierLightBg,
                onBackground = Color(0xFF0F172A),
                surface = GlacierLightSurface,
                onSurface = Color(0xFF0F172A),
                surfaceVariant = GlacierLightElevated,
                onSurfaceVariant = Color(0xFF475569),
                outline = Color(0xFFCBD5E1)
            )
        }
    }

    val glassTokens = if (darkTheme) {
        LiquidGlassTokens(
            isDark = true,
            glassSurface = ObsidianSurface.copy(alpha = glassIntensity.fillAlpha),
            glassSurfaceElevated = ObsidianElevated.copy(alpha = (glassIntensity.fillAlpha + 0.12f).coerceAtMost(0.95f)),
            glassBorderTop = Color.White.copy(alpha = glassIntensity.borderAlpha),
            glassBorderBottom = Color.White.copy(alpha = 0.05f),
            orbPrimary = colorScheme.primary.copy(alpha = 0.24f),
            orbSecondary = colorScheme.secondary.copy(alpha = 0.20f),
            orbTertiary = colorScheme.tertiary.copy(alpha = 0.15f),
            intensity = glassIntensity
        )
    } else {
        LiquidGlassTokens(
            isDark = false,
            glassSurface = Color.White.copy(alpha = (glassIntensity.fillAlpha + 0.08f).coerceAtMost(0.92f)),
            glassSurfaceElevated = Color.White.copy(alpha = (glassIntensity.fillAlpha + 0.16f).coerceAtMost(0.96f)),
            glassBorderTop = Color.White.copy(alpha = 0.85f),
            glassBorderBottom = colorScheme.primary.copy(alpha = 0.14f),
            orbPrimary = colorScheme.primary.copy(alpha = 0.18f),
            orbSecondary = colorScheme.secondary.copy(alpha = 0.14f),
            orbTertiary = colorScheme.tertiary.copy(alpha = 0.12f),
            intensity = glassIntensity
        )
    }

    CompositionLocalProvider(LocalLiquidGlass provides glassTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
