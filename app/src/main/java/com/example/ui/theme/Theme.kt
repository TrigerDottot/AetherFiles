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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.lumo.ProvideCrystalLumoTokens
import dev.chrisbanes.haze.HazeState

enum class AccentPreset(val label: String) {
    EXPRESSIVE_CRYSTAL("Expressive Crystal"),
    SAGE_CHARCOAL("Sage & Charcoal"),
    SLATE_COBALT("Slate Cobalt"),
    EDITORIAL_RED("Editorial Red"),
    AETHER_PEACH("Terracotta Peach"),
    DYNAMIC_SYSTEM("System Dynamic")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Crystal Dark"),
    LIGHT("Sky Mist")
}

enum class GlassIntensity(val label: String, val fillAlpha: Float, val borderAlpha: Float) {
    SUBTLE("Subtle", 0.56f, 0.34f),
    FROSTED("Frosted", 0.72f, 0.48f),
    CRYSTAL("Crystal", 0.84f, 0.62f)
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
    val dataSurface: Color,
    val dataSurfaceTonal: Color,
    val groupedSubSurface: Color,
    val dataBorder: Color,
    val glassHighlight: Color,
    val glassBorder: Color,
    val glassMistTint: Color,
    val crystalMintTint: Color,
    val softLavenderTint: Color,
    val pastelCoralTint: Color,
    val pillContainer: Color,
    val pillBorder: Color,
    val recessedInputFill: Color,
    val ctaGradientStart: Color,
    val ctaGradientEnd: Color,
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
        glassSurface = CrystalFrostWhite.copy(alpha = 0.78f),
        glassSurfaceElevated = PureWhite.copy(alpha = 0.88f),
        dataSurface = PureWhite.copy(alpha = 0.94f),
        dataSurfaceTonal = Color(0xFFF0F7FA).copy(alpha = 0.94f),
        groupedSubSurface = Color(0xFFE7F2F7).copy(alpha = 0.82f),
        dataBorder = CrystalHairline.copy(alpha = 0.28f),
        glassHighlight = PureWhite.copy(alpha = 0.94f),
        glassBorder = CrystalHairline.copy(alpha = 0.56f),
        glassMistTint = CrystalMint.copy(alpha = 0.10f),
        crystalMintTint = CrystalMint,
        softLavenderTint = SoftLavender,
        pastelCoralTint = PastelCoral,
        pillContainer = CrystalFrostWhite.copy(alpha = 0.84f),
        pillBorder = CrystalHairline.copy(alpha = 0.48f),
        recessedInputFill = Color(0xFFEDF5F9).copy(alpha = 0.88f),
        ctaGradientStart = CrystalTeal,
        ctaGradientEnd = CrystalTealDeep,
        secondaryText = CrystalInkMuted,
        shadowColor = Color(0xFF12303B).copy(alpha = 0.07f),
        intensity = GlassIntensity.CRYSTAL
    )
}

/**
 * Provides the shared [HazeState] so floating Expressive Crystal chrome layers can apply
 * real-time backdrop blurring over scrolling content and caustic backgrounds.
 */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(CrystalRadii.badge),
    small = RoundedCornerShape(CrystalRadii.input),
    medium = RoundedCornerShape(CrystalRadii.card),
    large = RoundedCornerShape(CrystalRadii.sheet),
    extraLarge = RoundedCornerShape(CrystalRadii.dialog)
)

fun concentricCornerRadius(outerRadius: Dp, padding: Dp, minRadius: Dp = 8.dp): Dp {
    val derived = outerRadius - padding
    return if (derived < minRadius) minRadius else derived
}

private fun autoContrastOn(bg: Color): Color =
    if (bg.luminance() < 0.45f) PureWhite else CrystalInk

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

/**
 * Root Material 3 + Liquid Glass theme wrapper for AetherFiles.
 *
 * Applies the **Expressive Crystal** palette (`SkyMist`, `CrystalMint`, `SoftLavender`,
 * `PastelCoral`), `Plus Jakarta Sans` + `Inter` typography, optional 6-slot [CustomThemeOverrides],
 * and provides [LocalLiquidGlass] surface/border/highlight tokens while respecting system
 * reduced-motion and reduced-transparency accessibility settings.
 */
