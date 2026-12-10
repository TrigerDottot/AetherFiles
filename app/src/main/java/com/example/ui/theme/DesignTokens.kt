package com.example.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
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
    val control: Dp = 16.dp
    val input: Dp = 20.dp
    val card: Dp = 24.dp
    val featureCard: Dp = 28.dp
    val drawer: Dp = 28.dp
    val sheet: Dp = 32.dp
    val dialog: Dp = 36.dp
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
 * Surface hierarchy separating translucent control chrome from high-contrast content/data cards.
 */
enum class CrystalSurfaceRole {
    /** Translucent frosted glass chrome for floating bars, search/filter drawer, pills, and FABs. */
    TranslucentControl,
    /** High-contrast, low-glare data surface keeping text, lists, and telemetry charts >= 4.5:1 legible. */
    HighContrastData,
    /** Subtle grouped sub-container using proximity & tonal tint rather than heavy borders. */
    GroupedSubContainer
}

/**
 * Damped physics-driven motion specs honoring reduced-motion accessibility.
 */
object CrystalMotion {
    val EaseOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val EaseInOut = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    val EaseIn = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    const val EnterDurationMs = 200
    const val ExitDurationMs = 150
    const val DropdownDurationMs = 180
    const val MoveDurationMs = 220
    const val PreviewSettleMs = 240
    const val IconSwapMs = 140
    const val StaggerStepMs = 24L
    const val MaxStaggerIndex = 7
    const val PressTargetScale = 0.97f

    fun liquidTabSpring(reducedMotion: Boolean) = if (reducedMotion) {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 10_000f)
    } else {
        spring(dampingRatio = 0.84f, stiffness = 430f)
    }

    fun windowScaleSpring(reducedMotion: Boolean) = if (reducedMotion) {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 10_000f)
    } else {
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    }

    fun drawerSettleSpring(reducedMotion: Boolean) = if (reducedMotion) {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 10_000f)
    } else {
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    }

    fun sheetSlideSpring(reducedMotion: Boolean) = if (reducedMotion) {
        spring<IntOffset>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 10_000f)
    } else {
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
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
