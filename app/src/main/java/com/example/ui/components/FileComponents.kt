package com.example.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.db.FileWithTags
import com.example.data.db.TagEntity
import com.example.data.mime.FileCategory
import com.example.data.prefs.SwipeGestureAction
import com.example.ui.FilePreviewState
import com.example.ui.theme.CatArchives
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocuments
import com.example.ui.theme.CatImages
import com.example.ui.theme.CatOther
import com.example.ui.theme.CatVault
import com.example.ui.theme.CatVideo
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

fun categoryVisual(category: String): Pair<ImageVector, Color> {
    return when (runCatching { FileCategory.valueOf(category) }.getOrDefault(FileCategory.OTHER)) {
        FileCategory.DOCUMENTS -> Icons.Filled.Description to CatDocuments
        FileCategory.IMAGES -> Icons.Filled.Image to CatImages
        FileCategory.VIDEO -> Icons.Filled.VideoFile to CatVideo
        FileCategory.AUDIO -> Icons.Filled.AudioFile to CatAudio
        FileCategory.ARCHIVES -> Icons.Filled.Archive to CatArchives
        FileCategory.CODE -> Icons.Filled.Code to Color(0xFF38BDF8)
        FileCategory.VAULT -> Icons.Filled.Lock to CatVault
        FileCategory.OTHER -> Icons.AutoMirrored.Filled.InsertDriveFile to CatOther
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileRowCard(
    item: FileWithTags,
    isSelected: Boolean,
    isBatchMode: Boolean,
    rightAction: SwipeGestureAction,
    leftAction: SwipeGestureAction,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onStarToggle: () -> Unit,
    onRightGesture: () -> Unit,
    onLeftGesture: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (icon, tint) = categoryVisual(item.file.category)
    val offsetX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val threshold = 140f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        // Subtle gesture hint backdrop
        if (offsetX.value != 0f) {
            val isRight = offsetX.value > 0f
            val hintAction = if (isRight) rightAction else leftAction
            val hintColor = if (isRight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(hintColor.copy(alpha = 0.22f))
                    .padding(horizontal = 20.dp),
                contentAlignment = if (isRight) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Text(
                    text = hintAction.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = hintColor
                )
            }
        }

        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(rightAction, leftAction) {
                    if (rightAction == SwipeGestureAction.NONE && leftAction == SwipeGestureAction.NONE) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                when {
                                    offsetX.value > threshold && rightAction != SwipeGestureAction.NONE -> onRightGesture()
                                    offsetX.value < -threshold && leftAction != SwipeGestureAction.NONE -> onLeftGesture()
                                }
                                offsetX.animateTo(0f, animationSpec = spring())
                            }
                        },
                        onDragCancel = {
                            scope.launch { offsetX.animateTo(0f, animationSpec = spring()) }
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            scope.launch {
                                val next = (offsetX.value + dragAmount).coerceIn(-220f, 220f)
                                offsetX.snapTo(next)
                            }
                        }
                    )
                }
                .combinedClickable(
                    onClick = onTap,
                    onLongClick = onLongPress
                )
                .testTag("file_row_${item.file.displayName}"),
            shape = RoundedCornerShape(20.dp),
            elevated = isSelected,
            tintOverride = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f) else null
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = item.file.category,
                            tint = tint
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.file.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${formatBytes(item.file.sizeBytes)} · ${item.file.parentPath} · ${formatTimestamp(item.file.lastModified)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.tags.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            item.tags.forEach { tag ->
                                val tagColor = Color(tag.colorHex)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(tagColor.copy(alpha = 0.18f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = tag.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tagColor
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isBatchMode) {
                    IconButton(
                        onClick = onStarToggle,
                        modifier = Modifier.testTag("star_btn_${item.file.displayName}")
                    ) {
                        Icon(
                            imageVector = if (item.file.isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (item.file.isStarred) "Unstar file" else "Star file",
                            tint = if (item.file.isStarred) Color(0xFFFBBF24) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileGridTile(
    item: FileWithTags,
    isSelected: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (icon, tint) = categoryVisual(item.file.category)
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onTap, onLongClick = onLongPress)
            .testTag("file_grid_${item.file.displayName}"),
        shape = RoundedCornerShape(20.dp),
        elevated = isSelected,
        tintOverride = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else null
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tint.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Filled.CheckCircle else icon,
                        contentDescription = item.file.category,
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else tint
                    )
                }
                if (item.file.isStarred) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = "Starred",
                        tint = Color(0xFFFBBF24),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = item.file.displayName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${formatBytes(item.file.sizeBytes)} · ${item.file.category}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun BatchActionBar(
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onTag: () -> Unit,
    onAddToFolder: () -> Unit,
    onZip: () -> Unit,
    onEncrypt: () -> Unit,
    onDelete: () -> Unit
) {
    AnimatedVisibility(
        visible = selectedCount > 0,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut()
    ) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            shape = RoundedCornerShape(24.dp),
            elevated = true
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$selectedCount",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(onClick = onSelectAll, modifier = Modifier.testTag("batch_select_all")) {
                        Icon(Icons.Filled.SelectAll, contentDescription = "Select all")
                    }
                    IconButton(onClick = onTag, modifier = Modifier.testTag("batch_tag")) {
                        Icon(Icons.Filled.Label, contentDescription = "Tag selected")
                    }
                    IconButton(onClick = onAddToFolder, modifier = Modifier.testTag("batch_folder")) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = "Add to folder")
                    }
                    IconButton(onClick = onZip, modifier = Modifier.testTag("batch_zip")) {
                        Icon(Icons.Filled.FolderZip, contentDescription = "Compress to ZIP")
                    }
                    IconButton(onClick = onEncrypt, modifier = Modifier.testTag("batch_encrypt")) {
                        Icon(Icons.Filled.Lock, contentDescription = "Encrypt to Vault")
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("batch_delete")) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                    }
                }
                IconButton(onClick = onClear, modifier = Modifier.testTag("batch_clear")) {
                    Icon(Icons.Filled.Close, contentDescription = "Cancel selection")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilePreviewDialog(
    preview: FilePreviewState,
    allTags: List<TagEntity>,
    onDismiss: () -> Unit,
    onToggleTag: (Long, Boolean) -> Unit,
    onEncryptOrDecrypt: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val item = preview.file
    val attachedIds = remember(item.tags) { item.tags.map { it.id }.toSet() }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = item.file.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.file.mimeType} · ${formatBytes(item.file.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (item.file.mimeType.startsWith("image/") && preview.localUri != null) {
                    AsyncImage(
                        model = preview.localUri,
                        contentDescription = item.file.displayName,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Crop
                    )
                }

                if (preview.textContent != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = preview.textContent.ifBlank { "(Empty file)" },
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Source: ${item.file.parentPath}", style = MaterialTheme.typography.bodySmall)
                    if (item.file.sha256Hash.isNotEmpty()) {
                        Text(
                            text = "SHA-256: ${item.file.sha256Hash.take(24)}...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text("Tags", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allTags.forEach { tag ->
                        val isAttached = tag.id in attachedIds
                        FilterChip(
                            selected = isAttached,
                            onClick = { onToggleTag(tag.id, !isAttached) },
                            label = { Text(tag.name) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (preview.localUri != null) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(preview.localUri, item.file.mimeType)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching { context.startActivity(Intent.createChooser(intent, "Open with")) }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open")
                        }
                        OutlinedButton(
                            onClick = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = item.file.mimeType
                                    putExtra(Intent.EXTRA_STREAM, preview.localUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching { context.startActivity(Intent.createChooser(share, "Share file")) }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share")
                        }
                    }
                }

                if (confirmDelete) {
                    Button(
                        onClick = onDelete,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Confirm Permanent Delete")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onEncryptOrDecrypt) {
                Icon(
                    imageVector = if (item.file.isEncrypted) Icons.Filled.LockOpen else Icons.Filled.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (item.file.isEncrypted) "Decrypt Copy" else "Move to Vault")
            }
        },
        dismissButton = {
            Row {
                if (!confirmDelete) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}