@Composable
fun AetherFilesTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPreset: AccentPreset = AccentPreset.EXPRESSIVE_CRYSTAL,
    glassIntensity: GlassIntensity = GlassIntensity.CRYSTAL,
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
        AccentPreset.EXPRESSIVE_CRYSTAL -> if (darkTheme) CrystalMint else CrystalTeal
        AccentPreset.SAGE_CHARCOAL -> SagePrimary
        AccentPreset.SLATE_COBALT -> CobaltPrimary
        AccentPreset.EDITORIAL_RED, AccentPreset.DYNAMIC_SYSTEM -> VibrantRed
        AccentPreset.AETHER_PEACH -> AetherPeachDeep
    }
    val primaryColor = customOverrides.primaryColor ?: basePrimary
    val onPrimaryColor = when {
        customOverrides.primaryColor != null -> autoContrastOn(primaryColor)
        accentPreset == AccentPreset.EXPRESSIVE_CRYSTAL && darkTheme -> CrystalTealDeep
        else -> PureWhite
    }

    val secondaryColor = when (accentPreset) {
        AccentPreset.EXPRESSIVE_CRYSTAL -> if (darkTheme) SoftLavender else Color(0xFF564B8A)
        AccentPreset.SAGE_CHARCOAL -> SageSecondary
        AccentPreset.SLATE_COBALT -> CobaltSecondary
        AccentPreset.EDITORIAL_RED, AccentPreset.DYNAMIC_SYSTEM -> if (darkTheme) GrayGreen else Charcoal
        AccentPreset.AETHER_PEACH -> AetherPeach
    }

    val isCrystalPreset = accentPreset == AccentPreset.EXPRESSIVE_CRYSTAL
    val lightSecondaryText = if (isCrystalPreset) CrystalInkMuted else Color(0xFF3E4A44)
    val darkSecondaryText = if (isCrystalPreset) Color(0xFFB5CDD6) else Color(0xFFC8D5D0)

    val baseScheme = when {
        accentPreset == AccentPreset.DYNAMIC_SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme && isCrystalPreset -> darkColorScheme(
            primary = primaryColor,
            onPrimary = onPrimaryColor,
            primaryContainer = CrystalTeal.copy(alpha = 0.42f),
            onPrimaryContainer = CrystalMint,
            secondary = SoftLavender,
            onSecondary = Color(0xFF211C3B),
            secondaryContainer = Color(0xFF2B2742),
            onSecondaryContainer = SoftLavender,
            tertiary = PastelCoral,
            onTertiary = Color(0xFF3B1A14),
            tertiaryContainer = PastelCoral.copy(alpha = 0.24f),
            onTertiaryContainer = PastelCoral,
            background = DarkCrystalBg,
            onBackground = CrystalFrostWhite,
            surface = DarkCrystalElevated,
            onSurface = PureWhite,
            surfaceVariant = DarkCrystalCard,
            onSurfaceVariant = darkSecondaryText,
            outline = CrystalHairline.copy(alpha = 0.34f),
            outlineVariant = CrystalHairline.copy(alpha = 0.18f),
            error = PastelCoral,
            onError = Color(0xFF3B1519)
        )
        !darkTheme && isCrystalPreset -> lightColorScheme(
            primary = primaryColor,
            onPrimary = onPrimaryColor,
            primaryContainer = CrystalMint,
            onPrimaryContainer = CrystalTealDeep,
            secondary = secondaryColor,
            onSecondary = PureWhite,
            secondaryContainer = SoftLavender,
            onSecondaryContainer = Color(0xFF2B244B),
            tertiary = PastelCoral,
            onTertiary = CrystalInk,
            tertiaryContainer = PastelCoral.copy(alpha = 0.30f),
            onTertiaryContainer = Color(0xFF4A2018),
            background = SkyMist,
            onBackground = CrystalInk,
            surface = CrystalFrostWhite,
            onSurface = CrystalInk,
            surfaceVariant = Color(0xFFDCEBF2),
            onSurfaceVariant = CrystalInkMuted,
            outline = CrystalHairline,
            outlineVariant = CrystalHairline.copy(alpha = 0.52f),
            error = StatusError,
            onError = PureWhite
        )
        darkTheme -> darkColorScheme(
            primary = primaryColor,
            onPrimary = onPrimaryColor,
            primaryContainer = primaryColor.copy(alpha = 0.24f),
            onPrimaryContainer = FrostWhite,
            secondary = secondaryColor,
            onSecondary = Charcoal,
            secondaryContainer = CharcoalCard,
            onSecondaryContainer = FrostWhite,
            tertiary = PastelCoral,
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
            primaryContainer = CrystalMint.copy(alpha = 0.55f),
            onPrimaryContainer = primaryColor,
            secondary = secondaryColor,
            onSecondary = PureWhite,
            secondaryContainer = SoftLavender.copy(alpha = 0.55f),
            onSecondaryContainer = Charcoal,
            tertiary = PastelCoral,
            onTertiary = Charcoal,
            background = SkyMist,
            onBackground = Charcoal,
            surface = CrystalFrostWhite,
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
    val finalOutline = customOverrides.borderColor?.copy(alpha = 0.55f) ?: baseScheme.outline

    val resolvedPrimaryContainer = when {
        customOverrides.primaryColor != null -> primaryColor.copy(alpha = if (effectiveDark) 0.28f else 0.16f)
        isCrystalPreset && !effectiveDark -> CrystalMint
        else -> baseScheme.primaryContainer
    }
    val resolvedOnPrimaryContainer = when {
        customOverrides.primaryColor != null -> if (effectiveDark) CrystalFrostWhite else primaryColor
        isCrystalPreset && !effectiveDark -> CrystalTealDeep
        else -> baseScheme.onPrimaryContainer
    }

    val colorScheme = baseScheme.copy(
        primary = primaryColor,
        onPrimary = onPrimaryColor,
        primaryContainer = resolvedPrimaryContainer,
        onPrimaryContainer = resolvedOnPrimaryContainer,
        background = finalBg,
        onBackground = finalOnBg,
        surface = finalSurface,
        onSurface = finalOnSurface,
        onSurfaceVariant = finalOnSurfaceVar,
        outline = finalOutline
    )

    val glassBase = customOverrides.cardColor ?: if (effectiveDark) DarkCrystalElevated else CrystalFrostWhite
    val elevatedBase = customOverrides.cardColor ?: if (effectiveDark) DarkCrystalCard else PureWhite
    val borderBase = customOverrides.borderColor ?: if (effectiveDark) Color(0xFF8AB0BE) else CrystalHairline

    val resolvedFillAlpha = if (reducedTransparency) 0.99f else glassIntensity.fillAlpha
    val resolvedElevatedAlpha = if (reducedTransparency) 1f else (glassIntensity.fillAlpha + 0.14f).coerceAtMost(0.94f)

    val ctaStart = when {
        customOverrides.primaryColor != null -> primaryColor
        isCrystalPreset && !effectiveDark -> CrystalTeal
        isCrystalPreset && effectiveDark -> CrystalMint
        else -> primaryColor
    }
    val ctaEnd = when {
        customOverrides.primaryColor != null -> lerp(primaryColor, Color.Black, 0.22f)
        isCrystalPreset && !effectiveDark -> CrystalTealDeep
        isCrystalPreset && effectiveDark -> Color(0xFF9CD4C8)
        else -> lerp(primaryColor, Color.Black, 0.18f)
    }

    val resolvedDataAlpha = if (reducedTransparency) 1f else if (effectiveDark) 0.91f else 0.94f
    val resolvedTonalDataBase = if (effectiveDark) {
        lerp(elevatedBase, DarkCrystalBg, 0.25f)
    } else {
        lerp(elevatedBase, Color(0xFFE7F2F7), 0.50f)
    }

    val glassTokens = LiquidGlassTokens(
        isDark = effectiveDark,
        glassSurface = glassBase.copy(alpha = resolvedFillAlpha),
        glassSurfaceElevated = elevatedBase.copy(alpha = resolvedElevatedAlpha),
        dataSurface = elevatedBase.copy(alpha = resolvedDataAlpha),
        dataSurfaceTonal = resolvedTonalDataBase.copy(alpha = resolvedDataAlpha),
        groupedSubSurface = if (effectiveDark) {
            DarkCrystalBg.copy(alpha = if (reducedTransparency) 0.96f else 0.62f)
        } else {
            Color(0xFFE8F2F7).copy(alpha = if (reducedTransparency) 0.96f else 0.78f)
        },
        dataBorder = borderBase.copy(alpha = if (reducedTransparency) 0.50f else if (effectiveDark) 0.20f else 0.26f),
        glassHighlight = if (effectiveDark) Color.White.copy(alpha = 0.24f) else PureWhite.copy(alpha = 0.94f),
        glassBorder = borderBase.copy(alpha = if (reducedTransparency) 0.70f else glassIntensity.borderAlpha),
        glassMistTint = if (reducedTransparency) Color.Transparent
        else (if (isCrystalPreset) CrystalMint else primaryColor).copy(alpha = if (effectiveDark) 0.08f else 0.10f),
        crystalMintTint = CrystalMint,
        softLavenderTint = SoftLavender,
        pastelCoralTint = PastelCoral,
        pillContainer = if (effectiveDark) {
            DarkCrystalCard.copy(alpha = if (reducedTransparency) 0.98f else 0.78f)
        } else {
            PureWhite.copy(alpha = if (reducedTransparency) 0.98f else 0.80f)
        },
        pillBorder = borderBase.copy(alpha = if (effectiveDark) 0.30f else 0.40f),
        recessedInputFill = if (effectiveDark) {
            DarkCrystalBg.copy(alpha = 0.70f)
        } else {
            Color(0xFFEAF3F8).copy(alpha = if (reducedTransparency) 0.98f else 0.86f)
        },
        ctaGradientStart = ctaStart,
        ctaGradientEnd = ctaEnd,
        secondaryText = finalOnSurfaceVar,
        shadowColor = if (effectiveDark) Color.Black.copy(alpha = 0.36f) else Color(0xFF143440).copy(alpha = 0.07f),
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
            shapes = AppShapes
        ) {
            ProvideCrystalLumoTokens(content = content)
        }
    }
}
