package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.runtime.LaunchedEffect
import com.example.ui.components.DashboardLoadingSkeleton
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ads.LiquidGlassNativeAdCard
import com.example.data.db.IndexedFileEntity
import com.example.data.repo.DefragmentationResult
import com.example.data.repo.FragmentationMetrics
import com.example.data.repo.IoBenchmarkResult
import com.example.data.repo.StorageHealthSummary
import com.example.data.repo.StorageVolumeInfo
import com.example.ui.components.ContentSurfaceCard
import com.example.ui.components.FileThumbnailBox
import com.google.android.gms.ads.nativead.NativeAd
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SecondaryOutlineButton
import com.example.ui.components.categoryVisual
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimestamp
import com.example.ui.components.pressScale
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
    val treePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let(onExploreSafUri) }

    val dupeGroups = remember(duplicates) {
        duplicates.groupBy { it.sha256Hash }.filter { it.value.size > 1 }.values.toList()
    }
    val latestIo = ioHistory.lastOrNull()
    var renameTarget by remember { mutableStateOf<IndexedFileEntity?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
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
                    text = "Capacity telemetry, I/O throughput, storage defragmentation, and duplicates",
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
                ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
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
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Storage Usage", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "${formatBytes(health.usedDeviceBytes)} of ${formatBytes(health.totalDeviceBytes)}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "${formatBytes(health.availableDeviceBytes)} free",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Workspace ${formatBytes(health.workspaceBytes)} / Vault ${formatBytes(health.vaultBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Read / Write Speed Telemetry Chart Card
            item(key = "dash_io_speeds") {
                ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "I/O Speed Telemetry",
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            SecondaryOutlineButton(
                                onClick = onRunBenchmark,
                                enabled = !isBenchmarkRunning,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("run_io_benchmark_btn")
                            ) {
                                Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isBenchmarkRunning) "Testing..." else "Test I/O", maxLines = 1, softWrap = false)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f))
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
                                color = GrayGreen.copy(alpha = 0.30f)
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
                                color = GrayGreen.copy(alpha = 0.30f)
                            )
                            TelemetryStatColumn(
                                label = "Seek Latency",
                                value = latestIo?.let { String.format(Locale.US, "%.2f ms", it.randomAccessLatencyMs) } ?: "--",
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

            // Fragmentation Analysis & Real Storage Defragmentation Card
            if (fragmentation != null) {
                item(key = "dash_fragmentation") {
                    val fragColor = when {
                        fragmentation.fragmentationPercent <= 25 -> CatImages
                        fragmentation.fragmentationPercent <= 55 -> StatusWarning
                        else -> MaterialTheme.colorScheme.primary
                    }
                    ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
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
                                            text = "Scatter",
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
                                        text = fragmentation.scatterStatus,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${fragmentation.dbFreelistPercent}% SQLite free pages / ${fragmentation.smallFileRatioPercent}% small objects",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Avg ${formatBytes(fragmentation.avgFileSizeBytes)} across ${fragmentation.totalIndexedCount} files (depth ${fragmentation.maxDirectoryDepth})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = fragColor
                                    )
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

                            lastDefragResult?.let { res ->
                                Text(
                                    text = "Last pass: compacted ${res.filesCompacted} files, freed ${res.dbPagesFreed} SQLite pages (${res.beforePercent}% to ${res.afterPercent}%)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Rewrites workspace files sequentially and vacuums the index database.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(10.dp))
                                PrimaryCtaButton(
                                    onClick = onDefragment,
                                    enabled = !isDefragmenting,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                    modifier = Modifier.testTag("defragment_btn")
                                ) {
                                    Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isDefragmenting) "Running..." else "Defragment", maxLines = 1)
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

            item(key = "dash_cat_breakdown") {
                ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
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

            item(key = "dash_volumes_explore") {
                ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
                    Column(
                        modifier = Modifier.padding(22.dp),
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
                                Text("Explore", maxLines = 1)
                            }
                        }

                        health.volumes.forEachIndexed { idx, vol ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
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
                                            Text(vol.label, style = MaterialTheme.typography.titleSmall)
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
                Text(
                    text = "No byte-identical duplicate files found across your indexed storage.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                )
            }
        } else {
            items(
                items = dupeGroups,
                key = { it.first().sha256Hash },
                contentType = { "dupe_group" }
            ) { group ->
                val reclaimBytes = group.drop(1).sumOf { it.sizeBytes }
                ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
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
                                Text("Keep First", maxLines = 1)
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
    val cardShape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .pressScale(interactionSource = cardInteraction)
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .clickable(
                interactionSource = cardInteraction,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onPreview
            )
            .border(1.dp, GrayGreen.copy(alpha = 0.28f), cardShape)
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
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(readColor)
                )
                Spacer(Modifier.width(6.dp))
                Text("Read MB/s", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                Text("Write MB/s", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            Text("${history.size} sample(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
