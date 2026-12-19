package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.crystalFloatingChrome
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Tactile vertical fast-scroll rail with floating Liquid Glass bubble indicator for [LazyListState].
 */
@Composable
fun ListFastScrollSlider(
    listState: LazyListState,
    totalItemCount: Int,
    labelForIndex: (Int) -> String = { "#${it + 1}" },
    onNearEnd: () -> Unit = {},
    onDragStateChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val canScroll by remember(listState, totalItemCount) {
        derivedStateOf {
            totalItemCount > 6 && (listState.canScrollForward || listState.canScrollBackward)
        }
    }
    val scrollFractionState = remember(listState, totalItemCount) {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount.coerceAtLeast(1)
            val visibleCount = info.visibleItemsInfo.size.coerceAtLeast(1)
            val maxFirst = (total - visibleCount).coerceAtLeast(1)
            (listState.firstVisibleItemIndex.toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
        }
    }
    val scope = rememberCoroutineScope()
    FastScrollTrack(
        visible = canScroll,
        externalFractionProvider = { scrollFractionState.value },
        totalItemCount = totalItemCount,
        labelForFraction = { frac ->
            val info = listState.layoutInfo
            val total = info.totalItemsCount.coerceAtLeast(1)
            val idx = (frac * (total - 1)).roundToInt().coerceIn(0, total - 1)
            labelForIndex(idx)
        },
        onSeekFraction = { frac ->
            val info = listState.layoutInfo
            val total = info.totalItemsCount.coerceAtLeast(1)
            val target = (frac * (total - 1)).roundToInt().coerceIn(0, total - 1)
            scope.launch {
                listState.scrollToItem(target)
            }
            if (frac >= 0.90f) onNearEnd()
        },
        onDragStateChanged = onDragStateChanged,
        modifier = modifier
    )
}

@Composable
fun GridFastScrollSlider(
    gridState: LazyGridState,
    totalItemCount: Int,
    labelForIndex: (Int) -> String = { "#${it + 1}" },
    onNearEnd: () -> Unit = {},
    onDragStateChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val canScroll by remember(gridState, totalItemCount) {
        derivedStateOf {
            totalItemCount > 6 && (gridState.canScrollForward || gridState.canScrollBackward)
        }
    }
    val scrollFractionState = remember(gridState, totalItemCount) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val total = info.totalItemsCount.coerceAtLeast(1)
            val visibleCount = info.visibleItemsInfo.size.coerceAtLeast(1)
            val maxFirst = (total - visibleCount).coerceAtLeast(1)
            (gridState.firstVisibleItemIndex.toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
        }
    }
    val scope = rememberCoroutineScope()
    FastScrollTrack(
        visible = canScroll,
        externalFractionProvider = { scrollFractionState.value },
        totalItemCount = totalItemCount,
        labelForFraction = { frac ->
            val info = gridState.layoutInfo
            val total = info.totalItemsCount.coerceAtLeast(1)
            val idx = (frac * (total - 1)).roundToInt().coerceIn(0, total - 1)
            labelForIndex(idx)
        },
        onSeekFraction = { frac ->
            val info = gridState.layoutInfo
            val total = info.totalItemsCount.coerceAtLeast(1)
            val target = (frac * (total - 1)).roundToInt().coerceIn(0, total - 1)
            scope.launch {
                gridState.scrollToItem(target)
            }
            if (frac >= 0.90f) onNearEnd()
        },
        onDragStateChanged = onDragStateChanged,
        modifier = modifier
    )
}

