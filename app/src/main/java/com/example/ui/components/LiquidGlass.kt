package com.example.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.lumo.components.Accordion
import com.example.ui.lumo.components.rememberAccordionState
import com.example.ui.theme.CrystalMotion
import com.example.ui.theme.CrystalRadii
import com.example.ui.theme.CrystalShapes
import com.example.ui.theme.CrystalSpacing
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.PureWhite
import com.example.ui.theme.crystalCardSurface
import com.example.ui.theme.crystalGlassSurface
import com.example.ui.theme.crystalGroupedSurface
import com.example.ui.theme.crystalHazeSource
import com.example.ui.theme.crystalHeroGlassSurface
import com.example.ui.theme.rememberCrystalCardModifier
import com.example.ui.theme.rememberMorphingCornerShape
import org.intellij.lang.annotations.Language
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.log10
import kotlin.math.pow
import com.example.ui.lumo.components.Switch as LumoSwitch
import com.example.ui.theme.pressScale as themePressScale
import com.example.ui.theme.staggeredEntrance as themeStaggeredEntrance

@Language("AGSL")
private const val LIQUID_CAUSTICS_AGSL = """
    uniform float2 uResolution;
    uniform float4 uPrimaryCaustic;
    uniform float4 uSecondaryCaustic;
    uniform float4 uTertiaryCaustic;
    uniform float uAlphaScale;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
        float aspect = uResolution.x / max(uResolution.y, 1.0);
        float2 p = float2(uv.x * aspect, uv.y);

        // Smooth refractive crystal waves and radial chromatic blooms
        float wave1 = sin(p.x * 3.1 + p.y * 2.4) * 0.5 + 0.5;
        float wave2 = cos(p.x * 2.2 - p.y * 3.4) * 0.5 + 0.5;

        float dPri = length(p - float2(0.84 * aspect, 0.14));
        float dSec = length(p - float2(0.18 * aspect, 0.42));
        float dTer = length(p - float2(0.76 * aspect, 0.79));
        float dMist = length(p - float2(0.32 * aspect, 0.87));

        float wPri = smoothstep(0.95, 0.0, dPri) * (0.72 + 0.28 * wave1);
        float wSec = smoothstep(0.82, 0.0, dSec) * (0.76 + 0.24 * wave2);
        float wTer = smoothstep(0.76, 0.0, dTer) * (0.78 + 0.22 * wave1);
        float wMist = smoothstep(0.72, 0.0, dMist);

        float4 col = uPrimaryCaustic * (wPri * 0.48 + wMist * 0.26)
                   + uSecondaryCaustic * (wSec * 0.42)
                   + uTertiaryCaustic * (wTer * 0.28);
        return half4(col * uAlphaScale);
    }
"""

object AetherMotion {
    val EaseOut = CrystalMotion.EaseOut
    val EaseInOut = CrystalMotion.EaseInOut
    val EaseIn = CrystalMotion.EaseIn
    const val EnterDurationMs = CrystalMotion.EnterDurationMs
    const val ExitDurationMs = CrystalMotion.ExitDurationMs
    const val DropdownDurationMs = CrystalMotion.DropdownDurationMs
    const val MoveDurationMs = CrystalMotion.MoveDurationMs
    const val PreviewSettleMs = CrystalMotion.PreviewSettleMs
    const val IconSwapMs = CrystalMotion.IconSwapMs
    const val StaggerStepMs = CrystalMotion.StaggerStepMs
    const val MaxStaggerIndex = CrystalMotion.MaxStaggerIndex
}

fun Modifier.pressScale(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    targetScale: Float = CrystalMotion.PressTargetScale
): Modifier = this.themePressScale(enabled, interactionSource, targetScale)

fun Modifier.staggeredEntrance(index: Int): Modifier =
    this.themeStaggeredEntrance(index)

