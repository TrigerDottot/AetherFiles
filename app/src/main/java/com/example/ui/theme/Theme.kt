package com.example.ui.theme

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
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

/**
 * Optical material presets grounded in Liquid Glass & Frosted Glass physics:
 * - [CRYSTAL]: Highest optical clarity (lowest milky fill, crisp blur, strong saturation lift, full AGSL edge refraction).
 * - [FROSTED]: Tactile diffused mineral glass (deepest blur, subtle film grain noise, denser frosted veil).
 * - [SUBTLE]: Airy low-weight translucent tint for minimal backdrop interference.
 */
enum class GlassIntensity(
    val label: String,
    val fillAlpha: Float,
    val borderAlpha: Float,
    val blurRadius: Dp,
    val noiseFactor: Float,
    val saturationBoost: Float,
    val refractionStrength: Float
) {
    SUBTLE(
        label = "Subtle",
        fillAlpha = 0.44f,
        borderAlpha = 0.30f,
        blurRadius = 10.dp,
        noiseFactor = 0.02f,
        saturationBoost = 1.08f,
        refractionStrength = 0.35f
    ),
    FROSTED(
        label = "Frosted",
        fillAlpha = 0.58f,
        borderAlpha = 0.44f,
        blurRadius = 24.dp,
        noiseFactor = 0.12f,
        saturationBoost = 1.20f,
        refractionStrength = 0.55f
    ),
    CRYSTAL(
        label = "Crystal",
        fillAlpha = 0.28f,
        borderAlpha = 0.68f,
        blurRadius = 16.dp,
        noiseFactor = 0.015f,
        saturationBoost = 1.38f,
        refractionStrength = 1.0f
    )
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

/**
 * Unified calibrated surface, ink, and caustic spectrum shared across the Compose app
 * and the Glance home-screen widget.
 */
@Immutable
data class PresetVisualPalette(
    val isDark: Boolean,
    val canvasTop: Color,
    val canvasMid: Color,
    val canvasBottom: Color,
    val surfaceBase: Color,
    val elevatedSurface: Color,
    val cardSurface: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val onBackground: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val hairline: Color,
    val causticPrimary: Color,
    val causticSecondary: Color,
    val causticTertiary: Color
)

@Immutable
data class LiquidGlassTokens(
    val isDark: Boolean,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val heroSurface: Color,
    val heroScrim: Color,
    val dataSurface: Color,
    val dataSurfaceTonal: Color,
    val groupedSubSurface: Color,
    val dataBorder: Color,
    val glassHighlight: Color,
    val glassBorder: Color,
    val heroBorder: Color,
    val glassMistTint: Color,
    val crystalMintTint: Color,
    val softLavenderTint: Color,
    val pastelCoralTint: Color,
    val canvasTop: Color,
    val canvasMid: Color,
    val canvasBottom: Color,
    val causticPrimary: Color,
    val causticSecondary: Color,
    val causticTertiary: Color,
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
        glassSurface = CrystalFrostWhite.copy(alpha = GlassIntensity.CRYSTAL.fillAlpha),
        glassSurfaceElevated = PureWhite.copy(alpha = 0.42f),
        heroSurface = CrystalFrostWhite.copy(alpha = 0.36f),
        heroScrim = PureWhite.copy(alpha = 0.62f),
        dataSurface = PureWhite.copy(alpha = 0.94f),
        dataSurfaceTonal = Color(0xFFF0F7FA).copy(alpha = 0.94f),
        groupedSubSurface = Color(0xFFE7F2F7).copy(alpha = 0.82f),
        dataBorder = CrystalHairline.copy(alpha = 0.28f),
        glassHighlight = PureWhite.copy(alpha = 0.96f),
        glassBorder = CrystalHairline.copy(alpha = GlassIntensity.CRYSTAL.borderAlpha),
        heroBorder = PureWhite.copy(alpha = 0.82f),
        glassMistTint = CrystalMint.copy(alpha = 0.08f),
        crystalMintTint = CrystalMint,
        softLavenderTint = SoftLavender,
        pastelCoralTint = PastelCoral,
        canvasTop = SkyMist,
        canvasMid = SkyMistSoft,
        canvasBottom = Color(0xFFDDF0F6),
        causticPrimary = CrystalMint,
        causticSecondary = SoftLavender,
        causticTertiary = PastelCoral,
        pillContainer = CrystalFrostWhite.copy(alpha = 0.68f),
        pillBorder = CrystalHairline.copy(alpha = 0.48f),
        recessedInputFill = Color(0xFFEDF5F9).copy(alpha = 0.82f),
        ctaGradientStart = CrystalTeal,
        ctaGradientEnd = CrystalTealDeep,
        secondaryText = CrystalInkMuted,
        shadowColor = Color(0xFF12303B).copy(alpha = 0.10f),
        intensity = GlassIntensity.CRYSTAL
    )
}

