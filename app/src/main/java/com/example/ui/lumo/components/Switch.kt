package com.example.ui.lumo.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.ui.lumo.CrystalLumoTheme
import com.example.ui.lumo.LocalContentColor
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.lumo.components.SwitchDefaults.RippleRadius
import com.example.ui.lumo.components.SwitchDefaults.SwitchHeight
import com.example.ui.lumo.components.SwitchDefaults.SwitchWidth
import com.example.ui.lumo.components.SwitchDefaults.ThumbSize
import com.example.ui.lumo.components.SwitchDefaults.ThumbSizeStateOffset
import com.example.ui.lumo.components.SwitchDefaults.TrackBorderWidth
import com.example.ui.lumo.components.SwitchDefaults.TrackShape
import com.example.ui.lumo.components.SwitchDefaults.UncheckedThumbSize
import com.example.ui.lumo.foundation.ripple
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.tooling.preview.Preview
import kotlin.math.roundToInt

@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    colors: SwitchColors = SwitchDefaults.colors(),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val scope = rememberCoroutineScope()
    val pressed by interactionSource.collectIsPressedAsState()
    val reducedMotion = LocalLiquidGlass.current.reducedMotion

    val animationState =
        remember {
            SwitchAnimationState(checked, pressed)
        }

    LaunchedEffect(checked, pressed, reducedMotion) {
        animationState.animateTo(checked, pressed, reducedMotion, scope)
    }

    val toggleableModifier =
        if (onCheckedChange != null) {
            Modifier.toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
            )
        } else {
            Modifier
        }

    SwitchComponent(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(toggleableModifier),
        checked = checked,
        enabled = enabled,
        colors = colors,
        interactionSource = interactionSource,
        thumbContent = thumbContent,
        thumbPosition = animationState.thumbPosition.value,
        thumbSizeOffset = animationState.thumbSizeOffset.value,
    )
}

@Composable
private fun SwitchComponent(
    modifier: Modifier,
    checked: Boolean,
    enabled: Boolean,
    colors: SwitchColors,
    interactionSource: InteractionSource,
    thumbContent: (@Composable () -> Unit)?,
    thumbPosition: Float,
    thumbSizeOffset: Float,
) {
    val borderColor = colors.borderColor(enabled = enabled, checked = checked)

    Box(
        modifier =
            modifier
                .size(SwitchWidth, SwitchHeight)
                .background(
                    color = colors.trackColor(enabled, checked),
                    shape = TrackShape,
                )
                .border(
                    width = TrackBorderWidth,
                    color = borderColor,
                    shape = TrackShape,
                ),
    ) {
        val checkedThumbSize = UncheckedThumbSize + ThumbSizeStateOffset * thumbPosition
        val uncheckedThumbSize =
            UncheckedThumbSize + ThumbSizeStateOffset * if (thumbPosition == 0f) thumbSizeOffset else thumbPosition

        val thumbSize = if (checked) checkedThumbSize else uncheckedThumbSize
        val verticalPadding = (SwitchHeight - ThumbSize) / 2

        Box(
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .size(thumbSize)
                    .offset {
                        val trackWidth = SwitchWidth.toPx()
                        val currentThumbSize = thumbSize.toPx()
                        val maxThumbSize = ThumbSize.toPx()
                        val padding = verticalPadding.toPx()

                        val totalMovableDistance = trackWidth - maxThumbSize - (padding * 2)
                        val sizeDifference = (maxThumbSize - currentThumbSize) / 2

                        IntOffset(
                            x = (padding + sizeDifference + (totalMovableDistance * thumbPosition)).roundToInt(),
                            y = 0,
                        )
                    }
                    .drawBehind {
                        drawCircle(
                            color = colors.thumbColor(enabled, checked),
                        )
                    }
                    .indication(
                        interactionSource = interactionSource,
                        indication =
                            ripple(
                                bounded = false,
                                radius = RippleRadius,
                            ),
                    ),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbContent != null) {
                CompositionLocalProvider(
                    LocalContentColor provides colors.iconColor(enabled, checked),
                ) {
                    thumbContent()
                }
            }
        }
    }
}

object SwitchDefaults {
    val ThumbSize = 20.dp
    val UncheckedThumbSize = 14.dp
    val ThumbSizeStateOffset = ThumbSize - UncheckedThumbSize
    val SwitchWidth = 48.dp
    val SwitchHeight = 28.dp
    val TrackBorderWidth = 1.25.dp
    val TrackShape = RoundedCornerShape(50)
    val RippleRadius = 22.dp

