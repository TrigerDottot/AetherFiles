package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.IndexedFileEntity
import com.example.data.repo.FragmentationMetrics
import com.example.data.repo.IoBenchmarkResult
import com.example.data.repo.StorageHealthSummary
import com.example.data.repo.StorageVolumeInfo
import com.example.ui.components.GlassCard
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.SecondaryOutlineButton
import com.example.ui.components.categoryVisual
import com.example.ui.components.formatBytes
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocuments
import com.example.ui.theme.CatImages
import com.example.ui.theme.GrayGreen
import com.example.ui.theme.StatusWarning
import java.util.Locale

@Composable
fun DashboardScreen(
    health: StorageHealthSummary?,
    ioHistory: List<IoBenchmarkResult>,
    isBenchmarkRunning: Boolean,
    fragmentation: FragmentationMetrics?,
    duplicates: List<IndexedFileEntity>,
    onRunBenchmark: () -> Unit,
    onCleanCacheAndTemp: () -> Unit,
    onDeduplicateGroup: (List<IndexedFileEntity>) -> Unit,
    onExploreVolume: (StorageVolumeInfo) -> Unit,
    onExploreSafUri: (Uri) -> Unit,
    onUnmountExternalTree: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val treePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let(onExploreSafUri) }

    val dupeGroups = duplicates.groupBy { it.sha256Hash }.filter { it.value.size > 1 }.values.toList()
    val latestIo = ioHistory.lastOrNull()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "dash_header") {
            Column {
                Text(
                    text = "STORAGE TELEMETRY & DIAGNOSTICS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Dashboard",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (health != null) {
            item(key = "dash_capacity_donut") {
                GlassCard(shape = RoundedCornerShape(40.dp), elevated = true) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        val totalCatBytes = health.categoryStats.sumOf { it.totalBytes }.coerceAtLeast(1L)
                        Box(
                            modifier = Modifier.size(126.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stroke = Stroke(width = 18.dp.toPx(), cap = StrokeCap.Round)
                                val pad = 10.dp.toPx()
                                val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                                if (health.categoryStats.isEmpty()) {
                                    drawArc(
                                        color = GrayGreen.copy(alpha = 0.35f),
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = Offset(pad, pad),
                                        size = arcSize,
                                        style = stroke
                                    )
                                } else {
                                    var start = -90f
                                    health.categoryStats.forEach { stat ->
                                        val sweep = ((stat.totalBytes.toFloat() / totalCatBytes) * 360f).coerceAtLeast(6f)
                                        val (_, color) = categoryVisual(stat.category)
                                        drawArc(
                                            color = color,
                                            startAngle = start,
                                            sweepAngle = (sweep - 3f).coerceAtLeast(2f),
                                            useCenter = false,
                                            topLeft = Offset(pad, pad),
                                            size = arcSize,
                                            style = stroke
                                        )
                                        start += sweep
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${health.healthScore}%",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = health.healthStatus.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Storage Usage", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "${formatBytes(health.usedDeviceBytes)} / ${formatBytes(health.totalDeviceBytes)}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "${formatBytes(health.availableDeviceBytes)} AVAILABLE".uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "WORKSPACE ${formatBytes(health.workspaceBytes)} · VAULT ${formatBytes(health.vaultBytes)}".uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Read / Write Speed Telemetry Chart Card
            item(key = "dash_io_speeds") {
                GlassCard(shape = RoundedCornerShape(40.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "READ / WRITE THROUGHPUT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "I/O Speed Telemetry",
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            SecondaryOutlineButton(
                                onClick = onRunBenchmark,
                                enabled = !isBenchmarkRunning,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("run_io_benchmark_btn")
                            ) {
                                Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isBenchmarkRunning) "Testing..." else "Test I/O", maxLines = 1)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetricPill(
                                label = "SEQ READ",
                                value = latestIo?.let { String.format(Locale.US, "%.0f MB/s", it.readSpeedMbPs) } ?: "—",
                                accent = CatImages,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "SEQ WRITE",
                                value = latestIo?.let { String.format(Locale.US, "%.0f MB/s", it.writeSpeedMbPs) } ?: "—",
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "SEEK LATENCY",
                                value = latestIo?.let { String.format(Locale.US, "%.2f ms", it.randomAccessLatencyMs) } ?: "—",
                                accent = CatDocuments,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        IoThroughputChart(
                            history = ioHistory,
                            readColor = CatImages,
                            writeColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                        )
                    }
                }
            }

            // Fragmentation Gauge & Scatter Metrics Card
            if (fragmentation != null) {
                item(key = "dash_fragmentation") {
                    val fragColor = when {
                        fragmentation.fragmentationPercent <= 25 -> CatImages
                        fragmentation.fragmentationPercent <= 55 -> StatusWarning
                        else -> MaterialTheme.colorScheme.primary
                    }
                    GlassCard(shape = RoundedCornerShape(40.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(104.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val stroke = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
                                        val pad = 8.dp.toPx()
                                        val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                                        drawArc(
                                            color = GrayGreen.copy(alpha = 0.25f),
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
                                            sweepAngle = 270f * (fragmentation.fragmentationPercent / 100f),
                                            useCenter = false,
                                            topLeft = Offset(pad, pad),
                                            size = arcSize,
                                            style = stroke
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "${fragmentation.fragmentationPercent}%",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = fragColor
                                        )
                                        Text(
                                            text = "FRAG",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "FRAGMENTATION ANALYSIS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = fragmentation.scatterStatus,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${fragmentation.smallFileRatioPercent}% small files (<16 KB) · Depth ${fragmentation.maxDirectoryDepth}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "AVG OBJECT ${formatBytes(fragmentation.avgFileSizeBytes)} · ${fragmentation.totalIndexedCount} FILES".uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = fragColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "dash_cat_breakdown") {
                GlassCard(shape = RoundedCornerShape(40.dp)) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Category Breakdown", style = MaterialTheme.typography.titleLarge)
                        val maxBytes = health.categoryStats.maxOfOrNull { it.totalBytes }?.coerceAtLeast(1L) ?: 1L
                        if (health.categoryStats.isEmpty()) {
                            Text("No indexed files yet.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            health.categoryStats.forEach { stat ->
                                val (_, color) = categoryVisual(stat.category)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(color)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text("${stat.category} (${stat.fileCount})", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Text(formatBytes(stat.totalBytes).uppercase(), style = MaterialTheme.typography.labelSmall)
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

            item(key = "dash_optimizer") {
                GlassCard(shape = RoundedCornerShape(40.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Temp & Cache Optimizer", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "${formatBytes(health.cacheReclaimableBytes)} reclaimable cache & temp artifacts",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        PrimaryCtaButton(
                            onClick = onCleanCacheAndTemp,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("clean_cache_btn")
                        ) {
                            Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Optimize", maxLines = 1)
                        }
                    }
                }
            }

            item(key = "dash_volumes_explore") {
                GlassCard(shape = RoundedCornerShape(40.dp)) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "MEMORY EXAMINATION",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Volumes & Storage",
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            SecondaryOutlineButton(
                                onClick = { treePicker.launch(null) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("explore_external_btn")
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Explore", maxLines = 1)
                            }
                        }

                        health.volumes.forEach { vol ->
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
                                            Text(vol.label, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = (if (vol.totalBytes > 0) {
                                                    "${formatBytes(vol.availableBytes)} free of ${formatBytes(vol.totalBytes)}"
                                                } else {
                                                    "External Memory Tree"
                                                }).uppercase(),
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
                                            Text("Explore", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                        }
                                        if (vol.treeUri != null) {
                                            IconButton(onClick = { onUnmountExternalTree(vol.treeUri) }) {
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

        item(key = "duplicates_header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "SHA-256 DUPLICATE FINDER (${dupeGroups.size} GROUP(S))",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (dupeGroups.isEmpty()) {
            item(key = "no_duplicates") {
                GlassCard(shape = RoundedCornerShape(24.dp), shadowElevation = 10.dp) {
                    Text(
                        text = "No byte-identical duplicate files detected across your indexed storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(dupeGroups, key = { it.first().sha256Hash }) { group ->
                val reclaimBytes = group.drop(1).sumOf { it.sizeBytes }
                GlassCard(shape = RoundedCornerShape(24.dp), shadowElevation = 12.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${group.size} copies · Save ${formatBytes(reclaimBytes)}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "SHA-256: ${group.first().sha256Hash.take(20)}...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            PrimaryCtaButton(
                                onClick = { onDeduplicateGroup(group) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text("Deduplicate", maxLines = 1)
                            }
                        }
                        group.forEach { copy ->
                            Text(
                                text = "• ${copy.displayName} (${copy.parentPath})",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(accent.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, color = accent, maxLines = 1)
        }
    }
}

@Composable
private fun IoThroughputChart(
    history: List<IoBenchmarkResult>,
    readColor: Color,
    writeColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val w = size.width
            val h = size.height
            val padH = 8.dp.toPx()
            val chartH = (h - padH * 2).coerceAtLeast(10f)

            // Horizontal reference lines
            listOf(0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                val y = padH + chartH * frac
                drawLine(
                    color = GrayGreen.copy(alpha = 0.25f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (history.isEmpty()) return@Canvas

            val points = if (history.size == 1) listOf(history.first(), history.first()) else history
            val maxSpeed = points.maxOf { maxOf(it.readSpeedMbPs, it.writeSpeedMbPs) }.coerceAtLeast(50f)
            val stepX = if (points.size > 1) w / (points.size - 1) else w

            fun buildPath(selector: (IoBenchmarkResult) -> Float): Path {
                val p = Path()
                points.forEachIndexed { idx, sample ->
                    val x = idx * stepX
                    val ratio = (selector(sample) / maxSpeed).coerceIn(0.05f, 1f)
                    val y = padH + chartH * (1f - ratio)
                    if (idx == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                return p
            }

            val readPath = buildPath { it.readSpeedMbPs }
            val writePath = buildPath { it.writeSpeedMbPs }

            val readArea = Path().apply {
                addPath(readPath)
                lineTo(w, padH + chartH)
                lineTo(0f, padH + chartH)
                close()
            }
            drawPath(
                path = readArea,
                brush = Brush.verticalGradient(listOf(readColor.copy(alpha = 0.22f), Color.Transparent))
            )
            drawPath(
                path = readPath,
                color = readColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = writePath,
                color = writeColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            points.forEachIndexed { idx, sample ->
                val x = idx * stepX
                val ry = padH + chartH * (1f - (sample.readSpeedMbPs / maxSpeed).coerceIn(0.05f, 1f))
                val wy = padH + chartH * (1f - (sample.writeSpeedMbPs / maxSpeed).coerceIn(0.05f, 1f))
                drawCircle(color = readColor, radius = 4.dp.toPx(), center = Offset(x, ry))
                drawCircle(color = writeColor, radius = 4.dp.toPx(), center = Offset(x, wy))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(readColor))
                Spacer(Modifier.width(4.dp))
                Text("READ MB/S", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(writeColor))
                Spacer(Modifier.width(4.dp))
                Text("WRITE MB/S", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            Text("${history.size} SAMPLE(S)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
