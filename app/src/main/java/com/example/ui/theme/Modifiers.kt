package com.example.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

object CrystalMotion {
    val EaseOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val EaseInOut = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    val EaseIn = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    const val EnterDurationMs = 220
    const val ExitDurationMs = 175
    const val DropdownDurationMs = 190
    const val MoveDurationMs = 240
    const val PreviewSettleMs = 260
    const val IconSwapMs = 150
    const val StaggerStepMs = 30L
    const val MaxStaggerIndex = 8
}

fun Modifier.pressScale(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    targetScale: Float = 0.97f
): Modifier = composed {
    val reducedMotion = LocalLiquidGlass.current.reducedMotion
    if (reducedMotion) return@composed this
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) targetScale else 1f,
        animationSpec = tween(
            durationMillis = if (pressed) 90 else 150,
            easing = CrystalMotion.EaseOut
        ),
        label = "crystal_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

fun Modifier.staggeredEntrance(index: Int): Modifier = composed {
    val reducedMotion = LocalLiquidGlass.current.reducedMotion
    if (reducedMotion) return@composed this
    val initialOffsetPx = with(LocalDensity.current) { 6.dp.toPx() }
    val translateY = remember { Animatable(initialOffsetPx) }
    LaunchedEffect(Unit) {
        val delayMs = (index.coerceIn(0, CrystalMotion.MaxStaggerIndex) * CrystalMotion.StaggerStepMs)
        if (delayMs > 0L) delay(delayMs)
        translateY.animateTo(
            0f,
            animationSpec = tween(CrystalMotion.EnterDurationMs, easing = CrystalMotion.EaseOut)
        )
    }
    this.graphicsLayer {
        this.translationY = translateY.value
    }
}

/**
 * Primary Expressive Crystal frosted glass container modifier with soft ambient elevation,
 * translucent vertical frost gradient, diagonal specular sheen, and crisp luminous rim.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.crystalGlassSurface(
    shape: Shape = RoundedCornerShape(32.dp),
    elevated: Boolean = false,
    tintOverride: Color? = null,
    borderWidth: Dp = 1.dp,
    shadowElevation: Dp = 14.dp,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val baseFill = tintOverride ?: if (elevated) glass.glassSurfaceElevated else glass.glassSurface
    val mistLayer = if (glass.reducedTransparency || tintOverride != null) Color.Transparent else glass.glassMistTint
    val hoverBoost = if (isHovered && (onClick != null || onLongClick != null)) {
        if (glass.isDark) Color.White.copy(alpha = 0.07f)
        else MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)
    } else {
        Color.Transparent
    }

    val sheenTop = if (glass.isDark) {
        lerp(baseFill, Color.White, 0.09f).copy(alpha = (baseFill.alpha + 0.08f).coerceAtMost(0.92f))
    } else {
        Color.White.copy(alpha = (baseFill.alpha + 0.18f).coerceAtMost(0.95f))
    }
    val bottomEdge = baseFill.copy(alpha = (baseFill.alpha * 0.90f).coerceAtLeast(if (glass.reducedTransparency) 0.98f else 0.42f))
    val surfaceBrush = Brush.verticalGradient(
        colors = listOf(
            if (tintOverride != null) baseFill else sheenTop,
            baseFill,
            bottomEdge
        )
    )
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            glass.glassHighlight,
            glass.glassBorder,
            glass.glassHighlight.copy(alpha = if (glass.isDark) 0.16f else 0.48f)
        )
    )

    val isInteractive = onClick != null || onLongClick != null
    this
        .then(if (isInteractive) Modifier.pressScale(enabled = enabled, interactionSource = interactionSource) else Modifier)
        .shadow(
            elevation = shadowElevation,
            shape = shape,
            clip = false,
            ambientColor = glass.shadowColor,
            spotColor = glass.shadowColor
        )
        .clip(shape)
        .background(surfaceBrush)
        .then(if (mistLayer != Color.Transparent) Modifier.background(mistLayer) else Modifier)
        .then(if (hoverBoost != Color.Transparent) Modifier.background(hoverBoost) else Modifier)
        .drawBehind {
            if (!glass.reducedTransparency) {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (glass.isDark) 0.07f else 0.28f),
                            Color.Transparent,
                            glass.crystalMintTint.copy(alpha = if (glass.isDark) 0.03f else 0.08f)
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width * 0.80f, size.height * 0.60f)
                    )
                )
            }
        }
        .then(
            if (isInteractive) {
                Modifier
                    .hoverable(interactionSource = interactionSource, enabled = enabled)
                    .combinedClickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = { onClick?.invoke() },
                        onLongClick = onLongClick
                    )
            } else {
                Modifier
            }
        )
        .border(width = borderWidth, brush = rimBrush, shape = shape)
}

/**
 * Reusable Expressive Crystal card modifier for list items, grid tiles, and dashboard cards.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.crystalCardSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    selected: Boolean = false,
    tonalContainer: Boolean = false,
    borderWidth: Dp = 1.dp,
    shadowElevation: Dp = 6.dp,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val baseSurface = when {
        selected -> lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.primaryContainer, 0.45f)
        tonalContainer -> lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceVariant, 0.36f)
        else -> MaterialTheme.colorScheme.surface
    }
    val hoveredBase = if (isHovered && (onClick != null || onLongClick != null)) {
        lerp(baseSurface, MaterialTheme.colorScheme.primary, 0.05f)
    } else {
        baseSurface
    }
    val cardAlpha = when {
        glass.reducedTransparency -> 1f
        selected -> (glass.intensity.fillAlpha + 0.14f).coerceAtMost(0.95f)
        else -> (glass.intensity.fillAlpha + 0.06f).coerceAtMost(0.92f)
    }
    val topFrostColor = if (glass.isDark) {
        lerp(hoveredBase, Color.White, 0.06f).copy(alpha = (cardAlpha + 0.04f).coerceAtMost(0.96f))
    } else {
        lerp(hoveredBase, Color.White, 0.38f).copy(alpha = (cardAlpha + 0.08f).coerceAtMost(0.97f))
    }
    val surfaceBrush = Brush.verticalGradient(
        colors = listOf(
            topFrostColor,
            hoveredBase.copy(alpha = cardAlpha)
        )
    )
    val rimBrush = if (selected) {
        Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                MaterialTheme.colorScheme.primary.copy(alpha = 0.44f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                glass.glassHighlight.copy(alpha = if (glass.isDark) 0.24f else 0.85f),
                glass.glassBorder.copy(alpha = if (glass.isDark) 0.36f else 0.55f),
                glass.glassBorder.copy(alpha = if (glass.isDark) 0.18f else 0.28f)
            )
        )
    }

    val isInteractive = onClick != null || onLongClick != null
    this
        .then(if (isInteractive) Modifier.pressScale(enabled = enabled, interactionSource = interactionSource) else Modifier)
        .shadow(
            elevation = if (selected) shadowElevation + 2.dp else shadowElevation,
            shape = shape,
            clip = false,
            ambientColor = glass.shadowColor,
            spotColor = glass.shadowColor
        )
        .clip(shape)
        .background(surfaceBrush)
        .then(
            if (isInteractive) {
                Modifier
                    .hoverable(interactionSource = interactionSource, enabled = enabled)
                    .combinedClickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = { onClick?.invoke() },
                        onLongClick = onLongClick
                    )
            } else {
                Modifier
            }
        )
        .border(width = borderWidth, brush = rimBrush, shape = shape)
}

/**
 * Floating luminous pill/dock modifier for top chrome, bottom nav bar, and nav rail.
 */
