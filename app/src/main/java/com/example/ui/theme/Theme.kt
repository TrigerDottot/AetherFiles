package com.example.ui.theme

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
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
    SUBTLE("Subtle", 0.56f, 0.24f),
    FROSTED("Frosted", 0.72f, 0.34f),
    CRYSTAL("Crystal", 0.88f, 0.44f)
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
    val hasCustomBackground: Boolean = false,
    val reducedMotion: Boolean = false,
    val reducedTransparency: Boolean = false
)

val LocalLiquidGlass = staticCompositionLocalOf {
    LiquidGlassTokens(
        isDark = false,
        glassSurface = PureWhite.copy(alpha = 0.72f),
        glassSurfaceElevated = PureWhite.copy(alpha = 0.86f),
        glassHighlight = PureWhite.copy(alpha = 0.58f),
        glassBorder = GrayGreen.copy(alpha = 0.36f),
        secondaryText = Color(0xFF3E4A44),
        shadowColor = Color.Black.copy(alpha = 0.08f),
        intensity = GlassIntensity.FROSTED
    )
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(18.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(36.dp),
    extraLarge = RoundedCornerShape(40.dp)
)

fun concentricCornerRadius(outerRadius: Dp, padding: Dp, minRadius: Dp = 8.dp): Dp {
    val derived = outerRadius - padding
    return if (derived < minRadius) minRadius else derived
}

private fun autoContrastOn(bg: Color): Color =
    if (bg.luminance() < 0.45f) PureWhite else Charcoal

private fun isReducedMotionActive(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)
}

private fun isReducedTransparencyActive(context: Context): Boolean {
    return runCatching {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val highTextContrast = runCatching {
            Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 1
        }.getOrDefault(false)
        highTextContrast || (am?.isEnabled == true && am.isTouchExplorationEnabled)
    }.getOrDefault(false)
}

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
    val reducedMotion = remember(context) { isReducedMotionActive(context) }
    val reducedTransparency = remember(context) { isReducedTransparencyActive(context) }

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

    val lightSecondaryText = Color(0xFF3E4A44)
    val darkSecondaryText = Color(0xFFC8D5D0)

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
            onSurfaceVariant = darkSecondaryText,
            outline = GrayGreen.copy(alpha = 0.34f),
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
            onSurfaceVariant = lightSecondaryText,
            outline = GrayGreen.copy(alpha = 0.50f),
            error = VibrantRed,
            onError = PureWhite
        )
    }

    val finalBg = customOverrides.backgroundColor ?: baseScheme.background
    val finalSurface = customOverrides.cardColor ?: baseScheme.surface
    val effectiveDark = finalBg.luminance() < 0.42f
    val finalOnBg = customOverrides.textColor ?: if (customOverrides.backgroundColor != null) autoContrastOn(finalBg) else baseScheme.onBackground
    val finalOnSurface = customOverrides.textColor ?: if (customOverrides.cardColor != null) autoContrastOn(finalSurface) else baseScheme.onSurface
    val finalOnSurfaceVar = when {
        customOverrides.textColor != null -> customOverrides.textColor.copy(alpha = 0.84f)
        customOverrides.cardColor != null -> autoContrastOn(finalSurface).copy(alpha = 0.82f)
        effectiveDark -> darkSecondaryText
        else -> lightSecondaryText
    }
    val finalOutline = customOverrides.borderColor?.copy(alpha = 0.52f) ?: baseScheme.outline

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

    val glassBase = customOverrides.cardColor ?: if (effectiveDark) CharcoalElevated else PureWhite
    val elevatedBase = customOverrides.cardColor ?: if (effectiveDark) CharcoalCard else PureWhite
    val borderBase = customOverrides.borderColor ?: GrayGreen

    val resolvedFillAlpha = if (reducedTransparency) 0.98f else glassIntensity.fillAlpha
    val resolvedElevatedAlpha = if (reducedTransparency) 1f else (glassIntensity.fillAlpha + 0.14f).coerceAtMost(0.95f)

    val glassTokens = LiquidGlassTokens(
        isDark = effectiveDark,
        glassSurface = glassBase.copy(alpha = resolvedFillAlpha),
        glassSurfaceElevated = elevatedBase.copy(alpha = resolvedElevatedAlpha),
        glassHighlight = if (effectiveDark) borderBase.copy(alpha = 0.22f) else PureWhite.copy(alpha = 0.74f),
        glassBorder = borderBase.copy(alpha = if (reducedTransparency) 0.60f else glassIntensity.borderAlpha),
        secondaryText = finalOnSurfaceVar,
        shadowColor = Color.Black.copy(alpha = if (effectiveDark) 0.28f else 0.08f),
        intensity = glassIntensity,
        customIconTint = customOverrides.iconColor,
        hasCustomBackground = customOverrides.backgroundColor != null,
        reducedMotion = reducedMotion,
        reducedTransparency = reducedTransparency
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
