package com.example.ui.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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

/**
 * Pre-allocated shape singletons matching [CrystalRadii] so hot list rows, chips, and cards
 * avoid allocating a new [RoundedCornerShape] on every recomposition.
 */
@Immutable
object CrystalShapes {
    val Badge = RoundedCornerShape(CrystalRadii.badge)
    val ChipSelected = RoundedCornerShape(CrystalRadii.chipSelected)
    val Control = RoundedCornerShape(CrystalRadii.control)
    val Input = RoundedCornerShape(CrystalRadii.input)
    val ChipIdle = RoundedCornerShape(CrystalRadii.chipIdle)
    val Card = RoundedCornerShape(CrystalRadii.card)
    val FeatureCard = RoundedCornerShape(CrystalRadii.featureCard)
    val Drawer = RoundedCornerShape(CrystalRadii.drawer)
    val Sheet = RoundedCornerShape(CrystalRadii.sheet)
    val Dialog = RoundedCornerShape(CrystalRadii.dialog)
    val Dock = RoundedCornerShape(CrystalRadii.dock)
    val Pill = RoundedCornerShape(CrystalRadii.pill)
    val Thumb10 = RoundedCornerShape(10.dp)
    val Thumb12 = RoundedCornerShape(12.dp)
}

/**
 * Per-surface holder that compiles an AGSL [RuntimeShader] at most once for the lifetime of a
 * mounted glass surface instead of recompiling on every resize, hover, or theme crossfade.
 */
private class CachedOpticsShader {
    val shader: RuntimeShader? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching { RuntimeShader(LIQUID_GLASS_OPTICS_AGSL) }.getOrNull()
    } else {
        null
    }
    val brush: ShaderBrush? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        shader?.let { ShaderBrush(it) }
    } else {
        null
    }
}

@Language("AGSL")
private const val LIQUID_GLASS_OPTICS_AGSL = """
    uniform float2 uResolution;
    uniform float uCornerRadius;
    uniform float uRefraction;
    uniform float4 uHighlightColor;
    uniform float4 uCausticPrimary;
    uniform float4 uCausticSecondary;

    float sdRoundedBox(float2 p, float2 b, float r) {
        float2 q = abs(p) - b + float2(r, r);
        return length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - r;
    }

    half4 main(float2 fragCoord) {
        float2 halfSize = max(uResolution * 0.5, float2(1.0, 1.0));
        float r = min(uCornerRadius, min(halfSize.x, halfSize.y));
        float2 p = fragCoord - halfSize;

        float sd = sdRoundedBox(p, halfSize, r);
        float inset = max(0.0, -sd);

        // Outward surface normal near rounded bezel for directional light & lensing
        float2 q = abs(p) - (halfSize - float2(r, r));
        float2 signP = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
        float2 rawNormal = (q.x > 0.0 || q.y > 0.0)
            ? max(q, float2(0.0, 0.0)) * signP
            : (abs(q.x) < abs(q.y) ? float2(signP.x, 0.0) : float2(0.0, signP.y));
        float2 normal = normalize(rawNormal + float2(0.0001, 0.0001));

        float2 topLeftLight = normalize(float2(-0.55, -0.84));
        float keyLight = clamp(dot(normal, topLeftLight), 0.0, 1.0);
        float bounceLight = clamp(dot(normal, float2(0.55, 0.84)), 0.0, 1.0);

        float bezelBand = smoothstep(18.0, 0.0, inset);
        float crispRim = smoothstep(4.5, 0.0, inset);

        // Subtle chromatic dispersion split along curved glass rim
        float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
        float diagSweep = smoothstep(0.0, 0.78, 1.0 - (uv.x * 0.62 + uv.y * 0.54));
        float prismWave = 0.5 + 0.5 * sin((uv.x - uv.y) * 9.0);

        float specular = (crispRim * (0.35 + 0.65 * keyLight) + bezelBand * keyLight * 0.34) * uRefraction;
        float internalGlow = bezelBand * bounceLight * 0.38 * uRefraction;
        float prismRim = crispRim * (0.28 + 0.72 * prismWave) * uRefraction;

        float4 col = uHighlightColor * (specular + diagSweep * 0.20)
                   + uCausticPrimary * (internalGlow + prismRim * 0.42)
                   + uCausticSecondary * (prismRim * 0.32 + smoothstep(0.40, 1.0, uv.x * 0.45 + uv.y * 0.55) * 0.25);

        return half4(col);
    }
"""

