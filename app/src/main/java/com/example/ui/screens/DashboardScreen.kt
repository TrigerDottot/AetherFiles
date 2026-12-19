package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.compose.common.shader.verticalGradient
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.core.common.Insets
import com.patrykandpatrick.vico.core.common.shader.ShaderProvider
import com.patrykandpatrick.vico.core.common.shape.CorneredShape
import com.example.ads.LiquidGlassNativeAdCard
import com.example.data.db.IndexedFileEntity
import com.example.data.repo.DefragmentationResult
import com.example.data.repo.FragmentationMetrics
import com.example.data.repo.IoBenchmarkResult
import com.example.data.repo.StorageHealthSummary
import com.example.data.repo.StorageVolumeInfo
import com.example.ui.components.ContentSurfaceCard
import com.example.ui.components.CrystalAccordionSection
import com.example.ui.components.DashboardLoadingSkeleton
import com.example.ui.components.FileThumbnailBox
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SecondaryOutlineButton
import com.example.ui.components.categoryVisual
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimestamp
import com.example.ui.components.pressScale
import com.example.ui.theme.CatDocuments
import com.example.ui.theme.CatImages
import com.example.ui.theme.CrystalMotion
import com.example.ui.theme.CrystalRadii
import com.example.ui.theme.CrystalSpacing
import com.example.ui.theme.GrayGreen
import com.example.ui.theme.LocalCrystalBottomInset
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.crystalGroupedSurface
import com.example.ui.theme.crystalHazeSource
import com.google.android.gms.ads.nativead.NativeAd
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun DashboardScreen(
    health: StorageHealthSummary?,
    ioHistory: List<IoBenchmarkResult>,
    isBenchmarkRunning: Boolean,
    fragmentation: FragmentationMetrics?,
    isDefragmenting: Boolean = false,
    lastDefragResult: DefragmentationResult? = null,
    duplicates: List<IndexedFileEntity>,
    nativeAd: NativeAd? = null,
    onRequestNativeAd: () -> Unit = {},
    onRunBenchmark: () -> Unit,
    onDefragment: () -> Unit = {},
    onDeduplicateGroup: (List<IndexedFileEntity>) -> Unit,
    onDeleteDuplicate: (String) -> Unit = {},
    onRenameDuplicate: (String, String) -> Unit = { _, _ -> },
    onPreviewDuplicate: (IndexedFileEntity, List<IndexedFileEntity>) -> Unit = { _, _ -> },
    onExploreVolume: (StorageVolumeInfo) -> Unit,
    onExploreSafUri: (Uri) -> Unit,
    onUnmountExternalTree: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) { onRequestNativeAd() }
    val glass = LocalLiquidGlass.current
    val treePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let(onExploreSafUri) }

    val dupeGroups = remember(duplicates) {
        duplicates.groupBy { it.sha256Hash }.filter { it.value.size > 1 }.values.toList()
    }
    val latestIo = ioHistory.lastOrNull()
    var renameTarget by remember { mutableStateOf<IndexedFileEntity?>(null) }

    // Progressive disclosure states
    var showIoChartDetails by remember { mutableStateOf(true) }
    var showFragDiagnostics by remember { mutableStateOf(false) }
    var showCategoryBreakdown by remember { mutableStateOf(false) }

    val dockBottomClearance = LocalCrystalBottomInset.current
    LazyColumn(
        contentPadding = PaddingValues(
            start = CrystalSpacing.lg,
            end = CrystalSpacing.lg,
            top = CrystalSpacing.lg,
            bottom = CrystalSpacing.lg + dockBottomClearance
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize().crystalHazeSource(zIndex = 1f)
    ) {
        item(key = "dash_header", contentType = { "dash_header" }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Dashboard",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Capacity overview, storage volumes, throughput, and duplicates",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (health == null) {
            item(key = "dash_loading_skeleton", contentType = { "skeleton" }) {
                DashboardLoadingSkeleton()
            }
        } else {
            item(key = "dash_capacity_donut", contentType = { "dash_health" }) {
                val donutSweepState = animateFloatAsState(
                    targetValue = 1f,
                    animationSpec = if (glass.reducedMotion) tween(0) else CrystalMotion.spatialFloatSpec(false),
                    label = "donut_sweep"
                )
                val catPalette = remember(health.categoryStats) {
                    health.categoryStats.map { it to categoryVisual(it.category).second }
                }
                val totalCatBytes = remember(health.categoryStats) {
                    health.categoryStats.sumOf { it.totalBytes }.coerceAtLeast(1L)
                }

                HeroGlassCard(
                    shape = RoundedCornerShape(CrystalRadii.featureCard),
                    cornerRadiusHint = CrystalRadii.featureCard
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(CrystalSpacing.xl),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(124.dp)
                                .drawWithCache {
                                    val strokeWidth = 17.dp.toPx()
                                    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                    val pad = 10.dp.toPx()
                                    val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                                    val trackColor = GrayGreen.copy(alpha = 0.24f)
                                    onDrawBehind {
                                        val sweepProgress = donutSweepState.value
                                        drawArc(
                                            color = trackColor,
                                            startAngle = 0f,
                                            sweepAngle = 360f,
                                            useCenter = false,
                                            topLeft = Offset(pad, pad),
                                            size = arcSize,
                                            style = stroke
                                        )
                                        if (catPalette.isNotEmpty()) {
                                            var start = -90f
                                            catPalette.forEach { (stat, color) ->
                                                val fullSweep = ((stat.totalBytes.toFloat() / totalCatBytes) * 360f).coerceAtLeast(8f)
                                                val animatedSweep = ((fullSweep - 4f).coerceAtLeast(3f)) * sweepProgress
                                                drawArc(
                                                    color = color,
                                                    startAngle = start,
                                                    sweepAngle = animatedSweep,
                                                    useCenter = false,
                                                    topLeft = Offset(pad, pad),
                                                    size = arcSize,
                                                    style = stroke
                                                )
                                                start += fullSweep
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${health.usedPercent}%",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Used",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text("Storage Usage", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "${formatBytes(health.usedDeviceBytes)} of ${formatBytes(health.totalDeviceBytes)}",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatBytes(health.availableDeviceBytes)} free",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Workspace ${formatBytes(health.workspaceBytes)} • Vault ${formatBytes(health.vaultBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Volumes & Storage (primary navigation action)
            item(key = "dash_volumes_explore") {
                ContentSurfaceCard(shape = RoundedCornerShape(CrystalRadii.featureCard)) {
                    Column(
                        modifier = Modifier.padding(CrystalSpacing.xl),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Volumes & Storage",
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            SecondaryOutlineButton(
                                onClick = { treePicker.launch(null) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("explore_external_btn")
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Explore", maxLines = 1, softWrap = false)
                            }
                        }

                        if (health.volumes.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .crystalGroupedSurface()
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = "No storage volumes detected yet. Tap Explore to mount an external folder.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            health.volumes.forEachIndexed { idx, vol ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f))
                                }
                                val usedVolRatio = if (vol.totalBytes > 0) {
                                    ((vol.totalBytes - vol.availableBytes).toFloat() / vol.totalBytes).coerceIn(0f, 1f)
                                } else 0f
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(
                                                imageVector = if (vol.isRemovable) Icons.Filled.SdStorage else Icons.Filled.Storage,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column {
                                                Text(vol.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    text = if (vol.totalBytes > 0) {
                                                        "${formatBytes(vol.availableBytes)} free of ${formatBytes(vol.totalBytes)}"
                                                    } else {
                                                        "External memory folder"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            SecondaryOutlineButton(
                                                onClick = {
                                                    if (vol.treeUri != null || vol.rootPath != null) {
                                                        onExploreVolume(vol)
                                                    } else {
                                                        treePicker.launch(null)
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Text("Explore", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                                            }
                                            if (vol.treeUri != null) {
                                                IconButton(
                                                    onClick = { onUnmountExternalTree(vol.treeUri) },
                                                    modifier = Modifier.minimumInteractiveComponentSize()
                                                ) {
                                                    Icon(Icons.Filled.Close, contentDescription = "Disconnect external volume", modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                    if (vol.totalBytes > 0) {
                                        LinearProgressIndicator(
                                            progress = { usedVolRatio },
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Read / Write Speed Telemetry Chart Card (Vico compose-m3 interactive chart)
            item(key = "dash_io_speeds") {
                ContentSurfaceCard(shape = RoundedCornerShape(CrystalRadii.featureCard)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(CrystalSpacing.xl),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "I/O Speed Telemetry",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (ioHistory.isEmpty()) "Run a benchmark to measure read/write throughput"
                                    else "${ioHistory.size} recorded pass(es)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            SecondaryOutlineButton(
                                onClick = {
                                    showIoChartDetails = true
                                    onRunBenchmark()
                                },
                                enabled = !isBenchmarkRunning,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("run_io_benchmark_btn")
                            ) {
                                Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (isBenchmarkRunning) "Testing" else "Test I/O", maxLines = 1, softWrap = false)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .crystalGroupedSurface(shape = RoundedCornerShape(CrystalRadii.input))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TelemetryStatColumn(
                                label = "Seq Read",
                                value = latestIo?.let { String.format(Locale.US, "%.0f MB/s", it.readSpeedMbPs) } ?: "--",
                                accent = CatImages,
                                modifier = Modifier.weight(1f)
                            )
                            VerticalDivider(
                                modifier = Modifier
                                    .height(30.dp)
                                    .padding(horizontal = 6.dp),
                                color = GrayGreen.copy(alpha = 0.28f)
                            )
                            TelemetryStatColumn(
                                label = "Seq Write",
                                value = latestIo?.let { String.format(Locale.US, "%.0f MB/s", it.writeSpeedMbPs) } ?: "--",
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            VerticalDivider(
                                modifier = Modifier
                                    .height(30.dp)
                                    .padding(horizontal = 6.dp),
                                color = GrayGreen.copy(alpha = 0.28f)
                            )
                            TelemetryStatColumn(
                                label = "Seek Latency",
                                value = latestIo?.let { String.format(Locale.US, "%.2f ms", it.randomAccessLatencyMs) } ?: "--",
                                accent = CatDocuments,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        CrystalAccordionSection(
                            title = "Throughput Trend Graph",
                            badgeText = if (ioHistory.isNotEmpty()) "${ioHistory.size} samples" else "No data",
                            leadingIcon = Icons.Filled.Insights,
                            expanded = showIoChartDetails,
                            onToggle = { showIoChartDetails = !showIoChartDetails },
                            headerTag = "io_chart_accordion_header"
                        ) {
                            if (ioHistory.isEmpty()) {
                                Text(
                                    text = "No I/O samples recorded yet. Tap Test I/O above to benchmark sequential read, write, and seek latency.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                IoThroughputChart(
                                    history = ioHistory,
                                    readColor = CatImages,
                                    writeColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(142.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Fragmentation Analysis & Progressive Diagnostics Accordion
            if (fragmentation != null) {
                item(key = "dash_fragmentation") {
                    val fragColor = when {
                        fragmentation.fragmentationPercent <= 25 -> CatImages
                        fragmentation.fragmentationPercent <= 55 -> StatusWarning
                        else -> MaterialTheme.colorScheme.primary
                    }
                    val arcProgress by animateFloatAsState(
                        targetValue = (fragmentation.fragmentationPercent / 100f).coerceIn(0f, 1f),
                        animationSpec = if (glass.reducedMotion) tween(0) else spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "scatter_arc"
                    )

                    ContentSurfaceCard(shape = RoundedCornerShape(CrystalRadii.featureCard)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(CrystalSpacing.xl),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(100.dp)
                                        .drawWithCache {
                                            val strokeWidth = 13.dp.toPx()
                                            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                            val pad = 8.dp.toPx()
                                            val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                                            val trackColor = GrayGreen.copy(alpha = 0.24f)
                                            val tickColor = GrayGreen.copy(alpha = 0.50f)
                                            val centerPt = Offset(size.width / 2f, size.height / 2f)
                                            val rInner = (arcSize.width / 2f) - strokeWidth * 0.85f
                                            val rOuter = rInner - 4.dp.toPx()
                                            onDrawBehind {
                                                drawArc(
                                                    color = trackColor,
                                                    startAngle = 135f,
                                                    sweepAngle = 270f,
                                                    useCenter = false,
                                                    topLeft = Offset(pad, pad),
                                                    size = arcSize,
                                                    style = stroke
                                                )
                                                drawArc(
                                                    color = fragColor,
                                                    startAngle = 135f,
                                                    sweepAngle = 270f * arcProgress,
                                                    useCenter = false,
                                                    topLeft = Offset(pad, pad),
                                                    size = arcSize,
                                                    style = stroke
                                                )
                                                for (step in 0..4) {
                                                    val angleRad = (135.0 + step * 67.5) * PI / 180.0
                                                    drawLine(
                                                        color = tickColor,
                                                        start = Offset(
                                                            centerPt.x + (rInner * cos(angleRad)).toFloat(),
                                                            centerPt.y + (rInner * sin(angleRad)).toFloat()
                                                        ),
                                                        end = Offset(
                                                            centerPt.x + (rOuter * cos(angleRad)).toFloat(),
                                                            centerPt.y + (rOuter * sin(angleRad)).toFloat()
                                                        ),
                                                        strokeWidth = 1.5.dp.toPx(),
                                                        cap = StrokeCap.Round
                                                    )
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "${fragmentation.fragmentationPercent}%",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = fragColor
                                        )
                                        Text(
                                            text = "Scatter",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = fragmentation.scatterStatus,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Rewrites workspace files sequentially and vacuums the index.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    PrimaryCtaButton(
                                        onClick = onDefragment,
                                        enabled = !isDefragmenting,
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                        modifier = Modifier.testTag("defragment_btn")
                                    ) {
                                        Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (isDefragmenting) "Running..." else "Defragment", maxLines = 1, softWrap = false)
                                    }
                                }
                            }

                            if (isDefragmenting) {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }

                            CrystalAccordionSection(
                                title = "SQLite & Directory Telemetry",
                                badgeText = "${fragmentation.dbFreelistPercent}% free pages",
                                expanded = showFragDiagnostics,
                                onToggle = { showFragDiagnostics = !showFragDiagnostics },
                                headerTag = "frag_diagnostics_accordion"
                            ) {
                                Text(
                                    text = "${fragmentation.dbFreelistPercent}% SQLite free pages • ${fragmentation.smallFileRatioPercent}% small objects",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Average file size ${formatBytes(fragmentation.avgFileSizeBytes)} across ${fragmentation.totalIndexedCount} files (max depth ${fragmentation.maxDirectoryDepth})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                lastDefragResult?.let { res ->
                                    Text(
                                        text = "Last pass compacted ${res.filesCompacted} files and freed ${res.dbPagesFreed} SQLite pages (${res.beforePercent}% -> ${res.afterPercent}%).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (nativeAd != null) {
                item(key = "dash_native_ad") {
                    LiquidGlassNativeAdCard(nativeAd = nativeAd)
                }
            }

            // Progressive Category Breakdown Accordion
            item(key = "dash_cat_breakdown") {
                ContentSurfaceCard(shape = RoundedCornerShape(CrystalRadii.featureCard)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        CrystalAccordionSection(
                            title = "Category Breakdown",
                            subtitle = if (health.categoryStats.isEmpty()) "No indexed files yet" else "${health.categoryStats.size} active file categories",
                            badgeText = "${health.categoryStats.sumOf { it.fileCount }} files",
                            leadingIcon = Icons.Filled.Category,
                            expanded = showCategoryBreakdown,
                            onToggle = { showCategoryBreakdown = !showCategoryBreakdown },
                            headerTag = "category_breakdown_accordion"
                        ) {
                            val maxBytes = health.categoryStats.maxOfOrNull { it.totalBytes }?.coerceAtLeast(1L) ?: 1L
                            if (health.categoryStats.isEmpty()) {
                                Text("No indexed files yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                health.categoryStats.forEach { stat ->
                                    val (_, color) = categoryVisual(stat.category)
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(10.dp)
                                                        .height(4.dp)
                                                        .clip(RoundedCornerShape(2.dp))
                                                        .background(color)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text("${stat.category} (${stat.fileCount})", style = MaterialTheme.typography.bodySmall)
                                            }
                                            Text(formatBytes(stat.totalBytes), style = MaterialTheme.typography.labelSmall)
                                        }
                                        LinearProgressIndicator(
                                            progress = { (stat.totalBytes.toFloat() / maxBytes).coerceIn(0.03f, 1f) },
                                            color = color,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "duplicates_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Duplicate Finder",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${dupeGroups.size} SHA-256 duplicate group(s) detected for side-by-side review",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (dupeGroups.isEmpty()) {
            item(key = "no_duplicates") {
                ContentSurfaceCard(
                    shape = RoundedCornerShape(CrystalRadii.card),
                    tonalContainer = true
                ) {
                    Text(
                        text = "No byte-identical duplicate files found across your indexed storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(
                count = dupeGroups.size,
                key = { idx -> dupeGroups[idx].first().sha256Hash },
                contentType = { "dupe_group" }
            ) { groupIndex ->
                val group = dupeGroups[groupIndex]
                val reclaimBytes = group.drop(1).sumOf { it.sizeBytes }
                ContentSurfaceCard(shape = RoundedCornerShape(CrystalRadii.featureCard)) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${group.size} copies (${formatBytes(reclaimBytes)} reclaimable)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "SHA-256 ${group.first().sha256Hash.take(18)}...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SecondaryOutlineButton(
                                onClick = { onDeduplicateGroup(group) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Keep First", maxLines = 1, softWrap = false)
                            }
                        }

                        if (group.size == 2) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                group.forEachIndexed { idx, copy ->
                                    DuplicateCopySideCard(
                                        copy = copy,
                                        indexLabel = "Copy ${idx + 1}",
                                        onPreview = { onPreviewDuplicate(copy, group) },
                                        onRename = { renameTarget = copy },
                                        onDelete = { onDeleteDuplicate(copy.uriString) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(group.size, key = { idx -> group[idx].uriString }) { idx ->
                                    val copy = group[idx]
                                    DuplicateCopySideCard(
                                        copy = copy,
                                        indexLabel = "Copy ${idx + 1}",
                                        onPreview = { onPreviewDuplicate(copy, group) },
                                        onRename = { renameTarget = copy },
                                        onDelete = { onDeleteDuplicate(copy.uriString) },
                                        modifier = Modifier.width(196.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        RenameFileDialog(
            currentName = target.displayName,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                onRenameDuplicate(target.uriString, newName)
                renameTarget = null
            }
        )
    }
}

@Composable
private fun DuplicateCopySideCard(
    copy: IndexedFileEntity,
    indexLabel: String,
    onPreview: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (catIcon, catTint) = categoryVisual(copy.category)
    val cardInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val cardShape = RoundedCornerShape(CrystalRadii.control)
    Column(
        modifier = modifier
            .pressScale(interactionSource = cardInteraction)
            .clip(cardShape)
            .crystalGroupedSurface(shape = cardShape)
            .clickable(
                interactionSource = cardInteraction,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onPreview
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FileThumbnailBox(
                uriString = copy.uriString,
                mimeType = copy.mimeType,
                categoryIcon = catIcon,
                tint = catTint,
                isSelected = false,
                isEncrypted = copy.isEncrypted,
                displayName = copy.displayName,
                sizeBytes = copy.sizeBytes,
                lastModified = copy.lastModified,
                boxSize = 52.dp,
                cornerRadius = 10.dp
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = indexLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = copy.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = copy.parentPath,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${formatBytes(copy.sizeBytes)} / ${formatTimestamp(copy.lastModified)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onRename,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("dupe_rename_${copy.displayName}")
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Rename", style = MaterialTheme.typography.labelMedium)
            }
            TextButton(
                onClick = onDelete,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("dupe_delete_${copy.displayName}")
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Delete", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun TelemetryStatColumn(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, color = accent, maxLines = 1)
    }
}

/**
 * Interactive Material 3 telemetry chart powered by **Vico** (`compose-m3`), supporting
 * dual Read/Write MB/s gradient curves, axis ticks, and touch-to-scrub marker tooltips.
 */
@Composable
private fun IoThroughputChart(
    history: List<IoBenchmarkResult>,
    readColor: Color,
    writeColor: Color,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlass.current
    val peakMbps = remember(history) {
        history.maxOfOrNull { maxOf(it.readSpeedMbPs, it.writeSpeedMbPs) } ?: 0f
    }
    val modelProducer = remember { CartesianChartModelProducer() }
    val chartPoints = remember(history) {
        if (history.size == 1) listOf(history.first(), history.first()) else history
    }

    LaunchedEffect(chartPoints) {
        if (chartPoints.isNotEmpty()) {
            modelProducer.runTransaction {
                lineSeries {
                    series(chartPoints.map { it.readSpeedMbPs })
                    series(chartPoints.map { it.writeSpeedMbPs })
                }
            }
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            if (history.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val gridColor = GrayGreen.copy(alpha = 0.22f)
                            val padX = 6.dp.toPx()
                            val padH = 10.dp.toPx()
                            val chartH = (size.height - padH * 2).coerceAtLeast(10f)
                            onDrawBehind {
                                listOf(0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                                    val y = padH + chartH * frac
                                    drawLine(
                                        gridColor,
                                        Offset(padX, y),
                                        Offset(size.width - padX, y),
                                        strokeWidth = 1.dp.toPx()
                                    )
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Tap Test I/O to capture throughput telemetry",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val readGradient = remember(readColor) {
                    ShaderProvider.verticalGradient(
                        intArrayOf(readColor.copy(alpha = 0.28f).toArgb(), Color.Transparent.toArgb())
                    )
                }
                val writeGradient = remember(writeColor) {
                    ShaderProvider.verticalGradient(
                        intArrayOf(writeColor.copy(alpha = 0.18f).toArgb(), Color.Transparent.toArgb())
                    )
                }
                val axisLabel = rememberAxisLabelComponent(
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val marker = rememberDefaultCartesianMarker(
                    label = rememberTextComponent(
                        color = MaterialTheme.colorScheme.onSurface,
                        background = rememberShapeComponent(
                            fill = fill(glass.glassSurfaceElevated),
                            shape = CorneredShape.Pill
                        ),
                        padding = Insets(horizontalDp = 10f, verticalDp = 4f)
                    )
                )

                ProvideVicoTheme(rememberM3VicoTheme()) {
                    CartesianChartHost(
                        chart = rememberCartesianChart(
                            rememberLineCartesianLayer(
                                lineProvider = LineCartesianLayer.LineProvider.series(
                                    LineCartesianLayer.rememberLine(
                                        fill = LineCartesianLayer.LineFill.single(fill(readColor)),
                                        areaFill = LineCartesianLayer.AreaFill.single(fill(readGradient))
                                    ),
                                    LineCartesianLayer.rememberLine(
                                        fill = LineCartesianLayer.LineFill.single(fill(writeColor)),
                                        areaFill = LineCartesianLayer.AreaFill.single(fill(writeGradient))
                                    )
                                )
                            ),
                            startAxis = VerticalAxis.rememberStart(label = axisLabel),
                            bottomAxis = HorizontalAxis.rememberBottom(
                                label = axisLabel,
                                valueFormatter = { _, value, _ -> "#${value.toInt() + 1}" }
                            ),
                            marker = marker
                        ),
                        modelProducer = modelProducer,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("vico_io_telemetry_chart")
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(readColor)
                )
                Spacer(Modifier.width(6.dp))
                Text("Read", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(writeColor)
                )
                Spacer(Modifier.width(6.dp))
                Text("Write", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = String.format(Locale.US, "Peak %.0f MB/s", peakMbps),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
