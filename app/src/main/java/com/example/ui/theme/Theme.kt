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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

enum class AccentPreset(val label: String) {
    EDITORIAL_RED("Editorial Red"),
    AETHER_PEACH("Terracotta Peach"),
    SAGE_CHARCOAL("Sage & Charcoal"),
    SLATE_COBALT("Slate Cobalt"),
    DYNAMIC_SYSTEM("System Dynamic")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Charcoal Dark"),
    LIGHT("Frost Light")
}

enum class GlassIntensity(val label: String, val fillAlpha: Float, val borderAlpha: Float) {
    SUBTLE("Subtle", 0.48f, 0.24f),
    FROSTED("Frosted", 0.66f, 0.34f),
    CRYSTAL("Crystal", 0.84f, 0.44f)
}

@Immutable
data class CustomThemeOverrides(
    val backgroundColor: Color? = null,
    val cardColor: Color? = null,
    val primaryColor: Color? = null,
    val textColor: Color? = null,
    val iconColor: Color? = null,
    val borderColor: Color? = null
)

@Immutable
data class LiquidGlassTokens(
    val isDark: Boolean,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassHighlight: Color,
    val glassBorder: Color,
    val secondaryText: Color,
    val shadowColor: Color,
    val intensity: GlassIntensity,
    val customIconTint: Color? = null,
    val hasCustomBackground: Boolean = false
)

val LocalLiquidGlass = staticCompositionLocalOf {
    LiquidGlassTokens(
        isDark = false,
        glassSurface = PureWhite.copy(alpha = 0.66f),
        glassSurfaceElevated = PureWhite.copy(alpha = 0.80f),
        glassHighlight = PureWhite.copy(alpha = 0.55f),
        glassBorder = GrayGreen.copy(alpha = 0.36f),
        secondaryText = Color(0xFF4F5E57),
        shadowColor = Color.Black.copy(alpha = 0.08f),
        intensity = GlassIntensity.FROSTED
    )
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(18.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(40.dp),
    extraLarge = RoundedCornerShape(40.dp)
)

private fun autoContrastOn(bg: Color): Color =
    if (bg.luminance() < 0.45f) PureWhite else Charcoal

@Composable
fun AetherFilesTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPreset: AccentPreset = AccentPreset.EDITORIAL_RED,
    glassIntensity: GlassIntensity = GlassIntensity.FROSTED,
    customOverrides: CustomThemeOverrides = CustomThemeOverrides(),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val context = LocalContext.current
    val basePrimary = when (accentPreset) {
        AccentPreset.EDITORIAL_RED, AccentPreset.DYNAMIC_SYSTEM -> VibrantRed
        AccentPreset.AETHER_PEACH -> AetherPeachDeep
        AccentPreset.SAGE_CHARCOAL -> SagePrimary
        AccentPreset.SLATE_COBALT -> CobaltPrimary
    }
    val primaryColor = customOverrides.primaryColor ?: basePrimary
    val onPrimaryColor = if (customOverrides.primaryColor != null) autoContrastOn(primaryColor) else PureWhite

    val secondaryColor = when (accentPreset) {
        AccentPreset.EDITORIAL_RED, AccentPreset.DYNAMIC_SYSTEM -> if (darkTheme) GrayGreen else Charcoal
        AccentPreset.AETHER_PEACH -> AetherPeach
        AccentPreset.SAGE_CHARCOAL -> SageSecondary
        AccentPreset.SLATE_COBALT -> CobaltSecondary
    }

    val baseScheme = when {
        accentPreset == AccentPreset.DYNAMIC_SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme(
            primary = primaryColor,
            onPrimary = onPrimaryColor,
            primaryContainer = primaryColor.copy(alpha = 0.22f),
            onPrimaryContainer = FrostWhite,
            secondary = secondaryColor,
            onSecondary = Charcoal,
            secondaryContainer = CharcoalCard,
            onSecondaryContainer = FrostWhite,
            tertiary = GrayGreen,
            onTertiary = Charcoal,
            background = Charcoal,
            onBackground = FrostWhite,
            surface = CharcoalElevated,
            onSurface = PureWhite,
            surfaceVariant = CharcoalCard,
            onSurfaceVariant = GrayGreen,
            outline = GrayGreen.copy(alpha = 0.30f),
            error = VibrantRed,
            onError = PureWhite
        )
        else -> lightColorScheme(
            primary = primaryColor,
            onPrimary = onPrimaryColor,
            primaryContainer = primaryColor.copy(alpha = 0.10f),
            onPrimaryContainer = primaryColor,
            secondary = secondaryColor,
            onSecondary = PureWhite,
            secondaryContainer = PureWhite,
            onSecondaryContainer = Charcoal,
            tertiary = SagePrimary,
            onTertiary = PureWhite,
            background = FrostWhite,
            onBackground = Charcoal,
            surface = PureWhite,
            onSurface = Charcoal,
            surfaceVariant = FrostSurfaceTint,
            onSurfaceVariant = Color(0xFF4F5E58),
            outline = GrayGreen.copy(alpha = 0.45f),
            error = VibrantRed,
            onError = PureWhite
        )
    }

    val finalBg = customOverrides.backgroundColor ?: baseScheme.background
    val finalSurface = customOverrides.cardColor ?: baseScheme.surface
    val finalOnBg = customOverrides.textColor ?: if (customOverrides.backgroundColor != null) autoContrastOn(finalBg) else baseScheme.onBackground
    val finalOnSurface = customOverrides.textColor ?: if (customOverrides.cardColor != null) autoContrastOn(finalSurface) else baseScheme.onSurface
    val finalOnSurfaceVar = (customOverrides.textColor ?: finalOnSurface).copy(alpha = 0.72f)
    val finalOutline = customOverrides.borderColor?.copy(alpha = 0.48f) ?: baseScheme.outline

    val colorScheme = baseScheme.copy(
        primary = primaryColor,
        onPrimary = onPrimaryColor,
        primaryContainer = primaryColor.copy(alpha = if (darkTheme) 0.22f else 0.12f),
        onPrimaryContainer = if (darkTheme) FrostWhite else primaryColor,
        background = finalBg,
        onBackground = finalOnBg,
        surface = finalSurface,
        onSurface = finalOnSurface,
        onSurfaceVariant = finalOnSurfaceVar,
        outline = finalOutline
    )

    val effectiveDark = finalBg.luminance() < 0.42f
    val glassBase = customOverrides.cardColor ?: if (effectiveDark) CharcoalElevated else PureWhite
    val elevatedBase = customOverrides.cardColor ?: if (effectiveDark) CharcoalCard else PureWhite
    val borderBase = customOverrides.borderColor ?: GrayGreen

    val glassTokens = LiquidGlassTokens(
        isDark = effectiveDark,
        glassSurface = glassBase.copy(alpha = glassIntensity.fillAlpha),
        glassSurfaceElevated = elevatedBase.copy(alpha = (glassIntensity.fillAlpha + 0.14f).coerceAtMost(0.95f)),
        glassHighlight = if (effectiveDark) borderBase.copy(alpha = 0.20f) else PureWhite.copy(alpha = 0.72f),
        glassBorder = borderBase.copy(alpha = glassIntensity.borderAlpha),
        secondaryText = finalOnSurfaceVar,
        shadowColor = Color.Black.copy(alpha = if (effectiveDark) 0.28f else 0.08f),
        intensity = glassIntensity,
        customIconTint = customOverrides.iconColor,
        hasCustomBackground = customOverrides.backgroundColor != null
    )

    CompositionLocalProvider(LocalLiquidGlass provides glassTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