    @Composable
    fun colors(
        checkedThumbColor: Color = CrystalLumoTheme.colors.onPrimary,
        checkedTrackColor: Color = CrystalLumoTheme.colors.primary,
        checkedBorderColor: Color = CrystalLumoTheme.colors.primary,
        checkedIconColor: Color = CrystalLumoTheme.colors.primary,
        uncheckedThumbColor: Color = LocalLiquidGlass.current.secondaryText,
        uncheckedTrackColor: Color = LocalLiquidGlass.current.recessedInputFill,
        uncheckedBorderColor: Color = LocalLiquidGlass.current.glassBorder,
        uncheckedIconColor: Color = CrystalLumoTheme.colors.onPrimary,
        disabledCheckedThumbColor: Color = CrystalLumoTheme.colors.onDisabled,
        disabledCheckedTrackColor: Color = CrystalLumoTheme.colors.disabled,
        disabledCheckedBorderColor: Color = CrystalLumoTheme.colors.disabled,
        disabledCheckedIconColor: Color = CrystalLumoTheme.colors.disabled,
        disabledUncheckedThumbColor: Color = CrystalLumoTheme.colors.disabled,
        disabledUncheckedTrackColor: Color = CrystalLumoTheme.colors.transparent,
        disabledUncheckedBorderColor: Color = CrystalLumoTheme.colors.disabled,
        disabledUncheckedIconColor: Color = CrystalLumoTheme.colors.onDisabled,
    ): SwitchColors =
        SwitchColors(
            checkedThumbColor = checkedThumbColor,
            checkedTrackColor = checkedTrackColor,
            checkedBorderColor = checkedBorderColor,
            checkedIconColor = checkedIconColor,
            uncheckedThumbColor = uncheckedThumbColor,
            uncheckedTrackColor = uncheckedTrackColor,
            uncheckedBorderColor = uncheckedBorderColor,
            uncheckedIconColor = uncheckedIconColor,
            disabledCheckedThumbColor = disabledCheckedThumbColor,
            disabledCheckedTrackColor = disabledCheckedTrackColor,
            disabledCheckedBorderColor = disabledCheckedBorderColor,
            disabledCheckedIconColor = disabledCheckedIconColor,
            disabledUncheckedThumbColor = disabledUncheckedThumbColor,
            disabledUncheckedTrackColor = disabledUncheckedTrackColor,
            disabledUncheckedBorderColor = disabledUncheckedBorderColor,
            disabledUncheckedIconColor = disabledUncheckedIconColor,
        )
}

@Stable
class SwitchColors(
    private val checkedThumbColor: Color,
    private val checkedTrackColor: Color,
    private val checkedBorderColor: Color,
    private val checkedIconColor: Color,
    private val uncheckedThumbColor: Color,
    private val uncheckedTrackColor: Color,
    private val uncheckedBorderColor: Color,
    private val uncheckedIconColor: Color,
    private val disabledCheckedThumbColor: Color,
    private val disabledCheckedTrackColor: Color,
    private val disabledCheckedBorderColor: Color,
    private val disabledCheckedIconColor: Color,
    private val disabledUncheckedThumbColor: Color,
    private val disabledUncheckedTrackColor: Color,
    private val disabledUncheckedBorderColor: Color,
    private val disabledUncheckedIconColor: Color,
) {
    @Stable
    internal fun thumbColor(enabled: Boolean, checked: Boolean): Color =
        when {
            enabled && checked -> checkedThumbColor
            enabled && !checked -> uncheckedThumbColor
            !enabled && checked -> disabledCheckedThumbColor
            else -> disabledUncheckedThumbColor
        }

    @Stable
    internal fun trackColor(enabled: Boolean, checked: Boolean): Color =
        when {
            enabled && checked -> checkedTrackColor
            enabled && !checked -> uncheckedTrackColor
            !enabled && checked -> disabledCheckedTrackColor
            else -> disabledUncheckedTrackColor
        }

    @Stable
    internal fun borderColor(enabled: Boolean, checked: Boolean): Color =
        when {
            enabled && checked -> checkedBorderColor
            enabled && !checked -> uncheckedBorderColor
            !enabled && checked -> disabledCheckedBorderColor
            else -> disabledUncheckedBorderColor
        }

    @Stable
    internal fun iconColor(enabled: Boolean, checked: Boolean): Color =
        when {
            enabled && checked -> checkedIconColor
            enabled && !checked -> uncheckedIconColor
            !enabled && checked -> disabledCheckedIconColor
            else -> disabledUncheckedIconColor
        }
}

@Stable
private class SwitchAnimationState(
    initialChecked: Boolean,
    initialPressed: Boolean,
) {
    var checked by mutableStateOf(initialChecked)
    var pressed by mutableStateOf(initialPressed)

    val thumbPosition = Animatable(if (checked) 1f else 0f)
    val thumbSizeOffset = Animatable(0f)

    val animationSpec =
        spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        )

    suspend fun animateTo(
        targetChecked: Boolean,
        targetPressed: Boolean,
        reducedMotion: Boolean,
        scope: CoroutineScope,
    ) {
        checked = targetChecked
        pressed = targetPressed

        if (reducedMotion) {
            thumbPosition.snapTo(if (targetChecked) 1f else 0f)
            thumbSizeOffset.snapTo(if (targetPressed) 1f else 0f)
            return
        }

        scope.launch {
            thumbPosition.animateTo(
                targetValue = if (targetChecked) 1f else 0f,
                animationSpec = animationSpec,
            )
        }
        scope.launch {
            thumbSizeOffset.animateTo(
                targetValue = if (targetPressed) 1f else 0f,
                animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
            )
        }
    }
}

@Preview
@Composable
private fun SwitchPreview() {
    CrystalLumoTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            val value =
                remember {
                    mutableStateOf(false)
                }

            Spacer(modifier = Modifier.size(16.dp))
            Switch(
                checked = value.value,
                onCheckedChange = {
                    value.value = it
                },
            )
            Spacer(modifier = Modifier.size(16.dp))
            Switch(
                checked = value.value,
                onCheckedChange = {
                    value.value = it
                },
            )
            Spacer(modifier = Modifier.size(16.dp))

            Switch(
                checked = true,
                onCheckedChange = {
                    value.value = it
                },
            )
            Spacer(modifier = Modifier.size(16.dp))

            Switch(
                checked = false,
                onCheckedChange = {
                    value.value = it
                },
            )
            Spacer(modifier = Modifier.size(16.dp))

            Switch(
                checked = true,
                enabled = false,
                onCheckedChange = {
                    value.value = it
                },
            )
            Spacer(modifier = Modifier.size(16.dp))

            Switch(
                checked = false,
                enabled = false,
                onCheckedChange = {
                    value.value = it
                },
            )
            Spacer(modifier = Modifier.size(16.dp))
        }
    }
}
