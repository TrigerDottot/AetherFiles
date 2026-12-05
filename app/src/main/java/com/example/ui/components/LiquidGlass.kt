package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.ui.theme.AetherIvory
import com.example.ui.theme.AetherPeach
import com.example.ui.theme.GrayGreen
import com.example.ui.theme.LocalLiquidGlass
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object AetherMotion {
    val EaseOut = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EaseInOut = CubicBezierEasing(0.42f, 0f, 0.18f, 1f)
    const val EnterDurationMs = 300
    const val ExitDurationMs = 240 // 20% shorter exits
    const val DropdownDurationMs = 210 // smooth inside 150-250ms
    const val MoveDurationMs = 320
    const val PreviewSettleMs = 360
    const val StaggerStepMs = 30L
}

fun Modifier.pressScale(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    targetScale: Float = 0.97f
): Modifier = composed {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) targetScale else 1f,
        animationSpec = tween(durationMillis = 140, easing = AetherMotion.EaseOut),
        label = "press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

fun Modifier.staggeredEntrance(index: Int): Modifier = composed {
    val alpha = remember { Animatable(0f) }
    val translateY = remember { Animatable(14f) }
    LaunchedEffect(Unit) {
        val delayMs = (index.coerceIn(0, 10) * AetherMotion.StaggerStepMs)
        if (delayMs > 0L) delay(delayMs)
        alpha.animateTo(1f, animationSpec = tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut))
    }
    LaunchedEffect(Unit) {
        val delayMs = (index.coerceIn(0, 10) * AetherMotion.StaggerStepMs)
        if (delayMs > 0L) delay(delayMs)
        translateY.animateTo(0f, animationSpec = tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut))
    }
    this.graphicsLayer {
        this.alpha = alpha.value
        this.translationY = translateY.value
    }
}

@Composable
fun AetherSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val stretchX = remember { Animatable(1f) }
    LaunchedEffect(checked) {
        stretchX.snapTo(1.12f)
        stretchX.animateTo(1f, animationSpec = tween(240, easing = AetherMotion.EaseOut))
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
        glass.hasCustomBackground && glass.isDark -> lerp(bgColor, Color.White, 0.05f)
        glass.hasCustomBackground -> lerp(bgColor, Color.Black, 0.04f)
        glass.isDark -> Color(0xFF1B2520)
        else -> Color(0xFFE6EEF6)
    }
    val lowerTone = when {
        glass.hasCustomBackground && glass.isDark -> lerp(bgColor, Color.Black, 0.14f)
        glass.hasCustomBackground -> lerp(bgColor, MaterialTheme.colorScheme.primary, 0.05f)
        glass.isDark -> Color(0xFF141B17)
        else -> Color(0xFFEDF2F7)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(bgColor, midTone, lowerTone)
                )
            )
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(40.dp),
    elevated: Boolean = false,
    tintOverride: Color? = null,
    borderWidth: Dp = 1.dp,
    shadowElevation: Dp = 16.dp,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalLiquidGlass.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val baseFill = tintOverride ?: if (elevated) glass.glassSurfaceElevated else glass.glassSurface
    val hoverBoost = if (isHovered && (onClick != null || onLongClick != null)) {
        if (glass.isDark) Color.White.copy(alpha = 0.06f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)
    } else Color.Transparent

    val sheenTop = if (glass.isDark) {
        Color.White.copy(alpha = (baseFill.alpha * 0.09f).coerceAtMost(0.12f))
    } else {
        Color.White.copy(alpha = (baseFill.alpha + 0.18f).coerceAtMost(0.96f))
    }
    val surfaceBrush = Brush.verticalGradient(
        colors = listOf(
            if (tintOverride != null) baseFill else sheenTop,
            baseFill,
            baseFill.copy(alpha = (baseFill.alpha * 0.92f).coerceAtLeast(0.28f))
        )
    )
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            glass.glassHighlight,
            glass.glassBorder,
            glass.glassBorder.copy(alpha = (glass.glassBorder.alpha * 0.65f))
        )
    )

    val isInteractive = onClick != null || onLongClick != null
    val clippedInteractive = modifier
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
        .then(if (hoverBoost != Color.Transparent) Modifier.background(hoverBoost) else Modifier)
        .then(
            if (isInteractive) {
                Modifier
                    .hoverable(interactionSource = interactionSource, enabled = enabled)
                    .combinedClickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        onClick = { onClick?.invoke() },
                        onLongClick = onLongClick
                    )
            } else {
                Modifier
            }
        )
        .border(width = borderWidth, brush = rimBrush, shape = shape)

    Box(modifier = clippedInteractive) {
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
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        contentPadding = contentPadding,
        modifier = modifier.pressScale(enabled = enabled, interactionSource = interactionSource),
        content = content
    )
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
            containerColor = glass.glassSurfaceElevated,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, glass.glassBorder.copy(alpha = if (glass.isDark) 0.45f else 0.75f)),
        contentPadding = contentPadding,
        modifier = modifier.pressScale(enabled = enabled, interactionSource = interactionSource),
        content = content
    )
}

@Composable
fun AetherBrandBadge(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    contentDescription: String? = "AetherFiles logo"
) {
    val shape = RoundedCornerShape((size.value * 0.30f).dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(AetherPeach)
            .border(0.5.dp, Color.White.copy(alpha = 0.28f), shape),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_aether_monogram_mark),
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(AetherIvory),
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
