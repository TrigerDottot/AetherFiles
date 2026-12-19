package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AllInbox
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import com.example.data.db.CloudConnectionEntity
import com.example.data.db.CustomFolderWithCount
import com.example.data.db.FileWithTags
import com.example.data.db.IndexedFileEntity
import com.example.data.db.MountedRootEntity
import com.example.data.db.TagEntity
import com.example.data.mime.FileCategory
import com.example.data.mime.MimeDetector
import com.example.data.prefs.SwipeGestureAction
import com.example.data.prefs.WorkspaceLayoutMode
import com.example.data.prefs.WorkspacePreferences
import com.example.data.repo.BrowserNode
import com.example.data.repo.ExternalRootDescriptor
import com.example.data.repo.StorageHealthSummary
import com.example.network.RemoteEntry
import com.example.ui.BrowseCrumb
import com.example.ui.StorageSource
import com.example.ui.components.AetherBrandBadge
import com.example.ui.components.AetherMotion
import com.example.ui.components.BatchActionBar
import com.example.ui.components.BrowserNodeCard
import com.example.ui.components.CloudRemoteLoadingSkeleton
import com.example.ui.components.ContentSurfaceCard
import com.example.ui.components.DirectoryLoadingSkeleton
import com.example.ui.components.FileGridTile
import com.example.ui.components.FileRowCard
import com.example.ui.components.GlassCard
import com.example.ui.components.GridFastScrollSlider
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.HomeLoadingSkeleton
import com.example.ui.components.ListFastScrollSlider
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.SecondaryOutlineButton
import com.example.ui.components.categoryVisual
import com.example.ui.components.formatBytes
import com.example.ui.components.staggeredEntrance
import com.example.ui.theme.CrystalMotion
import com.example.ui.theme.CrystalRadii
import com.example.ui.theme.LocalCrystalBottomInset
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.crystalHazeSource
import com.example.ui.theme.crystalGroupedSurface
import com.example.ui.theme.crystalPillSurface
import com.example.ui.theme.pressScale
import com.example.ui.theme.rememberMorphingCornerShape
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.File
import java.util.zip.Deflater
import kotlin.math.abs

/**
 * Primary file explorer screen featuring a collapsible quick-access drawer, swipe-action rows,
 * glass grid tiles, reorderable custom folder pins, multi-source browsing (Workspace, Internal,
 * SAF drives, SFTP/WebDAV), and interactive multi-select batch operations.
 */
