package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.FolderOpen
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.db.FileWithTags
import com.example.data.db.TagEntity
import com.example.data.media.ThumbnailEngine
import com.example.data.media.ThumbnailRequest
import com.example.data.mime.ApkMetadataHelper
import com.example.data.mime.FileCategory
import com.example.data.prefs.SwipeGestureAction
import com.example.data.repo.BrowserNode
import com.example.data.repo.DestinationFolderEntry
import com.example.ui.FilePreviewState
import com.example.ui.theme.CatArchives
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocuments
import com.example.ui.theme.CatImages
import com.example.ui.theme.CatOther
import com.example.ui.theme.CatVault
import com.example.ui.theme.CatVideo
import com.example.ui.theme.CrystalRadii
import com.example.ui.theme.CrystalShapes
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val VISUAL_DOCUMENTS = Icons.Filled.Description to CatDocuments
private val VISUAL_IMAGES = Icons.Filled.Image to CatImages
private val VISUAL_VIDEO = Icons.Filled.VideoFile to CatVideo
private val VISUAL_AUDIO = Icons.Filled.AudioFile to CatAudio
private val VISUAL_ARCHIVES = Icons.Filled.Archive to CatArchives
private val VISUAL_CODE = Icons.Filled.Code to CatDocuments
private val VISUAL_VAULT = Icons.Filled.Lock to CatVault
private val VISUAL_OTHER = Icons.AutoMirrored.Filled.InsertDriveFile to CatOther

/** Maps a [FileCategory] name to its representative Material icon and WCAG-safe accent tint in O(1). */
fun categoryVisual(category: String): Pair<ImageVector, Color> {
    return when (category) {
        "DOCUMENTS" -> VISUAL_DOCUMENTS
        "IMAGES" -> VISUAL_IMAGES
        "VIDEO" -> VISUAL_VIDEO
        "AUDIO" -> VISUAL_AUDIO
        "ARCHIVES" -> VISUAL_ARCHIVES
        "CODE" -> VISUAL_CODE
        "VAULT" -> VISUAL_VAULT
        else -> VISUAL_OTHER
    }
}

fun supportsThumbnail(mimeType: String): Boolean {
    return mimeType.startsWith("image/") ||
        mimeType.startsWith("video/") ||
        mimeType.startsWith("audio/") ||
        mimeType == "application/pdf"
}

