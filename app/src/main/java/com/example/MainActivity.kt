package com.example

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.db.IndexedFileEntity
import com.example.data.prefs.WorkspaceLayoutMode
import com.example.ui.AetherViewModel
import com.example.ui.components.FilePreviewDialog
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.screens.ConnectSyncScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FilesDashboardScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.screens.WorkspaceSettingsScreen
import com.example.ui.theme.AetherFilesTheme
import com.example.ui.theme.LocalLiquidGlass
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable object FilesRoute
@Serializable object VaultRoute
@Serializable object ConnectRoute
@Serializable object DashboardRoute
@Serializable object SettingsRoute

private data class NavTab(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private val TopTabs = listOf(
    NavTab(FilesRoute, "Files", Icons.Filled.Folder, Icons.Outlined.Folder, "nav_files"),
    NavTab(VaultRoute, "Vault", Icons.Filled.Lock, Icons.Outlined.Lock, "nav_vault"),
    NavTab(ConnectRoute, "Connect", Icons.Filled.CloudSync, Icons.Outlined.CloudSync, "nav_connect"),
    NavTab(DashboardRoute, "Dashboard", Icons.Filled.Analytics, Icons.Outlined.Analytics, "nav_dashboard"),
    NavTab(SettingsRoute, "Studio", Icons.Filled.Tune, Icons.Outlined.Tune, "nav_settings")
)

class MainActivity : FragmentActivity() {

    private fun applyImmersiveStatusBar() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveStatusBar()
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyImmersiveStatusBar()

        val initialTab = intent?.getStringExtra("extra_tab")
        val action = intent?.action
        val isPickerMode = action == Intent.ACTION_GET_CONTENT ||
            action == Intent.ACTION_OPEN_DOCUMENT ||
            action == Intent.ACTION_PICK
        val allowMultiplePick = intent?.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false) == true
        val pickerMimeFilter = intent?.type

        setContent {
            val viewModel: AetherViewModel = viewModel()
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass
            val scope = rememberCoroutineScope()

            AetherFilesTheme(
                themeMode = prefs.themeMode,
                accentPreset = prefs.accentPreset,
                glassIntensity = prefs.glassIntensity
            ) {
                AetherRootShell(
                    viewModel = viewModel,
                    widthSizeClass = widthSizeClass,
                    initialTab = initialTab,
                    isPickerMode = isPickerMode,
                    allowMultiplePick = allowMultiplePick,
                    pickerMimeFilter = pickerMimeFilter,
                    onPickSingle = { item ->
                        scope.launch {
                            val uri = viewModel.resolvePickerUri(item)
                            if (uri != null) {
                                val result = Intent().apply {
                                    data = uri
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                setResult(Activity.RESULT_OK, result)
                                finish()
                            }
                        }
                    },
                    onPickMultiple = { items ->
                        scope.launch {
                            val uris = items.mapNotNull { viewModel.resolvePickerUri(it) }
                            if (uris.isNotEmpty()) {
                                val clip = ClipData.newRawUri(null, uris.first())
                                uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                                val result = Intent().apply {
                                    data = uris.first()
                                    clipData = clip
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                setResult(Activity.RESULT_OK, result)
                                finish()
                            }
                        }
                    },
                    onCancelPick = {
                        setResult(Activity.RESULT_CANCELED)
                        finish()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

@Composable
private fun AetherRootShell(
    viewModel: AetherViewModel,
    widthSizeClass: WindowWidthSizeClass,
    initialTab: String?,
    isPickerMode: Boolean,
    allowMultiplePick: Boolean,
    pickerMimeFilter: String?,
    onPickSingle: (IndexedFileEntity) -> Unit,
    onPickMultiple: (List<IndexedFileEntity>) -> Unit,
    onCancelPick: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissionState()
    }

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val files by viewModel.activeFolderFiles.collectAsStateWithLifecycle()
    val recentFiles by viewModel.recentFiles.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val customFolders by viewModel.customFolders.collectAsStateWithLifecycle()
    val activeCustomFolderId by viewModel.activeCustomFolderId.collectAsStateWithLifecycle()
    val activeSource by viewModel.activeSource.collectAsStateWithLifecycle()
    val mountedRoots by viewModel.mountedRoots.collectAsStateWithLifecycle()
    val browseTrail by viewModel.browseTrail.collectAsStateWithLifecycle()
    val browserNodes by viewModel.browserNodes.collectAsStateWithLifecycle()
    val isDirectoryLoading by viewModel.isDirectoryLoading.collectAsStateWithLifecycle()
    val existingDeviceFolders by viewModel.existingDeviceFolders.collectAsStateWithLifecycle()
    val selectedUris by viewModel.selectedUris.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedTagId by viewModel.selectedTagId.collectAsStateWithLifecycle()
    val vaultFiles by viewModel.vaultFiles.collectAsStateWithLifecycle()
    val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsStateWithLifecycle()
    val cloudConnections by viewModel.cloudConnections.collectAsStateWithLifecycle()
    val activeRemoteConn by viewModel.activeRemoteConn.collectAsStateWithLifecycle()
    val remoteEntries by viewModel.remoteEntries.collectAsStateWithLifecycle()
    val isRemoteLoading by viewModel.isRemoteLoading.collectAsStateWithLifecycle()
    val lanState by viewModel.lanState.collectAsStateWithLifecycle()
    val dlnaStatus by viewModel.dlnaStatus.collectAsStateWithLifecycle()
    val transferRecords by viewModel.transferRecords.collectAsStateWithLifecycle()
    val storageHealth by viewModel.storageHealth.collectAsStateWithLifecycle()
    val ioHistory by viewModel.ioBenchmarkHistory.collectAsStateWithLifecycle()
    val isBenchmarkRunning by viewModel.isBenchmarkRunning.collectAsStateWithLifecycle()
    val fragmentation by viewModel.fragmentationMetrics.collectAsStateWithLifecycle()
    val duplicates by viewModel.duplicates.collectAsStateWithLifecycle()
    val previewState by viewModel.previewState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val hasAllFilesPermission by viewModel.hasAllFilesPermission.collectAsStateWithLifecycle()

    val pickerFilteredFiles = remember(files, isPickerMode, pickerMimeFilter) {
        if (!isPickerMode || pickerMimeFilter.isNullOrBlank() || pickerMimeFilter == "*/*") {
            files
        } else {
            val prefix = pickerMimeFilter.substringBefore('/')
            val exact = !pickerMimeFilter.endsWith("/*")
            files.filter { item ->
                if (exact) item.file.mimeType.equals(pickerMimeFilter, ignoreCase = true)
                else item.file.mimeType.startsWith("$prefix/", ignoreCase = true)
            }
        }
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.dismissBanner()
    }

    LaunchedEffect(initialTab) {
        when (initialTab) {
            "vault" -> navController.navigate(VaultRoute) { launchSingleTop = true }
            "health", "dashboard" -> navController.navigate(DashboardRoute) { launchSingleTop = true }
            "connect" -> navController.navigate(ConnectRoute) { launchSingleTop = true }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination
    val useNavRail = widthSizeClass != WindowWidthSizeClass.Compact

    fun navigateToTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LiquidGlassBackground {
        val glass = LocalLiquidGlass.current
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.navigationBars,
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = glass.glassSurfaceElevated,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        TopTabs.forEach { tab ->
                            val selected = currentDest?.hasRoute(tab.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = glass.glassSurfaceElevated,
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(84.dp)
                    ) {
                        TopTabs.forEach { tab ->
                            val selected = currentDest?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = FilesRoute,
                        enterTransition = { fadeIn(animationSpec = tween(250, easing = FastOutSlowInEasing)) },
                        exitTransition = { fadeOut(animationSpec = tween(250, easing = FastOutSlowInEasing)) },
                        popEnterTransition = { fadeIn(animationSpec = tween(250, easing = FastOutSlowInEasing)) },
                        popExitTransition = { fadeOut(animationSpec = tween(250, easing = FastOutSlowInEasing)) }
                    ) {
                        composable<FilesRoute> {
                            FilesDashboardScreen(
                                files = pickerFilteredFiles,
                                recentFiles = recentFiles,
                                tags = tags,
                                customFolders = customFolders,
                                activeCustomFolderId = activeCustomFolderId,
                                activeSource = activeSource,
                                mountedRoots = mountedRoots,
                                cloudConnections = cloudConnections,
                                browseTrail = browseTrail,
                                browserNodes = browserNodes,
                                isDirectoryLoading = isDirectoryLoading,
                                isScanning = isScanning,
                                existingDeviceFolders = existingDeviceFolders,
                                activeRemoteConn = activeRemoteConn,
                                remoteEntries = remoteEntries,
                                isRemoteLoading = isRemoteLoading,
                                selectedUris = selectedUris,
                                searchQuery = searchQuery,
                                selectedCategory = selectedCategory,
                                selectedTagId = selectedTagId,
                                preferences = prefs,
                                storageHealth = storageHealth,
                                hasAllFilesPermission = hasAllFilesPermission,
                                isPickerMode = isPickerMode,
                                allowMultiplePick = allowMultiplePick,
                                pickerMimeFilter = pickerMimeFilter,
                                onPermissionRefresh = viewModel::refreshPermissionState,
                                onDismissPermissionRundown = viewModel::dismissPermissionRundown,
                                onPickerConfirmMultiple = onPickMultiple,
                                onPickerCancel = onCancelPick,
                                onSelectSource = viewModel::selectSource,
                                onNavigateIntoFolder = viewModel::navigateIntoFolder,
                                onNavigateToCrumb = viewModel::navigateToCrumb,
                                onNavigateUp = viewModel::navigateUpFolder,
                                onSearchChange = viewModel::setSearchQuery,
                                onSelectCategory = viewModel::selectCategory,
                                onSelectTag = viewModel::selectTagFilter,
                                onOpenCustomFolder = viewModel::openCustomFolder,
                                onToggleLayoutMode = {
                                    val next = if (prefs.layoutMode == WorkspaceLayoutMode.LIST)
                                        WorkspaceLayoutMode.GRID else WorkspaceLayoutMode.LIST
                                    viewModel.setLayoutMode(next)
                                },
                                onRescan = viewModel::rescanStorage,
                                onFileTap = { item ->
                                    when {
                                        isPickerMode && allowMultiplePick -> viewModel.toggleSelection(item.file.uriString)
                                        isPickerMode -> onPickSingle(item.file)
                                        selectedUris.isNotEmpty() -> viewModel.toggleSelection(item.file.uriString)
                                        else -> viewModel.openPreview(item)
                                    }
                                },
                                onFileLongPress = { item -> viewModel.toggleSelection(item.file.uriString) },
                                onToggleStar = viewModel::toggleStar,
                                onEncryptFile = viewModel::encryptSingleFile,
                                onImportMediaUri = { uri -> viewModel.importUri(uri, toVault = false) },
                                onImportDocumentUri = { uri -> viewModel.importUri(uri, toVault = false) },
                                onExploreSafUri = { uri -> viewModel.mountExternalTree(uri, exploreImmediately = true) },
                                onCreateDirectory = viewModel::createFolder,
                                onCreateDocument = { name, body -> viewModel.createDocument(name, body, encryptToVault = false) },
                                onCreateCustomFolder = viewModel::createCustomFolder,
                                onLinkSafCustomFolder = viewModel::linkSafTreeAsCustomFolder,
                                onCreateTag = viewModel::createTag,
                                onAssignTagToFile = { uri, tagId, attach -> viewModel.toggleTagOnFile(uri, tagId, attach) },
                                onDownloadRemoteEntry = viewModel::downloadRemoteEntry,
                                onSelectAll = viewModel::selectAllVisible,
                                onClearSelection = viewModel::clearSelection,
                                onBatchTag = viewModel::batchAssignTag,
                                onBatchAddToFolder = viewModel::addSelectedToCustomFolder,
                                onBatchZip = viewModel::batchCreateZip,
                                onBatchEncrypt = viewModel::batchEncryptSelected,
                                onBatchDelete = viewModel::batchDeleteSelected
                            )
                        }
                        composable<VaultRoute> {
                            VaultScreen(
                                vaultFiles = vaultFiles,
                                isUnlocked = isVaultUnlocked,
                                preferences = prefs,
                                onUnlockWithPin = viewModel::unlockVaultWithPin,
                                onUnlockBiometricSuccess = viewModel::unlockVaultWithBiometricSuccess,
                                onLockVault = viewModel::lockVault,
                                onSetVaultPin = viewModel::setVaultPin,
                                onClearVaultPin = viewModel::clearVaultPin,
                                onSetBiometricEnabled = viewModel::setBiometricEnabled,
                                onImportToVault = { uri -> viewModel.importUri(uri, toVault = true) },
                                onCreateEncryptedNote = { name, body -> viewModel.createDocument(name, body, encryptToVault = true) },
                                onFileTap = { item ->
                                    if (isPickerMode) onPickSingle(item.file)
                                    else viewModel.openPreview(item)
                                },
                                onDecryptToWorkspace = viewModel::decryptVaultItemToWorkspace
                            )
                        }
                        composable<ConnectRoute> {
                            ConnectSyncScreen(
                                cloudConnections = cloudConnections,
                                activeRemoteConn = activeRemoteConn,
                                remoteEntries = remoteEntries,
                                isRemoteLoading = isRemoteLoading,
                                localFiles = files,
                                lanState = lanState,
                                dlnaStatus = dlnaStatus,
                                transferRecords = transferRecords,
                                onSaveConnection = viewModel::saveCloudConnection,
                                onDeleteConnection = viewModel::deleteCloudConnection,
                                onBrowseConnection = viewModel::browseCloudConnection,
                                onCloseRemoteBrowser = viewModel::closeRemoteBrowser,
                                onDownloadRemoteEntry = viewModel::downloadRemoteEntry,
                                onUploadLocalFile = viewModel::uploadFileToCloud,
                                onTriggerBackgroundSync = viewModel::triggerBackgroundSyncNow,
                                onToggleLanServer = viewModel::toggleLanServer,
                                onRegenerateLanPin = viewModel::regenerateLanPin,
                                onSendLanFile = viewModel::sendFileOverLan,
                                onToggleDlna = viewModel::toggleDlnaServer
                            )
                        }
                        composable<DashboardRoute> {
                            DashboardScreen(
                                health = storageHealth,
                                ioHistory = ioHistory,
                                isBenchmarkRunning = isBenchmarkRunning,
                                fragmentation = fragmentation,
                                duplicates = duplicates,
                                onRunBenchmark = viewModel::runIoBenchmark,
                                onCleanCacheAndTemp = viewModel::cleanCacheAndTemp,
                                onDeduplicateGroup = viewModel::deduplicateGroup,
                                onExploreVolume = { vol ->
                                    viewModel.exploreVolume(vol)
                                    navigateToTab(FilesRoute)
                                },
                                onExploreSafUri = { uri ->
                                    viewModel.mountExternalTree(uri, exploreImmediately = true)
                                    navigateToTab(FilesRoute)
                                },
                                onUnmountExternalTree = viewModel::unmountExternalTree
                            )
                        }
                        composable<SettingsRoute> {
                            WorkspaceSettingsScreen(
                                preferences = prefs,
                                hasAllFilesPermission = hasAllFilesPermission,
                                onPermissionRefresh = viewModel::refreshPermissionState,
                                onSetThemeMode = viewModel::setThemeMode,
                                onSetAccentPreset = viewModel::setAccentPreset,
                                onSetGlassIntensity = viewModel::setGlassIntensity,
                                onSetLayoutMode = viewModel::setLayoutMode,
                                onSetShowHidden = viewModel::setShowHiddenFiles,
                                onUpdateModules = viewModel::updateModules,
                                onSetGestures = viewModel::setGestureActions,
                                onUpdateWidgetConfig = viewModel::updateWidgetConfig
                            )
                        }
                    }
                }
            }
        }
    }

    previewState?.let { preview ->
        FilePreviewDialog(
            preview = preview,
            allTags = tags,
            onDismiss = viewModel::closePreview,
            onToggleTag = { tagId, attach ->
                viewModel.toggleTagOnFile(preview.file.file.uriString, tagId, attach)
            },
            onEncryptOrDecrypt = {
                if (preview.file.file.isEncrypted) {
                    viewModel.decryptVaultItemToWorkspace(preview.file.file.uriString)
                } else {
                    viewModel.encryptSingleFile(preview.file.file.uriString)
                }
                viewModel.closePreview()
            },
            onExtractArchive = viewModel::extractPreviewArchive,
            onCompressZip = {
                val baseName = preview.file.file.displayName.substringBeforeLast('.')
                viewModel.compressSingleOrFolder(preview.file.file.uriString, "$baseName.zip")
                viewModel.closePreview()
            },
            onDelete = {
                viewModel.deleteSingleFile(preview.file.file.uriString)
                viewModel.closePreview()
            }
        )
    }
}
