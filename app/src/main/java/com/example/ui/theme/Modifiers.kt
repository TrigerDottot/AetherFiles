package com.example.ui.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Animatable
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import org.intellij.lang.annotations.Language

@Language("AGSL")
private const val CRYSTAL_SPECULAR_AGSL = """
    uniform float2 uResolution;
    uniform float4 uHighlightColor;
    uniform float4 uTintColor;
    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
        float diag = smoothstep(0.0, 0.72, 1.0 - (uv.x * 0.65 + uv.y * 0.55));
        float topRim = smoothstep(0.18, 0.0, uv.y);
        float4 col = uHighlightColor * (diag * 0.35 + topRim * 0.55)
                   + uTintColor * smoothstep(0.35, 1.0, uv.x * 0.5 + uv.y * 0.5);
        return half4(col);
    }
"""

fun Modifier.pressScale(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    targetScale: Float = CrystalMotion.PressTargetScale
): Modifier = composed {
    val reducedMotion = LocalLiquidGlass.current.reducedMotion
    if (reducedMotion) return@composed this
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) targetScale else 1f,
        animationSpec = tween(
            durationMillis = if (pressed) 80 else 150,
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
 * Marks a background canvas or scrollable container as a real-time Haze blur source.
 */
fun Modifier.crystalHazeSource(zIndex: Float = 1f): Modifier = composed {
    val hazeState = LocalHazeState.current
    val glass = LocalLiquidGlass.current
    if (hazeState != null && !glass.reducedTransparency) {
        this.hazeSource(state = hazeState, zIndex = zIndex)
    } else {
        this
    }
}

private fun GlassIntensity.hazeBlurRadius(): Dp = when (this) {
    GlassIntensity.SUBTLE -> 12.dp
    GlassIntensity.FROSTED -> 18.dp
    GlassIntensity.CRYSTAL -> 24.dp
}

/**
 * Applies hardware-accelerated Haze backdrop blur behind translucent Expressive Crystal surfaces.
 */
fun Modifier.crystalHazeBackdrop(
    tintColor: Color,
    blurRadius: Dp
): Modifier = composed {
    val hazeState = LocalHazeState.current
    val glass = LocalLiquidGlass.current
    if (hazeState != null && !glass.reducedTransparency) {
        this.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = tintColor.copy(alpha = 1f),
                tint = HazeTint(tintColor),
                blurRadius = blurRadius,
                noiseFactor = 0.03f
            )
        )
    } else {
        this
    }
}

/**
 * Translucent Control Layer modifier for floating drawers, bars, and feature glass sheets.
 * Combines real-time Haze backdrop blurring with [Modifier.drawWithCache] and AGSL
 * [RuntimeShader] specular sheen on Android 13+ while respecting reduced-transparency mode.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.crystalGlassSurface(
    shape: Shape = RoundedCornerShape(CrystalRadii.sheet),
    elevated: Boolean = false,
    tintOverride: Color? = null,
    borderWidth: Dp = 1.dp,
    shadowElevation: Dp = 12.dp,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val hazeActive = LocalHazeState.current != null && !glass.reducedTransparency
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val rawFill = tintOverride ?: if (elevated) glass.glassSurfaceElevated else glass.glassSurface
    val baseFill = if (hazeActive && tintOverride == null) {
        rawFill.copy(alpha = (rawFill.alpha * 0.56f).coerceIn(0.30f, 0.72f))
    } else {
        rawFill
    }
    val hazeTint = (tintOverride ?: rawFill).copy(
        alpha = if (glass.isDark) 0.52f else 0.54f
    )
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
        Color.White.copy(alpha = (baseFill.alpha + 0.16f).coerceAtMost(0.95f))
    }
    val bottomEdge = baseFill.copy(alpha = (baseFill.alpha * 0.90f).coerceAtLeast(if (glass.reducedTransparency) 0.98f else 0.36f))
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
            glass.glassHighlight.copy(alpha = if (glass.isDark) 0.16f else 0.45f)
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
        .crystalHazeBackdrop(tintColor = hazeTint, blurRadius = glass.intensity.hazeBlurRadius())
        .background(surfaceBrush)
        .then(if (mistLayer != Color.Transparent) Modifier.background(mistLayer) else Modifier)
        .then(if (hoverBoost != Color.Transparent) Modifier.background(hoverBoost) else Modifier)
        .drawWithCache {
            if (glass.reducedTransparency) {
                onDrawBehind { }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val shader = runCatching { RuntimeShader(CRYSTAL_SPECULAR_AGSL) }.getOrNull()
                if (shader != null) {
                    shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                    val hiAlpha = if (glass.isDark) 0.08f else 0.24f
                    val tintAlpha = if (glass.isDark) 0.04f else 0.09f
                    shader.setFloatUniform("uHighlightColor", 1f, 1f, 1f, hiAlpha)
                    shader.setFloatUniform(
                        "uTintColor",
                        glass.crystalMintTint.red,
                        glass.crystalMintTint.green,
                        glass.crystalMintTint.blue,
                        tintAlpha
                    )
                    val shaderBrush = ShaderBrush(shader)
                    onDrawBehind { drawRect(brush = shaderBrush) }
                } else {
                    val fallbackBrush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (glass.isDark) 0.07f else 0.24f),
                            Color.Transparent,
                            glass.crystalMintTint.copy(alpha = if (glass.isDark) 0.03f else 0.08f)
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width * 0.80f, size.height * 0.60f)
                    )
                    onDrawBehind { drawRect(brush = fallbackBrush) }
                }
            } else {
                val sheenBrush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (glass.isDark) 0.07f else 0.24f),
                        Color.Transparent,
                        glass.crystalMintTint.copy(alpha = if (glass.isDark) 0.03f else 0.08f)
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width * 0.80f, size.height * 0.60f)
                )
                onDrawBehind { drawRect(brush = sheenBrush) }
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
 * High-Contrast Content / Data Surface card modifier for file rows, charts, and primary panels.
 * Uses crisp data surface opacity and subtle hairline rims so text & charts stay >= 4.5:1 legible.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.crystalCardSurface(
    shape: Shape = RoundedCornerShape(CrystalRadii.card),
    selected: Boolean = false,
    tonalContainer: Boolean = false,
    borderWidth: Dp = 0.75.dp,
    shadowElevation: Dp = 5.dp,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val baseSurface = when {
        selected -> lerp(glass.dataSurface, MaterialTheme.colorScheme.primaryContainer, 0.42f)
        tonalContainer -> glass.dataSurfaceTonal
        else -> glass.dataSurface
    }
    val hoveredBase = if (isHovered && (onClick != null || onLongClick != null)) {
        lerp(baseSurface, MaterialTheme.colorScheme.primary, 0.04f)
    } else {
        baseSurface
    }
    val topFrostColor = if (glass.isDark) {
        lerp(hoveredBase, Color.White, 0.04f)
    } else {
        lerp(hoveredBase, PureWhite, 0.35f)
    }
    val rimBrush = if (selected) {
        Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.76f),
                MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                glass.glassHighlight.copy(alpha = if (glass.isDark) 0.16f else 0.72f),
                glass.dataBorder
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
        .drawWithCache {
            val cardBrush = Brush.verticalGradient(
                colors = listOf(topFrostColor, hoveredBase)
            )
            onDrawBehind {
                drawRect(brush = cardBrush)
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
        .border(width = if (selected) 1.25.dp else borderWidth, brush = rimBrush, shape = shape)
}

/**
 * Grouped sub-container inside cards (metrics strips, expandable details) using proximity and
 * soft tonal background rather than heavy nested borders.
 */
