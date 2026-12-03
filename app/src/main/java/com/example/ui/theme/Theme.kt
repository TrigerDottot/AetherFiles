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
    EDITORIAL_RED("Editorial Red"),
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
data class LiquidGlassTokens(
    val isDark: Boolean,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassHighlight: Color,
    val glassBorder: Color,
    val secondaryText: Color,
    val shadowColor: Color,
    val intensity: GlassIntensity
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

@Composable
fun AetherFilesTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPreset: AccentPreset = AccentPreset.EDITORIAL_RED,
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
    val primaryColor = when (accentPreset) {
        AccentPreset.EDITORIAL_RED, AccentPreset.DYNAMIC_SYSTEM -> VibrantRed
        AccentPreset.SAGE_CHARCOAL -> SagePrimary
        AccentPreset.SLATE_COBALT -> CobaltPrimary
    }
    val secondaryColor = when (accentPreset) {
        AccentPreset.EDITORIAL_RED, AccentPreset.DYNAMIC_SYSTEM -> if (darkTheme) GrayGreen else Charcoal
        AccentPreset.SAGE_CHARCOAL -> SageSecondary
        AccentPreset.SLATE_COBALT -> CobaltSecondary
    }

    val colorScheme = when {
        accentPreset == AccentPreset.DYNAMIC_SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme(
            primary = primaryColor,
            onPrimary = PureWhite,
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
            onPrimary = PureWhite,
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

    val glassTokens = if (darkTheme) {
        LiquidGlassTokens(
            isDark = true,
            glassSurface = CharcoalElevated.copy(alpha = glassIntensity.fillAlpha),
            glassSurfaceElevated = CharcoalCard.copy(alpha = (glassIntensity.fillAlpha + 0.12f).coerceAtMost(0.94f)),
            glassHighlight = GrayGreen.copy(alpha = 0.16f),
            glassBorder = GrayGreen.copy(alpha = glassIntensity.borderAlpha),
            secondaryText = GrayGreen,
            shadowColor = Color.Black.copy(alpha = 0.28f),
            intensity = glassIntensity
        )
    } else {
        LiquidGlassTokens(
            isDark = false,
            glassSurface = PureWhite.copy(alpha = glassIntensity.fillAlpha),
            glassSurfaceElevated = PureWhite.copy(alpha = (glassIntensity.fillAlpha + 0.14f).coerceAtMost(0.95f)),
            glassHighlight = PureWhite.copy(alpha = 0.72f),
            glassBorder = GrayGreen.copy(alpha = glassIntensity.borderAlpha),
            secondaryText = Color(0xFF4F5E58),
            shadowColor = Color.Black.copy(alpha = 0.08f),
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