@Composable
fun AetherSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val reducedMotion = LocalLiquidGlass.current.reducedMotion
    val stretchX = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(checked) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        if (reducedMotion) return@LaunchedEffect
        stretchX.snapTo(1.14f)
        stretchX.animateTo(
            targetValue = 1f,
            animationSpec = CrystalMotion.spatialFloatSpec(reducedMotion = false)
        )
    }
    LumoSwitch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier.graphicsLayer { scaleX = stretchX.value }
    )
}

/**
 * Ambient Expressive Crystal backdrop rendered on the GPU via [Modifier.drawWithCache]
 * using preset-reactive AGSL [RuntimeShader] caustics on Android 13+ with a cached Canvas
 * radial-gradient fallback on older API levels and critically damped color crossfades.
 */
@Composable
fun LiquidGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalLiquidGlass.current
    val effectsColorSpec = remember(glass.reducedMotion) {
        CrystalMotion.effectsColorSpec(glass.reducedMotion)
    }

    val canvasTop by animateColorAsState(glass.canvasTop, effectsColorSpec, label = "canvas_top")
    val canvasMid by animateColorAsState(glass.canvasMid, effectsColorSpec, label = "canvas_mid")
    val canvasBottom by animateColorAsState(glass.canvasBottom, effectsColorSpec, label = "canvas_bottom")
    val causticPrimary by animateColorAsState(glass.causticPrimary, effectsColorSpec, label = "caustic_pri")
    val causticSecondary by animateColorAsState(glass.causticSecondary, effectsColorSpec, label = "caustic_sec")
    val causticTertiary by animateColorAsState(glass.causticTertiary, effectsColorSpec, label = "caustic_ter")

    val cachedCausticsShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_CAUSTICS_AGSL) }.getOrNull()
        } else {
            null
        }
    }
    val cachedCausticsBrush = remember(cachedCausticsShader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            cachedCausticsShader?.let { ShaderBrush(it) }
        } else {
            null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .crystalHazeSource(zIndex = 0f)
                .drawWithCache {
                    val baseBrush = Brush.linearGradient(colors = listOf(canvasTop, canvasMid, canvasBottom))
                    if (glass.reducedTransparency) {
                        onDrawBehind {
                            drawRect(brush = baseBrush)
                        }
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && cachedCausticsShader != null && cachedCausticsBrush != null) {
                        val w = size.width.coerceAtLeast(1f)
                        val h = size.height.coerceAtLeast(1f)
                        cachedCausticsShader.setFloatUniform("uResolution", w, h)
                        cachedCausticsShader.setFloatUniform(
                            "uPrimaryCaustic",
                            causticPrimary.red,
                            causticPrimary.green,
                            causticPrimary.blue,
                            1f
                        )
                        cachedCausticsShader.setFloatUniform(
                            "uSecondaryCaustic",
                            causticSecondary.red,
                            causticSecondary.green,
                            causticSecondary.blue,
                            1f
                        )
                        cachedCausticsShader.setFloatUniform(
                            "uTertiaryCaustic",
                            causticTertiary.red,
                            causticTertiary.green,
                            causticTertiary.blue,
                            1f
                        )
                        cachedCausticsShader.setFloatUniform("uAlphaScale", if (glass.isDark) 0.38f else 0.90f)
                        onDrawBehind {
                            drawRect(brush = baseBrush)
                            drawRect(brush = cachedCausticsBrush)
                        }
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val orbs = createBackdropOrbBrushes(
                            w = size.width,
                            h = size.height,
                            isDark = glass.isDark,
                            primaryCaustic = causticPrimary,
                            secondaryCaustic = causticSecondary,
                            tertiaryCaustic = causticTertiary
                        )
                        onDrawBehind {
                            drawRect(brush = baseBrush)
                            orbs.forEach { (brush, center, radius) ->
                                drawCircle(brush = brush, radius = radius, center = center)
                            }
                        }
                    } else {
                        val orbs = createBackdropOrbBrushes(
                            w = size.width,
                            h = size.height,
                            isDark = glass.isDark,
                            primaryCaustic = causticPrimary,
                            secondaryCaustic = causticSecondary,
                            tertiaryCaustic = causticTertiary
                        )
                        onDrawBehind {
                            drawRect(brush = baseBrush)
                            orbs.forEach { (brush, center, radius) ->
                                drawCircle(brush = brush, radius = radius, center = center)
                            }
                        }
                    }
                }
        )
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}