/**
 * Provides the shared [HazeState] so floating Expressive Crystal chrome layers and hero cards
 * apply real-time backdrop blurring over scrolling content and caustic backgrounds.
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

internal fun autoContrastOn(bg: Color): Color =
    if (bg.luminance() < 0.45f) PureWhite else CrystalInk

internal fun ensureWcagContrast(
    preferred: Color,
    background: Color,
    fallbackDark: Color = CrystalInk,
    fallbackLight: Color = PureWhite
): Color {
    val solidBg = background.copy(alpha = 1f)
    if (wcagContrastRatio(preferred.copy(alpha = 1f), solidBg) >= CrystalAccessibility.MinTextContrastRatio) {
        return preferred
    }
    return if (wcagContrastRatio(fallbackDark, solidBg) >= wcagContrastRatio(fallbackLight, solidBg)) {
        fallbackDark
    } else {
        fallbackLight
    }
}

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
 * Resolves a thermally and chromatically harmonious visual palette for every [AccentPreset]
 * and [ThemeMode], ensuring matched light/dark canvases, contrast-safe inks, and caustics.
 */
fun resolvePresetVisualPalette(
    accentPreset: AccentPreset,
    darkTheme: Boolean,
    customOverrides: CustomThemeOverrides = CustomThemeOverrides(),
    dynamicSystemScheme: ColorScheme? = null
): PresetVisualPalette {
    val effectiveDark = customOverrides.backgroundColor?.let { it.luminance() < 0.42f } ?: darkTheme

    val presetBase: PresetVisualPalette = when {
        accentPreset == AccentPreset.DYNAMIC_SYSTEM && dynamicSystemScheme != null -> {
            val bg = dynamicSystemScheme.background
            val surf = dynamicSystemScheme.surface
            val surfVar = dynamicSystemScheme.surfaceVariant
            PresetVisualPalette(
                isDark = effectiveDark,
                canvasTop = bg,
                canvasMid = lerp(bg, dynamicSystemScheme.primaryContainer, if (effectiveDark) 0.14f else 0.22f),
                canvasBottom = lerp(bg, dynamicSystemScheme.tertiaryContainer, if (effectiveDark) 0.16f else 0.20f),
                surfaceBase = surf,
                elevatedSurface = lerp(surf, dynamicSystemScheme.surfaceVariant, 0.45f),
                cardSurface = surfVar,
                primary = dynamicSystemScheme.primary,
                onPrimary = dynamicSystemScheme.onPrimary,
                primaryContainer = dynamicSystemScheme.primaryContainer,
                onPrimaryContainer = dynamicSystemScheme.onPrimaryContainer,
                secondary = dynamicSystemScheme.secondary,
                onSecondary = dynamicSystemScheme.onSecondary,
                secondaryContainer = dynamicSystemScheme.secondaryContainer,
                onSecondaryContainer = dynamicSystemScheme.onSecondaryContainer,
                tertiary = dynamicSystemScheme.tertiary,
                onTertiary = dynamicSystemScheme.onTertiary,
                tertiaryContainer = dynamicSystemScheme.tertiaryContainer,
                onTertiaryContainer = dynamicSystemScheme.onTertiaryContainer,
                onBackground = dynamicSystemScheme.onBackground,
                onSurface = dynamicSystemScheme.onSurface,
                onSurfaceVariant = dynamicSystemScheme.onSurfaceVariant,
                hairline = dynamicSystemScheme.outline,
                causticPrimary = lerp(dynamicSystemScheme.primary, if (effectiveDark) PureWhite else dynamicSystemScheme.primaryContainer, 0.35f),
                causticSecondary = lerp(dynamicSystemScheme.secondary, dynamicSystemScheme.secondaryContainer, 0.45f),
                causticTertiary = lerp(dynamicSystemScheme.tertiary, dynamicSystemScheme.tertiaryContainer, 0.45f)
            )
        }

        accentPreset == AccentPreset.EXPRESSIVE_CRYSTAL && effectiveDark -> PresetVisualPalette(
            isDark = true,
            canvasTop = DarkCrystalBg,
            canvasMid = Color(0xFF102028),
            canvasBottom = Color(0xFF0D1B22),
            surfaceBase = DarkCrystalElevated,
            elevatedSurface = DarkCrystalCard,
            cardSurface = DarkCrystalCard,
            primary = CrystalMint,
            onPrimary = CrystalTealDeep,
            primaryContainer = CrystalTeal.copy(alpha = 0.56f),
            onPrimaryContainer = CrystalMint,
            secondary = SoftLavender,
            onSecondary = Color(0xFF211C3B),
            secondaryContainer = Color(0xFF2B2742),
            onSecondaryContainer = SoftLavender,
            tertiary = PastelCoral,
            onTertiary = Color(0xFF3B1A14),
            tertiaryContainer = PastelCoral.copy(alpha = 0.24f),
            onTertiaryContainer = PastelCoral,
            onBackground = CrystalFrostWhite,
            onSurface = PureWhite,
            onSurfaceVariant = Color(0xFFB5CDD6),
            hairline = Color(0xFF8AB0BE),
            causticPrimary = CrystalMint,
            causticSecondary = SoftLavender,
            causticTertiary = PastelCoral
        )

        accentPreset == AccentPreset.EXPRESSIVE_CRYSTAL -> PresetVisualPalette(
            isDark = false,
            canvasTop = SkyMist,
            canvasMid = SkyMistSoft,
            canvasBottom = Color(0xFFDDF0F6),
            surfaceBase = CrystalFrostWhite,
            elevatedSurface = PureWhite,
            cardSurface = Color(0xFFDCEBF2),
            primary = CrystalTeal,
            onPrimary = PureWhite,
            primaryContainer = CrystalMint,
            onPrimaryContainer = CrystalTealDeep,
            secondary = Color(0xFF564B8A),
            onSecondary = PureWhite,
            secondaryContainer = SoftLavender,
            onSecondaryContainer = Color(0xFF2B244B),
            tertiary = PastelCoral,
            onTertiary = CrystalInk,
            tertiaryContainer = PastelCoral.copy(alpha = 0.30f),
            onTertiaryContainer = Color(0xFF4A2018),
            onBackground = CrystalInk,
            onSurface = CrystalInk,
            onSurfaceVariant = CrystalInkMuted,
            hairline = CrystalHairline,
            causticPrimary = CrystalMint,
            causticSecondary = SoftLavender,
            causticTertiary = PastelCoral
        )

        accentPreset == AccentPreset.SAGE_CHARCOAL && effectiveDark -> PresetVisualPalette(
            isDark = true,
            canvasTop = SageDarkBg,
            canvasMid = Color(0xFF152019),
            canvasBottom = Color(0xFF111B15),
            surfaceBase = SageDarkElevated,
            elevatedSurface = SageDarkCard,
            cardSurface = SageDarkCard,
            primary = SageCausticPrimary,
            onPrimary = Color(0xFF0E261C),
            primaryContainer = SagePrimary.copy(alpha = 0.56f),
            onPrimaryContainer = SageCausticPrimary,
            secondary = SageCausticSecondary,
            onSecondary = SageDarkBg,
            secondaryContainer = Color(0xFF25342B),
            onSecondaryContainer = SageCausticSecondary,
            tertiary = Color(0xFFE0C8A8),
            onTertiary = Color(0xFF2E2212),
            tertiaryContainer = Color(0xFF3A2F20),
            onTertiaryContainer = Color(0xFFEBD9BE),
            onBackground = Color(0xFFF0F6F2),
            onSurface = PureWhite,
            onSurfaceVariant = Color(0xFFB8CCC0),
            hairline = Color(0xFF7FA38F),
            causticPrimary = SageCausticPrimary,
            causticSecondary = SageCausticSecondary,
            causticTertiary = SageCausticTertiary
        )

        accentPreset == AccentPreset.SAGE_CHARCOAL -> PresetVisualPalette(
            isDark = false,
            canvasTop = SageMist,
            canvasMid = SageMistSoft,
            canvasBottom = Color(0xFFE0ECE5),
            surfaceBase = SageSurface,
            elevatedSurface = PureWhite,
            cardSurface = Color(0xFFE1ECE5),
            primary = SagePrimary,
            onPrimary = PureWhite,
            primaryContainer = SageCausticPrimary,
            onPrimaryContainer = Color(0xFF122C21),
            secondary = SageSecondary,
            onSecondary = PureWhite,
            secondaryContainer = SageCausticSecondary,
            onSecondaryContainer = SageInk,
            tertiary = Color(0xFF8C6239),
            onTertiary = PureWhite,
            tertiaryContainer = Color(0xFFF3E2CE),
            onTertiaryContainer = Color(0xFF382411),
            onBackground = SageInk,
            onSurface = SageInk,
            onSurfaceVariant = SageInkMuted,
            hairline = SageHairline,
            causticPrimary = SageCausticPrimary,
            causticSecondary = SageCausticSecondary,
            causticTertiary = SageCausticTertiary
        )

        accentPreset == AccentPreset.SLATE_COBALT && effectiveDark -> PresetVisualPalette(
            isDark = true,
            canvasTop = CobaltDarkBg,
            canvasMid = Color(0xFF121E2F),
            canvasBottom = Color(0xFF0E1826),
            surfaceBase = CobaltDarkElevated,
            elevatedSurface = CobaltDarkCard,
            cardSurface = CobaltDarkCard,
            primary = CobaltCausticPrimary,
            onPrimary = Color(0xFF0E2338),
            primaryContainer = CobaltSecondary.copy(alpha = 0.56f),
            onPrimaryContainer = CobaltCausticPrimary,
            secondary = CobaltCausticSecondary,
            onSecondary = Color(0xFF1A2040),
            secondaryContainer = Color(0xFF242F47),
            onSecondaryContainer = CobaltCausticSecondary,
            tertiary = Color(0xFF9EDAE0),
            onTertiary = Color(0xFF0D2B2E),
            tertiaryContainer = Color(0xFF1A3A40),
            onTertiaryContainer = Color(0xFFC2ECEF),
            onBackground = Color(0xFFEFF4FA),
            onSurface = PureWhite,
            onSurfaceVariant = Color(0xFFB7C7DA),
            hairline = Color(0xFF7D9AB8),
            causticPrimary = CobaltCausticPrimary,
            causticSecondary = CobaltCausticSecondary,
            causticTertiary = CobaltCausticTertiary
        )

        accentPreset == AccentPreset.SLATE_COBALT -> PresetVisualPalette(
            isDark = false,
            canvasTop = CobaltMist,
            canvasMid = CobaltMistSoft,
            canvasBottom = Color(0xFFDDE6F1),
            surfaceBase = CobaltSurface,
            elevatedSurface = PureWhite,
            cardSurface = Color(0xFFDDE7F2),
            primary = CobaltPrimary,
            onPrimary = PureWhite,
            primaryContainer = CobaltCausticPrimary,
            onPrimaryContainer = Color(0xFF112538),
            secondary = CobaltSecondary,
            onSecondary = PureWhite,
            secondaryContainer = CobaltCausticSecondary,
            onSecondaryContainer = CobaltInk,
            tertiary = Color(0xFF3E6F78),
            onTertiary = PureWhite,
            tertiaryContainer = Color(0xFFD2ECEF),
            onTertiaryContainer = Color(0xFF122C30),
            onBackground = CobaltInk,
            onSurface = CobaltInk,
            onSurfaceVariant = CobaltInkMuted,
            hairline = CobaltHairline,
            causticPrimary = CobaltCausticPrimary,
            causticSecondary = CobaltCausticSecondary,
            causticTertiary = CobaltCausticTertiary
        )

        accentPreset == AccentPreset.EDITORIAL_RED && effectiveDark -> PresetVisualPalette(
            isDark = true,
            canvasTop = EditorialDarkBg,
            canvasMid = Color(0xFF20171A),
            canvasBottom = Color(0xFF191214),
            surfaceBase = EditorialDarkElevated,
            elevatedSurface = EditorialDarkCard,
            cardSurface = EditorialDarkCard,
            primary = Color(0xFFFFB3B8),
            onPrimary = Color(0xFF4D0812),
            primaryContainer = VibrantRed.copy(alpha = 0.44f),
            onPrimaryContainer = Color(0xFFFFDADC),
            secondary = EditorialCausticSecondary,
            onSecondary = Color(0xFF2B1C20),
            secondaryContainer = Color(0xFF36272B),
            onSecondaryContainer = EditorialCausticSecondary,
            tertiary = Color(0xFFC8D6D4),
            onTertiary = Color(0xFF1B2423),
            tertiaryContainer = Color(0xFF293432),
            onTertiaryContainer = Color(0xFFE0ECEA),
            onBackground = Color(0xFFFAF3F4),
            onSurface = PureWhite,
            onSurfaceVariant = Color(0xFFD4BFC2),
            hairline = Color(0xFF9F7E83),
            causticPrimary = EditorialCausticPrimary,
            causticSecondary = EditorialCausticSecondary,
            causticTertiary = EditorialCausticTertiary
        )

        accentPreset == AccentPreset.EDITORIAL_RED -> PresetVisualPalette(
            isDark = false,
            canvasTop = EditorialAlabaster,
            canvasMid = EditorialAlabasterSoft,
            canvasBottom = Color(0xFFEDE4E4),
            surfaceBase = EditorialSurface,
            elevatedSurface = PureWhite,
            cardSurface = Color(0xFFEDE2E3),
            primary = VibrantRed,
            onPrimary = PureWhite,
            primaryContainer = Color(0xFFFFDADC),
            onPrimaryContainer = Color(0xFF540511),
            secondary = Charcoal,
            onSecondary = PureWhite,
            secondaryContainer = EditorialCausticSecondary,
            onSecondaryContainer = EditorialInk,
            tertiary = Color(0xFF3E5A58),
            onTertiary = PureWhite,
            tertiaryContainer = EditorialCausticTertiary,
            onTertiaryContainer = Color(0xFF182827),
            onBackground = EditorialInk,
            onSurface = EditorialInk,
            onSurfaceVariant = EditorialInkMuted,
            hairline = EditorialHairline,
            causticPrimary = EditorialCausticPrimary,
            causticSecondary = EditorialCausticSecondary,
            causticTertiary = EditorialCausticTertiary
        )

        accentPreset == AccentPreset.AETHER_PEACH && effectiveDark -> PresetVisualPalette(
            isDark = true,
            canvasTop = PeachDarkBg,
            canvasMid = Color(0xFF241814),
            canvasBottom = Color(0xFF1D1410),
            surfaceBase = PeachDarkElevated,
            elevatedSurface = PeachDarkCard,
            cardSurface = PeachDarkCard,
            primary = Color(0xFFFFB59D),
            onPrimary = Color(0xFF471A0D),
            primaryContainer = AetherPeachDeep.copy(alpha = 0.50f),
            onPrimaryContainer = Color(0xFFFFDBD0),
            secondary = PeachCausticSecondary,
            onSecondary = Color(0xFF332110),
            secondaryContainer = Color(0xFF3B2A22),
            onSecondaryContainer = PeachCausticSecondary,
            tertiary = PeachCausticTertiary,
            onTertiary = Color(0xFF281D36),
            tertiaryContainer = Color(0xFF362B45),
            onTertiaryContainer = PeachCausticTertiary,
            onBackground = Color(0xFFFCF4EE),
            onSurface = PureWhite,
            onSurfaceVariant = Color(0xFFD8C2B8),
            hairline = Color(0xFFA8897A),
            causticPrimary = PeachCausticPrimary,
            causticSecondary = PeachCausticSecondary,
            causticTertiary = PeachCausticTertiary
        )

        accentPreset == AccentPreset.AETHER_PEACH -> PresetVisualPalette(
            isDark = false,
            canvasTop = PeachIvory,
            canvasMid = PeachIvorySoft,
            canvasBottom = Color(0xFFF6E6DA),
            surfaceBase = PeachSurface,
            elevatedSurface = PureWhite,
            cardSurface = Color(0xFFF3E4DA),
            primary = AetherPeachDeep,
            onPrimary = PureWhite,
            primaryContainer = PeachCausticPrimary,
            onPrimaryContainer = Color(0xFF4A1D10),
            secondary = Color(0xFF7D5333),
            onSecondary = PureWhite,
            secondaryContainer = PeachCausticSecondary,
            onSecondaryContainer = PeachInk,
            tertiary = Color(0xFF6B5387),
            onTertiary = PureWhite,
            tertiaryContainer = PeachCausticTertiary,
            onTertiaryContainer = Color(0xFF291D38),
            onBackground = PeachInk,
            onSurface = PeachInk,
            onSurfaceVariant = PeachInkMuted,
            hairline = PeachHairline,
            causticPrimary = PeachCausticPrimary,
            causticSecondary = PeachCausticSecondary,
            causticTertiary = PeachCausticTertiary
        )

        effectiveDark -> PresetVisualPalette(
            isDark = true,
            canvasTop = DynamicFallbackDarkBg,
            canvasMid = DynamicFallbackDarkElevated,
            canvasBottom = Color(0xFF111629),
            surfaceBase = DynamicFallbackDarkElevated,
            elevatedSurface = DynamicFallbackDarkCard,
            cardSurface = DynamicFallbackDarkCard,
            primary = Color(0xFFB7C4FF),
            onPrimary = Color(0xFF14245C),
            primaryContainer = DynamicFallbackPrimary.copy(alpha = 0.56f),
            onPrimaryContainer = Color(0xFFDCE2FF),
            secondary = Color(0xFFCFC4FA),
            onSecondary = Color(0xFF251E4A),
            secondaryContainer = Color(0xFF2C264F),
            onSecondaryContainer = Color(0xFFE6DFFF),
            tertiary = DynamicFallbackTertiary,
            onTertiary = Color(0xFF3A1812),
            tertiaryContainer = DynamicFallbackTertiary.copy(alpha = 0.25f),
            onTertiaryContainer = Color(0xFFFFD8D1),
            onBackground = Color(0xFFF1F3FA),
            onSurface = PureWhite,
            onSurfaceVariant = Color(0xFFC0C8DF),
            hairline = Color(0xFF8894B8),
            causticPrimary = Color(0xFFB7C4FF),
            causticSecondary = Color(0xFFCFC4FA),
            causticTertiary = Color(0xFFF3B3A6)
        )

        else -> PresetVisualPalette(
            isDark = false,
            canvasTop = DynamicFallbackMist,
            canvasMid = Color(0xFFF5F7FC),
            canvasBottom = Color(0xFFE2E7F5),
            surfaceBase = Color(0xFFFAFBFD),
            elevatedSurface = PureWhite,
            cardSurface = Color(0xFFE2E6F2),
            primary = DynamicFallbackPrimary,
            onPrimary = PureWhite,
            primaryContainer = Color(0xFFDCE2FF),
            onPrimaryContainer = Color(0xFF14245C),
            secondary = DynamicFallbackSecondary,
            onSecondary = PureWhite,
            secondaryContainer = Color(0xFFE8E2FF),
            onSecondaryContainer = Color(0xFF251E4A),
            tertiary = DynamicFallbackTertiary,
            onTertiary = CrystalInk,
            tertiaryContainer = Color(0xFFFCE2DC),
            onTertiaryContainer = Color(0xFF461D15),
            onBackground = Color(0xFF141B2D),
            onSurface = Color(0xFF141B2D),
            onSurfaceVariant = Color(0xFF454E66),
            hairline = Color(0xFFB9C2DB),
            causticPrimary = Color(0xFFC7D3FA),
            causticSecondary = Color(0xFFDFD7FA),
            causticTertiary = Color(0xFFF6C6BC)
        )
    }

    val finalPrimary = customOverrides.primaryColor ?: presetBase.primary
    val finalOnPrimary = if (customOverrides.primaryColor != null) autoContrastOn(finalPrimary) else presetBase.onPrimary
    val finalBg = customOverrides.backgroundColor ?: presetBase.canvasTop
    val finalSurface = customOverrides.cardColor ?: presetBase.surfaceBase
    val finalElevated = customOverrides.cardColor ?: presetBase.elevatedSurface
    val finalOnBg = ensureWcagContrast(
        preferred = customOverrides.textColor
            ?: if (customOverrides.backgroundColor != null) autoContrastOn(finalBg) else presetBase.onBackground,
        background = finalBg
    )
    val finalOnSurface = ensureWcagContrast(
        preferred = customOverrides.textColor
            ?: if (customOverrides.cardColor != null) autoContrastOn(finalSurface) else presetBase.onSurface,
        background = finalSurface
    )
    val finalOnSurfaceVar = ensureWcagContrast(
        preferred = when {
            customOverrides.textColor != null -> customOverrides.textColor.copy(alpha = 0.86f)
            customOverrides.cardColor != null -> autoContrastOn(finalSurface).copy(alpha = 0.84f)
            else -> presetBase.onSurfaceVariant
        },
        background = finalSurface
    )
    val finalHairline = customOverrides.borderColor ?: presetBase.hairline

    val finalPrimaryContainer = if (customOverrides.primaryColor != null) {
        finalPrimary.copy(alpha = if (effectiveDark) 0.30f else 0.18f)
    } else {
        presetBase.primaryContainer
    }
    val finalOnPrimaryContainer = if (customOverrides.primaryColor != null) {
        if (effectiveDark) PureWhite else ensureWcagContrast(finalPrimary, finalElevated)
    } else {
        presetBase.onPrimaryContainer
    }

    val finalCanvasMid = if (customOverrides.backgroundColor != null) {
        lerp(finalBg, if (effectiveDark) PureWhite else finalPrimary, 0.06f)
    } else {
        presetBase.canvasMid
    }
    val finalCanvasBottom = if (customOverrides.backgroundColor != null) {
        lerp(finalBg, if (effectiveDark) Color.Black else presetBase.causticPrimary, 0.09f)
    } else {
        presetBase.canvasBottom
    }

    val finalCausticPrimary = if (customOverrides.primaryColor != null) {
        lerp(finalPrimary, if (effectiveDark) PureWhite else presetBase.causticPrimary, 0.38f)
    } else {
        presetBase.causticPrimary
    }
    val finalCausticSecondary = if (customOverrides.primaryColor != null) {
        lerp(finalPrimary, presetBase.causticSecondary, 0.52f)
    } else {
        presetBase.causticSecondary
    }
    val finalCausticTertiary = if (customOverrides.borderColor != null) {
        lerp(customOverrides.borderColor, presetBase.causticTertiary, 0.45f)
    } else {
        presetBase.causticTertiary
    }

    return presetBase.copy(
        isDark = effectiveDark,
        canvasTop = finalBg,
        canvasMid = finalCanvasMid,
        canvasBottom = finalCanvasBottom,
        surfaceBase = finalSurface,
        elevatedSurface = finalElevated,
        primary = finalPrimary,
        onPrimary = finalOnPrimary,
        primaryContainer = finalPrimaryContainer,
        onPrimaryContainer = finalOnPrimaryContainer,
        onBackground = finalOnBg,
        onSurface = finalOnSurface,
        onSurfaceVariant = finalOnSurfaceVar,
        hairline = finalHairline,
        causticPrimary = finalCausticPrimary,
        causticSecondary = finalCausticSecondary,
        causticTertiary = finalCausticTertiary
    )
}

