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
import kotlinx.coroutines.launch
import org.intellij.lang.annotations.Language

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
    val reducedMotion = LocalLiquidGlass.current.reducedMotion
    if (reducedMotion) return@composed this
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) targetScale else 1f,
        animationSpec = CrystalMotion.pressScaleSpec(reducedMotion = false, isPressed = pressed),
        label = "crystal_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * M3E split-spec staggered entrance:
 * - Spatial translation settles with buoyant spring overshoot.
 * - Opacity settles critically damped (zero overshoot/shimmer).
 */
fun Modifier.staggeredEntrance(index: Int): Modifier = composed {
    val reducedMotion = LocalLiquidGlass.current.reducedMotion
    if (reducedMotion) return@composed this
    val initialOffsetPx = with(LocalDensity.current) { 12.dp.toPx() }
    val translateY = remember { Animatable(initialOffsetPx) }
    val alphaAnim = remember { Animatable(0.45f) }
    LaunchedEffect(Unit) {
        val delayMs = (index.coerceIn(0, CrystalMotion.MaxStaggerIndex) * CrystalMotion.StaggerStepMs)
        if (delayMs > 0L) delay(delayMs)
        launch {
            translateY.animateTo(
                targetValue = 0f,
                animationSpec = CrystalMotion.spatialFloatSpec(reducedMotion = false)
            )
        }
        launch {
            alphaAnim.animateTo(
                targetValue = 1f,
                animationSpec = CrystalMotion.effectsFloatSpec(reducedMotion = false)
            )
        }
    }
    this.graphicsLayer {
        this.translationY = translateY.value
        this.alpha = alphaAnim.value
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
    return RoundedCornerShape(animatedRadius.coerceAtLeast(0.dp))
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
    shape: Shape = RoundedCornerShape(CrystalRadii.sheet),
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
    val hazeActive = LocalHazeState.current != null && !glass.reducedTransparency
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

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
    val hoverBoost = if (isHovered && (onClick != null || onLongClick != null)) {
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
        .crystalHazeBackdrop(
            tintColor = hazeTint,
            blurRadius = glass.intensity.blurRadius,
            noiseFactor = glass.intensity.noiseFactor
        )
        .background(surfaceBrush)
        .then(if (mistLayer != Color.Transparent) Modifier.background(mistLayer) else Modifier)
        .then(if (hoverBoost != Color.Transparent) Modifier.background(hoverBoost) else Modifier)
        .liquidOpticsOverlay(
            glass = glass,
            cornerPx = cornerPx,
            refractionMultiplier = 1f
        )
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
 * High-refraction Liquid Glass surface tailored for flagship Hero Cards (storage banner,
 * dashboard capacity donut, vault gate, connect hero). Preserves real-time backdrop blur and
 * curved AGSL bevel refraction while anchoring typography with a gentle contrast-safe scrim.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.crystalHeroGlassSurface(
    shape: Shape = RoundedCornerShape(CrystalRadii.featureCard),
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
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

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
        .crystalHazeBackdrop(
            tintColor = hazeTint,
            blurRadius = glass.intensity.blurRadius,
            noiseFactor = glass.intensity.noiseFactor
        )
        .background(heroBrush)
        .liquidOpticsOverlay(
            glass = glass,
            cornerPx = cornerPx,
            refractionMultiplier = 1.15f
        )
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
        .border(width = borderWidth, brush = heroRimBrush, shape = shape)
}

/**
 * Shared AGSL optical bevel, chromatic rim dispersion, and directional specular sheen layer
 * with pre-API 33 cached Brush fallback.
 */
private fun Modifier.liquidOpticsOverlay(
    glass: LiquidGlassTokens,
    cornerPx: Float,
    refractionMultiplier: Float
): Modifier = this.drawWithCache {
    if (glass.reducedTransparency) {
        onDrawBehind { }
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = runCatching { RuntimeShader(LIQUID_GLASS_OPTICS_AGSL) }.getOrNull()
        if (shader != null) {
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
            val shaderBrush = ShaderBrush(shader)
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
    val rimPrimary = MaterialTheme.colorScheme.primary
    val rimBrush = remember(selected, rimPrimary, glass.glassHighlight, glass.dataBorder, glass.isDark) {
        if (selected) {
            Brush.linearGradient(
                colors = listOf(
                    rimPrimary.copy(alpha = 0.78f),
                    rimPrimary.copy(alpha = 0.44f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    glass.glassHighlight.copy(alpha = if (glass.isDark) 0.18f else 0.76f),
                    glass.dataBorder
                )
            )
        }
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
 * Floating luminous Liquid Glass chrome modifier for the detached Pill Dock and Navigation Rail.
 */
fun Modifier.crystalFloatingChrome(
    shape: Shape = RoundedCornerShape(CrystalRadii.dock),
    borderWidth: Dp = 1.dp,
    cornerRadiusHint: Dp = CrystalRadii.dock
): Modifier = composed {
    val glass = LocalLiquidGlass.current
    val density = LocalDensity.current
    val cornerPx = with(density) { cornerRadiusHint.toPx() }
    val hazeActive = LocalHazeState.current != null && !glass.reducedTransparency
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
    this
        .shadow(
            elevation = 16.dp,
            shape = shape,
            clip = false,
            ambientColor = glass.shadowColor,
            spotColor = glass.shadowColor
        )
        .clip(shape)
        .crystalHazeBackdrop(
            tintColor = hazeTint,
            blurRadius = glass.intensity.blurRadius,
            noiseFactor = glass.intensity.noiseFactor
        )
        .background(dockBrush)
        .liquidOpticsOverlay(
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
    shape: Shape = RoundedCornerShape(CrystalRadii.pill)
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
                    glass.glassHighlight.copy(alpha = if (glass.isDark) 0.16f else 0.76f)
                )
            ),
            shape = shape
        )
}
