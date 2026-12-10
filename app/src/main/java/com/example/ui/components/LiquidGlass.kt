package com.example.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CrystalMint
import com.example.ui.theme.CrystalMotion
import com.example.ui.theme.CrystalRadii
import com.example.ui.theme.CrystalSpacing
import com.example.ui.theme.DarkCrystalBg
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.PastelCoral
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SkyMistSoft
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.crystalCardSurface
import com.example.ui.theme.crystalGlassSurface
import com.example.ui.theme.crystalGroupedSurface
import com.example.ui.theme.pressScale as themePressScale
import com.example.ui.theme.staggeredEntrance as themeStaggeredEntrance
import org.intellij.lang.annotations.Language
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

@Language("AGSL")
private const val LIQUID_CAUSTICS_AGSL = """
    uniform float2 uResolution;
    uniform float4 uMint;
    uniform float4 uLavender;
    uniform float4 uCoral;
    uniform float uAlphaScale;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
        float aspect = uResolution.x / max(uResolution.y, 1.0);
        float2 p = float2(uv.x * aspect, uv.y);

        // Smooth refractive crystal waves and radial pastel blooms
        float wave1 = sin(p.x * 3.1 + p.y * 2.4) * 0.5 + 0.5;
        float wave2 = cos(p.x * 2.2 - p.y * 3.4) * 0.5 + 0.5;

        float dMint = length(p - float2(0.84 * aspect, 0.14));
        float dLav = length(p - float2(0.18 * aspect, 0.42));
        float dCoral = length(p - float2(0.76 * aspect, 0.79));
        float dMist = length(p - float2(0.32 * aspect, 0.87));

        float wMint = smoothstep(0.95, 0.0, dMint) * (0.72 + 0.28 * wave1);
        float wLav = smoothstep(0.82, 0.0, dLav) * (0.76 + 0.24 * wave2);
        float wCoral = smoothstep(0.76, 0.0, dCoral) * (0.78 + 0.22 * wave1);
        float wMist = smoothstep(0.72, 0.0, dMist);

        float4 col = uMint * (wMint * 0.46 + wMist * 0.28)
                   + uLavender * (wLav * 0.40)
                   + uCoral * (wCoral * 0.24);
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
        stretchX.snapTo(1.10f)
        stretchX.animateTo(
            1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
        )
    }
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier.graphicsLayer { scaleX = stretchX.value }
    )
}

/**
 * Ambient Expressive Crystal backdrop rendered on the GPU via [Modifier.drawWithCache]
 * using AGSL [RuntimeShader] caustics on Android 13+ with a cached Canvas radial-gradient
 * fallback on older API levels and a clean solid tone when reduced-transparency is active.
 */
@Composable
fun LiquidGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalLiquidGlass.current
    val bgColor = MaterialTheme.colorScheme.background
    val midTone = when {
        glass.hasCustomBackground && glass.isDark -> lerp(bgColor, Color.White, 0.06f)
        glass.hasCustomBackground -> lerp(bgColor, Color.Black, 0.04f)
        glass.isDark -> Color(0xFF132229)
        else -> SkyMistSoft
    }
    val lowerTone = when {
        glass.hasCustomBackground && glass.isDark -> lerp(bgColor, Color.Black, 0.14f)
        glass.hasCustomBackground -> lerp(bgColor, MaterialTheme.colorScheme.primary, 0.06f)
        glass.isDark -> DarkCrystalBg
        else -> Color(0xFFEDF6FA)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val baseBrush = Brush.linearGradient(colors = listOf(bgColor, midTone, lowerTone))
                if (glass.reducedTransparency) {
                    onDrawBehind {
                        drawRect(brush = baseBrush)
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val shader = runCatching { RuntimeShader(LIQUID_CAUSTICS_AGSL) }.getOrNull()
                    if (shader != null) {
                        val w = size.width.coerceAtLeast(1f)
                        val h = size.height.coerceAtLeast(1f)
                        shader.setFloatUniform("uResolution", w, h)
                        shader.setFloatUniform("uMint", CrystalMint.red, CrystalMint.green, CrystalMint.blue, 1f)
                        shader.setFloatUniform("uLavender", SoftLavender.red, SoftLavender.green, SoftLavender.blue, 1f)
                        shader.setFloatUniform("uCoral", PastelCoral.red, PastelCoral.green, PastelCoral.blue, 1f)
                        shader.setFloatUniform("uAlphaScale", if (glass.isDark) 0.34f else 0.92f)
                        val shaderBrush = ShaderBrush(shader)
                        onDrawBehind {
                            drawRect(brush = baseBrush)
                            drawRect(brush = shaderBrush)
                        }
                    } else {
                        val orbs = createBackdropOrbBrushes(size.width, size.height, glass.isDark)
                        onDrawBehind {
                            drawRect(brush = baseBrush)
                            orbs.forEach { (brush, center, radius) ->
                                drawCircle(brush = brush, radius = radius, center = center)
                            }
                        }
                    }
                } else {
                    val orbs = createBackdropOrbBrushes(size.width, size.height, glass.isDark)
                    onDrawBehind {
                        drawRect(brush = baseBrush)
                        orbs.forEach { (brush, center, radius) ->
                            drawCircle(brush = brush, radius = radius, center = center)
                        }
                    }
                }
            }
    ) {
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

private fun createBackdropOrbBrushes(w: Float, h: Float, isDark: Boolean): List<BackdropOrb> {
    val safeW = w.coerceAtLeast(1f)
    val topCenter = Offset(safeW * 0.85f, h * 0.12f)
    val midCenter = Offset(safeW * 0.18f, h * 0.40f)
    val bottomCenter = Offset(safeW * 0.78f, h * 0.78f)
    val ribbonCenter = Offset(safeW * 0.34f, h * 0.86f)
    return listOf(
        BackdropOrb(
            brush = Brush.radialGradient(
                colors = listOf(CrystalMint.copy(alpha = if (isDark) 0.16f else 0.42f), Color.Transparent),
                center = topCenter,
                radius = safeW * 0.78f
            ),
            center = topCenter,
            radius = safeW * 0.78f
        ),
        BackdropOrb(
            brush = Brush.radialGradient(
                colors = listOf(SoftLavender.copy(alpha = if (isDark) 0.12f else 0.36f), Color.Transparent),
                center = midCenter,
                radius = safeW * 0.68f
            ),
            center = midCenter,
            radius = safeW * 0.68f
        ),
        BackdropOrb(
            brush = Brush.radialGradient(
                colors = listOf(PastelCoral.copy(alpha = if (isDark) 0.10f else 0.22f), Color.Transparent),
                center = bottomCenter,
                radius = safeW * 0.66f
            ),
            center = bottomCenter,
            radius = safeW * 0.66f
        ),
        BackdropOrb(
            brush = Brush.radialGradient(
                colors = listOf(CrystalMint.copy(alpha = if (isDark) 0.08f else 0.26f), Color.Transparent),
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
    shape: Shape = RoundedCornerShape(CrystalRadii.card),
    selected: Boolean = false,
    tonalContainer: Boolean = false,
    borderWidth: Dp = 0.75.dp,
    shadowElevation: Dp = 5.dp,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.crystalCardSurface(
            shape = shape,
            selected = selected,
            tonalContainer = tonalContainer,
            borderWidth = borderWidth,
            shadowElevation = shadowElevation,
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
    shape: Shape = RoundedCornerShape(CrystalRadii.sheet),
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
 * critically damped expansion animation respecting reduced-motion accessibility.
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
        animationSpec = if (glass.reducedMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "accordion_chevron"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .crystalGroupedSurface(shape = RoundedCornerShape(CrystalRadii.input)),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(CrystalRadii.input))
                .clickable(onClick = onToggle)
                .padding(horizontal = CrystalSpacing.md, vertical = 10.dp)
                .then(if (headerTag != null) Modifier.testTag(headerTag) else Modifier),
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

        AnimatedVisibility(
            visible = expanded,
            enter = if (glass.reducedMotion) fadeIn(tween(0)) else (
                fadeIn(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) +
                    expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                ),
            exit = if (glass.reducedMotion) fadeOut(tween(0)) else (
                fadeOut(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseIn)) +
                    shrinkVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = CrystalSpacing.md, end = CrystalSpacing.md, bottom = CrystalSpacing.md),
                verticalArrangement = Arrangement.spacedBy(CrystalSpacing.sm),
                content = content
            )
        }
    }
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
    val pillShape = RoundedCornerShape(CrystalRadii.card)
    val gradientColors = if (enabled) {
        listOf(glass.ctaGradientStart, glass.ctaGradientEnd)
    } else {
        listOf(
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        )
    }
    val contentCol = if (enabled) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f)
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = pillShape,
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
                shape = pillShape,
                ambientColor = glass.shadowColor,
                spotColor = glass.shadowColor
            )
            .clip(pillShape)
            .background(Brush.verticalGradient(gradientColors))
            .border(
                width = 0.85.dp,
                color = if (enabled) glass.glassHighlight.copy(alpha = if (glass.isDark) 0.25f else 0.55f) else Color.Transparent,
                shape = pillShape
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
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(CrystalRadii.card),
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
                CrystalMint.copy(alpha = 0.75f)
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

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (log10(bytes.toDouble()) / log10(1000.0)).toInt().coerceIn(0, units.lastIndex)
    val value = bytes / 1000.0.pow(digitGroups.toDouble())
    return if (digitGroups == 0) "$bytes B" else String.format(Locale.US, "%.1f %s", value, units[digitGroups])
}

fun formatTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return "Unknown"
    val diff = System.currentTimeMillis() - epochMs
    return when {
        diff < 60_000L -> "Just now"
        diff < 3_600_000L -> "${diff / 60_000L}m ago"
        diff < 86_400_000L -> "${diff / 3_600_000L}h ago"
        else -> SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(epochMs))
    }
}