private data class BackdropOrb(
    val brush: Brush,
    val center: Offset,
    val radius: Float
)

private fun createBackdropOrbBrushes(
    w: Float,
    h: Float,
    isDark: Boolean,
    primaryCaustic: Color,
    secondaryCaustic: Color,
    tertiaryCaustic: Color
): List<BackdropOrb> {
    val safeW = w.coerceAtLeast(1f)
    val topCenter = Offset(safeW * 0.85f, h * 0.12f)
    val midCenter = Offset(safeW * 0.18f, h * 0.40f)
    val bottomCenter = Offset(safeW * 0.78f, h * 0.78f)
    val ribbonCenter = Offset(safeW * 0.34f, h * 0.86f)
    return listOf(
        BackdropOrb(
            brush = Brush.radialGradient(
                colors = listOf(primaryCaustic.copy(alpha = if (isDark) 0.18f else 0.44f), Color.Transparent),
                center = topCenter,
                radius = safeW * 0.78f
            ),
            center = topCenter,
            radius = safeW * 0.78f
        ),
        BackdropOrb(
            brush = Brush.radialGradient(
                colors = listOf(secondaryCaustic.copy(alpha = if (isDark) 0.14f else 0.38f), Color.Transparent),
                center = midCenter,
                radius = safeW * 0.68f
            ),
            center = midCenter,
            radius = safeW * 0.68f
        ),
        BackdropOrb(
            brush = Brush.radialGradient(
                colors = listOf(tertiaryCaustic.copy(alpha = if (isDark) 0.12f else 0.26f), Color.Transparent),
                center = bottomCenter,
                radius = safeW * 0.66f
            ),
            center = bottomCenter,
            radius = safeW * 0.66f
        ),
        BackdropOrb(
            brush = Brush.radialGradient(
                colors = listOf(primaryCaustic.copy(alpha = if (isDark) 0.10f else 0.28f), Color.Transparent),
                center = ribbonCenter,
                radius = safeW * 0.60f
            ),
            center = ribbonCenter,
            radius = safeW * 0.60f
        )
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContentSurfaceCard(
    modifier: Modifier = Modifier,
    shape: Shape = CrystalShapes.Card,
    selected: Boolean = false,
    tonalContainer: Boolean = false,
    borderWidth: Dp = 0.75.dp,
    shadowElevation: Dp = 5.dp,
    enabled: Boolean = true,
    enablePressScale: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val cardMod = rememberCrystalCardModifier(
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
    val onSurface = MaterialTheme.colorScheme.onSurface
    val needsContentColor = LocalContentColor.current != onSurface
    Box(modifier = modifier.then(cardMod)) {
        if (needsContentColor) {
            CompositionLocalProvider(LocalContentColor provides onSurface) {
                content()
            }
        } else {
            content()
        }
    }
}

/**
 * High-refraction Liquid Glass Hero Card for flagship surfaces (storage summary,
 * capacity donut, vault gate, transfer hero, permission banner).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HeroGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = CrystalShapes.FeatureCard,
    cornerRadiusHint: Dp = CrystalRadii.featureCard,
    borderWidth: Dp = 1.1.dp,
    shadowElevation: Dp = 10.dp,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.crystalHeroGlassSurface(
            shape = shape,
            borderWidth = borderWidth,
            shadowElevation = shadowElevation,
            cornerRadiusHint = cornerRadiusHint,
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick
        )
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = CrystalShapes.Sheet,
    cornerRadiusHint: Dp = CrystalRadii.sheet,
    elevated: Boolean = false,
    tintOverride: Color? = null,
    borderWidth: Dp = 1.dp,
    shadowElevation: Dp = 12.dp,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.crystalGlassSurface(
            shape = shape,
            elevated = elevated,
            tintOverride = tintOverride,
            borderWidth = borderWidth,
            shadowElevation = shadowElevation,
            cornerRadiusHint = cornerRadiusHint,
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick
        )
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}

/**
 * Progressive-disclosure accordion section with a 48dp+ touch header, summary badge, and
 * M3E buoyant expansion & chevron physics respecting reduced-motion accessibility.
 */
@Composable
fun CrystalAccordionSection(
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    leadingIcon: ImageVector? = null,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    headerTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val glass = LocalLiquidGlass.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (glass.reducedMotion) tween(0) else CrystalMotion.spatialFloatSpec(false),
        label = "accordion_chevron"
    )

    val accordionState = rememberAccordionState(
        expanded = expanded,
        onExpandedChange = { onToggle() }
    )
    val accordionShape = RoundedCornerShape(CrystalRadii.input)

    Accordion(
        modifier = modifier
            .fillMaxWidth()
            .crystalGroupedSurface(shape = accordionShape),
        headerModifier = Modifier
            .clip(accordionShape)
            .then(if (headerTag != null) Modifier.testTag(headerTag) else Modifier),
        state = accordionState,
        animate = !glass.reducedMotion,
        headerContent = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = CrystalSpacing.md, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (leadingIcon != null) {
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = null,
                            tint = glass.customIconTint ?: MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!badgeText.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(CrystalRadii.pill))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                    )
                }
            }
        },
        bodyContent = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = CrystalSpacing.md, end = CrystalSpacing.md, bottom = CrystalSpacing.md),
                verticalArrangement = Arrangement.spacedBy(CrystalSpacing.sm),
                content = content
            )
        }
    )
}