/**
 * Tactile M3E press weight: compresses quickly to [targetScale] on touch and rebounds with
 * buoyant Liquid Glass overshoot on release.
 */
fun Modifier.pressScale(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    targetScale: Float = CrystalMotion.PressTargetScale
): Modifier = composed {
    if (!enabled) return@composed this
    val reducedMotion = LocalLiquidGlass.current.reducedMotion
    if (reducedMotion) return@composed this
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (pressed) targetScale else 1f,
        animationSpec = CrystalMotion.pressScaleSpec(reducedMotion = false, isPressed = pressed),
        label = "crystal_press_scale"
    )
    this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

/**
 * Lightweight M3E staggered entrance driven by a single [Animatable] read exclusively in the
 * GPU [graphicsLayer] draw phase (zero child coroutines, zero relayout/recomposition per frame).
 */
fun Modifier.staggeredEntrance(index: Int): Modifier = composed {
    val reducedMotion = LocalLiquidGlass.current.reducedMotion
    if (reducedMotion || index > 5) return@composed this
    val initialOffsetPx = with(LocalDensity.current) { 10.dp.toPx() }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val delayMs = (index.coerceIn(0, 5) * 20L)
        if (delayMs > 0L) delay(delayMs)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = CrystalMotion.effectsFloatSpec(reducedMotion = false)
        )
    }
    this.graphicsLayer {
        val p = progress.value
        translationY = initialOffsetPx * (1f - p)
        alpha = 0.65f + (0.35f * p)
    }
}

/**
 * M3E corner-radius shape morphing helper transitioning smoothly between pill and squircle
 * using buoyant spatial spring physics.
 */
@Composable
fun rememberMorphingCornerShape(
    morphed: Boolean,
    idleRadius: Dp = CrystalRadii.chipIdle,
    morphedRadius: Dp = CrystalRadii.chipSelected
): Shape {
    val reducedMotion = LocalLiquidGlass.current.reducedMotion
    val targetRadius = if (morphed) {
        morphedRadius.coerceAtLeast(0.dp)
    } else {
        idleRadius.coerceAtLeast(0.dp)
    }
    val animatedRadius by animateDpAsState(
        targetValue = targetRadius,
        animationSpec = CrystalMotion.spatialDpSpec(reducedMotion),
        label = "crystal_shape_morph"
    )
    return remember(animatedRadius) { RoundedCornerShape(animatedRadius.coerceAtLeast(0.dp)) }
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

/**
 * Applies hardware-accelerated Haze backdrop blur behind translucent Expressive Crystal
 * surfaces using calibrated blur radius and frost micro-grain per [GlassIntensity].
 */
fun Modifier.crystalHazeBackdrop(
    tintColor: Color,
    blurRadius: Dp,
    noiseFactor: Float = 0.03f
): Modifier = composed {
    val hazeState = LocalHazeState.current
    val glass = LocalLiquidGlass.current
    if (hazeState != null && !glass.reducedTransparency) {
        val fallbackBg = tintColor.copy(
            alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.14f else 0.90f
        )
        this.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = fallbackBg,
                tint = HazeTint(tintColor),
                blurRadius = blurRadius,
                noiseFactor = noiseFactor
            )
        )
    } else {
        this
    }
}