@Composable
fun FilesDashboardScreen(
    files: List<FileWithTags>,
    totalFilteredCount: Int = files.size,
    hasMoreFiles: Boolean = false,
    recentFiles: List<FileWithTags>,
    tags: List<TagEntity>,
    customFolders: List<CustomFolderWithCount>,
    activeCustomFolderId: Long?,
    activeSource: StorageSource,
    externalDiskRoots: List<ExternalRootDescriptor> = emptyList(),
    mountedRoots: List<MountedRootEntity>,
    cloudConnections: List<CloudConnectionEntity>,
    browseTrail: List<BrowseCrumb>,
    browserNodes: List<BrowserNode>,
    isDirectoryLoading: Boolean,
    isScanning: Boolean = false,
    isInitialHomeLoading: Boolean = false,
    existingDeviceFolders: List<File>,
    activeRemoteConn: CloudConnectionEntity?,
    remoteEntries: List<RemoteEntry>,
    isRemoteLoading: Boolean,
    selectedUris: Set<String>,
    searchQuery: String,
    selectedCategory: FileCategory?,
    selectedTagId: Long?,
    preferences: WorkspacePreferences,
    storageHealth: StorageHealthSummary?,
    hasAllFilesPermission: Boolean,
    onPermissionRefresh: () -> Unit,
    onDismissPermissionRundown: () -> Unit,
    onSelectSource: (StorageSource) -> Unit,
    onNavigateIntoFolder: (BrowserNode) -> Unit,
    onNavigateToCrumb: (Int) -> Unit,
    onNavigateUp: () -> Boolean,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (FileCategory?) -> Unit,
    onSelectTag: (Long?) -> Unit,
    onOpenCustomFolder: (Long) -> Unit,
    onReorderCustomFolders: (List<Long>) -> Unit = {},
    onToggleLayoutMode: () -> Unit,
    onRescan: () -> Unit,
    onLoadMoreFiles: () -> Unit = {},
    onFileTap: (FileWithTags, List<FileWithTags>) -> Unit,
    onFileLongPress: (FileWithTags) -> Unit,
    onToggleStar: (FileWithTags) -> Unit,
    onEncryptFile: (String) -> Unit,
    onImportMediaUri: (Uri) -> Unit,
    onImportDocumentUri: (Uri) -> Unit,
    onExploreSafUri: (Uri) -> Unit,
    onCreateDirectory: (String) -> Unit,
    onCreateDocument: (String, String) -> Unit,
    onCreateCustomFolder: (String, Long, String?) -> Unit,
    onLinkSafCustomFolder: (Uri) -> Unit,
    onCreateTag: (String, Long) -> Unit,
    onAssignTagToFile: (String, Long, Boolean) -> Unit,
    onDownloadRemoteEntry: (RemoteEntry) -> Unit,
    onRetryRemote: () -> Unit = {},
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onBatchShare: () -> Unit = {},
    onBatchTag: (Long) -> Unit,
    onBatchAddToFolder: (Long) -> Unit,
    onBatchCopyTo: () -> Unit = {},
    onBatchMoveTo: () -> Unit = {},
    onBatchZip: (String, Int) -> Unit,
    onBatchEncrypt: () -> Unit,
    onBatchDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val glass = LocalLiquidGlass.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val headerIconTint = glass.customIconTint ?: MaterialTheme.colorScheme.onBackground

    val currentFolderKey = remember(activeSource, activeCustomFolderId, browseTrail) {
        val trailKey = browseTrail.joinToString(">") { it.idOrPath }
        "${activeSource.label}|${activeCustomFolderId ?: ""}|$trailKey"
    }

    val listState = remember(activeCustomFolderId, activeSource) { LazyListState(0, 0) }
    val dirListState = remember(currentFolderKey) { LazyListState(0, 0) }
    val cloudListState = remember(activeSource) { LazyListState(0, 0) }
    val gridState = remember(activeCustomFolderId, activeSource) { LazyGridState(0, 0) }
    var dirVisibleLimit by remember(currentFolderKey) { mutableIntStateOf(100) }
    var searchFocusToken by remember { mutableIntStateOf(0) }
    val searchFocusRequester = remember { FocusRequester() }

    var drawerHeightPx by remember { mutableIntStateOf(0) }
    // Normalized [0f..1f] drawer collapse state preserves exact upper-half collapsed/expanded
    // state across folder opens even if drawerHeightPx shifts when breadcrumbs appear/update.
    var collapseFraction by remember { mutableFloatStateOf(0f) }
    var isFastScrolling by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    val collapsePx by remember {
        derivedStateOf {
            if (drawerHeightPx <= 0) 0f
            else (collapseFraction * drawerHeightPx.toFloat()).coerceIn(0f, drawerHeightPx.toFloat())
        }
    }
    val topContentPaddingDp = with(density) {
        if (drawerHeightPx > 0) drawerHeightPx.toDp() + 2.dp else 188.dp
    }

    val isDirectoryMode = browseTrail.isNotEmpty()
    val isCloudMode = activeSource is StorageSource.CloudSource
    val isGridActive = !isCloudMode && !isDirectoryMode && preferences.layoutMode == WorkspaceLayoutMode.GRID

    fun isActiveScrollAtTop(): Boolean {
        return when {
            isCloudMode -> cloudListState.firstVisibleItemIndex == 0 && cloudListState.firstVisibleItemScrollOffset < 24
            isDirectoryMode -> dirListState.firstVisibleItemIndex == 0 && dirListState.firstVisibleItemScrollOffset < 24
            isGridActive -> gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset < 24
            else -> listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 24
        }
    }

    LaunchedEffect(searchQuery.isNotEmpty()) {
        if (searchQuery.isNotEmpty() && collapseFraction > 0f) {
            settleJob?.cancel()
            val anim = Animatable(collapseFraction)
            anim.animateTo(
                targetValue = 0f,
                animationSpec = if (glass.reducedMotion) tween(0) else tween(200, easing = AetherMotion.EaseOut)
            ) {
                collapseFraction = value
            }
        }
    }

    val headerNestedScroll = remember(searchQuery, drawerHeightPx, isFastScrolling, isCloudMode, isDirectoryMode, isGridActive, glass.reducedMotion) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!isFastScrolling && searchQuery.isBlank() && drawerHeightPx > 0) {
                    settleJob?.cancel()
                    val maxPx = drawerHeightPx.toFloat()
                    val currentPx = collapseFraction * maxPx
                    val nextPx = (currentPx - available.y).coerceIn(0f, maxPx)
                    val nextFraction = (nextPx / maxPx).coerceIn(0f, 1f)
                    if (nextFraction != collapseFraction) {
                        collapseFraction = nextFraction
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!isFastScrolling && searchQuery.isBlank() && drawerHeightPx > 0) {
                    val targetFraction = if (isActiveScrollAtTop() || collapseFraction < 0.42f) 0f else 1f
                    if (abs(collapseFraction - targetFraction) > 0.005f) {
                        settleJob?.cancel()
                        settleJob = scope.launch {
                            val anim = Animatable(collapseFraction)
                            anim.animateTo(
                                targetValue = targetFraction,
                                animationSpec = CrystalMotion.drawerSettleSpring(glass.reducedMotion)
                            ) {
                                collapseFraction = value
                            }
                        }
                    }
                }
                return Velocity.Zero
            }
        }
    }

    LaunchedEffect(listState, hasMoreFiles) {
        if (!hasMoreFiles) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 5
        }.distinctUntilChanged().collect { nearEnd ->
            if (nearEnd && hasMoreFiles) onLoadMoreFiles()
        }
    }
    LaunchedEffect(gridState, hasMoreFiles) {
        if (!hasMoreFiles) return@LaunchedEffect
        snapshotFlow {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 6
        }.distinctUntilChanged().collect { nearEnd ->
            if (nearEnd && hasMoreFiles) onLoadMoreFiles()
        }
    }
    var fabMenuOpen by remember { mutableStateOf(false) }
    var showNewDocDialog by remember { mutableStateOf(false) }
    var showNewDirDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewTagDialog by remember { mutableStateOf(false) }
    var showBatchTagPicker by remember { mutableStateOf(false) }
    var showBatchFolderPicker by remember { mutableStateOf(false) }
    var showZipDialog by remember { mutableStateOf(false) }
    var quickTagTargetUri by remember { mutableStateOf<String?>(null) }

    val legacyStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { onPermissionRefresh() }

    fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            runCatching { context.startActivity(intent) }.onFailure {
                context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            legacyStorageLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris -> uris.forEach(onImportMediaUri) }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportDocumentUri) }

    val treeExplorerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let(onExploreSafUri) }

    val linkFolderSafPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let(onLinkSafCustomFolder) }

    if (activeCustomFolderId != null || browseTrail.isNotEmpty() || activeSource != StorageSource.AllIndexed) {
        BackHandler { onNavigateUp() }
    }

    val activeFolder = customFolders.firstOrNull { it.folder.id == activeCustomFolderId }

    val displayedNodes = remember(browserNodes, searchQuery, selectedCategory) {
        browserNodes.filter { node ->
            val qOk = searchQuery.isBlank() || node.name.contains(searchQuery, ignoreCase = true)
            val catOk = selectedCategory == null || node.isDirectory ||
                node.fileItem?.file?.category == selectedCategory.name
            qOk && catOk
        }
    }
    val pagedDirNodes = remember(displayedNodes, dirVisibleLimit) {
        if (displayedNodes.size <= dirVisibleLimit) displayedNodes else displayedNodes.take(dirVisibleLimit)
    }
    val hasMoreDirNodes = pagedDirNodes.size < displayedNodes.size

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Fixed-height compact top header bar (never resizes scrollable area)
            val showHeaderSearchBtn by remember(searchQuery) {
                derivedStateOf { collapseFraction > 0.65f && searchQuery.isBlank() }
            }
            FilesCompactTopBar(
                activeFolder = activeFolder,
                browseTrail = browseTrail,
                activeSource = activeSource,
                isDirectoryMode = isDirectoryMode,
                isCloudMode = isCloudMode,
                isScanning = isScanning,
                showHeaderSearchBtn = showHeaderSearchBtn,
                preferences = preferences,
                headerIconTint = headerIconTint,
                onNavigateUp = onNavigateUp,
                onExpandSearchFromHeader = {
                    settleJob?.cancel()
                    settleJob = scope.launch {
                        val anim = Animatable(collapseFraction)
                        anim.animateTo(
                            targetValue = 0f,
                            animationSpec = CrystalMotion.drawerSettleSpring(glass.reducedMotion)
                        ) {
                            collapseFraction = value
                        }
                        searchFocusToken += 1
                    }
                },
                onToggleLayoutMode = onToggleLayoutMode,
                onRescan = onRescan
            )

            // Fixed-bounds scrollable viewport: FastScrollSlider is anchored directly here
            // so scrolling or scrubbing never shifts its bounds or snatches it out of touch.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .nestedScroll(headerNestedScroll)
            ) {
                Box(modifier = Modifier.fillMaxSize().crystalHazeSource(zIndex = 1f)) {
                when {
                    isCloudMode -> {
                        FilesCloudBrowserBody(
                            cloudListState = cloudListState,
                            topContentPadding = topContentPaddingDp,
                            isRemoteLoading = isRemoteLoading,
                            activeSourceLabel = activeSource.label,
                            remoteEntries = remoteEntries,
                            activeRemoteStatusMessage = activeRemoteConn?.statusMessage,
                            onDownloadRemoteEntry = onDownloadRemoteEntry,
                            onRetryRemote = onRetryRemote,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    isDirectoryMode -> {
                        val folderScale = remember(currentFolderKey) {
                            Animatable(if (glass.reducedMotion) 1f else 0.975f)
                        }
                        val folderAlpha = remember(currentFolderKey) {
                            Animatable(if (glass.reducedMotion) 1f else 0.55f)
                        }
                        LaunchedEffect(currentFolderKey, glass.reducedMotion) {
                            if (!glass.reducedMotion) {
                                launch {
                                    folderScale.animateTo(
                                        targetValue = 1f,
                                        animationSpec = CrystalMotion.windowScaleSpring(false)
                                    )
                                }
                                launch {
                                    folderAlpha.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)
                                    )
                                }
                            }
                        }
                        FilesDirectoryBrowserBody(
                            dirListState = dirListState,
                            topContentPadding = topContentPaddingDp,
                            displayedNodes = displayedNodes,
                            pagedNodes = pagedDirNodes,
                            hasMoreDirNodes = hasMoreDirNodes,
                            onLoadMoreDirNodes = { dirVisibleLimit += 100 },
                            isDirectoryLoading = isDirectoryLoading,
                            hasAllFilesPermission = hasAllFilesPermission,
                            isInternalSource = activeSource is StorageSource.InternalStorage,
                            browseTrail = browseTrail,
                            selectedUris = selectedUris,
                            preferences = preferences,
                            onRequestAllFilesAccess = { requestAllFilesAccess() },
                            onNavigateIntoFolder = onNavigateIntoFolder,
                            onFileTap = onFileTap,
                            onFileLongPress = onFileLongPress,
                            onToggleStar = onToggleStar,
                            onEncryptFile = onEncryptFile,
                            onQuickTagUri = { quickTagTargetUri = it },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = folderScale.value
                                    scaleY = folderScale.value
                                    alpha = folderAlpha.value
                                }
                        )
                    }

                    preferences.layoutMode == WorkspaceLayoutMode.GRID -> {
                        FilesIndexedGridBody(
                            gridState = gridState,
                            topContentPadding = topContentPaddingDp,
                            files = files,
                            totalFilteredCount = totalFilteredCount,
                            hasMoreFiles = hasMoreFiles,
                            isInitialHomeLoading = isInitialHomeLoading && activeCustomFolderId == null && searchQuery.isBlank() && selectedCategory == null && selectedTagId == null,
                            selectedUris = selectedUris,
                            onLoadMoreFiles = onLoadMoreFiles,
                            onFileTap = onFileTap,
                            onFileLongPress = onFileLongPress,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    else -> {
                        FilesIndexedListBody(
                            listState = listState,
                            topContentPadding = topContentPaddingDp,
                            files = files,
                            totalFilteredCount = totalFilteredCount,
                            hasMoreFiles = hasMoreFiles,
                            isInitialHomeLoading = isInitialHomeLoading,
                            recentFiles = recentFiles,
                            customFolders = customFolders,
                            activeCustomFolderId = activeCustomFolderId,
                            activeFolderExists = activeFolder != null,
                            searchQuery = searchQuery,
                            selectedCategory = selectedCategory,
                            selectedTagId = selectedTagId,
                            selectedUris = selectedUris,
                            preferences = preferences,
                            storageHealth = storageHealth,
                            hasAllFilesPermission = hasAllFilesPermission,
                            onRequestAllFilesAccess = { requestAllFilesAccess() },
                            onDismissPermissionRundown = onDismissPermissionRundown,
                            onSelectSource = onSelectSource,
                            onShowNewFolderDialog = { showNewFolderDialog = true },
                            onOpenCustomFolder = onOpenCustomFolder,
                            onReorderCustomFolders = onReorderCustomFolders,
                            onImportMediaClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            onImportDocClick = { docPicker.launch(arrayOf("*/*")) },
                            onLoadMoreFiles = onLoadMoreFiles,
                            onFileTap = onFileTap,
                            onFileLongPress = onFileLongPress,
                            onToggleStar = onToggleStar,
                            onEncryptFile = onEncryptFile,
                            onQuickTagUri = { quickTagTargetUri = it },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                }

                // Floating Frosted Liquid Glass controls drawer smoothly translating over scroll
                val isExpandedVisible by remember {
                    derivedStateOf { collapseFraction < 0.85f }
                }
                FilesFloatingControlsDrawer(
                    browseTrail = browseTrail,
                    activeSource = activeSource,
                    isDirectoryMode = isDirectoryMode,
                    isCloudMode = isCloudMode,
                    searchFocusRequester = searchFocusRequester,
                    searchFocusToken = searchFocusToken,
                    isExpandedVisible = isExpandedVisible,
                    activeCustomFolderId = activeCustomFolderId,
                    externalDiskRoots = externalDiskRoots,
                    mountedRoots = mountedRoots,
                    cloudConnections = cloudConnections,
                    displayedNodesCount = displayedNodes.size,
                    totalFilteredCount = totalFilteredCount,
                    searchQuery = searchQuery,
                    selectedCategory = selectedCategory,
                    selectedTagId = selectedTagId,
                    tags = tags,
                    onSelectSource = onSelectSource,
                    onExploreSafClick = { treeExplorerPicker.launch(null) },
                    onNavigateToCrumb = onNavigateToCrumb,
                    onSearchChange = onSearchChange,
                    onSelectCategory = onSelectCategory,
                    onSelectTag = onSelectTag,
                    onShowNewTagDialog = { showNewTagDialog = true },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            if (size.height > 0 && size.height != drawerHeightPx) {
                                drawerHeightPx = size.height
                            }
                        }
                        .graphicsLayer {
                            translationY = -collapsePx
                            alpha = (1f - collapseFraction * 0.25f).coerceIn(0f, 1f)
                        }
                )

                // Decoupled static-height FastScrollSlider rendered above list & drawer
                when {
                    isCloudMode -> {
                        ListFastScrollSlider(
                            listState = cloudListState,
                            totalItemCount = remoteEntries.size,
                            labelForIndex = { idx -> remoteEntries.getOrNull(idx)?.name ?: "#${idx + 1}" },
                            onDragStateChanged = { isFastScrolling = it },
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }
                    isDirectoryMode -> {
                        ListFastScrollSlider(
                            listState = dirListState,
                            totalItemCount = pagedDirNodes.size,
                            labelForIndex = { idx -> pagedDirNodes.getOrNull(idx)?.name ?: "#${idx + 1}" },
                            onNearEnd = { if (hasMoreDirNodes) dirVisibleLimit += 100 },
                            onDragStateChanged = { isFastScrolling = it },
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }
                    preferences.layoutMode == WorkspaceLayoutMode.GRID -> {
                        GridFastScrollSlider(
                            gridState = gridState,
                            totalItemCount = files.size,
                            labelForIndex = { idx -> files.getOrNull(idx)?.file?.displayName ?: "#${idx + 1}" },
                            onNearEnd = { if (hasMoreFiles) onLoadMoreFiles() },
                            onDragStateChanged = { isFastScrolling = it },
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }
                    else -> {
                        ListFastScrollSlider(
                            listState = listState,
                            totalItemCount = files.size,
                            labelForIndex = { idx -> files.getOrNull(idx)?.file?.displayName ?: "#${idx + 1}" },
                            onNearEnd = { if (hasMoreFiles) onLoadMoreFiles() },
                            onDragStateChanged = { isFastScrolling = it },
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }
                }
            }
        }

        val bottomDockClearance = LocalCrystalBottomInset.current
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = (bottomDockClearance - 8.dp).coerceAtLeast(0.dp))
        ) {
            BatchActionBar(
                selectedCount = selectedUris.size,
                onSelectAll = onSelectAll,
                onClear = onClearSelection,
                onShare = onBatchShare,
                onTag = { showBatchTagPicker = true },
                onAddToFolder = { showBatchFolderPicker = true },
                onCopyTo = onBatchCopyTo,
                onMoveTo = onBatchMoveTo,
                onZip = { showZipDialog = true },
                onEncrypt = onBatchEncrypt,
                onDelete = onBatchDelete
            )
        }

        if (selectedUris.isEmpty()) {
            FilesActionFab(
                fabMenuOpen = fabMenuOpen,
                onSetFabMenuOpen = { fabMenuOpen = it },
                onNewDoc = { showNewDocDialog = true },
                onNewDir = { showNewDirDialog = true },
                onImportMedia = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                },
                onImportDoc = { docPicker.launch(arrayOf("*/*")) },
                onExploreSaf = { treeExplorerPicker.launch(null) },
                onNewCustomFolder = { showNewFolderDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = bottomDockClearance + 8.dp)
            )
        }
    }

    FilesDialogsOverlay(
        showNewDocDialog = showNewDocDialog,
        onDismissNewDoc = { showNewDocDialog = false },
        onCreateDocument = onCreateDocument,
        showNewDirDialog = showNewDirDialog,
        onDismissNewDir = { showNewDirDialog = false },
        onCreateDirectory = onCreateDirectory,
        showNewFolderDialog = showNewFolderDialog,
        onDismissNewFolder = { showNewFolderDialog = false },
        onLinkSafFolderClick = {
            showNewFolderDialog = false
            linkFolderSafPicker.launch(null)
        },
        existingDeviceFolders = existingDeviceFolders,
        onCreateCustomFolder = onCreateCustomFolder,
        showNewTagDialog = showNewTagDialog,
        onDismissNewTag = { showNewTagDialog = false },
        onCreateTag = onCreateTag,
        showBatchTagPicker = showBatchTagPicker,
        quickTagTargetUri = quickTagTargetUri,
        onDismissTagPicker = {
            showBatchTagPicker = false
            quickTagTargetUri = null
        },
        files = files,
        tags = tags,
        onAssignTagToFile = onAssignTagToFile,
        onBatchTag = onBatchTag,
        showBatchFolderPicker = showBatchFolderPicker,
        onDismissBatchFolderPicker = { showBatchFolderPicker = false },
        customFolders = customFolders,
        onBatchAddToFolder = onBatchAddToFolder,
        showZipDialog = showZipDialog,
        onDismissZipDialog = { showZipDialog = false },
        onBatchZip = onBatchZip
    )
}


@Composable
private fun FilesCompactTopBar(
    activeFolder: CustomFolderWithCount?,
    browseTrail: List<BrowseCrumb>,
    activeSource: StorageSource,
    isDirectoryMode: Boolean,
    isCloudMode: Boolean,
    isScanning: Boolean,
    showHeaderSearchBtn: Boolean,
    preferences: WorkspacePreferences,
    headerIconTint: Color,
    onNavigateUp: () -> Boolean,
    onExpandSearchFromHeader: () -> Unit,
    onToggleLayoutMode: () -> Unit,
    onRescan: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                val showBack = activeFolder != null || browseTrail.size > 1 || activeSource != StorageSource.AllIndexed
                AnimatedContent(
                    targetState = showBack,
                    transitionSpec = {
                        fadeIn(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) togetherWith
                            fadeOut(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut))
                    },
                    label = "files_header_leading"
                ) { isBack ->
                    if (isBack) {
                        IconButton(onClick = { onNavigateUp() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Navigate up")
                        }
                    } else {
                        Box(modifier = Modifier.padding(end = 12.dp)) {
                            AetherBrandBadge(size = 36.dp)
                        }
                    }
                }
                Column {
                    Text(
                        text = activeFolder?.folder?.name
                            ?: browseTrail.lastOrNull()?.label
                            ?: activeSource.label,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleText = when {
                        activeFolder != null -> "Custom folder"
                        isCloudMode -> "SFTP / WebDAV source"
                        isDirectoryMode -> "Folder browser"
                        else -> null
                    }
                    if (subtitleText != null) {
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val pillGlass = LocalLiquidGlass.current
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(
                    visible = showHeaderSearchBtn,
                    enter = fadeIn(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) +
                        scaleIn(initialScale = 0.95f, animationSpec = tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)),
                    exit = fadeOut(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut)) +
                        scaleOut(targetScale = 0.95f, animationSpec = tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut))
                ) {
                    IconButton(
                        onClick = onExpandSearchFromHeader,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .crystalPillSurface(shape = RoundedCornerShape(14.dp))
                            .testTag("header_search_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search and filter files",
                            tint = headerIconTint
                        )
                    }
                }
                IconButton(
                    onClick = onToggleLayoutMode,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .crystalPillSurface(shape = RoundedCornerShape(14.dp))
                        .testTag("toggle_layout_btn")
                ) {
                    Icon(
                        imageVector = if (preferences.layoutMode == WorkspaceLayoutMode.LIST)
                            Icons.Filled.GridView else Icons.AutoMirrored.Filled.ViewList,
                        contentDescription = "Switch layout mode",
                        tint = headerIconTint
                    )
                }
                IconButton(
                    onClick = onRescan,
                    enabled = !isScanning,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .crystalPillSurface(shape = RoundedCornerShape(14.dp))
                        .testTag("rescan_btn")
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Refresh index",
                            tint = headerIconTint
                        )
                    }
                }
            }
        }
        if (isScanning) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
        }
    }
}