/**
 * Root Material 3 + Liquid Glass theme wrapper for AetherFiles.
 *
 * Applies the recalibrated preset spectrum (`Expressive Crystal`, `Sage & Charcoal`,
 * `Slate Cobalt`, `Editorial Red`, `Terracotta Peach`, or `System Dynamic`),
 * `Plus Jakarta Sans` + `Inter` typography, optional 6-slot [CustomThemeOverrides],
 * and provides [LocalLiquidGlass] optical tokens while respecting system reduced-motion
 * and reduced-transparency accessibility preferences.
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

    val dynamicScheme = if (accentPreset == AccentPreset.DYNAMIC_SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }

    val resolved = remember(accentPreset, darkTheme, customOverrides, dynamicScheme) {
        resolvePresetVisualPalette(
            accentPreset = accentPreset,
            darkTheme = darkTheme,
            customOverrides = customOverrides,
            dynamicSystemScheme = dynamicScheme
        )
    }
    val effectiveDark = resolved.isDark

    val colorScheme = if (effectiveDark) {
        darkColorScheme(
            primary = resolved.primary,
            onPrimary = resolved.onPrimary,
            primaryContainer = resolved.primaryContainer,
            onPrimaryContainer = resolved.onPrimaryContainer,
            secondary = resolved.secondary,
            onSecondary = resolved.onSecondary,
            secondaryContainer = resolved.secondaryContainer,
            onSecondaryContainer = resolved.onSecondaryContainer,
            tertiary = resolved.tertiary,
            onTertiary = resolved.onTertiary,
            tertiaryContainer = resolved.tertiaryContainer,
            onTertiaryContainer = resolved.onTertiaryContainer,
            background = resolved.canvasTop,
            onBackground = resolved.onBackground,
            surface = resolved.surfaceBase,
            onSurface = resolved.onSurface,
            surfaceVariant = resolved.cardSurface,
            onSurfaceVariant = resolved.onSurfaceVariant,
            outline = resolved.hairline.copy(alpha = 0.42f),
            outlineVariant = resolved.hairline.copy(alpha = 0.22f),
            error = if (accentPreset == AccentPreset.EDITORIAL_RED) VibrantRed else PastelCoral,
            onError = if (accentPreset == AccentPreset.EDITORIAL_RED) PureWhite else Color(0xFF3B1519)
        )
    } else {
        lightColorScheme(
            primary = resolved.primary,
            onPrimary = resolved.onPrimary,
            primaryContainer = resolved.primaryContainer,
            onPrimaryContainer = resolved.onPrimaryContainer,
            secondary = resolved.secondary,
            onSecondary = resolved.onSecondary,
            secondaryContainer = resolved.secondaryContainer,
            onSecondaryContainer = resolved.onSecondaryContainer,
            tertiary = resolved.tertiary,
            onTertiary = resolved.onTertiary,
            tertiaryContainer = resolved.tertiaryContainer,
            onTertiaryContainer = resolved.onTertiaryContainer,
            background = resolved.canvasTop,
            onBackground = resolved.onBackground,
            surface = resolved.surfaceBase,
            onSurface = resolved.onSurface,
            surfaceVariant = resolved.cardSurface,
            onSurfaceVariant = resolved.onSurfaceVariant,
            outline = resolved.hairline,
            outlineVariant = resolved.hairline.copy(alpha = 0.52f),
            error = if (accentPreset == AccentPreset.EDITORIAL_RED) VibrantRed else StatusError,
            onError = PureWhite
        )
    }

    val resolvedFillAlpha = if (reducedTransparency) 0.99f else glassIntensity.fillAlpha
    val resolvedElevatedAlpha = when {
        reducedTransparency -> 1f
        glassIntensity == GlassIntensity.CRYSTAL -> 0.40f
        else -> (glassIntensity.fillAlpha + 0.14f).coerceAtMost(0.92f)
    }
    val resolvedHeroAlpha = when {
        reducedTransparency -> 1f
        glassIntensity == GlassIntensity.CRYSTAL -> 0.34f
        glassIntensity == GlassIntensity.FROSTED -> 0.62f
        else -> 0.48f
    }

    val ctaStart = resolved.primary
    val ctaEnd = when {
        customOverrides.primaryColor != null -> lerp(resolved.primary, Color.Black, 0.22f)
        accentPreset == AccentPreset.EXPRESSIVE_CRYSTAL && !effectiveDark -> CrystalTealDeep
        accentPreset == AccentPreset.EXPRESSIVE_CRYSTAL && effectiveDark -> Color(0xFF9CD4C8)
        effectiveDark -> lerp(resolved.primary, Color.Black, 0.18f)
        else -> lerp(resolved.primary, Color.Black, 0.22f)
    }

    val resolvedDataAlpha = if (reducedTransparency) 1f else if (effectiveDark) 0.91f else 0.94f
    val resolvedTonalDataBase = if (effectiveDark) {
        lerp(resolved.elevatedSurface, resolved.canvasTop, 0.28f)
    } else {
        lerp(resolved.elevatedSurface, resolved.canvasTop, 0.42f)
    }

    val glassTokens = LiquidGlassTokens(
        isDark = effectiveDark,
        glassSurface = resolved.surfaceBase.copy(alpha = resolvedFillAlpha),
        glassSurfaceElevated = resolved.elevatedSurface.copy(alpha = resolvedElevatedAlpha),
        heroSurface = resolved.elevatedSurface.copy(alpha = resolvedHeroAlpha),
        heroScrim = if (effectiveDark) {
            resolved.surfaceBase.copy(alpha = if (reducedTransparency) 0.98f else 0.46f)
        } else {
            PureWhite.copy(alpha = if (reducedTransparency) 0.98f else 0.58f)
        },
        dataSurface = resolved.elevatedSurface.copy(alpha = resolvedDataAlpha),
        dataSurfaceTonal = resolvedTonalDataBase.copy(alpha = resolvedDataAlpha),
        groupedSubSurface = if (effectiveDark) {
            resolved.canvasTop.copy(alpha = if (reducedTransparency) 0.96f else 0.64f)
        } else {
            lerp(resolved.canvasTop, resolved.surfaceBase, 0.45f).copy(
                alpha = if (reducedTransparency) 0.96f else 0.78f
            )
        },
        dataBorder = resolved.hairline.copy(alpha = if (reducedTransparency) 0.50f else if (effectiveDark) 0.20f else 0.26f),
        glassHighlight = if (effectiveDark) Color.White.copy(alpha = 0.30f) else PureWhite.copy(alpha = 0.96f),
        glassBorder = resolved.hairline.copy(alpha = if (reducedTransparency) 0.74f else glassIntensity.borderAlpha),
        heroBorder = if (effectiveDark) {
            resolved.causticPrimary.copy(alpha = 0.38f)
        } else {
            PureWhite.copy(alpha = 0.88f)
        },
        glassMistTint = if (reducedTransparency) {
            Color.Transparent
        } else {
            resolved.causticPrimary.copy(alpha = if (effectiveDark) 0.08f else 0.11f)
        },
        crystalMintTint = resolved.causticPrimary,
        softLavenderTint = resolved.causticSecondary,
        pastelCoralTint = resolved.causticTertiary,
        canvasTop = resolved.canvasTop,
        canvasMid = resolved.canvasMid,
        canvasBottom = resolved.canvasBottom,
        causticPrimary = resolved.causticPrimary,
        causticSecondary = resolved.causticSecondary,
        causticTertiary = resolved.causticTertiary,
        pillContainer = if (effectiveDark) {
            resolved.elevatedSurface.copy(alpha = if (reducedTransparency) 0.98f else 0.72f)
        } else {
            PureWhite.copy(alpha = if (reducedTransparency) 0.98f else 0.74f)
        },
        pillBorder = resolved.hairline.copy(alpha = if (effectiveDark) 0.34f else 0.44f),
        recessedInputFill = if (effectiveDark) {
            resolved.canvasTop.copy(alpha = if (reducedTransparency) 0.96f else 0.72f)
        } else {
            lerp(resolved.canvasTop, PureWhite, 0.55f).copy(alpha = if (reducedTransparency) 0.98f else 0.84f)
        },
        ctaGradientStart = ctaStart,
        ctaGradientEnd = ctaEnd,
        secondaryText = resolved.onSurfaceVariant,
        shadowColor = if (effectiveDark) Color.Black.copy(alpha = 0.42f) else lerp(resolved.primary, Color(0xFF0E2028), 0.65f).copy(alpha = 0.10f),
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