/**
 * Translucent Control Layer modifier for floating drawers, bars, overlays, and dialogs.
 * Pairs real-time Haze backdrop blurring with [Modifier.drawWithCache] + AGSL [RuntimeShader]
 * curved bezel refraction & directional specular highlights on Android 13+.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.crystalGlassSurface(
    shape: Shape = CrystalShapes.Sheet,
    elevated: Boolean = false,
    tintOverride: Color? = null,
    borderWidth: Dp = 1.dp,
    shadowElevation: Dp = 12.dp,
    cornerRadiusHint: Dp = CrystalRadii.sheet,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val density = LocalDensity.current
    val cornerPx = with(density) { cornerRadiusHint.toPx() }
    val hazeState = LocalHazeState.current
    val hazeActive = hazeState != null && !glass.reducedTransparency
    val isInteractive = onClick != null || onLongClick != null
    val interactionSource = if (isInteractive) remember { MutableInteractionSource() } else null
    val isHovered = if (isInteractive && interactionSource != null) {
        interactionSource.collectIsHoveredAsState().value
    } else {
        false
    }
    val cachedShader = remember { CachedOpticsShader() }

    val rawFill = tintOverride ?: if (elevated) glass.glassSurfaceElevated else glass.glassSurface
    // Crystal mode keeps tint optically transparent so blurred colors stay vibrant (saturation boost feel)
    val baseFill = when {
        glass.reducedTransparency -> rawFill.copy(alpha = 0.99f)
        hazeActive && tintOverride == null -> {
            val scale = when (glass.intensity) {
                GlassIntensity.CRYSTAL -> 0.54f
                GlassIntensity.FROSTED -> 0.74f
                GlassIntensity.SUBTLE -> 0.58f
            }
            rawFill.copy(alpha = (rawFill.alpha * scale).coerceIn(0.18f, 0.72f))
        }
        else -> rawFill
    }
    val hazeTintAlpha = when (glass.intensity) {
        GlassIntensity.CRYSTAL -> if (glass.isDark) 0.24f else 0.22f
        GlassIntensity.FROSTED -> if (glass.isDark) 0.56f else 0.58f
        GlassIntensity.SUBTLE -> if (glass.isDark) 0.34f else 0.36f
    }
    val hazeTint = (tintOverride ?: rawFill).copy(alpha = hazeTintAlpha)
    val mistLayer = if (glass.reducedTransparency || tintOverride != null) Color.Transparent else glass.glassMistTint
    val hoverBoost = if (isHovered && isInteractive) {
        if (glass.isDark) Color.White.copy(alpha = 0.08f)
        else MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)
    } else {
        Color.Transparent
    }

    val sheenTop = if (glass.isDark) {
        lerp(baseFill, Color.White, 0.12f).copy(alpha = (baseFill.alpha + 0.08f).coerceAtMost(0.92f))
    } else {
        Color.White.copy(alpha = (baseFill.alpha + 0.16f).coerceAtMost(0.94f))
    }
    val bottomEdge = baseFill.copy(
        alpha = (baseFill.alpha * 0.92f).coerceAtLeast(if (glass.reducedTransparency) 0.98f else 0.18f)
    )
    val surfaceBrush = remember(tintOverride, sheenTop, baseFill, bottomEdge) {
        Brush.verticalGradient(
            colors = listOf(
                if (tintOverride != null) baseFill else sheenTop,
                baseFill,
                bottomEdge
            )
        )
    }
    val rimBrush = remember(glass.glassHighlight, glass.glassBorder, glass.causticPrimary, glass.isDark) {
        Brush.linearGradient(
            colors = listOf(
                glass.glassHighlight,
                glass.glassBorder,
                glass.causticPrimary.copy(alpha = if (glass.isDark) 0.30f else 0.52f)
            )
        )
    }
    val hazeModifier = if (hazeActive && hazeState != null) {
        val fallbackBg = hazeTint.copy(
            alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.14f else 0.90f
        )
        Modifier.hazeEffect(
            state = hazeState,
            style = remember(fallbackBg, hazeTint, glass.intensity) {
                HazeStyle(
                    backgroundColor = fallbackBg,
                    tint = HazeTint(hazeTint),
                    blurRadius = glass.intensity.blurRadius,
                    noiseFactor = glass.intensity.noiseFactor
                )
            }
        )
    } else {
        Modifier
    }

    this
        .then(if (isInteractive && interactionSource != null) Modifier.pressScale(enabled = enabled, interactionSource = interactionSource) else Modifier)
        .then(
            if (shadowElevation > 0.dp) {
                Modifier.shadow(
                    elevation = shadowElevation,
                    shape = shape,
                    clip = false,
                    ambientColor = glass.shadowColor,
                    spotColor = glass.shadowColor
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .then(hazeModifier)
        .background(surfaceBrush)
        .then(if (mistLayer != Color.Transparent) Modifier.background(mistLayer) else Modifier)
        .then(if (hoverBoost != Color.Transparent) Modifier.background(hoverBoost) else Modifier)
        .liquidOpticsOverlay(
            cachedShader = cachedShader,
            glass = glass,
            cornerPx = cornerPx,
            refractionMultiplier = 1f
        )
        .then(
            if (isInteractive && interactionSource != null) {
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
 * High-refraction Liquid Glass surface tailored for flagship Hero Cards (storage banner,
 * dashboard capacity donut, vault gate, connect hero). Preserves real-time backdrop blur and
 * curved AGSL bevel refraction while anchoring typography with a gentle contrast-safe scrim.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.crystalHeroGlassSurface(
    shape: Shape = CrystalShapes.FeatureCard,
    borderWidth: Dp = 1.1.dp,
    shadowElevation: Dp = 10.dp,
    cornerRadiusHint: Dp = CrystalRadii.featureCard,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val density = LocalDensity.current
    val cornerPx = with(density) { cornerRadiusHint.toPx() }
    val hazeState = LocalHazeState.current
    val hazeActive = hazeState != null && !glass.reducedTransparency
    val isInteractive = onClick != null || onLongClick != null
    val interactionSource = if (isInteractive) remember { MutableInteractionSource() } else null
    val isHovered = if (isInteractive && interactionSource != null) {
        interactionSource.collectIsHoveredAsState().value
    } else {
        false
    }
    val cachedShader = remember { CachedOpticsShader() }

    val heroFill = glass.heroSurface
    val scrim = glass.heroScrim
    val hazeTintAlpha = when (glass.intensity) {
        GlassIntensity.CRYSTAL -> if (glass.isDark) 0.26f else 0.24f
        GlassIntensity.FROSTED -> if (glass.isDark) 0.56f else 0.58f
        GlassIntensity.SUBTLE -> if (glass.isDark) 0.36f else 0.38f
    }
    val hazeTint = glass.heroSurface.copy(alpha = hazeTintAlpha)

    val heroBrush = remember(heroFill, scrim, isHovered, glass.isDark) {
        val hoverShift = if (isHovered) 0.05f else 0f
        Brush.verticalGradient(
            colors = listOf(
                lerp(heroFill, scrim, 0.42f + hoverShift),
                lerp(heroFill, scrim, 0.72f + hoverShift),
                lerp(heroFill, scrim, 0.56f + hoverShift)
            )
        )
    }
    val heroRimBrush = remember(glass.glassHighlight, glass.heroBorder, glass.causticPrimary, glass.causticSecondary) {
        Brush.linearGradient(
            colors = listOf(
                glass.glassHighlight,
                glass.heroBorder,
                glass.causticPrimary.copy(alpha = 0.52f),
                glass.causticSecondary.copy(alpha = 0.38f)
            )
        )
    }
    val hazeModifier = if (hazeActive && hazeState != null) {
        val fallbackBg = hazeTint.copy(
            alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.14f else 0.90f
        )
        Modifier.hazeEffect(
            state = hazeState,
            style = remember(fallbackBg, hazeTint, glass.intensity) {
                HazeStyle(
                    backgroundColor = fallbackBg,
                    tint = HazeTint(hazeTint),
                    blurRadius = glass.intensity.blurRadius,
                    noiseFactor = glass.intensity.noiseFactor
                )
            }
        )
    } else {
        Modifier
    }

    this
        .then(if (isInteractive && interactionSource != null) Modifier.pressScale(enabled = enabled, interactionSource = interactionSource) else Modifier)
        .then(
            if (shadowElevation > 0.dp) {
                Modifier.shadow(
                    elevation = shadowElevation,
                    shape = shape,
                    clip = false,
                    ambientColor = glass.shadowColor,
                    spotColor = glass.shadowColor
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .then(hazeModifier)
        .background(heroBrush)
        .liquidOpticsOverlay(
            cachedShader = cachedShader,
            glass = glass,
            cornerPx = cornerPx,
            refractionMultiplier = 1.15f
        )
        .then(
            if (isInteractive && interactionSource != null) {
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
        .border(width = borderWidth, brush = heroRimBrush, shape = shape)
}

/**
 * Shared AGSL optical bevel, chromatic rim dispersion, and directional specular sheen layer
 * reusing a per-surface [CachedOpticsShader] with pre-API 33 cached Brush fallback.
 */
