package com.example.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/**
 * Semantic corner radii tokens for Expressive Crystal UI layers.
 */
@Immutable
object CrystalRadii {
    val badge: Dp = 12.dp
    val chipSelected: Dp = 14.dp
    val control: Dp = 16.dp
    val input: Dp = 20.dp
    val chipIdle: Dp = 24.dp
    val card: Dp = 24.dp
    val featureCard: Dp = 28.dp
    val drawer: Dp = 28.dp
    val sheet: Dp = 32.dp
    val dialog: Dp = 36.dp
    val dock: Dp = 34.dp
    val pill: Dp = 999.dp
}

/**
 * Semantic spacing rhythm tokens across padding, gaps, and stacked sections.
 */
@Immutable
object CrystalSpacing {
    val xxs: Dp = 4.dp
    val xs: Dp = 6.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 22.dp
    val xxl: Dp = 28.dp
    val dockMargin: Dp = 18.dp
}

/**
 * Accessibility minimum touch-target & contrast thresholds.
 */
@Immutable
object CrystalAccessibility {
    val MinTouchTarget: Dp = 48.dp
    const val MinTextContrastRatio: Float = 4.5f
}

/**
 * Bottom clearance provided by [MainActivity] so scrolling content passes behind the floating
 * detached pill dock cleanly while still letting the final item clear the dock when scrolled to bottom.
 */
val LocalCrystalBottomInset = compositionLocalOf { 104.dp }

/**
 * Surface hierarchy separating high-refraction Liquid Glass chrome and hero cards from
 * scannable high-contrast content rows.
 */
enum class CrystalSurfaceRole {
    /** High-refraction Liquid Glass chrome for floating docks, drawers, pills, and hero cards. */
    TranslucentControl,
    /** High-contrast, low-glare data surface keeping dense text, lists, and charts >= 4.5:1 legible. */
    HighContrastData,
    /** Subtle grouped sub-container using proximity & tonal tint rather than heavy borders. */
    GroupedSubContainer
}

/**
 * Material 3 Expressive (M3E) two-tier physics system:
 * - **Spatial springs**: Buoyant underdamped springs with tactile overshoot for position, scale,
 *   size, and corner-radius shape morphing.
 * - **Effects springs**: Strictly critically damped (`DampingRatioNoBouncy`) springs for opacity,
 *   color tints, and highlight shifts so visual luminance never shimmers.
 */
object CrystalMotion {
    val EaseOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val EaseInOut = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    val EaseIn = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    const val EnterDurationMs = 220
    const val ExitDurationMs = 150
    const val DropdownDurationMs = 180
    const val MoveDurationMs = 240
    const val PreviewSettleMs = 260
    const val IconSwapMs = 150
    const val StaggerStepMs = 26L
    const val MaxStaggerIndex = 7
    const val PressTargetScale = 0.96f

    private const val REDUCED_STIFFNESS = 10_000f

    // --- M3E Spatial Springs (buoyant liquid glass overshoot) ---

    fun spatialFloatSpec(reducedMotion: Boolean) = if (reducedMotion) {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = REDUCED_STIFFNESS)
    } else {
        spring(dampingRatio = 0.64f, stiffness = 410f)
    }

    fun spatialDpSpec(reducedMotion: Boolean) = if (reducedMotion) {
        spring<Dp>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = REDUCED_STIFFNESS)
    } else {
        spring(dampingRatio = 0.66f, stiffness = 400f)
    }

    fun pressScaleSpec(reducedMotion: Boolean, isPressed: Boolean) = when {
        reducedMotion -> spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = REDUCED_STIFFNESS)
        isPressed -> spring(dampingRatio = 0.85f, stiffness = 780f)
        else -> spring(dampingRatio = 0.56f, stiffness = 390f)
    }

    fun liquidTabSpring(reducedMotion: Boolean) = if (reducedMotion) {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = REDUCED_STIFFNESS)
    } else {
        spring(dampingRatio = 0.62f, stiffness = 385f)
    }

    fun windowScaleSpring(reducedMotion: Boolean) = if (reducedMotion) {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = REDUCED_STIFFNESS)
    } else {
        spring(dampingRatio = 0.68f, stiffness = 380f)
    }

    fun drawerSettleSpring(reducedMotion: Boolean) = if (reducedMotion) {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = REDUCED_STIFFNESS)
    } else {
        spring(dampingRatio = 0.72f, stiffness = 400f)
    }

    fun sheetSlideSpring(reducedMotion: Boolean) = if (reducedMotion) {
        spring<IntOffset>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = REDUCED_STIFFNESS)
    } else {
        spring(dampingRatio = 0.68f, stiffness = 410f)
    }

    // --- M3E Effects Springs (critically damped, zero overshoot) ---

    fun effectsFloatSpec(reducedMotion: Boolean) = if (reducedMotion) {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = REDUCED_STIFFNESS)
    } else {
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 520f)
    }

    fun effectsColorSpec(reducedMotion: Boolean) = if (reducedMotion) {
        spring<Color>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = REDUCED_STIFFNESS)
    } else {
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f)
    }
}

/**
 * Computes WCAG 2.1 relative contrast ratio between [foreground] and [background].
 */
fun wcagContrastRatio(foreground: Color, background: Color): Float {
    val l1 = foreground.luminance()
    val l2 = background.luminance()
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}
