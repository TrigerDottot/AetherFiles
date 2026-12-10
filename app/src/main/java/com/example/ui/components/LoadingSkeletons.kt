package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalLiquidGlass

@Composable
private fun rememberShimmerBrush(): Brush {
    val glass = LocalLiquidGlass.current
    val baseColor = glass.crystalMintTint.copy(alpha = if (glass.isDark) 0.16f else 0.30f)
    if (glass.reducedMotion) {
        return SolidColor(baseColor)
    }
    val transition = rememberInfiniteTransition(label = "aether_shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_offset"
    )
    val highlightColor = glass.glassHighlight.copy(alpha = if (glass.isDark) 0.14f else 0.60f)
    return Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(progress - 360f, 0f),
        end = Offset(progress, 260f)
    )
}

@Composable
private fun ShimmerBar(
    brush: Brush,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(brush)
    )
}

@Composable
fun HomeLoadingSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("home_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Storage ribbon skeleton
        ContentSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ShimmerBar(brush, Modifier.width(120.dp).height(14.dp))
                    ShimmerBar(brush, Modifier.width(72.dp).height(14.dp))
                }
                ShimmerBar(brush, Modifier.fillMaxWidth(0.62f).height(22.dp))
                ShimmerBar(brush, Modifier.fillMaxWidth().height(8.dp))
            }
        }

        // Recent horizontal cards skeleton
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            repeat(3) {
                ContentSurfaceCard(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                        ShimmerBar(brush, Modifier.fillMaxWidth(0.85f).height(14.dp))
                        ShimmerBar(brush, Modifier.fillMaxWidth(0.45f).height(10.dp))
                    }
                }
            }
        }

        // File rows skeleton
        repeat(5) {
            SkeletonFileRow(brush = brush)
        }
    }
}

@Composable
fun DirectoryLoadingSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("directory_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        repeat(6) {
            SkeletonFileRow(brush = brush)
        }
    }
}

@Composable
fun CloudRemoteLoadingSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("cloud_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        repeat(4) {
            ContentSurfaceCard(shape = RoundedCornerShape(24.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ShimmerBar(brush, Modifier.fillMaxWidth(0.65f).height(14.dp))
                            ShimmerBar(brush, Modifier.fillMaxWidth(0.35f).height(10.dp))
                        }
                    }
                    ShimmerBar(brush, Modifier.width(74.dp).height(28.dp))
                }
            }
        }
    }
}

@Composable
fun DashboardLoadingSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
            .testTag("dashboard_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(CircleShape)
                        .background(brush)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShimmerBar(brush, Modifier.fillMaxWidth(0.75f).height(20.dp))
                    ShimmerBar(brush, Modifier.fillMaxWidth(0.60f).height(14.dp))
                    ShimmerBar(brush, Modifier.fillMaxWidth(0.50f).height(12.dp))
                }
            }
        }
        ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShimmerBar(brush, Modifier.fillMaxWidth(0.55f).height(20.dp))
                ShimmerBar(brush, Modifier.fillMaxWidth().height(96.dp))
            }
        }
    }
}

@Composable
private fun SkeletonFileRow(brush: Brush) {
    ContentSurfaceCard(shape = RoundedCornerShape(24.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(brush)
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ShimmerBar(brush, Modifier.fillMaxWidth(0.68f).height(14.dp))
                ShimmerBar(brush, Modifier.fillMaxWidth(0.42f).height(10.dp))
            }
        }
    }
}
