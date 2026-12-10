package com.example.ui.lumo.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.ui.lumo.foundation.ripple
import com.example.ui.theme.CrystalMotion
import com.example.ui.theme.LocalLiquidGlass

@Composable
fun Accordion(
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    state: AccordionState = rememberAccordionState(),
    animate: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    headerContent: @Composable () -> Unit,
    bodyContent: @Composable () -> Unit,
) {
    val expanded = state.expanded
    val reducedMotion = LocalLiquidGlass.current.reducedMotion

    val clickableModifier =
        if (state.clickable) {
            Modifier.clickable(
                enabled = state.enabled,
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = { state.toggle() },
            )
        } else {
            Modifier
        }

    Column(modifier = modifier) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics {
                        role = Role.Button
                        stateDescription = if (expanded) "Expanded" else "Collapsed"
                    }
                    .then(headerModifier)
                    .then(clickableModifier),
        ) {
            headerContent()
        }

        if (animate && !reducedMotion) {
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(CrystalMotion.EnterDurationMs, easing = CrystalMotion.EaseOut)) +
                    expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    ),
                exit = fadeOut(tween(CrystalMotion.ExitDurationMs, easing = CrystalMotion.EaseIn)) +
                    shrinkVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    ),
            ) {
                val progress by transition.animateFloat(label = "accordion transition") { enterState ->
                    if (enterState == EnterExitState.Visible) 1f else 0f
                }

                state.updateProgress(progress)

                bodyContent()
            }
        } else {
            if (expanded) {
                state.updateProgress(1f)
                bodyContent()
            } else {
                state.updateProgress(0f)
            }
        }
    }
}

@Composable
fun rememberAccordionState(
    expanded: Boolean = false,
    enabled: Boolean = true,
    clickable: Boolean = true,
    onExpandedChange: ((Boolean) -> Unit)? = null,
): AccordionState {
    val state = remember {
        AccordionState(expanded, enabled, clickable, onExpandedChange)
    }
    LaunchedEffect(expanded, enabled, clickable, onExpandedChange) {
        state.syncExpanded(expanded)
        state.enabled = enabled
        state.clickable = clickable
        state.onExpandedChange = onExpandedChange
    }
    return state
}

class AccordionState(
    expanded: Boolean = false,
    var enabled: Boolean = true,
    var clickable: Boolean = true,
    var onExpandedChange: ((Boolean) -> Unit)? = null,
) {
    var expanded by mutableStateOf(expanded)
        private set

    var animationProgress by mutableFloatStateOf(if (expanded) 1f else 0f)
        private set

    fun syncExpanded(value: Boolean) {
        if (expanded != value) {
            expanded = value
        }
    }

    fun toggle() {
        if (!enabled) return
        expanded = !expanded
        onExpandedChange?.invoke(expanded)
    }

    fun updateProgress(progress: Float) {
        animationProgress = progress
    }

    fun collapse() {
        expanded = false
    }
}

@Composable
fun rememberAccordionGroupState(
    count: Int,
    allowMultipleOpen: Boolean = false,
): AccordionGroupState {
    return remember { AccordionGroupState(count, allowMultipleOpen) }
}

class AccordionGroupState(
    count: Int,
    private val allowMultipleOpen: Boolean,
) {
    private val states = List(count) { AccordionState() }
    private var openedIndex by mutableIntStateOf(-1)

    fun getState(index: Int): AccordionState {
        val state = states[index]
        state.onExpandedChange = { isExpanded ->
            if (allowMultipleOpen) {
                if (!isExpanded && openedIndex == index) {
                    openedIndex = -1
                }
            } else {
                if (isExpanded) {
                    openedIndex = index
                    states.forEachIndexed { i, otherState ->
                        if (i != index) otherState.collapse()
                    }
                } else if (openedIndex == index) {
                    openedIndex = -1
                }
            }
        }
        return state
    }

    fun collapseAll() {
        states.forEach { it.collapse() }
        openedIndex = -1
    }

    fun expand(index: Int) {
        if (index in states.indices) {
            states[index].toggle()
        }
    }
}