@Composable
fun PrimaryCtaButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val glass = LocalLiquidGlass.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val morphShape = rememberMorphingCornerShape(
        morphed = pressed,
        idleRadius = CrystalRadii.card,
        morphedRadius = CrystalRadii.control
    )
    val ctaBrush = remember(enabled, glass.ctaGradientStart, glass.ctaGradientEnd) {
        if (enabled) {
            Brush.verticalGradient(listOf(glass.ctaGradientStart, glass.ctaGradientEnd))
        } else {
            null
        }
    }
    val disabledBg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.13f)
    val contentCol = if (enabled) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f)
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = morphShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            contentColor = contentCol,
            disabledContentColor = contentCol
        ),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .pressScale(enabled = enabled, interactionSource = interactionSource)
            .shadow(
                elevation = if (enabled) 5.dp else 0.dp,
                shape = morphShape,
                ambientColor = glass.shadowColor,
                spotColor = glass.shadowColor
            )
            .clip(morphShape)
            .then(
                if (ctaBrush != null) Modifier.background(ctaBrush)
                else Modifier.background(disabledBg)
            )
            .border(
                width = 0.85.dp,
                color = if (enabled) glass.glassHighlight.copy(alpha = if (glass.isDark) 0.28f else 0.62f) else Color.Transparent,
                shape = morphShape
            )
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
fun SecondaryOutlineButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val glass = LocalLiquidGlass.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val morphShape = rememberMorphingCornerShape(
        morphed = pressed,
        idleRadius = CrystalRadii.card,
        morphedRadius = CrystalRadii.control
    )
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = morphShape,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = glass.pillContainer,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(0.85.dp, glass.glassBorder.copy(alpha = if (glass.isDark) 0.44f else 0.65f)),
        contentPadding = contentPadding,
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .pressScale(enabled = enabled, interactionSource = interactionSource),
        content = content
    )
}

/**
 * In-app brand badge using ic_aether_monogram_mark inside a luminous Expressive Crystal container.
 */
