package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CrystalMint
import com.example.ui.theme.CrystalMotion
import com.example.ui.theme.DarkCrystalBg
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.PastelCoral
import com.example.ui.theme.SkyMistSoft
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.crystalCardSurface
import com.example.ui.theme.crystalGlassSurface
import com.example.ui.theme.pressScale as themePressScale
import com.example.ui.theme.staggeredEntrance as themeStaggeredEntrance
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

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
    targetScale: Float = 0.97f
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
        stretchX.snapTo(1.12f)
        stretchX.animateTo(
            1f,
            animationSpec = androidx.compose.animation.core.tween(190, easing = AetherMotion.EaseOut)
        )
    }
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier.graphicsLayer { scaleX = stretchX.value }
    )
}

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
            .background(Brush.linearGradient(colors = listOf(bgColor, midTone, lowerTone)))
    ) {
        if (!glass.reducedTransparency) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val topOrbCenter = Offset(w * 0.85f, h * 0.12f)
                val midOrbCenter = Offset(w * 0.18f, h * 0.40f)
                val bottomOrbCenter = Offset(w * 0.78f, h * 0.78f)
                val ribbonCenter = Offset(w * 0.34f, h * 0.86f)

                // Crystal Mint luminous wave (top right)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CrystalMint.copy(alpha = if (glass.isDark) 0.16f else 0.42f),
                            Color.Transparent
                        ),
                        center = topOrbCenter,
                        radius = w * 0.78f
                    ),
                    radius = w * 0.78f,
                    center = topOrbCenter
                )
                // Soft Lavender translucent bloom (left mid)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            SoftLavender.copy(alpha = if (glass.isDark) 0.12f else 0.36f),
                            Color.Transparent
                        ),
                        center = midOrbCenter,
                        radius = w * 0.68f
                    ),
                    radius = w * 0.68f,
                    center = midOrbCenter
                )
                // Pastel Coral warmth accent (lower right)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            PastelCoral.copy(alpha = if (glass.isDark) 0.10f else 0.22f),
                            Color.Transparent
                        ),
                        center = bottomOrbCenter,
                        radius = w * 0.66f
                    ),
                    radius = w * 0.66f,
                    center = bottomOrbCenter
                )
                // Soft Crystal Mint lower mist
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CrystalMint.copy(alpha = if (glass.isDark) 0.08f else 0.26f),
                            Color.Transparent
                        ),
                        center = ribbonCenter,
                        radius = w * 0.60f
                    ),
                    radius = w * 0.60f,
                    center = ribbonCenter
                )
            }
        }
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContentSurfaceCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    selected: Boolean = false,
    tonalContainer: Boolean = false,
    borderWidth: Dp = 1.dp,
    shadowElevation: Dp = 6.dp,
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
    shape: Shape = RoundedCornerShape(32.dp),
    elevated: Boolean = false,
    tintOverride: Color? = null,
    borderWidth: Dp = 1.dp,
    shadowElevation: Dp = 14.dp,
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
    val pillShape = RoundedCornerShape(24.dp)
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
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f)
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
            .pressScale(enabled = enabled, interactionSource = interactionSource)
            .shadow(
                elevation = if (enabled) 6.dp else 0.dp,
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
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = glass.pillContainer,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, glass.glassBorder.copy(alpha = if (glass.isDark) 0.48f else 0.72f)),
        contentPadding = contentPadding,
        modifier = modifier.pressScale(enabled = enabled, interactionSource = interactionSource),
        content = content
    )
}

/**
 * In-app brand badge using ic_aether_monogram_mark inside a luminous Expressive Crystal container
 * (replaces the peach square badge inside the app).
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
                Color.White.copy(alpha = 0.94f),
                CrystalMint.copy(alpha = 0.75f)
            )
        )
    }
    val markTint = glass.customIconTint ?: if (glass.isDark) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primary
    }

    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = 5.dp,
                shape = shape,
                ambientColor = glass.shadowColor,
                spotColor = glass.shadowColor
            )
            .clip(shape)
            .background(badgeBrush)
            .border(
                width = 1.dp,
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