fun Modifier.crystalGroupedSurface(
    shape: Shape = RoundedCornerShape(CrystalRadii.input)
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    this
        .clip(shape)
        .background(glass.groupedSubSurface)
}

/**
 * Floating luminous chrome dock modifier for Bottom Navigation Bar and Navigation Rail.
 */
fun Modifier.crystalFloatingChrome(
    shape: Shape = RoundedCornerShape(topStart = CrystalRadii.drawer, topEnd = CrystalRadii.drawer),
    borderWidth: Dp = 0.85.dp
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val hazeActive = LocalHazeState.current != null && !glass.reducedTransparency
    val topSheen = when {
        glass.reducedTransparency -> glass.glassSurfaceElevated
        hazeActive -> if (glass.isDark) glass.glassSurfaceElevated.copy(alpha = 0.48f) else PureWhite.copy(alpha = 0.56f)
        glass.isDark -> glass.glassSurfaceElevated
        else -> PureWhite.copy(alpha = 0.86f)
    }
    val bottomSheet = if (hazeActive) {
        glass.glassSurfaceElevated.copy(alpha = (glass.glassSurfaceElevated.alpha * 0.56f).coerceIn(0.36f, 0.72f))
    } else {
        glass.glassSurfaceElevated
    }
    val hazeTint = glass.glassSurfaceElevated.copy(alpha = if (glass.isDark) 0.56f else 0.58f)
    this
        .shadow(
            elevation = 10.dp,
            shape = shape,
            clip = false,
            ambientColor = glass.shadowColor,
            spotColor = glass.shadowColor
        )
        .clip(shape)
        .crystalHazeBackdrop(tintColor = hazeTint, blurRadius = glass.intensity.hazeBlurRadius())
        .background(Brush.verticalGradient(listOf(topSheen, bottomSheet)))
        .border(
            width = borderWidth,
            brush = Brush.verticalGradient(
                colors = listOf(
                    glass.glassHighlight.copy(alpha = if (glass.isDark) 0.24f else 0.90f),
                    glass.glassBorder.copy(alpha = 0.20f)
                )
            ),
            shape = shape
        )
}

/**
 * Frosted chromatic pill modifier for filter chips, tags, and compact header action pills.
 */
fun Modifier.crystalPillSurface(
    selected: Boolean = false,
    accentTint: Color? = null,
    shape: Shape = RoundedCornerShape(CrystalRadii.pill)
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val fill = when {
        selected -> accentTint ?: MaterialTheme.colorScheme.primaryContainer
        accentTint != null -> accentTint.copy(alpha = if (glass.isDark) 0.22f else 0.20f)
        else -> glass.pillContainer
    }
    val rim = when {
        selected -> (accentTint ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.50f)
        accentTint != null -> accentTint.copy(alpha = 0.30f)
        else -> glass.pillBorder
    }
    this
        .clip(shape)
        .background(fill)
        .border(0.85.dp, rim, shape)
}

/**
 * Soft recessed crystal input container for search bars and breadcrumbs.
 */
fun Modifier.crystalInputSurface(
    shape: Shape = RoundedCornerShape(CrystalRadii.input)
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    this
        .clip(shape)
        .background(glass.recessedInputFill)
        .border(
            width = 0.85.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    glass.glassBorder.copy(alpha = 0.45f),
                    glass.glassHighlight.copy(alpha = if (glass.isDark) 0.14f else 0.72f)
                )
            ),
            shape = shape
        )
}