@Composable
fun AetherBrandBadge(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    contentDescription: String? = "AetherFiles monogram"
) {
    val glass = LocalLiquidGlass.current
    val shape = RoundedCornerShape((size.value * 0.30f).dp)
    val badgeBrush = if (glass.isDark) {
        Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                PureWhite.copy(alpha = 0.94f),
                glass.causticPrimary.copy(alpha = 0.72f)
            )
        )
    }
    val markTint = glass.customIconTint ?: MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = 4.dp,
                shape = shape,
                ambientColor = glass.shadowColor,
                spotColor = glass.shadowColor
            )
            .clip(shape)
            .background(badgeBrush)
            .border(
                width = 0.85.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        glass.glassHighlight,
                        glass.glassBorder
                    )
                ),
                shape = shape
            )
            .testTag("aether_monogram_mark_badge"),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_aether_monogram_mark),
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(markTint),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(size * 0.16f)
        )
    }
}

private val BYTE_UNITS = arrayOf("B", "KB", "MB", "GB", "TB")
private const val MAX_DAY_CACHE_SIZE = 512
private const val TZ_REFRESH_MS = 5_000L
private val DAY_FORMAT_CACHE = ConcurrentHashMap<Long, String>(128)
@Volatile private var lastTzCheckMs: Long = 0L
@Volatile private var cachedTimeZone: TimeZone = TimeZone.getDefault()
@Volatile private var lastCacheLocaleTag: String = ""
@Volatile private var lastCacheTzId: String = ""

private val DATE_FORMATTER: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
    SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    if (bytes < 1_000L) return "$bytes B"
    val unit: String
    val divisor: Long
    when {
        bytes < 1_000_000L -> { unit = "KB"; divisor = 1_000L }
        bytes < 1_000_000_000L -> { unit = "MB"; divisor = 1_000_000L }
        bytes < 1_000_000_000_000L -> { unit = "GB"; divisor = 1_000_000_000L }
        else -> { unit = "TB"; divisor = 1_000_000_000_000L }
    }
    // Round half-up to 1 decimal place without String.format/Locale overhead
    val tenths = (bytes * 10L + divisor / 2L) / divisor
    val whole = tenths / 10L
    val frac = tenths % 10L
    return "$whole.$frac $unit"
}

fun formatTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return "Unknown"
    val now = System.currentTimeMillis()
    val diff = now - epochMs
    return when {
        diff < 60_000L -> "Just now"
        diff < 3_600_000L -> "${diff / 60_000L}m ago"
        diff < 86_400_000L -> "${diff / 3_600_000L}h ago"
        else -> {
            var tz = cachedTimeZone
            if (now - lastTzCheckMs > TZ_REFRESH_MS) {
                tz = TimeZone.getDefault()
                val localeTag = Locale.getDefault().toLanguageTag()
                val tzId = tz.id
                if (tzId != lastCacheTzId || localeTag != lastCacheLocaleTag) {
                    DAY_FORMAT_CACHE.clear()
                    lastCacheTzId = tzId
                    lastCacheLocaleTag = localeTag
                }
                cachedTimeZone = tz
                lastTzCheckMs = now
            }
            val localDayKey = Math.floorDiv(epochMs + tz.getOffset(epochMs).toLong(), 86_400_000L)
            DAY_FORMAT_CACHE[localDayKey]?.let { return it }
            val formatter = DATE_FORMATTER.get()
            val formatted = if (formatter != null) {
                formatter.timeZone = tz
                formatter.format(Date(epochMs))
            } else {
                ""
            }
            if (DAY_FORMAT_CACHE.size >= MAX_DAY_CACHE_SIZE) {
                DAY_FORMAT_CACHE.clear()
            }
            if (formatted.isNotEmpty()) {
                DAY_FORMAT_CACHE[localDayKey] = formatted
            }
            formatted
        }
    }
}