@Composable
private fun FilesFloatingControlsDrawer(
    browseTrail: List<BrowseCrumb>,
    activeSource: StorageSource,
    isDirectoryMode: Boolean,
    isCloudMode: Boolean,
    searchFocusRequester: FocusRequester,
    searchFocusToken: Int,
    isExpandedVisible: Boolean,
    activeCustomFolderId: Long?,
    externalDiskRoots: List<ExternalRootDescriptor>,
    mountedRoots: List<MountedRootEntity>,
    cloudConnections: List<CloudConnectionEntity>,
    displayedNodesCount: Int,
    totalFilteredCount: Int,
    searchQuery: String,
    selectedCategory: FileCategory?,
    selectedTagId: Long?,
    tags: List<TagEntity>,
    onSelectSource: (StorageSource) -> Unit,
    onExploreSafClick: () -> Unit,
    onNavigateToCrumb: (Int) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (FileCategory?) -> Unit,
    onSelectTag: (Long?) -> Unit,
    onShowNewTagDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(searchFocusToken, isExpandedVisible) {
        if (searchFocusToken > 0 && isExpandedVisible) {
            delay(180L)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    val glass = LocalLiquidGlass.current
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = glass.pillContainer,
        labelColor = MaterialTheme.colorScheme.onSurface,
        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
    )
    val chipShape = RoundedCornerShape(999.dp)

    Box(modifier = modifier.padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 6.dp)) {
        GlassCard(
            shape = RoundedCornerShape(CrystalRadii.drawer),
            cornerRadiusHint = CrystalRadii.drawer,
            elevated = true,
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Top Source Picker Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("source_picker_bar"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val allSelected = activeSource is StorageSource.AllIndexed && activeCustomFolderId == null
                    FilterChip(
                        selected = allSelected,
                        onClick = { onSelectSource(StorageSource.AllIndexed) },
                        leadingIcon = { Icon(Icons.Filled.AllInbox, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("All Indexed") },
                        shape = rememberMorphingCornerShape(allSelected),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = allSelected,
                            borderColor = glass.pillBorder,
                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        )
                    )
                    val wsSelected = activeSource is StorageSource.Workspace
                    FilterChip(
                        selected = wsSelected,
                        onClick = { onSelectSource(StorageSource.Workspace) },
                        leadingIcon = { Icon(Icons.Filled.Workspaces, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Workspace") },
                        shape = rememberMorphingCornerShape(wsSelected),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = wsSelected,
                            borderColor = glass.pillBorder,
                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        )
                    )
                    val intSelected = activeSource is StorageSource.InternalStorage
                    FilterChip(
                        selected = intSelected,
                        onClick = { onSelectSource(StorageSource.InternalStorage) },
                        leadingIcon = { Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Internal") },
                        shape = rememberMorphingCornerShape(intSelected),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = intSelected,
                            borderColor = glass.pillBorder,
                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        )
                    )
                    externalDiskRoots.forEach { ext ->
                        val diskSource = StorageSource.ExternalDisk(ext.rootDir.absolutePath, ext.label)
                        val isSel = activeSource == diskSource
                        FilterChip(
                            selected = isSel,
                            onClick = { onSelectSource(diskSource) },
                            leadingIcon = { Icon(Icons.Filled.SdStorage, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(ext.label, maxLines = 1) },
                            shape = chipShape,
                            colors = chipColors,
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSel,
                                borderColor = glass.pillBorder,
                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            )
                        )
                    }
                    mountedRoots.forEach { root ->
                        val safSource = StorageSource.SafVolume(root.treeUri, root.label)
                        val isSel = activeSource == safSource
                        FilterChip(
                            selected = isSel,
                            onClick = { onSelectSource(safSource) },
                            leadingIcon = { Icon(Icons.Filled.SdStorage, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(root.label, maxLines = 1) },
                            shape = chipShape,
                            colors = chipColors,
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSel,
                                borderColor = glass.pillBorder,
                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            )
                        )
                    }
                    cloudConnections.forEach { conn ->
                        val cSource = StorageSource.CloudSource(conn)
                        val isSel = (activeSource as? StorageSource.CloudSource)?.connection?.id == conn.id
                        FilterChip(
                            selected = isSel,
                            onClick = { onSelectSource(cSource) },
                            leadingIcon = { Icon(Icons.Filled.Cloud, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(conn.displayName, maxLines = 1) },
                            shape = chipShape,
                            colors = chipColors,
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSel,
                                borderColor = glass.pillBorder,
                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            )
                        )
                    }
                    TextButton(
                        onClick = onExploreSafClick,
                        modifier = Modifier.testTag("source_explore_btn")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Explore")
                    }
                }

                // Folder Breadcrumb Trail when navigating storage folders
                if (browseTrail.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .crystalGroupedSurface(shape = RoundedCornerShape(CrystalRadii.control))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        browseTrail.forEachIndexed { idx, crumb ->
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
                                color = if (idx == browseTrail.lastIndex) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onNavigateToCrumb(idx) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = {
                        Text(
                            if (isDirectoryMode) "Filter $displayedNodesCount folder items..."
                            else "Search $totalFilteredCount files, MIME types, or tags..."
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = glass.recessedInputFill,
                        unfocusedContainerColor = glass.recessedInputFill,
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.68f),
                        unfocusedBorderColor = glass.glassBorder,
                        focusedLeadingIconColor = MaterialTheme.colorScheme.primary,
                        unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(searchFocusRequester)
                        .testTag("search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val allCatSelected = selectedCategory == null
                    FilterChip(
                        selected = allCatSelected,
                        onClick = { onSelectCategory(null) },
                        label = { Text("All") },
                        shape = rememberMorphingCornerShape(allCatSelected),
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = allCatSelected,
                            borderColor = glass.pillBorder,
                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        )
                    )
                    val categoryChoices = listOf(
                        FileCategory.DOCUMENTS,
                        FileCategory.IMAGES,
                        FileCategory.VIDEO,
                        FileCategory.AUDIO,
                        FileCategory.ARCHIVES,
                        FileCategory.CODE
                    )
                    categoryChoices.forEach { cat ->
                        val catSelected = selectedCategory == cat
                        FilterChip(
                            selected = catSelected,
                            onClick = { onSelectCategory(cat) },
                            label = { Text(cat.label) },
                            shape = rememberMorphingCornerShape(catSelected),
                            colors = chipColors,
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = catSelected,
                                borderColor = glass.pillBorder,
                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            )
                        )
                    }
                }

                if (!isDirectoryMode && !isCloudMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tags.forEach { tag ->
                            val color = Color(tag.colorHex)
                            val tagSelected = selectedTagId == tag.id
                            FilterChip(
                                selected = tagSelected,
                                onClick = { onSelectTag(tag.id) },
                                shape = chipShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = color.copy(alpha = if (glass.isDark) 0.22f else 0.16f),
                                    labelColor = MaterialTheme.colorScheme.onSurface,
                                    selectedContainerColor = color.copy(alpha = if (glass.isDark) 0.38f else 0.28f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = tagSelected,
                                    borderColor = color.copy(alpha = 0.28f),
                                    selectedBorderColor = color.copy(alpha = 0.72f)
                                ),
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(color)
                                    )
                                },
                                label = { Text(tag.name) }
                            )
                        }
                        TextButton(onClick = onShowNewTagDialog) {
                            Icon(Icons.Filled.Label, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New Tag")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilesDialogsOverlay(
    showNewDocDialog: Boolean,
    onDismissNewDoc: () -> Unit,
    onCreateDocument: (String, String) -> Unit,
    showNewDirDialog: Boolean,
    onDismissNewDir: () -> Unit,
    onCreateDirectory: (String) -> Unit,
    showNewFolderDialog: Boolean,
    onDismissNewFolder: () -> Unit,
    onLinkSafFolderClick: () -> Unit,
    existingDeviceFolders: List<File>,
    onCreateCustomFolder: (String, Long, String?) -> Unit,
    showNewTagDialog: Boolean,
    onDismissNewTag: () -> Unit,
    onCreateTag: (String, Long) -> Unit,
    showBatchTagPicker: Boolean,
    quickTagTargetUri: String?,
    onDismissTagPicker: () -> Unit,
    files: List<FileWithTags>,
    tags: List<TagEntity>,
    onAssignTagToFile: (String, Long, Boolean) -> Unit,
    onBatchTag: (Long) -> Unit,
    showBatchFolderPicker: Boolean,
    onDismissBatchFolderPicker: () -> Unit,
    customFolders: List<CustomFolderWithCount>,
    onBatchAddToFolder: (Long) -> Unit,
    showZipDialog: Boolean,
    onDismissZipDialog: () -> Unit,
    onBatchZip: (String, Int) -> Unit
) {
    if (showNewDocDialog) {
        var name by remember { mutableStateOf("Notes_${System.currentTimeMillis() % 1000}.md") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissNewDoc,
            shape = RoundedCornerShape(40.dp),
            title = { Text("Create Workspace Document") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Filename") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Content") }, minLines = 4)
                }
            },
            confirmButton = {
                PrimaryCtaButton(onClick = {
                    onCreateDocument(name, body)
                    onDismissNewDoc()
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = onDismissNewDoc) { Text("Cancel") }
            }
        )
    }

    if (showNewDirDialog) {
        var dirName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissNewDir,
            shape = RoundedCornerShape(40.dp),
            title = { Text("Create Folder") },
            text = {
                OutlinedTextField(value = dirName, onValueChange = { dirName = it }, label = { Text("Folder Name") }, singleLine = true)
            },
            confirmButton = {
                PrimaryCtaButton(onClick = {
                    onCreateDirectory(dirName)
                    onDismissNewDir()
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = onDismissNewDir) { Text("Cancel") }
            }
        )
    }

    if (showNewFolderDialog) {
        var modeExisting by remember { mutableStateOf(false) }
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissNewFolder,
            shape = RoundedCornerShape(40.dp),
            title = { Text("Custom Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val glass = LocalLiquidGlass.current
                    val dialogChipColors = FilterChipDefaults.filterChipColors(
                        containerColor = glass.pillContainer,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !modeExisting,
                            onClick = { modeExisting = false },
                            shape = RoundedCornerShape(999.dp),
                            colors = dialogChipColors,
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = !modeExisting,
                                borderColor = glass.pillBorder,
                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)
                            ),
                            label = { Text("New Virtual", maxLines = 1, softWrap = false) }
                        )
                        FilterChip(
                            selected = modeExisting,
                            onClick = { modeExisting = true },
                            shape = RoundedCornerShape(999.dp),
                            colors = dialogChipColors,
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = modeExisting,
                                borderColor = glass.pillBorder,
                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)
                            ),
                            label = { Text("Pick Existing", maxLines = 1, softWrap = false) }
                        )
                    }
                    if (!modeExisting) {
                        OutlinedTextField(
                            value = folderName,
                            onValueChange = { folderName = it },
                            label = { Text("Folder Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SecondaryOutlineButton(
                                onClick = onLinkSafFolderClick,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Browse Any Device Folder")
                            }
                            existingDeviceFolders.forEach { dir ->
                                SecondaryOutlineButton(
                                    onClick = {
                                        onCreateCustomFolder(dir.name, 0xFFCA0013, dir.absolutePath)
                                        onDismissNewFolder()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(dir.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (!modeExisting) {
                    PrimaryCtaButton(
                        onClick = {
                            onCreateCustomFolder(folderName, 0xFFCA0013, null)
                            onDismissNewFolder()
                        },
                        enabled = folderName.isNotBlank()
                    ) { Text("Create") }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissNewFolder) { Text("Cancel") }
            }
        )
    }

    if (showNewTagDialog) {
        var tagName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissNewTag,
            shape = RoundedCornerShape(40.dp),
            title = { Text("Create Tag") },
            text = {
                OutlinedTextField(value = tagName, onValueChange = { tagName = it }, label = { Text("Tag Label") }, singleLine = true)
            },
            confirmButton = {
                PrimaryCtaButton(onClick = {
                    onCreateTag(tagName, 0xFFCA0013)
                    onDismissNewTag()
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = onDismissNewTag) { Text("Cancel") }
            }
        )
    }

    if (showBatchTagPicker || quickTagTargetUri != null) {
        val targetFile = quickTagTargetUri?.let { targetUri ->
            files.firstOrNull { it.file.uriString == targetUri }
        }
        val attachedTagIds = remember(targetFile) {
            targetFile?.tags?.map { it.id }?.toSet() ?: emptySet()
        }
        AlertDialog(
            onDismissRequest = onDismissTagPicker,
            shape = RoundedCornerShape(40.dp),
            title = { Text(if (quickTagTargetUri != null) "Toggle File Tags" else "Assign Tag") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.forEach { tag ->
                        val isAttached = tag.id in attachedTagIds
                        SecondaryOutlineButton(
                            onClick = {
                                val single = quickTagTargetUri
                                if (single != null) onAssignTagToFile(single, tag.id, !isAttached)
                                else onBatchTag(tag.id)
                                onDismissTagPicker()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isAttached) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(if (isAttached) "${tag.name} (Remove)" else tag.name)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onDismissTagPicker) { Text("Close") }
            }
        )
    }

    if (showBatchFolderPicker) {
        AlertDialog(
            onDismissRequest = onDismissBatchFolderPicker,
            shape = RoundedCornerShape(40.dp),
            title = { Text("Add to Custom Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val virtualOnly = customFolders.filter { it.folder.linkedPathOrUri.isNullOrBlank() }
                    if (virtualOnly.isEmpty()) {
                        Text("Create a virtual custom folder first.")
                    } else {
                        virtualOnly.forEach { cf ->
                            SecondaryOutlineButton(
                                onClick = {
                                    onBatchAddToFolder(cf.folder.id)
                                    onDismissBatchFolderPicker()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(cf.folder.name) }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onDismissBatchFolderPicker) { Text("Close") }
            }
        )
    }

    if (showZipDialog) {
        var zipName by remember { mutableStateOf("Archive_${System.currentTimeMillis() % 10000}.zip") }
        var level by remember { mutableIntStateOf(Deflater.DEFAULT_COMPRESSION) }
        AlertDialog(
            onDismissRequest = onDismissZipDialog,
            shape = RoundedCornerShape(40.dp),
            title = { Text("Compress to ZIP Archive") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = zipName,
                        onValueChange = { zipName = it },
                        label = { Text("Archive Filename") },
                        singleLine = true
                    )
                    Text("Compression level", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val glass = LocalLiquidGlass.current
                    val zipChipColors = FilterChipDefaults.filterChipColors(
                        containerColor = glass.pillContainer,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            Deflater.BEST_SPEED to "Fast",
                            Deflater.DEFAULT_COMPRESSION to "Balanced",
                            Deflater.BEST_COMPRESSION to "Maximum"
                        ).forEach { (compLevel, compLabel) ->
                            val isSelected = level == compLevel
                            FilterChip(
                                selected = isSelected,
                                onClick = { level = compLevel },
                                shape = RoundedCornerShape(999.dp),
                                colors = zipChipColors,
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = glass.pillBorder,
                                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)
                                ),
                                label = { Text(compLabel, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                PrimaryCtaButton(onClick = {
                    onBatchZip(zipName, level)
                    onDismissZipDialog()
                }) { Text("Compress") }
            },
            dismissButton = {
                TextButton(onClick = onDismissZipDialog) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun FilesCloudBrowserBody(
    cloudListState: LazyListState,
    topContentPadding: Dp,
    isRemoteLoading: Boolean,
    activeSourceLabel: String,
    remoteEntries: List<RemoteEntry>,
    activeRemoteStatusMessage: String?,
    onDownloadRemoteEntry: (RemoteEntry) -> Unit,
    onRetryRemote: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        val dockBottomPad = LocalCrystalBottomInset.current + 12.dp
        LazyColumn(
            state = cloudListState,
            contentPadding = PaddingValues(
                top = topContentPadding,
                start = 16.dp,
                end = if (remoteEntries.size > 6) 30.dp else 16.dp,
                bottom = dockBottomPad
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (isRemoteLoading) {
                item(key = "cloud_loading", contentType = { "skeleton" }) {
                    CloudRemoteLoadingSkeleton()
                }
            } else if (remoteEntries.isEmpty()) {
                item(key = "cloud_empty_source", contentType = { "empty" }) {
                    ContentSurfaceCard(
                        shape = RoundedCornerShape(CrystalRadii.featureCard),
                        tonalContainer = true
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Remote Directory Unavailable or Empty", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = activeRemoteStatusMessage ?: "No entries returned from $activeSourceLabel.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SecondaryOutlineButton(
                                onClick = onRetryRemote,
                                modifier = Modifier.testTag("files_cloud_retry_btn")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry Connection")
                            }
                        }
                    }
                }
            } else {
                items(
                    items = remoteEntries,
                    key = { "rem_${it.remotePathOrId}_${it.name}" },
                    contentType = { "remote_entry" }
                ) { entry ->
                    ContentSurfaceCard(shape = RoundedCornerShape(24.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.Cloud,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(entry.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = if (entry.isDirectory) "Directory" else formatBytes(entry.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (!entry.isDirectory) {
                                SecondaryOutlineButton(
                                    onClick = { onDownloadRemoteEntry(entry) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Download", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildDirFileSiblings(
    displayedNodes: List<BrowserNode>,
    browseTrail: List<BrowseCrumb>
): List<FileWithTags> {
    val fallbackParent = browseTrail.lastOrNull()?.label ?: "Folder"
    return displayedNodes.filter { !it.isDirectory }.map { n ->
        val nUri = n.fileItem?.file?.uriString
            ?: n.localPath?.let { Uri.fromFile(File(it)).toString() }
            ?: n.id
        n.fileItem ?: FileWithTags(
            IndexedFileEntity(
                uriString = nUri,
                displayName = n.name,
                parentPath = fallbackParent,
                sourceType = "DEVICE_STORAGE",
                sourceId = "browse",
                mimeType = n.mimeType,
                category = MimeDetector.categorize(n.mimeType, n.name, false).name,
                sizeBytes = n.sizeBytes,
                lastModified = n.lastModified,
                lastAccessedAt = n.lastModified,
                sha256Hash = "",
                isEncrypted = false,
                isStarred = false,
                isHiddenOrTemp = false
            ),
            emptyList()
        )
    }
}

@Composable
private fun FilesDirectoryBrowserBody(
    dirListState: LazyListState,
    topContentPadding: Dp,
    displayedNodes: List<BrowserNode>,
    pagedNodes: List<BrowserNode>,
    hasMoreDirNodes: Boolean,
    onLoadMoreDirNodes: () -> Unit,
    isDirectoryLoading: Boolean,
    hasAllFilesPermission: Boolean,
    isInternalSource: Boolean,
    browseTrail: List<BrowseCrumb>,
    selectedUris: Set<String>,
    preferences: WorkspacePreferences,
    onRequestAllFilesAccess: () -> Unit,
    onNavigateIntoFolder: (BrowserNode) -> Unit,
    onFileTap: (FileWithTags, List<FileWithTags>) -> Unit,
    onFileLongPress: (FileWithTags) -> Unit,
    onToggleStar: (FileWithTags) -> Unit,
    onEncryptFile: (String) -> Unit,
    onQuickTagUri: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(dirListState, hasMoreDirNodes) {
        if (!hasMoreDirNodes) return@LaunchedEffect
        snapshotFlow {
            val info = dirListState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 6
        }.distinctUntilChanged().collect { nearEnd ->
            if (nearEnd && hasMoreDirNodes) {
                onLoadMoreDirNodes()
            }
        }
    }

    Box(modifier = modifier) {
        val dockBottomPad = LocalCrystalBottomInset.current + 12.dp
        LazyColumn(
            state = dirListState,
            contentPadding = PaddingValues(
                top = topContentPadding,
                start = 16.dp,
                end = if (pagedNodes.size > 6) 30.dp else 16.dp,
                bottom = dockBottomPad
            ),
            modifier = Modifier
                .fillMaxSize()
                .testTag("directory_browser_list")
        ) {
            if (isDirectoryLoading && displayedNodes.isEmpty()) {
                item(key = "dir_loading_skeleton", contentType = { "skeleton" }) {
                    DirectoryLoadingSkeleton()
                }
            } else if (displayedNodes.isEmpty()) {
                item(key = "dir_empty", contentType = { "empty" }) {
                    ContentSurfaceCard(
                        shape = RoundedCornerShape(28.dp),
                        tonalContainer = true
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("Empty folder", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = if (!hasAllFilesPermission && isInternalSource) {
                                    "Grant All Files Access to browse device folders outside app memory."
                                } else {
                                    "No files or subdirectories here yet."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!hasAllFilesPermission && isInternalSource) {
                                PrimaryCtaButton(
                                    onClick = onRequestAllFilesAccess,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Text("Allow All Files")
                                }
                            }
                        }
                    }
                }
            } else {
                if (isDirectoryLoading) {
                    item(key = "dir_loading_bar", contentType = { "progress" }) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                    }
                }
                items(
                    items = pagedNodes,
                    key = { it.id },
                    contentType = { if (it.isDirectory) "dir_folder" else "dir_file" }
                ) { node ->
                    val nodeUri = node.fileItem?.file?.uriString
                        ?: node.localPath?.let { Uri.fromFile(File(it)).toString() }
                        ?: node.id
                    if (node.isDirectory) {
                        BrowserNodeCard(
                            node = node,
                            isSelected = nodeUri in selectedUris,
                            onTap = {
                                if (selectedUris.isEmpty()) {
                                    onNavigateIntoFolder(node)
                                } else {
                                    onToggleFolderOrFileSelection(nodeUri, onFileLongPress, node)
                                }
                            },
                            onLongPress = {
                                onToggleFolderOrFileSelection(nodeUri, onFileLongPress, node)
                            }
                        )
                    } else {
                        val resolvedItem = node.fileItem ?: FileWithTags(
                            IndexedFileEntity(
                                uriString = nodeUri,
                                displayName = node.name,
                                parentPath = browseTrail.lastOrNull()?.label ?: "Folder",
                                sourceType = "DEVICE_STORAGE",
                                sourceId = "browse",
                                mimeType = node.mimeType,
                                category = MimeDetector.categorize(node.mimeType, node.name, false).name,
                                sizeBytes = node.sizeBytes,
                                lastModified = node.lastModified,
                                lastAccessedAt = node.lastModified,
                                sha256Hash = "",
                                isEncrypted = false,
                                isStarred = false,
                                isHiddenOrTemp = false
                            ),
                            emptyList()
                        )
                        FileRowCard(
                            item = resolvedItem,
                            isSelected = resolvedItem.file.uriString in selectedUris,
                            isBatchMode = selectedUris.isNotEmpty(),
                            rightAction = preferences.rightSwipeAction,
                            leftAction = preferences.leftSwipeAction,
                            onTap = {
                                val siblings = buildDirFileSiblings(displayedNodes, browseTrail)
                                onFileTap(resolvedItem, siblings)
                            },
                            onLongPress = { onFileLongPress(resolvedItem) },
                            onStarToggle = { onToggleStar(resolvedItem) },
                            onRightGesture = {
                                when (preferences.rightSwipeAction) {
                                    SwipeGestureAction.STAR -> onToggleStar(resolvedItem)
                                    SwipeGestureAction.ENCRYPT_VAULT -> onEncryptFile(resolvedItem.file.uriString)
                                    SwipeGestureAction.TAG_QUICK -> onQuickTagUri(resolvedItem.file.uriString)
                                    SwipeGestureAction.NONE -> {}
                                }
                            },
                            onLeftGesture = {
                                when (preferences.leftSwipeAction) {
                                    SwipeGestureAction.STAR -> onToggleStar(resolvedItem)
                                    SwipeGestureAction.ENCRYPT_VAULT -> onEncryptFile(resolvedItem.file.uriString)
                                    SwipeGestureAction.TAG_QUICK -> onQuickTagUri(resolvedItem.file.uriString)
                                    SwipeGestureAction.NONE -> {}
                                }
                            }
                        )
                    }
                }
                if (hasMoreDirNodes) {
                    item(key = "dir_load_more", contentType = { "load_more" }) {
                        SecondaryOutlineButton(
                            onClick = onLoadMoreDirNodes,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .testTag("dir_load_more_btn")
                        ) {
                            Text("Show Next 100 (${pagedNodes.size} / ${displayedNodes.size})")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilesIndexedGridBody(
    gridState: LazyGridState,
    topContentPadding: Dp,
    files: List<FileWithTags>,
    totalFilteredCount: Int,
    hasMoreFiles: Boolean,
    isInitialHomeLoading: Boolean,
    selectedUris: Set<String>,
    onLoadMoreFiles: () -> Unit,
    onFileTap: (FileWithTags, List<FileWithTags>) -> Unit,
    onFileLongPress: (FileWithTags) -> Unit,
    modifier: Modifier = Modifier
) {
    if (isInitialHomeLoading && files.isEmpty()) {
        HomeLoadingSkeleton(modifier = modifier.padding(top = topContentPadding))
        return
    }
    Box(modifier = modifier) {
        val dockBottomPad = LocalCrystalBottomInset.current + 12.dp
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = 160.dp),
            contentPadding = PaddingValues(
                top = topContentPadding,
                start = 16.dp,
                end = if (files.size > 6) 30.dp else 16.dp,
                bottom = dockBottomPad
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(
                items = files,
                key = { _, it -> it.file.uriString },
                contentType = { _, _ -> "grid_file" }
            ) { idx, item ->
                FileGridTile(
                    item = item,
                    isSelected = item.file.uriString in selectedUris,
                    onTap = { onFileTap(item, files) },
                    onLongPress = { onFileLongPress(item) },
                    modifier = if (idx < 6) Modifier.staggeredEntrance(idx) else Modifier
                )
            }
            if (hasMoreFiles) {
                item(key = "grid_load_more", span = { GridItemSpan(maxLineSpan) }, contentType = { "load_more" }) {
                    SecondaryOutlineButton(
                        onClick = onLoadMoreFiles,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    ) {
                        Text("Load More (${files.size} / $totalFilteredCount)")
                    }
                }
            }
        }
    }
}

@Composable
private fun FilesIndexedListBody(
    listState: LazyListState,
    topContentPadding: Dp,
    files: List<FileWithTags>,
    totalFilteredCount: Int,
    hasMoreFiles: Boolean,
    isInitialHomeLoading: Boolean,
    recentFiles: List<FileWithTags>,
    customFolders: List<CustomFolderWithCount>,
    activeCustomFolderId: Long?,
    activeFolderExists: Boolean,
    searchQuery: String,
    selectedCategory: FileCategory?,
    selectedTagId: Long?,
    selectedUris: Set<String>,
    preferences: WorkspacePreferences,
    storageHealth: StorageHealthSummary?,
    hasAllFilesPermission: Boolean,
    onRequestAllFilesAccess: () -> Unit,
    onDismissPermissionRundown: () -> Unit,
    onSelectSource: (StorageSource) -> Unit,
    onShowNewFolderDialog: () -> Unit,
    onOpenCustomFolder: (Long) -> Unit,
    onReorderCustomFolders: (List<Long>) -> Unit = {},
    onImportMediaClick: () -> Unit,
    onImportDocClick: () -> Unit,
    onLoadMoreFiles: () -> Unit,
    onFileTap: (FileWithTags, List<FileWithTags>) -> Unit,
    onFileLongPress: (FileWithTags) -> Unit,
    onToggleStar: (FileWithTags) -> Unit,
    onEncryptFile: (String) -> Unit,
    onQuickTagUri: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        val dockBottomPad = LocalCrystalBottomInset.current + 12.dp
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = topContentPadding,
                start = 16.dp,
                end = if (files.size > 6) 30.dp else 16.dp,
                bottom = dockBottomPad
            ),
            modifier = Modifier.fillMaxSize()
        ) {
            if (!hasAllFilesPermission && !preferences.permissionRundownDismissed) {
                item(key = "all_files_rundown", contentType = { "rundown" }) {
                    HeroGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp),
                        shape = RoundedCornerShape(CrystalRadii.dialog),
                        cornerRadiusHint = CrystalRadii.dialog
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("See all your device files", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Grant All Files Access to browse device folders, inspect APKs, detect duplicates, and compress or extract archives.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PrimaryCtaButton(
                                    onClick = onRequestAllFilesAccess,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f).testTag("grant_all_files_btn")
                                ) {
                                    Text("Allow All Files")
                                }
                                SecondaryOutlineButton(
                                    onClick = onDismissPermissionRundown,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier.testTag("skip_rundown_btn")
                                ) {
                                    Text("Not Now")
                                }
                            }
                        }
                    }
                }
            }

            if (activeCustomFolderId == null && searchQuery.isBlank() && selectedCategory == null && selectedTagId == null) {
                if (preferences.showStorageBanner && storageHealth != null) {
                    item(key = "storage_ribbon", contentType = { "storage_ribbon" }) {
                        val usedRatio = if (storageHealth.totalDeviceBytes > 0) {
                            (storageHealth.usedDeviceBytes.toFloat() / storageHealth.totalDeviceBytes).coerceIn(0f, 1f)
                        } else 0f
                        HeroGlassCard(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                            shape = RoundedCornerShape(CrystalRadii.featureCard),
                            cornerRadiusHint = CrystalRadii.featureCard
                        ) {
                            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Device Storage", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("${storageHealth.usedPercent}% used — ${storageHealth.healthStatus}", style = MaterialTheme.typography.titleLarge)
                                    }
                                    Text(
                                        text = "${formatBytes(storageHealth.availableDeviceBytes)} free",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { usedRatio },
                                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${storageHealth.volumes.size} volumes / Vault ${formatBytes(storageHealth.vaultBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    SecondaryOutlineButton(
                                        onClick = { onSelectSource(StorageSource.InternalStorage) },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("explore_storage_btn")
                                    ) {
                                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Explore", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                if (preferences.showRecentModule && recentFiles.isNotEmpty()) {
                    item(key = "recent_module", contentType = { "recent_module" }) {
                        Column(modifier = Modifier.padding(bottom = 14.dp)) {
                            Text(
                                text = "Recent Files",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(
                                    items = recentFiles,
                                    key = { "rec_${it.file.uriString}" },
                                    contentType = { "recent_card" }
                                ) { rec ->
                                    val (icon, tint) = categoryVisual(rec.file.category)
                                    ContentSurfaceCard(
                                        modifier = Modifier.width(154.dp),
                                        shape = RoundedCornerShape(20.dp),
                                        shadowElevation = 0.dp,
                                        onClick = { onFileTap(rec, recentFiles) }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(icon, contentDescription = rec.file.category, tint = tint)
                                            Text(
                                                text = rec.file.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = formatBytes(rec.file.sizeBytes),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (preferences.showFoldersModule) {
                    item(key = "custom_folders_module", contentType = { "custom_folders_module" }) {
                        Column(modifier = Modifier.padding(bottom = 14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Custom Folders", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (customFolders.size > 1) {
                                        Text(
                                            text = "Hold & drag to reorder pins",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                        )
                                    }
                                }
                                TextButton(onClick = onShowNewFolderDialog) {
                                    Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add / Link")
                                }
                            }
                            if (customFolders.isEmpty()) {
                                ContentSurfaceCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(20.dp),
                                    tonalContainer = true,
                                    onClick = onShowNewFolderDialog
                                ) {
                                    Text(
                                        text = "Create custom folders or link existing device folders for one-tap access.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            } else {
                                val glass = LocalLiquidGlass.current
                                val haptic = LocalHapticFeedback.current
                                var orderedFolders by remember(customFolders) { mutableStateOf(customFolders) }
                                val folderRowState = rememberLazyListState()
                                val reorderState = rememberReorderableLazyListState(folderRowState) { from, to ->
                                    orderedFolders = orderedFolders.toMutableList().apply {
                                        if (from.index in indices && to.index in indices) {
                                            add(to.index, removeAt(from.index))
                                        }
                                    }
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                LazyRow(
                                    state = folderRowState,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.testTag("custom_folders_reorder_row")
                                ) {
                                    items(
                                        items = orderedFolders,
                                        key = { "cf_${it.folder.id}" },
                                        contentType = { "custom_folder_pin" }
                                    ) { cf ->
                                        ReorderableItem(reorderState, key = "cf_${cf.folder.id}") { isDragging ->
                                            val color = Color(cf.folder.colorHex)
                                            val subtitle = if (!cf.folder.linkedPathOrUri.isNullOrBlank()) {
                                                "Linked folder"
                                            } else {
                                                "${cf.itemCount} items"
                                            }
                                            val dragScale = if (isDragging && !glass.reducedMotion) 1.03f else 1f
                                            val dragElevation = if (isDragging) 12.dp else 5.dp
                                            ContentSurfaceCard(
                                                modifier = Modifier
                                                    .width(166.dp)
                                                    .graphicsLayer {
                                                        scaleX = dragScale
                                                        scaleY = dragScale
                                                    }
                                                    .longPressDraggableHandle(
                                                        onDragStarted = {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        },
                                                        onDragStopped = {
                                                            onReorderCustomFolders(orderedFolders.map { it.folder.id })
                                                        }
                                                    )
                                                    .testTag("custom_folder_pin_${cf.folder.id}"),
                                                shape = RoundedCornerShape(20.dp),
                                                selected = isDragging,
                                                shadowElevation = dragElevation,
                                                onClick = { onOpenCustomFolder(cf.folder.id) }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(14.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(Icons.Filled.Folder, contentDescription = null, tint = color)
                                                    Spacer(Modifier.width(10.dp))
                                                    Column {
                                                        Text(
                                                            text = cf.folder.name,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = subtitle,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isInitialHomeLoading && files.isEmpty() && activeCustomFolderId == null && searchQuery.isBlank() && selectedCategory == null && selectedTagId == null) {
                item(key = "home_loading_skeleton", contentType = { "skeleton" }) {
                    HomeLoadingSkeleton()
                }
            } else if (files.isEmpty()) {
                item(key = "empty_state", contentType = { "empty" }) {
                    ContentSurfaceCard(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        shape = RoundedCornerShape(28.dp),
                        tonalContainer = true
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("No matching files", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Grant All Files Access above or import photos, documents, and external folders.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SecondaryOutlineButton(onClick = onImportMediaClick) { Text("Import Media") }
                                PrimaryCtaButton(onClick = onImportDocClick) { Text("Import File") }
                            }
                        }
                    }
                }
            } else {
                item(key = "files_section_header", contentType = { "section_header" }) {
                    val countLabel = if (hasMoreFiles) "${files.size} of $totalFilteredCount" else "${files.size}"
                    Text(
                        text = if (activeFolderExists) "Folder Contents" else "Indexed Files ($countLabel)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                itemsIndexed(
                    items = files,
                    key = { _, it -> it.file.uriString },
                    contentType = { _, _ -> "indexed_file" }
                ) { idx, item ->
                    FileRowCard(
                        item = item,
                        isSelected = item.file.uriString in selectedUris,
                        isBatchMode = selectedUris.isNotEmpty(),
                        rightAction = preferences.rightSwipeAction,
                        leftAction = preferences.leftSwipeAction,
                        onTap = { onFileTap(item, files) },
                        onLongPress = { onFileLongPress(item) },
                        onStarToggle = { onToggleStar(item) },
                        onRightGesture = {
                            when (preferences.rightSwipeAction) {
                                SwipeGestureAction.STAR -> onToggleStar(item)
                                SwipeGestureAction.ENCRYPT_VAULT -> onEncryptFile(item.file.uriString)
                                SwipeGestureAction.TAG_QUICK -> onQuickTagUri(item.file.uriString)
                                SwipeGestureAction.NONE -> {}
                            }
                        },
                        onLeftGesture = {
                            when (preferences.leftSwipeAction) {
                                SwipeGestureAction.STAR -> onToggleStar(item)
                                SwipeGestureAction.ENCRYPT_VAULT -> onEncryptFile(item.file.uriString)
                                SwipeGestureAction.TAG_QUICK -> onQuickTagUri(item.file.uriString)
                                SwipeGestureAction.NONE -> {}
                            }
                        },
                        modifier = if (idx < 6) Modifier.staggeredEntrance(idx) else Modifier
                    )
                }
                if (hasMoreFiles) {
                    item(key = "list_load_more", contentType = { "load_more" }) {
                        SecondaryOutlineButton(
                            onClick = onLoadMoreFiles,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .testTag("load_more_files_btn")
                        ) {
                            Text("Load Next ${preferences.itemsPerPage} (${files.size} / $totalFilteredCount)")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilesActionFab(
    fabMenuOpen: Boolean,
    onSetFabMenuOpen: (Boolean) -> Unit,
    onNewDoc: () -> Unit,
    onNewDir: () -> Unit,
    onImportMedia: () -> Unit,
    onImportDoc: () -> Unit,
    onExploreSaf: () -> Unit,
    onNewCustomFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlass.current
    val fabShape = RoundedCornerShape(24.dp)
    Box(modifier = modifier) {
        FloatingActionButton(
            onClick = { onSetFabMenuOpen(true) },
            shape = fabShape,
            containerColor = Color.Transparent,
            contentColor = Color.White,
            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
            modifier = Modifier
                .pressScale()
                .shadow(
                    elevation = 12.dp,
                    shape = fabShape,
                    clip = false,
                    ambientColor = glass.shadowColor,
                    spotColor = glass.shadowColor
                )
                .clip(fabShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(glass.ctaGradientStart, glass.ctaGradientEnd)
                    )
                )
                .border(1.dp, glass.glassHighlight.copy(alpha = 0.72f), fabShape)
                .testTag("add_file_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add or import files")
        }
        DropdownMenu(
            expanded = fabMenuOpen,
            onDismissRequest = { onSetFabMenuOpen(false) }
        ) {
            DropdownMenuItem(
                text = { Text("New Document / Note") },
                leadingIcon = { Icon(Icons.Filled.NoteAdd, null) },
                onClick = {
                    onSetFabMenuOpen(false)
                    onNewDoc()
                }
            )
            DropdownMenuItem(
                text = { Text("New Subfolder") },
                leadingIcon = { Icon(Icons.Filled.CreateNewFolder, null) },
                onClick = {
                    onSetFabMenuOpen(false)
                    onNewDir()
                }
            )
            DropdownMenuItem(
                text = { Text("Import Photos / Videos") },
                leadingIcon = { Icon(Icons.Filled.PhotoLibrary, null) },
                onClick = {
                    onSetFabMenuOpen(false)
                    onImportMedia()
                }
            )
            DropdownMenuItem(
                text = { Text("Import Document") },
                leadingIcon = { Icon(Icons.Filled.UploadFile, null) },
                onClick = {
                    onSetFabMenuOpen(false)
                    onImportDoc()
                }
            )
            DropdownMenuItem(
                text = { Text("Explore External Storage / SD") },
                leadingIcon = { Icon(Icons.Filled.SdStorage, null) },
                onClick = {
                    onSetFabMenuOpen(false)
                    onExploreSaf()
                }
            )
            DropdownMenuItem(
                text = { Text("Add / Link Custom Folder") },
                leadingIcon = { Icon(Icons.Filled.Folder, null) },
                onClick = {
                    onSetFabMenuOpen(false)
                    onNewCustomFolder()
                }
            )
        }
    }
}

private fun onToggleFolderOrFileSelection(
    nodeUri: String,
    onFileLongPress: (FileWithTags) -> Unit,
    node: BrowserNode
) {
    onFileLongPress(
        FileWithTags(
            IndexedFileEntity(
                uriString = nodeUri,
                displayName = node.name,
                parentPath = "Folder",
                sourceType = "DEVICE_STORAGE",
                sourceId = "browse",
                mimeType = node.mimeType,
                category = FileCategory.OTHER.name,
                sizeBytes = node.sizeBytes,
                lastModified = node.lastModified,
                lastAccessedAt = node.lastModified,
                sha256Hash = "",
                isEncrypted = false,
                isStarred = false,
                isHiddenOrTemp = false
            ),
            emptyList()
        )
    )
}
