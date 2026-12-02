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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.IndexedFileEntity
import com.example.data.repo.StorageHealthSummary
import com.example.ui.components.GlassCard
import com.example.ui.components.categoryVisual
import com.example.ui.components.formatBytes

@Composable
fun StorageHealthScreen(
    health: StorageHealthSummary?,
    duplicates: List<IndexedFileEntity>,
    onCleanCacheAndTemp: () -> Unit,
    onDeduplicateGroup: (List<IndexedFileEntity>) -> Unit,
    onMountExternalTree: (Uri) -> Unit,
    onUnmountExternalTree: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val treePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let(onMountExternalTree) }

    val dupeGroups = duplicates.groupBy { it.sha256Hash }.filter { it.value.size > 1 }.values.toList()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "health_header") {
            Text(
                text = "Storage Health & Analytics",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (health != null) {
            item(key = "health_donut") {
                GlassCard(shape = RoundedCornerShape(24.dp), elevated = true) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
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
                                        color = androidx.compose.ui.graphics.Color(0xFF38BDF8).copy(alpha = 0.25f),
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
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = health.healthStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Device Capacity", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${formatBytes(health.usedDeviceBytes)} / ${formatBytes(health.totalDeviceBytes)}",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = "${formatBytes(health.availableDeviceBytes)} available",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Workspace ${formatBytes(health.workspaceBytes)} · Vault ${formatBytes(health.vaultBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Category Breakdown
            item(key = "cat_breakdown") {
                GlassCard(shape = RoundedCornerShape(22.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Category Breakdown", style = MaterialTheme.typography.titleMedium)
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
                                        Text(formatBytes(stat.totalBytes), style = MaterialTheme.typography.labelSmall)
                                    }
                                    LinearProgressIndicator(
                                        progress = { (stat.totalBytes.toFloat() / maxBytes).coerceIn(0.03f, 1f) },
                                        color = color,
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

            // Optimizer Card
            item(key = "optimizer_card") {
                GlassCard(shape = RoundedCornerShape(22.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Temp & Cache Optimizer", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${formatBytes(health.cacheReclaimableBytes)} reclaimable cache & temp artifacts",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = onCleanCacheAndTemp,
                            modifier = Modifier.testTag("clean_cache_btn")
                        ) {
                            Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Optimize")
                        }
                    }
                }
            }

            // Storage Volumes & External Expansion
            item(key = "volumes_card") {
                GlassCard(shape = RoundedCornerShape(22.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Storage Volumes & External SD", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(onClick = { treePicker.launch(null) }) {
                                Icon(Icons.Filled.SdStorage, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Mount")
                            }
                        }
                        health.volumes.forEach { vol ->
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
                                            text = if (vol.totalBytes > 0) "${formatBytes(vol.availableBytes)} free of ${formatBytes(vol.totalBytes)}" else "SAF External Tree",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (vol.treeUri != null) {
                                    TextButton(onClick = { onUnmountExternalTree(vol.treeUri) }) {
                                        Text("Unmount")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Duplicate Finder
        item(key = "duplicates_header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "SHA-256 Duplicate Finder (${dupeGroups.size} group(s))",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        if (dupeGroups.isEmpty()) {
            item(key = "no_duplicates") {
                GlassCard(shape = RoundedCornerShape(18.dp)) {
                    Text(
                        text = "No byte-identical duplicate files detected across your indexed storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(dupeGroups, key = { it.first().sha256Hash }) { group ->
                val reclaimBytes = group.drop(1).sumOf { it.sizeBytes }
                GlassCard(shape = RoundedCornerShape(20.dp)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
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
                            Button(onClick = { onDeduplicateGroup(group) }) {
                                Text("Deduplicate")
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