fun Modifier.crystalFloatingChrome(
    shape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    borderWidth: Dp = 1.dp
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val topSheen = if (glass.isDark) {
        glass.glassSurfaceElevated
    } else {
        Color.White.copy(alpha = if (glass.reducedTransparency) 0.99f else 0.86f)
    }
    val bottomSheet = glass.glassSurfaceElevated
    this
        .shadow(
            elevation = 10.dp,
            shape = shape,
            clip = false,
            ambientColor = glass.shadowColor,
            spotColor = glass.shadowColor
        )
        .clip(shape)
        .background(Brush.verticalGradient(listOf(topSheen, bottomSheet)))
        .border(
            width = borderWidth,
            brush = Brush.verticalGradient(
                colors = listOf(
                    glass.glassHighlight.copy(alpha = if (glass.isDark) 0.28f else 0.92f),
                    glass.glassBorder.copy(alpha = 0.24f)
                )
            ),
            shape = shape
        )
}

/**
 * Frosted chromatic pill modifier for filter chips, tags, and compact badges.
 */
fun Modifier.crystalPillSurface(
    selected: Boolean = false,
    accentTint: Color? = null,
    shape: Shape = RoundedCornerShape(999.dp)
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val fill = when {
        selected -> accentTint ?: MaterialTheme.colorScheme.primaryContainer
        accentTint != null -> accentTint.copy(alpha = if (glass.isDark) 0.22f else 0.24f)
        else -> glass.pillContainer
    }
    val rim = when {
        selected -> (accentTint ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.55f)
        accentTint != null -> accentTint.copy(alpha = 0.36f)
        else -> glass.pillBorder
    }
    this
        .clip(shape)
        .background(fill)
        .border(1.dp, rim, shape)
}

/**
 * Soft recessed crystal input container for search bars and breadcrumbs.
 */
fun Modifier.crystalInputSurface(
    shape: Shape = RoundedCornerShape(22.dp)
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    this
        .clip(shape)
        .background(glass.recessedInputFill)
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    glass.glassBorder.copy(alpha = 0.50f),
                    glass.glassHighlight.copy(alpha = if (glass.isDark) 0.14f else 0.78f)
                )
            ),
            shape = shape
        )
}
