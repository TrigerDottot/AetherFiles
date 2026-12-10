package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalLiquidGlass
import com.valentinilk.shimmer.LocalShimmerTheme
import com.valentinilk.shimmer.Shimmer
import com.valentinilk.shimmer.ShimmerBounds
import com.valentinilk.shimmer.ShimmerTheme
import com.valentinilk.shimmer.rememberShimmer
import com.valentinilk.shimmer.shimmer

/**
 * Provides a window-coordinated Expressive Crystal shimmer theme using `compose-shimmer`
 * while honoring system `reducedMotion` accessibility preferences.
 */
@Composable
private fun WithCrystalShimmer(content: @Composable (shimmer: Shimmer?, baseTint: Color) -> Unit) {
    val glass = LocalLiquidGlass.current
    val baseTint = glass.crystalMintTint.copy(alpha = if (glass.isDark) 0.22f else 0.34f)
    if (glass.reducedMotion) {
        content(null, baseTint)
        return
    }
    val highlight = glass.glassHighlight.copy(alpha = if (glass.isDark) 0.40f else 0.90f)
    val theme = remember(glass.isDark, baseTint, highlight) {
        ShimmerTheme(
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = LinearEasing, delayMillis = 120),
                repeatMode = RepeatMode.Restart
            ),
            blendMode = BlendMode.SrcOver,
            rotation = 18f,
            shaderColors = listOf(
                baseTint.copy(alpha = 0.28f),
                highlight,
                baseTint.copy(alpha = 0.28f)
            ),
            shaderColorStops = listOf(0.0f, 0.5f, 1.0f),
            shimmerWidth = 280.dp
        )
    }
    CompositionLocalProvider(LocalShimmerTheme provides theme) {
        val shimmerInstance = rememberShimmer(shimmerBounds = ShimmerBounds.Window)
        content(shimmerInstance, baseTint)
    }
}

@Composable
private fun Modifier.crystalShimmerModifier(shimmer: Shimmer?): Modifier =
    if (shimmer != null) this.shimmer(shimmer) else this

@Composable
private fun ShimmerBar(
    shimmer: Shimmer?,
    baseTint: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .crystalShimmerModifier(shimmer)
            .background(baseTint)
    )
}

@Composable
fun HomeLoadingSkeleton(modifier: Modifier = Modifier) {
    WithCrystalShimmer { shimmer, baseTint ->
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("home_loading_skeleton"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                        ShimmerBar(shimmer, baseTint, Modifier.width(120.dp).height(14.dp))
                        ShimmerBar(shimmer, baseTint, Modifier.width(72.dp).height(14.dp))
                    }
                    ShimmerBar(shimmer, baseTint, Modifier.fillMaxWidth(0.62f).height(22.dp))
                    ShimmerBar(shimmer, baseTint, Modifier.fillMaxWidth().height(8.dp))
                }
            }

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
                                    .crystalShimmerModifier(shimmer)
                                    .background(baseTint)
                            )
                            ShimmerBar(shimmer, baseTint, Modifier.fillMaxWidth(0.85f).height(14.dp))
                            ShimmerBar(shimmer, baseTint, Modifier.fillMaxWidth(0.45f).height(10.dp))
                        }
                    }
                }
            }

            repeat(5) {
                SkeletonFileRow(shimmer = shimmer, baseTint = baseTint)
            }
        }
    }
}

@Composable
fun DirectoryLoadingSkeleton(modifier: Modifier = Modifier) {
    WithCrystalShimmer { shimmer, baseTint ->
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("directory_loading_skeleton"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(6) {
                SkeletonFileRow(shimmer = shimmer, baseTint = baseTint)
            }
        }
    }
}

@Composable
fun CloudRemoteLoadingSkeleton(modifier: Modifier = Modifier) {
    WithCrystalShimmer { shimmer, baseTint ->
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
                                    .crystalShimmerModifier(shimmer)
                                    .background(baseTint)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ShimmerBar(shimmer, baseTint, Modifier.fillMaxWidth(0.65f).height(14.dp))
                                ShimmerBar(shimmer, baseTint, Modifier.fillMaxWidth(0.35f).height(10.dp))
                            }
                        }
                        ShimmerBar(shimmer, baseTint, Modifier.width(74.dp).height(28.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardLoadingSkeleton(modifier: Modifier = Modifier) {
    WithCrystalShimmer { shimmer, baseTint ->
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
                            .crystalShimmerModifier(shimmer)
                            .background(baseTint)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShimmerBar(shimmer, baseTint, Modifier.fillMaxWidth(0.75f).height(20.dp))
                        ShimmerBar(shimmer, baseTint, Modifier.fillMaxWidth(0.60f).height(14.dp))
                        ShimmerBar(shimmer, baseTint, Modifier.fillMaxWidth(0.50f).height(12.dp))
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
                    ShimmerBar(shimmer, baseTint, Modifier.fillMaxWidth(0.55f).height(20.dp))
                    ShimmerBar(shimmer, baseTint, Modifier.fillMaxWidth().height(96.dp))
                }
            }
        }
    }
}

@Composable
private fun SkeletonFileRow(
    shimmer: Shimmer?,
    baseTint: Color
) {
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
                    .crystalShimmerModifier(shimmer)
                    .background(baseTint)
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ShimmerBar(shimmer, baseTint, Modifier.fillMaxWidth(0.68f).height(14.dp))
                ShimmerBar(shimmer, baseTint, Modifier.fillMaxWidth(0.42f).height(10.dp))
            }
        }
    }
}