private fun Modifier.liquidOpticsOverlay(
    cachedShader: CachedOpticsShader,
    glass: LiquidGlassTokens,
    cornerPx: Float,
    refractionMultiplier: Float
): Modifier = this.drawWithCache {
    if (glass.reducedTransparency) {
        onDrawBehind { }
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = cachedShader.shader
        val shaderBrush = cachedShader.brush
        if (shader != null && shaderBrush != null) {
            shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            shader.setFloatUniform("uCornerRadius", cornerPx.coerceAtLeast(4f))
            shader.setFloatUniform(
                "uRefraction",
                (glass.intensity.refractionStrength * refractionMultiplier).coerceIn(0.15f, 1.4f)
            )
            val hiAlpha = if (glass.isDark) 0.14f else 0.30f
            val c1Alpha = if (glass.isDark) 0.08f else 0.14f
            val c2Alpha = if (glass.isDark) 0.06f else 0.10f
            shader.setFloatUniform("uHighlightColor", 1f, 1f, 1f, hiAlpha)
            shader.setFloatUniform(
                "uCausticPrimary",
                glass.causticPrimary.red,
                glass.causticPrimary.green,
                glass.causticPrimary.blue,
                c1Alpha
            )
            shader.setFloatUniform(
                "uCausticSecondary",
                glass.causticSecondary.red,
                glass.causticSecondary.green,
                glass.causticSecondary.blue,
                c2Alpha
            )
            onDrawBehind { drawRect(brush = shaderBrush) }
        } else {
            val fallbackBrush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (glass.isDark) 0.09f else 0.28f),
                    Color.Transparent,
                    glass.causticPrimary.copy(alpha = if (glass.isDark) 0.05f else 0.12f)
                ),
                start = Offset.Zero,
                end = Offset(size.width * 0.85f, size.height * 0.65f)
            )
            onDrawBehind { drawRect(brush = fallbackBrush) }
        }
    } else {
        val sheenBrush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = if (glass.isDark) 0.09f else 0.28f),
                Color.Transparent,
                glass.causticPrimary.copy(alpha = if (glass.isDark) 0.05f else 0.12f)
            ),
            start = Offset.Zero,
            end = Offset(size.width * 0.85f, size.height * 0.65f)
        )
        onDrawBehind { drawRect(brush = sheenBrush) }
    }
}