@Composable
private fun FastScrollTrack(
    visible: Boolean,
    externalFractionProvider: () -> Float,
    totalItemCount: Int,
    labelForFraction: (Float) -> String,
    onSeekFraction: (Float) -> Unit,
    onDragStateChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlass.current
    val density = LocalDensity.current
    var trackHeightPx by remember { mutableIntStateOf(1) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    fun setDragging(active: Boolean) {
        if (isDragging != active) {
            isDragging = active
            onDragStateChanged(active)
        }
    }

    val thumbHeightPx = with(density) { 46.dp.toPx() }
    val usableHeightPx = (trackHeightPx.toFloat() - thumbHeightPx).coerceAtLeast(1f)
    val labelOffsetXPx = with(density) { (-46).dp.toPx() }

    // No tween while held; softly relax when released, stretch 12% while dragging (read in graphicsLayer)
    val thumbStretchState = animateFloatAsState(
        targetValue = if (isDragging) 1.12f else 1f,
        animationSpec = tween(durationMillis = if (isDragging) 120 else 220, easing = AetherMotion.EaseOut),
        label = "fast_scroll_thumb_stretch"
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)),
        exit = fadeOut(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .padding(top = 8.dp, bottom = 92.dp, end = 4.dp),
            contentAlignment = Alignment.TopEnd
        ) {
            // Floating quick-jump label pill shown while scrubbing
            AnimatedVisibility(
                visible = isDragging,
                enter = fadeIn(tween(180, easing = AetherMotion.EaseOut)) +
                    scaleIn(initialScale = 0.95f, animationSpec = tween(180, easing = AetherMotion.EaseOut)),
                exit = fadeOut(tween(140, easing = AetherMotion.EaseOut)) +
                    scaleOut(targetScale = 0.95f, animationSpec = tween(140, easing = AetherMotion.EaseOut)),
                modifier = Modifier
                    .graphicsLayer {
                        translationX = labelOffsetXPx
                        translationY = dragFraction * usableHeightPx
                    }
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 172.dp)
                        .crystalFloatingChrome(shape = RoundedCornerShape(18.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = labelForFraction(dragFraction),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Draggable right-edge gutter (generous width for reliable finger grab)
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .fillMaxHeight()
                    .onSizeChanged { trackHeightPx = it.height.coerceAtLeast(1) }
                    .pointerInput(totalItemCount, trackHeightPx) {
                        detectTapGestures { offset ->
                            val frac = ((offset.y - thumbHeightPx * 0.5f) / usableHeightPx).coerceIn(0f, 1f)
                            dragFraction = frac
                            onSeekFraction(frac)
                        }
                    }
                    .pointerInput(totalItemCount, trackHeightPx) {
                        detectVerticalDragGestures(
                            onDragStart = { startOffset ->
                                setDragging(true)
                                val frac = ((startOffset.y - thumbHeightPx * 0.5f) / usableHeightPx).coerceIn(0f, 1f)
                                dragFraction = frac
                                onSeekFraction(frac)
                            },
                            onDragEnd = { setDragging(false) },
                            onDragCancel = { setDragging(false) },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                val frac = ((change.position.y - thumbHeightPx * 0.5f) / usableHeightPx).coerceIn(0f, 1f)
                                dragFraction = frac
                                onSeekFraction(frac)
                            }
                        )
                    }
                    .testTag("files_fast_scroll_slider"),
                contentAlignment = Alignment.TopEnd
            ) {
                // Subtle translucent vertical track rail
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 3.dp)
                        .width(6.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDragging) 0.55f else 0.25f))
                )

                // Movable capsule thumb positioned purely in GPU graphicsLayer draw phase
                Row(
                    modifier = Modifier
                        .padding(end = 1.dp)
                        .graphicsLayer {
                            val activeFrac = if (isDragging) dragFraction else externalFractionProvider()
                            translationY = activeFrac * usableHeightPx
                            scaleY = thumbStretchState.value
                        }
                        .size(width = if (isDragging) 12.dp else 10.dp, height = 46.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDragging) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                        )
                        .border(1.dp, glass.glassHighlight.copy(alpha = 0.7f), CircleShape),
                    verticalAlignment = Alignment.CenterVertically
                ) {}
            }
        }
    }
}