@Composable
fun FileThumbnailBox(
    uriString: String,
    mimeType: String,
    categoryIcon: ImageVector,
    tint: Color,
    isSelected: Boolean,
    isEncrypted: Boolean,
    displayName: String = "",
    sizeBytes: Long = 0L,
    lastModified: Long = 0L,
    boxSize: Dp = 46.dp,
    cornerRadius: Dp = 16.dp,
    preloadedApkMeta: com.example.data.mime.ApkMetadata? = null,
    skipApkCheck: Boolean = false
) {
    val context = LocalContext.current
    val glass = LocalLiquidGlass.current
    val resolvedTint = glass.customIconTint ?: tint
    val isApk = !skipApkCheck && !isEncrypted && ApkMetadataHelper.isApkFile(mimeType, displayName)
    var apkMeta by remember(uriString, sizeBytes, lastModified, isApk, preloadedApkMeta) {
        mutableStateOf(
            preloadedApkMeta ?: if (isApk) ApkMetadataHelper.getCached(uriString, sizeBytes, lastModified) else null
        )
    }
    if (isApk && apkMeta == null) {
        LaunchedEffect(uriString, sizeBytes, lastModified) {
            apkMeta = ApkMetadataHelper.loadApkMetadata(context, uriString, sizeBytes, lastModified)
        }
    }

    val thumbShape = when (cornerRadius) {
        12.dp -> CrystalShapes.Thumb12
        10.dp -> CrystalShapes.Thumb10
        else -> remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    }
    Box(
        modifier = Modifier
            .size(boxSize)
            .clip(thumbShape)
            .background(resolvedTint.copy(alpha = if (glass.isDark) 0.18f else 0.14f))
            .border(1.dp, resolvedTint.copy(alpha = 0.24f), thumbShape),
        contentAlignment = Alignment.Center
    ) {
        val apkIcon = apkMeta?.iconBitmap
        if (apkIcon != null) {
            Image(
                bitmap = apkIcon,
                contentDescription = apkMeta?.appLabel ?: displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .clip(RoundedCornerShape((cornerRadius.value - 3f).coerceAtLeast(4f).dp))
            )
        } else {
            Icon(
                imageVector = if (isApk) Icons.Filled.Android else categoryIcon,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(boxSize * 0.48f)
            )
        }
        if (!isEncrypted && !isApk && supportsThumbnail(mimeType)) {
            val imageLoader = remember(context) { ThumbnailEngine.getImageLoader(context) }
            AsyncImage(
                model = remember(uriString, mimeType) { ThumbnailRequest(uriString, mimeType) },
                imageLoader = imageLoader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.82f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserNodeCard(
    node: BrowserNode,
    isSelected: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val category = if (node.isDirectory) FileCategory.OTHER.name
    else node.fileItem?.file?.category ?: FileCategory.OTHER.name
    val (icon, tint) = categoryVisual(category)

    ContentSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("browser_node_${node.name}"),
        shape = CrystalShapes.Card,
        selected = isSelected,
        shadowElevation = 0.dp,
        enablePressScale = false,
        onClick = onTap,
        onLongClick = onLongPress
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (node.isDirectory) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CrystalShapes.Thumb12)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.Folder,
                        contentDescription = "Folder",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                FileThumbnailBox(
                    uriString = node.fileItem?.file?.uriString ?: node.id,
                    mimeType = node.mimeType,
                    categoryIcon = icon,
                    tint = tint,
                    isSelected = isSelected,
                    isEncrypted = false,
                    displayName = node.name,
                    sizeBytes = node.sizeBytes,
                    lastModified = node.lastModified,
                    cornerRadius = 12.dp
                )
            }
            Spacer(Modifier.width(12.dp))
            val nodeSubtitle = remember(node.isDirectory, node.childCount, node.sizeBytes, node.mimeType, node.lastModified) {
                if (node.isDirectory) {
                    "${node.childCount} items / ${formatTimestamp(node.lastModified)}"
                } else {
                    "${formatBytes(node.sizeBytes)} / ${node.mimeType} / ${formatTimestamp(node.lastModified)}"
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = node.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = nodeSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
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
    val swipeEnabled = rightAction != SwipeGestureAction.NONE || leftAction != SwipeGestureAction.NONE
    val offsetXState = if (swipeEnabled) remember { mutableFloatStateOf(0f) } else null
    val scope = if (swipeEnabled) rememberCoroutineScope() else null
    val threshold = 140f
    val latestRightGesture by rememberUpdatedState(onRightGesture)
    val latestLeftGesture by rememberUpdatedState(onLeftGesture)
    val swipeDirection = if (offsetXState != null) {
        remember {
            derivedStateOf {
                val v = offsetXState.floatValue
                when {
                    v > 2f -> 1
                    v < -2f -> -1
                    else -> 0
                }
            }
        }.value
    } else {
        0
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
    ) {
        if (swipeDirection != 0) {
            val isRight = swipeDirection > 0
            val hintAction = if (isRight) rightAction else leftAction
            val hintColor = if (isRight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
            val hintLabel = if (hintAction == SwipeGestureAction.STAR && item.file.isStarred) {
                "UNSTAR"
            } else {
                hintAction.label.uppercase()
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(CrystalShapes.Card)
                    .background(hintColor.copy(alpha = 0.14f))
                    .padding(horizontal = 20.dp),
                contentAlignment = if (isRight) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Text(
                    text = hintLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = hintColor
                )
            }
        }

        val dragModifier = if (offsetXState != null && scope != null) {
            Modifier
                .graphicsLayer {
                    val tx = offsetXState.floatValue
                    translationX = tx
                    if (tx != 0f) {
                        val dragRatio = (abs(tx) / 220f).coerceIn(0f, 1f)
                        scaleX = 1f + (dragRatio * 0.03f)
                    }
                }
                .pointerInput(rightAction, leftAction) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val current = offsetXState.floatValue
                            when {
                                current > threshold && rightAction != SwipeGestureAction.NONE -> latestRightGesture()
                                current < -threshold && leftAction != SwipeGestureAction.NONE -> latestLeftGesture()
                            }
                            scope.launch {
                                animate(
                                    initialValue = offsetXState.floatValue,
                                    targetValue = 0f,
                                    animationSpec = tween(AetherMotion.MoveDurationMs, easing = AetherMotion.EaseOut)
                                ) { value, _ -> offsetXState.floatValue = value }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                animate(
                                    initialValue = offsetXState.floatValue,
                                    targetValue = 0f,
                                    animationSpec = tween(AetherMotion.MoveDurationMs, easing = AetherMotion.EaseOut)
                                ) { value, _ -> offsetXState.floatValue = value }
                            }
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            offsetXState.floatValue = (offsetXState.floatValue + dragAmount).coerceIn(-220f, 220f)
                        }
                    )
                }
        } else {
            Modifier
        }

        ContentSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .then(dragModifier)
                .testTag("file_row_${item.file.displayName}"),
            shape = CrystalShapes.Card,
            selected = isSelected,
            shadowElevation = 0.dp,
            enablePressScale = false,
            onClick = onTap,
            onLongClick = onLongPress
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val context = LocalContext.current
                val isApk = !item.file.isEncrypted && ApkMetadataHelper.isApkFile(item.file.mimeType, item.file.displayName)
                var apkMeta by remember(item.file.uriString, item.file.sizeBytes, item.file.lastModified, isApk) {
                    mutableStateOf(
                        if (isApk) ApkMetadataHelper.getCached(item.file.uriString, item.file.sizeBytes, item.file.lastModified) else null
                    )
                }
                if (isApk && apkMeta == null) {
                    LaunchedEffect(item.file.uriString, item.file.sizeBytes, item.file.lastModified) {
                        apkMeta = ApkMetadataHelper.loadApkMetadata(context, item.file.uriString, item.file.sizeBytes, item.file.lastModified)
                    }
                }

                FileThumbnailBox(
                    uriString = item.file.uriString,
                    mimeType = item.file.mimeType,
                    categoryIcon = icon,
                    tint = tint,
                    isSelected = isSelected,
                    isEncrypted = item.file.isEncrypted,
                    displayName = item.file.displayName,
                    sizeBytes = item.file.sizeBytes,
                    lastModified = item.file.lastModified,
                    cornerRadius = 12.dp,
                    preloadedApkMeta = apkMeta,
                    skipApkCheck = true
                )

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
                    val rowSubtitle = remember(
                        item.file.sizeBytes,
                        item.file.parentPath,
                        item.file.lastModified,
                        isApk,
                        apkMeta
                    ) {
                        if (isApk && apkMeta != null) {
                            val ver = apkMeta?.versionName?.let { "v$it" } ?: "v${apkMeta?.versionCode}"
                            "${apkMeta?.appLabel} (${apkMeta?.packageName}) • $ver • ${formatBytes(item.file.sizeBytes)}"
                        } else {
                            "${formatBytes(item.file.sizeBytes)} / ${item.file.parentPath} / ${formatTimestamp(item.file.lastModified)}"
                        }
                    }
                    Text(
                        text = rowSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.tags.isNotEmpty()) {
                        val rowGlass = LocalLiquidGlass.current
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val tagLimit = item.tags.size.coerceAtMost(3)
                            for (tIdx in 0 until tagLimit) {
                                val tag = item.tags[tIdx]
                                val tagColor = Color(tag.colorHex)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .clip(CrystalShapes.Pill)
                                        .background(tagColor.copy(alpha = if (rowGlass.isDark) 0.24f else 0.16f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(tagColor)
                                    )
                                    Text(
                                        text = tag.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isBatchMode) {
                    val starred = item.file.isStarred
                    IconButton(
                        onClick = onStarToggle,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("star_btn_${item.file.displayName}")
                    ) {
                        Icon(
                            imageVector = if (starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (starred) "Unstar file" else "Star file",
                            tint = if (starred) StatusWarning else MaterialTheme.colorScheme.onSurfaceVariant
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
    ContentSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("file_grid_${item.file.displayName}"),
        shape = CrystalShapes.Card,
        selected = isSelected,
        shadowElevation = 0.dp,
        enablePressScale = false,
        onClick = onTap,
        onLongClick = onLongPress
    ) {
        val tileContext = LocalContext.current
        val isApkTile = !item.file.isEncrypted && ApkMetadataHelper.isApkFile(item.file.mimeType, item.file.displayName)
        var apkTileMeta by remember(item.file.uriString, item.file.sizeBytes, item.file.lastModified, isApkTile) {
            mutableStateOf(
                if (isApkTile) ApkMetadataHelper.getCached(item.file.uriString, item.file.sizeBytes, item.file.lastModified) else null
            )
        }
        if (isApkTile && apkTileMeta == null) {
            LaunchedEffect(item.file.uriString, item.file.sizeBytes, item.file.lastModified) {
                apkTileMeta = ApkMetadataHelper.loadApkMetadata(tileContext, item.file.uriString, item.file.sizeBytes, item.file.lastModified)
            }
        }
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FileThumbnailBox(
                    uriString = item.file.uriString,
                    mimeType = item.file.mimeType,
                    categoryIcon = icon,
                    tint = tint,
                    isSelected = isSelected,
                    isEncrypted = item.file.isEncrypted,
                    displayName = item.file.displayName,
                    sizeBytes = item.file.sizeBytes,
                    lastModified = item.file.lastModified,
                    boxSize = 44.dp,
                    cornerRadius = 10.dp,
                    preloadedApkMeta = apkTileMeta,
                    skipApkCheck = true
                )
                if (item.file.isStarred) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = "Starred",
                        tint = StatusWarning,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = item.file.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val tileSubtitle = remember(item.file.sizeBytes, item.file.category, isApkTile, apkTileMeta) {
                if (isApkTile && apkTileMeta != null) {
                    "${apkTileMeta?.appLabel} • v${apkTileMeta?.versionName ?: apkTileMeta?.versionCode}"
                } else {
                    "${formatBytes(item.file.sizeBytes)} / ${item.file.category}"
                }
            }
            Text(
                text = tileSubtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun BatchActionBar(
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onShare: () -> Unit = {},
    onTag: () -> Unit,
    onAddToFolder: () -> Unit,
    onCopyTo: () -> Unit = {},
    onMoveTo: () -> Unit = {},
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
            shape = RoundedCornerShape(28.dp),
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
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onSelectAll,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("batch_select_all")
                    ) {
                        Icon(Icons.Filled.SelectAll, contentDescription = "Select all")
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("batch_share")
                    ) {
                        Icon(
                            Icons.Filled.Share,
                            contentDescription = "Share selected",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onTag,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("batch_tag")
                    ) {
                        Icon(Icons.Filled.Label, contentDescription = "Tag selected")
                    }
                    IconButton(
                        onClick = onAddToFolder,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("batch_folder")
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = "Add to folder")
                    }
                    IconButton(
                        onClick = onCopyTo,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("batch_copy_to")
                    ) {
                        Icon(Icons.Filled.FolderCopy, contentDescription = "Copy to folder")
                    }
                    IconButton(
                        onClick = onMoveTo,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("batch_move_to")
                    ) {
                        Icon(Icons.Filled.Folder, contentDescription = "Move to folder")
                    }
                    IconButton(
                        onClick = onZip,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("batch_zip")
                    ) {
                        Icon(Icons.Filled.FolderZip, contentDescription = "Compress to ZIP")
                    }
                    IconButton(
                        onClick = onEncrypt,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("batch_encrypt")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = "Encrypt to Vault")
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("batch_delete")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                    }
                }
                IconButton(
                    onClick = onClear,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("batch_clear")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Cancel selection")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun FilePreviewDialog(
    preview: FilePreviewState,
    siblings: List<FileWithTags> = emptyList(),
    allTags: List<TagEntity>,
    onSelectSibling: (FileWithTags) -> Unit = {},
    onDismiss: () -> Unit,
    onToggleTag: (Long, Boolean) -> Unit,
    onEncryptOrDecrypt: () -> Unit,
    onExtractArchive: () -> Unit,
    onCompressZip: () -> Unit,
    onInstallApk: () -> Unit = {},
    onShareClick: () -> Unit = {},
    onRename: () -> Unit = {},
    onMakeCopy: () -> Unit = {},
    onCopyTo: () -> Unit = {},
    onMoveTo: () -> Unit = {},
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val effectiveSiblings = remember(siblings, preview.file) {
        when {
            siblings.isEmpty() -> listOf(preview.file)
            siblings.any { it.file.uriString == preview.file.file.uriString } -> siblings
            else -> listOf(preview.file) + siblings
        }
    }
    val initialIndex = remember(effectiveSiblings, preview.file.file.uriString) {
        effectiveSiblings.indexOfFirst { it.file.uriString == preview.file.file.uriString }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { effectiveSiblings.size }
    )

    // Keep pager aligned if external file rename updates URI
    LaunchedEffect(preview.file.file.uriString, effectiveSiblings.size) {
        val targetIdx = effectiveSiblings.indexOfFirst { it.file.uriString == preview.file.file.uriString }
        if (targetIdx >= 0 && targetIdx != pagerState.currentPage && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(targetIdx)
        }
    }

    // Load newly settled page details automatically when swiping left/right
    LaunchedEffect(pagerState.settledPage, effectiveSiblings) {
        val settled = effectiveSiblings.getOrNull(pagerState.settledPage)
        if (settled != null && settled.file.uriString != preview.file.file.uriString) {
            onSelectSibling(settled)
        }
    }

    var confirmDelete by remember(preview.file.file.uriString) { mutableStateOf(false) }
    LaunchedEffect(confirmDelete) {
        if (confirmDelete) {
            delay(4000L)
            confirmDelete = false
        }
    }

    val deleteScale by animateFloatAsState(
        targetValue = if (confirmDelete) 1.04f else 1f,
        animationSpec = tween(160, easing = AetherMotion.EaseOut),
        label = "delete_confirm_pulse"
    )

    var popoverVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { popoverVisible = true }

    val glass = LocalLiquidGlass.current
    val activeItem = effectiveSiblings.getOrNull(pagerState.currentPage) ?: preview.file

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AnimatedVisibility(
            visible = popoverVisible,
            enter = fadeIn(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) +
                scaleIn(initialScale = 0.95f, animationSpec = tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)),
            exit = fadeOut(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut))
        ) {
            Surface(
                shape = RoundedCornerShape(40.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 8.dp,
                shadowElevation = 24.dp,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 520.dp)
                    .defaultMinSize(minHeight = 280.dp)
                    .animateContentSize(
                        animationSpec = tween(
                            durationMillis = AetherMotion.PreviewSettleMs,
                            easing = AetherMotion.EaseInOut
                        )
                    )
                    .border(1.dp, glass.glassBorder, RoundedCornerShape(40.dp))
                    .testTag("file_details_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (effectiveSiblings.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Swipe sides to browse files",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "${pagerState.currentPage + 1} / ${effectiveSiblings.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        pageSpacing = 14.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("file_details_pager")
                    ) { pageIdx ->
                        val item = effectiveSiblings[pageIdx]
                        val isLoadedPage = item.file.uriString == preview.file.file.uriString && !preview.isLoading
                        val attachedIds = remember(item.tags) { item.tags.map { it.id }.toSet() }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 196.dp)
                                .heightIn(max = 490.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = item.file.displayName,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.file.mimeType} / ${formatBytes(item.file.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            AnimatedContent(
                                targetState = isLoadedPage,
                                transitionSpec = {
                                    fadeIn(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) togetherWith
                                        fadeOut(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut))
                                },
                                label = "preview_page_content_ready"
                            ) { ready ->
                                if (!ready) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp)
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(26.dp),
                                                strokeWidth = 2.5.dp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "Loading preview & file details...",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        // Reactive Full Picture Display (uncropped Fit + tap to zoom)
                                        if (item.file.mimeType.startsWith("image/") && preview.localUri != null) {
                                            ReactiveFullImage(
                                                uri = preview.localUri,
                                                contentDescription = item.file.displayName
                                            )
                                        }

                                        // Embedded Audio Mini Player
                                        if (preview.isAudio && preview.localUri != null) {
                                            AudioMiniPlayer(
                                                uri = preview.localUri,
                                                title = item.file.displayName
                                            )
                                        }

                                        // Embedded Video Mini Player
                                        if (preview.isVideo && preview.localUri != null) {
                                            VideoMiniPlayer(uri = preview.localUri)
                                        }

                                        // Lightweight Docs Reader (PDF, DOCX, Markdown, Code, Text)
                                        if (preview.isPdf || preview.isDocx || preview.textContent != null) {
                                            LightweightDocsReader(
                                                textContent = preview.textContent,
                                                isPdf = preview.isPdf,
                                                isDocx = preview.isDocx,
                                                uri = preview.localUri
                                            )
                                        }

                                        // ZIP / RAR Archive Inspector & Extractor
                                        if (preview.isArchive) {
                                            ArchiveInspectorSection(
                                                entries = preview.archiveEntries,
                                                fileName = item.file.displayName,
                                                isExtracting = preview.isExtracting,
                                                onExtract = onExtractArchive
                                            )
                                        }

                                        // Android APK Metadata Inspector & Native Installer Handoff
                                        if (preview.isApk) {
                                            ApkInspectorSection(
                                                fileName = item.file.displayName,
                                                sizeBytes = item.file.sizeBytes,
                                                apkMetadata = preview.apkMetadata,
                                                onInstallApk = onInstallApk
                                            )
                                        }

                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "Location: ${item.file.parentPath}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (item.file.sha256Hash.isNotEmpty()) {
                                                var copiedHash by remember(item.file.sha256Hash) { mutableStateOf(false) }
                                                LaunchedEffect(copiedHash) {
                                                    if (copiedHash) {
                                                        delay(1800)
                                                        copiedHash = false
                                                    }
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    SelectionContainer(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "SHA-256: ${item.file.sha256Hash}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                            cm?.setPrimaryClip(ClipData.newPlainText("SHA-256", item.file.sha256Hash))
                                                            copiedHash = true
                                                        },
                                                        modifier = Modifier
                                                            .minimumInteractiveComponentSize()
                                                            .testTag("copy_sha256_btn")
                                                    ) {
                                                        AnimatedContent(
                                                            targetState = copiedHash,
                                                            transitionSpec = {
                                                                (fadeIn(tween(AetherMotion.IconSwapMs, easing = AetherMotion.EaseOut)) +
                                                                    scaleIn(initialScale = 0.85f, animationSpec = tween(AetherMotion.IconSwapMs, easing = AetherMotion.EaseOut))) togetherWith
                                                                    fadeOut(tween(120, easing = AetherMotion.EaseIn))
                                                            },
                                                            label = "copy_hash_icon_swap"
                                                        ) { isCopied ->
                                                            Icon(
                                                                imageVector = if (isCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                                                contentDescription = if (isCopied) "Hash copied" else "Copy SHA-256 hash",
                                                                tint = if (isCopied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                    if (copiedHash) {
                                                        Text(
                                                            text = "Copied",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (allTags.isNotEmpty()) {
                                            Text("Tags", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                allTags.forEach { tag ->
                                                    val isAttached = tag.id in attachedIds
                                                    FilterChip(
                                                        selected = isAttached,
                                                        onClick = { onToggleTag(tag.id, !isAttached) },
                                                        label = { Text(tag.name) },
                                                        shape = RoundedCornerShape(999.dp),
                                                        colors = FilterChipDefaults.filterChipColors(
                                                            containerColor = glass.pillContainer,
                                                            labelColor = MaterialTheme.colorScheme.onSurface,
                                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                        )
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (preview.isApk && !item.file.isEncrypted) {
                                                SecondaryOutlineButton(
                                                    onClick = onInstallApk,
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("preview_install_apk_btn")
                                                ) {
                                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Install", maxLines = 1)
                                                }
                                            } else if (preview.localUri != null && preview.localUri.scheme != "file") {
                                                SecondaryOutlineButton(
                                                    onClick = {
                                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                                            setDataAndType(preview.localUri, item.file.mimeType)
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                        runCatching { context.startActivity(Intent.createChooser(intent, "Open with")) }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Open", maxLines = 1)
                                                }
                                            }
                                            SecondaryOutlineButton(
                                                onClick = onShareClick,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("preview_share_btn")
                                            ) {
                                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Share", maxLines = 1)
                                            }
                                            if (!item.file.isEncrypted && !preview.isArchive) {
                                                SecondaryOutlineButton(
                                                    onClick = onCompressZip,
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Filled.FolderZip, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Zip", maxLines = 1)
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            SecondaryOutlineButton(
                                                onClick = onRename,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("preview_rename_btn")
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Rename", maxLines = 1)
                                            }
                                            if (!item.file.isEncrypted) {
                                                SecondaryOutlineButton(
                                                    onClick = onMakeCopy,
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("preview_make_copy_btn")
                                                ) {
                                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Make Copy", maxLines = 1)
                                                }
                                            }
                                        }

                                        if (!item.file.isEncrypted) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                SecondaryOutlineButton(
                                                    onClick = onCopyTo,
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("preview_copy_to_btn")
                                                ) {
                                                    Icon(Icons.Filled.FolderCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Copy To", maxLines = 1)
                                                }
                                                SecondaryOutlineButton(
                                                    onClick = onMoveTo,
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("preview_move_to_btn")
                                                ) {
                                                    Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Move To", maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    // Bottom bar: Two-tap inline Delete button + Vault/Decrypt + Close (Primary CTA)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TextButton(
                                onClick = {
                                    if (!confirmDelete) {
                                        confirmDelete = true
                                    } else {
                                        onDelete()
                                    }
                                },
                                colors = if (confirmDelete) {
                                    ButtonDefaults.textButtonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    )
                                } else {
                                    ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    )
                                },
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .graphicsLayer {
                                        scaleX = deleteScale
                                        scaleY = deleteScale
                                    }
                                    .testTag("preview_delete_btn")
                            ) {
                                AnimatedContent(
                                    targetState = confirmDelete,
                                    transitionSpec = {
                                        fadeIn(tween(150, easing = AetherMotion.EaseOut)) togetherWith
                                            fadeOut(tween(120, easing = AetherMotion.EaseOut))
                                    },
                                    label = "delete_btn_label"
                                ) { confirming ->
                                    Text(
                                        text = if (confirming) "Confirm Delete" else "Delete",
                                        maxLines = 1
                                    )
                                }
                            }

                            SecondaryOutlineButton(
                                onClick = onEncryptOrDecrypt,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("preview_vault_btn")
                            ) {
                                Icon(
                                    imageVector = if (activeItem.file.isEncrypted) Icons.Filled.LockOpen else Icons.Filled.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(if (activeItem.file.isEncrypted) "Decrypt" else "Vault", maxLines = 1)
                            }
                        }

                        PrimaryCtaButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("preview_close_btn")
                        ) {
                            Text("Close", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RenameFileDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(currentName) { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(40.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Rename File") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Filename") },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_file_input")
            )
        },
        confirmButton = {
            PrimaryCtaButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank() && text.trim() != currentName,
                modifier = Modifier.testTag("rename_file_confirm_btn")
            ) {
                Text("Rename")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun DestinationFolderPickerDialog(
    title: String,
    confirmLabel: String,
    loadRoots: suspend () -> List<DestinationFolderEntry>,
    loadSubfolders: suspend (String, Boolean) -> List<DestinationFolderEntry>,
    createSubfolder: suspend (String, Boolean, String) -> DestinationFolderEntry?,
    onDismiss: () -> Unit,
    onSelectDestination: (String, Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var roots by remember { mutableStateOf<List<DestinationFolderEntry>>(emptyList()) }
    var trail by remember { mutableStateOf<List<DestinationFolderEntry>>(emptyList()) }
    var subfolders by remember { mutableStateOf<List<DestinationFolderEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var showNewSubfolder by remember { mutableStateOf(false) }
    var newSubfolderName by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        isLoading = true
        val rootList = loadRoots()
        roots = rootList
        val first = rootList.firstOrNull()
        if (first != null) {
            trail = listOf(first)
            subfolders = loadSubfolders(first.pathOrUri, first.isSafUri)
        }
        isLoading = false
    }

    val currentDest = trail.lastOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(40.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val pickerGlass = LocalLiquidGlass.current
                    roots.forEach { root ->
                        FilterChip(
                            selected = trail.firstOrNull()?.pathOrUri == root.pathOrUri,
                            onClick = {
                                scope.launch {
                                    isLoading = true
                                    trail = listOf(root)
                                    subfolders = loadSubfolders(root.pathOrUri, root.isSafUri)
                                    isLoading = false
                                }
                            },
                            label = { Text(root.label, maxLines = 1) },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = pickerGlass.pillContainer,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }

                if (trail.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        trail.forEachIndexed { idx, crumb ->
                            if (idx > 0) {
                                Text(
                                    text = " / ",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = crumb.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (idx == trail.lastIndex) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val nextTrail = trail.take(idx + 1)
                                        scope.launch {
                                            isLoading = true
                                            trail = nextTrail
                                            subfolders = loadSubfolders(crumb.pathOrUri, crumb.isSafUri)
                                            isLoading = false
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (showNewSubfolder && currentDest != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newSubfolderName,
                            onValueChange = { newSubfolderName = it },
                            label = { Text("New folder name") },
                            singleLine = true,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                val trimmed = newSubfolderName.trim()
                                if (trimmed.isNotEmpty()) {
                                    scope.launch {
                                        val created = createSubfolder(currentDest.pathOrUri, currentDest.isSafUri, trimmed)
                                        if (created != null) {
                                            trail = trail + created
                                            subfolders = loadSubfolders(created.pathOrUri, created.isSafUri)
                                            newSubfolderName = ""
                                            showNewSubfolder = false
                                        }
                                    }
                                }
                            }
                        ) {
                            Text("Create")
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isLoading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        }
                    } else if (subfolders.isEmpty()) {
                        Text(
                            text = "Files will be placed directly inside ${currentDest?.label ?: "this folder"}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        subfolders.forEachIndexed { idx, sub ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        scope.launch {
                                            isLoading = true
                                            trail = trail + sub
                                            subfolders = loadSubfolders(sub.pathOrUri, sub.isSafUri)
                                            isLoading = false
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = sub.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            PrimaryCtaButton(
                onClick = {
                    val dest = currentDest ?: return@PrimaryCtaButton
                    onSelectDestination(dest.pathOrUri, dest.isSafUri)
                },
                enabled = currentDest != null,
                modifier = Modifier.testTag("dest_picker_confirm_btn")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                if (currentDest != null) {
                    TextButton(onClick = { showNewSubfolder = !showNewSubfolder }) {
                        Text("New Folder")
                    }
                }
            }
        }
    )
}