/**
 * High-Contrast Content / Data Surface card modifier for file rows, charts, and dense panels.
 * Uses crisp data surface opacity and subtle hairline rims so text & telemetry stay >= 4.5:1 legible.
 */
/**
 * Cached brushes shared across all visible cards of a given [LiquidGlassTokens] + color scheme
 * to avoid allocating new [Brush] shaders on every scrolling row bind.
 */
@Immutable
internal data class CrystalCardBrushes(
    val normalBg: Brush,
    val tonalBg: Brush,
    val selectedBg: Brush,
    val normalRim: Brush,
    val selectedRim: Brush
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberCrystalCardModifier(
    shape: Shape = CrystalShapes.Card,
    selected: Boolean = false,
    tonalContainer: Boolean = false,
    borderWidth: Dp = 0.75.dp,
    shadowElevation: Dp = 5.dp,
    enabled: Boolean = true,
    enablePressScale: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
): Modifier {
    val glass = LocalLiquidGlass.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val brushes = remember(glass.dataSurface, glass.dataSurfaceTonal, glass.glassHighlight, glass.dataBorder, glass.isDark, primaryColor, primaryContainer) {
        val topMix = if (glass.isDark) Color.White else PureWhite
        val topAlpha = if (glass.isDark) 0.04f else 0.35f
        val normalBase = glass.dataSurface
        val tonalBase = glass.dataSurfaceTonal
        val selectedBase = lerp(normalBase, primaryContainer, 0.42f)
        CrystalCardBrushes(
            normalBg = Brush.verticalGradient(listOf(lerp(normalBase, topMix, topAlpha), normalBase)),
            tonalBg = Brush.verticalGradient(listOf(lerp(tonalBase, topMix, topAlpha), tonalBase)),
            selectedBg = Brush.verticalGradient(listOf(lerp(selectedBase, topMix, topAlpha), selectedBase)),
            normalRim = Brush.linearGradient(
                listOf(
                    glass.glassHighlight.copy(alpha = if (glass.isDark) 0.18f else 0.76f),
                    glass.dataBorder
                )
            ),
            selectedRim = Brush.linearGradient(
                listOf(primaryColor.copy(alpha = 0.78f), primaryColor.copy(alpha = 0.44f))
            )
        )
    }

    val isInteractive = onClick != null || onLongClick != null
    val cardBrush = when {
        selected -> brushes.selectedBg
        tonalContainer -> brushes.tonalBg
        else -> brushes.normalBg
    }
    val rimBrush = if (selected) brushes.selectedRim else brushes.normalRim
    val effectiveElevation = if (shadowElevation > 0.dp && selected) shadowElevation + 2.dp else shadowElevation
    val effectiveBorderWidth = if (selected) 1.25.dp else borderWidth

    var mod: Modifier = Modifier
    if (effectiveElevation > 0.dp) {
        mod = mod.shadow(
            elevation = effectiveElevation,
            shape = shape,
            clip = false,
            ambientColor = glass.shadowColor,
            spotColor = glass.shadowColor
        )
    }
    if (isInteractive) {
        val interactionSource = remember { MutableInteractionSource() }
        if (enablePressScale && enabled && !glass.reducedMotion) {
            val pressed by interactionSource.collectIsPressedAsState()
            val scaleState = animateFloatAsState(
                targetValue = if (pressed) CrystalMotion.PressTargetScale else 1f,
                animationSpec = CrystalMotion.pressScaleSpec(reducedMotion = false, isPressed = pressed),
                label = "card_press_scale"
            )
            mod = mod.graphicsLayer {
                val s = scaleState.value
                if (s != 1f) {
                    scaleX = s
                    scaleY = s
                }
            }
        }
        val indication = LocalIndication.current
        mod = mod
            .clip(shape)
            .background(cardBrush)
            .combinedClickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = indication,
                onClick = { onClick?.invoke() },
                onLongClick = onLongClick
            )
            .border(width = effectiveBorderWidth, brush = rimBrush, shape = shape)
    } else {
        mod = mod
            .clip(shape)
            .background(cardBrush)
            .border(width = effectiveBorderWidth, brush = rimBrush, shape = shape)
    }
    return mod
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.crystalCardSurface(
    shape: Shape = CrystalShapes.Card,
    selected: Boolean = false,
    tonalContainer: Boolean = false,
    borderWidth: Dp = 0.75.dp,
    shadowElevation: Dp = 5.dp,
    enabled: Boolean = true,
    enablePressScale: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
): Modifier = composed {
    this.then(
        rememberCrystalCardModifier(
            shape = shape,
            selected = selected,
            tonalContainer = tonalContainer,
            borderWidth = borderWidth,
            shadowElevation = shadowElevation,
            enabled = enabled,
            enablePressScale = enablePressScale,
            onClick = onClick,
            onLongClick = onLongClick
        )
    )
}

/**
 * Grouped sub-container inside cards (metrics strips, expandable details) using proximity and
 * soft tonal background rather than heavy nested borders.
 */
fun Modifier.crystalGroupedSurface(
    shape: Shape = CrystalShapes.Input
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    this
        .clip(shape)
        .background(glass.groupedSubSurface)
}

/**
 * Floating luminous Liquid Glass chrome modifier for the detached Pill Dock and Navigation Rail.
 */
fun Modifier.crystalFloatingChrome(
    shape: Shape = CrystalShapes.Dock,
    borderWidth: Dp = 1.dp,
    cornerRadiusHint: Dp = CrystalRadii.dock
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val density = LocalDensity.current
    val cornerPx = with(density) { cornerRadiusHint.toPx() }
    val hazeState = LocalHazeState.current
    val hazeActive = hazeState != null && !glass.reducedTransparency
    val cachedShader = remember { CachedOpticsShader() }
    val topSheen = when {
        glass.reducedTransparency -> glass.glassSurfaceElevated
        hazeActive -> when (glass.intensity) {
            GlassIntensity.CRYSTAL -> if (glass.isDark) glass.glassSurfaceElevated.copy(alpha = 0.28f) else PureWhite.copy(alpha = 0.34f)
            GlassIntensity.FROSTED -> if (glass.isDark) glass.glassSurfaceElevated.copy(alpha = 0.54f) else PureWhite.copy(alpha = 0.62f)
            GlassIntensity.SUBTLE -> if (glass.isDark) glass.glassSurfaceElevated.copy(alpha = 0.42f) else PureWhite.copy(alpha = 0.48f)
        }
        glass.isDark -> glass.glassSurfaceElevated
        else -> PureWhite.copy(alpha = 0.86f)
    }
    val bottomSheet = when {
        glass.reducedTransparency -> glass.glassSurfaceElevated
        hazeActive -> when (glass.intensity) {
            GlassIntensity.CRYSTAL -> glass.glassSurfaceElevated.copy(alpha = if (glass.isDark) 0.22f else 0.24f)
            GlassIntensity.FROSTED -> glass.glassSurfaceElevated.copy(alpha = if (glass.isDark) 0.50f else 0.54f)
            GlassIntensity.SUBTLE -> glass.glassSurfaceElevated.copy(alpha = if (glass.isDark) 0.36f else 0.38f)
        }
        else -> glass.glassSurfaceElevated
    }
    val hazeTintAlpha = when (glass.intensity) {
        GlassIntensity.CRYSTAL -> if (glass.isDark) 0.24f else 0.22f
        GlassIntensity.FROSTED -> if (glass.isDark) 0.56f else 0.58f
        GlassIntensity.SUBTLE -> if (glass.isDark) 0.36f else 0.38f
    }
    val hazeTint = glass.glassSurfaceElevated.copy(alpha = hazeTintAlpha)
    val dockBrush = remember(topSheen, bottomSheet) {
        Brush.verticalGradient(listOf(topSheen, bottomSheet))
    }
    val dockRimBrush = remember(glass.glassHighlight, glass.glassBorder, glass.causticPrimary, glass.isDark) {
        Brush.linearGradient(
            colors = listOf(
                glass.glassHighlight.copy(alpha = if (glass.isDark) 0.32f else 0.94f),
                glass.glassBorder,
                glass.causticPrimary.copy(alpha = if (glass.isDark) 0.28f else 0.54f)
            )
        )
    }
    val hazeModifier = if (hazeActive && hazeState != null) {
        val fallbackBg = hazeTint.copy(
            alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.14f else 0.90f
        )
        Modifier.hazeEffect(
            state = hazeState,
            style = remember(fallbackBg, hazeTint, glass.intensity) {
                HazeStyle(
                    backgroundColor = fallbackBg,
                    tint = HazeTint(hazeTint),
                    blurRadius = glass.intensity.blurRadius,
                    noiseFactor = glass.intensity.noiseFactor
                )
            }
        )
    } else {
        Modifier
    }
    this
        .shadow(
            elevation = 16.dp,
            shape = shape,
            clip = false,
            ambientColor = glass.shadowColor,
            spotColor = glass.shadowColor
        )
        .clip(shape)
        .then(hazeModifier)
        .background(dockBrush)
        .liquidOpticsOverlay(
            cachedShader = cachedShader,
            glass = glass,
            cornerPx = cornerPx,
            refractionMultiplier = 1.20f
        )
        .border(width = borderWidth, brush = dockRimBrush, shape = shape)
}

/**
 * Frosted chromatic pill modifier for filter chips, tags, and compact header action pills.
 */
fun Modifier.crystalPillSurface(
    selected: Boolean = false,
    accentTint: Color? = null,
    shape: Shape = CrystalShapes.Pill
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val fill = when {
        selected -> accentTint ?: MaterialTheme.colorScheme.primaryContainer
        accentTint != null -> accentTint.copy(alpha = if (glass.isDark) 0.22f else 0.20f)
        else -> glass.pillContainer
    }
    val rim = when {
        selected -> (accentTint ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.54f)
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
    shape: Shape = CrystalShapes.Input
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val inputBorderBrush = remember(glass.glassBorder, glass.glassHighlight, glass.isDark) {
        Brush.verticalGradient(
            colors = listOf(
                glass.glassBorder.copy(alpha = 0.45f),
                glass.glassHighlight.copy(alpha = if (glass.isDark) 0.16f else 0.76f)
            )
        )
    }
    this
        .clip(shape)
        .background(glass.recessedInputFill)
        .border(
            width = 0.85.dp,
            brush = inputBorderBrush,
            shape = shape
        )
}
