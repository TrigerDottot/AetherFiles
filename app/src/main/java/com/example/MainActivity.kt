package com.example

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import com.example.ads.AnchoredAdaptiveBannerSlot
import com.example.ads.NativeAdPlacement
import com.example.data.db.FileWithTags
import com.example.data.db.IndexedFileEntity
import com.example.data.prefs.WorkspaceLayoutMode
import com.example.data.prefs.WorkspacePreferences
import androidx.activity.compose.BackHandler
import com.example.ui.AetherViewModel
import com.example.ui.components.AetherMotion
import com.example.ui.components.DestinationFolderPickerDialog
import com.example.ui.components.EncryptedUnlockDialog
import com.example.ui.components.FilePreviewDialog
import com.example.ui.components.HelpCenterDialog
import com.example.ui.components.HelpQuickAction
import com.example.ui.components.HelpTopicId
import com.example.ui.components.IncomingLanTransferDialog
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.NativeMediaPickerGuideDialog
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SecureShareDialog
import com.example.ui.components.VaultAuthDialog
import com.example.ui.screens.CloudSyncTutorialDialog
import com.example.ui.screens.ConnectSyncScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FilesDashboardScreen
import com.example.ui.screens.LegalAndAdAgreementDialog
import com.example.ui.screens.OnboardingAndLegalScreen
import com.example.ui.screens.ThemeCustomizerOverlay
import com.example.ui.screens.VaultScreen
import com.example.ui.screens.WorkspaceSettingsScreen
import com.example.ui.theme.AetherFilesTheme
import com.example.ui.theme.CustomThemeOverrides
import com.example.ui.theme.LocalLiquidGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

private const val ACTION_PICK_IMAGES = "android.provider.action.PICK_IMAGES"
private const val EXTRA_PICK_IMAGES_MAX = "android.provider.extra.PICK_IMAGES_MAX"

data class PickerRequest(
    val isActive: Boolean = false,
    val isMediaPicker: Boolean = false,
    val allowMultiple: Boolean = false,
    val maxPickCount: Int = Int.MAX_VALUE,
    val mimeFilters: List<String> = emptyList(),
    val displayFilterLabel: String = "*/*",
    val isInAppPreview: Boolean = false
)

private sealed interface ProtectedVaultAction {
    data class DecryptToWorkspace(val uriString: String) : ProtectedVaultAction
}

private fun parsePickerRequest(intent: Intent?): PickerRequest {
    if (intent == null) return PickerRequest()
    val action = intent.action ?: return PickerRequest()
    val isSupportedPicker = action == Intent.ACTION_GET_CONTENT ||
        action == Intent.ACTION_OPEN_DOCUMENT ||
        action == Intent.ACTION_PICK ||
        action == ACTION_PICK_IMAGES
    if (!isSupportedPicker) return PickerRequest()

    val rawFilters = mutableListOf<String>()
    intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.let { extras ->
        extras.filter { it.isNotBlank() }.forEach { rawFilters += it.lowercase() }
    }
    intent.type?.takeIf { it.isNotBlank() }?.let { rawType ->
        when (rawType.lowercase()) {
            "vnd.android.cursor.dir/image" -> rawFilters += "image/*"
            "vnd.android.cursor.dir/video" -> rawFilters += "video/*"
            "vnd.android.cursor.dir/audio" -> rawFilters += "audio/*"
            else -> rawFilters += rawType.lowercase()
        }
    }
    if (rawFilters.isEmpty() && action == Intent.ACTION_PICK) {
        val dataStr = intent.data?.toString()?.lowercase().orEmpty()
        when {
            dataStr.contains("/images/") -> rawFilters += "image/*"
            dataStr.contains("/video/") -> rawFilters += "video/*"
            dataStr.contains("/audio/") -> rawFilters += "audio/*"
        }
    }
    if (rawFilters.isEmpty() && action == ACTION_PICK_IMAGES) {
        rawFilters += listOf("image/*", "video/*")
    }

    val distinctFilters = rawFilters.distinct()
    val maxImages = if (action == ACTION_PICK_IMAGES) {
        intent.getIntExtra(EXTRA_PICK_IMAGES_MAX, 1).coerceAtLeast(1)
    } else {
        Int.MAX_VALUE
    }
    val allowMultiple = intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false) || maxImages > 1

    val isMediaOnly = action == ACTION_PICK_IMAGES || (
        distinctFilters.isNotEmpty() && distinctFilters.all {
            it.startsWith("image/") || it.startsWith("video/") || it.startsWith("audio/")
        }
    )

    return PickerRequest(
        isActive = true,
        isMediaPicker = isMediaOnly,
        allowMultiple = allowMultiple,
        maxPickCount = maxImages,
        mimeFilters = distinctFilters,
        displayFilterLabel = if (distinctFilters.isEmpty()) "*/*" else distinctFilters.joinToString(", "),
        isInAppPreview = false
    )
}

private fun matchesPickerMime(fileMime: String, filters: List<String>): Boolean {
    if (filters.isEmpty() || filters.any { it == "*/*" }) return true
    return filters.any { filter ->
        if (filter.endsWith("/*")) {
            val prefix = filter.substringBefore('/')
            fileMime.startsWith("$prefix/", ignoreCase = true)
        } else {
            fileMime.equals(filter, ignoreCase = true)
        }
    }
}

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
    NavTab(DashboardRoute, "Dashboard", Icons.Filled.Analytics, Icons.Outlined.Analytics, "nav_dashboard"),
    NavTab(ConnectRoute, "Connect", Icons.Filled.CloudSync, Icons.Outlined.CloudSync, "nav_connect"),
    NavTab(FilesRoute, "Files", Icons.Filled.Folder, Icons.Outlined.Folder, "nav_files"),
    NavTab(VaultRoute, "Vault", Icons.Filled.Lock, Icons.Outlined.Lock, "nav_vault"),
    NavTab(SettingsRoute, "Studio", Icons.Filled.Tune, Icons.Outlined.Tune, "nav_settings")
)

private fun extractExternalViewUri(intent: Intent?): Uri? {
    if (intent?.action != Intent.ACTION_VIEW) return null
    return intent.data
}

class MainActivity : FragmentActivity() {

    private var pickerRequestState by mutableStateOf(PickerRequest())
    private var initialTabState by mutableStateOf<String?>(null)
    private var externalViewUriState by mutableStateOf<Uri?>(null)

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

        initialTabState = intent?.getStringExtra("extra_tab")
        pickerRequestState = parsePickerRequest(intent)
        externalViewUriState = extractExternalViewUri(intent)

        setContent {
            val viewModel: AetherViewModel = viewModel()
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass
            val scope = rememberCoroutineScope()
            val currentPicker = pickerRequestState

            val customOverrides = remember(prefs) {
                CustomThemeOverrides(
                    backgroundColor = prefs.customBackgroundColor?.let { Color(it) },
                    cardColor = prefs.customCardColor?.let { Color(it) },
                    primaryColor = prefs.customPrimaryColor?.let { Color(it) },
                    textColor = prefs.customTextColor?.let { Color(it) },
                    iconColor = prefs.customIconColor?.let { Color(it) },
                    borderColor = prefs.customBorderColor?.let { Color(it) }
                )
            }

            AetherFilesTheme(
                themeMode = prefs.themeMode,
                accentPreset = prefs.accentPreset,
                glassIntensity = prefs.glassIntensity,
                customOverrides = customOverrides
            ) {
                AetherRootShell(
                    viewModel = viewModel,
                    widthSizeClass = widthSizeClass,
                    initialTab = initialTabState,
                    externalViewUri = externalViewUriState,
                    onConsumedExternalViewUri = { externalViewUriState = null },
                    pickerRequest = currentPicker,
                    onOpenInAppMediaPicker = {
                        viewModel.clearSelection()
                        pickerRequestState = PickerRequest(
                            isActive = true,
                            isMediaPicker = true,
                            allowMultiple = true,
                            mimeFilters = listOf("image/*", "video/*", "audio/*"),
                            displayFilterLabel = "Photos, Videos & Audio",
                            isInAppPreview = true
                        )
                    },
                    onPickSingle = { item ->
                        scope.launch {
                            val uri = viewModel.resolvePickerUri(item)
                            if (uri != null) {
                                if (currentPicker.isInAppPreview) {
                                    viewModel.clearSelection()
                                    pickerRequestState = PickerRequest()
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = item.mimeType
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching { startActivity(Intent.createChooser(share, "Share picked media")) }
                                } else {
                                    val result = Intent().apply {
                                        data = uri
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    setResult(Activity.RESULT_OK, result)
                                    finish()
                                }
                            }
                        }
                    },
                    onPickMultiple = { items ->
                        scope.launch {
                            val uris = items.mapNotNull { viewModel.resolvePickerUri(it) }
                            if (uris.isNotEmpty()) {
                                if (currentPicker.isInAppPreview) {
                                    viewModel.clearSelection()
                                    pickerRequestState = PickerRequest()
                                    val shareIntent = if (uris.size == 1) {
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = items.first().mimeType
                                            putExtra(Intent.EXTRA_STREAM, uris.first())
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                    } else {
                                        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                            type = "*/*"
                                            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                    }
                                    runCatching { startActivity(Intent.createChooser(shareIntent, "Use ${uris.size} media file(s)")) }
                                } else {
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
                        }
                    },
                    onCancelPick = {
                        viewModel.clearSelection()
                        if (currentPicker.isInAppPreview) {
                            pickerRequestState = PickerRequest()
                        } else {
                            setResult(Activity.RESULT_CANCELED)
                            finish()
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("extra_tab")?.let { initialTabState = it }
        val parsed = parsePickerRequest(intent)
        if (parsed.isActive) {
            pickerRequestState = parsed
        }
        extractExternalViewUri(intent)?.let { externalViewUriState = it }
    }
}

@Composable
private fun AetherRootShell(
    viewModel: AetherViewModel,
    widthSizeClass: WindowWidthSizeClass,
    initialTab: String?,
    externalViewUri: Uri?,
    onConsumedExternalViewUri: () -> Unit,
    pickerRequest: PickerRequest,
    onOpenInAppMediaPicker: () -> Unit,
    onPickSingle: (IndexedFileEntity) -> Unit,
    onPickMultiple: (List<IndexedFileEntity>) -> Unit,
    onCancelPick: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var pendingVaultAction by remember { mutableStateOf<ProtectedVaultAction?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAppResumed()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onAppBackgrounded()
    }

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val isPreferencesLoaded by viewModel.isPreferencesLoaded.collectAsStateWithLifecycle()
    val files by viewModel.activeFolderFiles.collectAsStateWithLifecycle()
    val totalFilteredCount by viewModel.totalFilteredCount.collectAsStateWithLifecycle()
    val hasMoreFiles by viewModel.hasMoreFiles.collectAsStateWithLifecycle()
    val recentFiles by viewModel.recentFiles.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val customFolders by viewModel.customFolders.collectAsStateWithLifecycle()
    val activeCustomFolderId by viewModel.activeCustomFolderId.collectAsStateWithLifecycle()
    val activeSource by viewModel.activeSource.collectAsStateWithLifecycle()
    val externalDiskRoots by viewModel.externalDiskRoots.collectAsStateWithLifecycle()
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
    val isDecoySession by viewModel.isDecoySession.collectAsStateWithLifecycle()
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
    val isDefragmenting by viewModel.isDefragmenting.collectAsStateWithLifecycle()
    val lastDefragResult by viewModel.lastDefragResult.collectAsStateWithLifecycle()
    val duplicates by viewModel.duplicates.collectAsStateWithLifecycle()
    val previewState by viewModel.previewState.collectAsStateWithLifecycle()
    val previewSiblings by viewModel.previewSiblings.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val isInitialHomeLoading by viewModel.isInitialHomeLoading.collectAsStateWithLifecycle()
    val hasAllFilesPermission by viewModel.hasAllFilesPermission.collectAsStateWithLifecycle()
    val adsConsentState by viewModel.adsConsentState.collectAsStateWithLifecycle()
    val dashboardNativeAd by viewModel.dashboardNativeAd.collectAsStateWithLifecycle()
    val connectNativeAd by viewModel.connectNativeAd.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        val activity = context as? Activity
        if (activity != null) {
            viewModel.gatherAdConsentAndInit(activity)
        }
    }

    var renameTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var destPickerRequest by remember { mutableStateOf<Pair<List<String>, Boolean>?>(null) }
    var showThemeCustomizer by remember { mutableStateOf(false) }
    var showHelpCenter by remember { mutableStateOf(false) }
    var activeHelpTopic by remember { mutableStateOf<HelpTopicId?>(null) }
    var showMediaPickerGuide by remember { mutableStateOf(false) }
    var showLegalDialog by remember { mutableStateOf(false) }
    var showWelcomeReplay by remember { mutableStateOf(false) }
    var showCloudTutorialDialog by remember { mutableStateOf(false) }

    fun openHelpCenter(topicId: HelpTopicId?) {
        activeHelpTopic = topicId
        showHelpCenter = true
    }

    val pickerFilteredFiles = remember(files, pickerRequest) {
        if (!pickerRequest.isActive) {
            files
        } else {
            files.filter { item -> matchesPickerMime(item.file.mimeType, pickerRequest.mimeFilters) }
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
    val isOnVaultTab = currentDest?.hasRoute(VaultRoute::class) == true
    var wasOnVaultTab by remember { mutableStateOf(false) }
    LaunchedEffect(isOnVaultTab) {
        if (wasOnVaultTab && !isOnVaultTab) {
            viewModel.onVaultTabLeft()
        }
        wasOnVaultTab = isOnVaultTab
    }
    val useNavRail = widthSizeClass != WindowWidthSizeClass.Compact
    val isOnboardingOverlayActive = (isPreferencesLoaded &&
        prefs.requiresInitialSetupGate &&
        !pickerRequest.isActive &&
        externalViewUri == null) || showWelcomeReplay
    val isProtectedAdFreeFlow = isOnVaultTab ||
        pickerRequest.isActive ||
        previewState != null ||
        showThemeCustomizer ||
        isOnboardingOverlayActive
    val showAnchoredBanner = !isProtectedAdFreeFlow && selectedUris.isEmpty()

    var isTabLoading by remember { mutableStateOf(false) }
    val navScope = rememberCoroutineScope()
    LaunchedEffect(currentDest?.route) {
        if (isTabLoading) {
            delay(180L)
            isTabLoading = false
        }
    }

    fun navigateToTab(route: Any) {
        if (currentDest?.hasRoute(route::class) == true) return
        isTabLoading = true
        navScope.launch {
            // Yield one frame so the loading bar renders immediately before NavHost switches destinations
            delay(16L)
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidGlassBackground {
        val glass = LocalLiquidGlass.current
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.navigationBars,
            bottomBar = {
                if (!useNavRail) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AnchoredAdaptiveBannerSlot(
                            adUnitId = viewModel.admobBannerUnitId,
                            isVisible = showAnchoredBanner,
                            canRequestAds = adsConsentState.canRequestAds,
                            isMobileAdsInitialized = adsConsentState.isMobileAdsInitialized
                        )
                        NavigationBar(
                            containerColor = glass.glassSurfaceElevated,
                            modifier = Modifier
                                .border(0.5.dp, glass.glassBorder)
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            TopTabs.forEach { tab ->
                                val selected = currentDest?.hasRoute(tab.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        AnimatedContent(
                                            targetState = selected,
                                            transitionSpec = {
                                                (fadeIn(tween(AetherMotion.IconSwapMs, easing = AetherMotion.EaseOut)) +
                                                    scaleIn(
                                                        initialScale = 0.85f,
                                                        animationSpec = tween(AetherMotion.IconSwapMs, easing = AetherMotion.EaseOut)
                                                    )) togetherWith
                                                    fadeOut(tween(AetherMotion.IconSwapMs, easing = AetherMotion.EaseIn))
                                            },
                                            label = "nav_icon_${tab.tag}"
                                        ) { isSel ->
                                            Icon(
                                                imageVector = if (isSel) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                                tint = if (isSel) MaterialTheme.colorScheme.primary else (glass.customIconTint ?: MaterialTheme.colorScheme.onSurfaceVariant)
                                            )
                                        }
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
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
                            .border(0.5.dp, glass.glassBorder)
                    ) {
                        TopTabs.forEach { tab ->
                            val selected = currentDest?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    AnimatedContent(
                                        targetState = selected,
                                        transitionSpec = {
                                            (fadeIn(tween(AetherMotion.IconSwapMs, easing = AetherMotion.EaseOut)) +
                                                scaleIn(
                                                    initialScale = 0.85f,
                                                    animationSpec = tween(AetherMotion.IconSwapMs, easing = AetherMotion.EaseOut)
                                                )) togetherWith
                                                fadeOut(tween(AetherMotion.IconSwapMs, easing = AetherMotion.EaseIn))
                                        },
                                        label = "rail_icon_${tab.tag}"
                                    ) { isSel ->
                                        Icon(
                                            imageVector = if (isSel) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                            tint = if (isSel) MaterialTheme.colorScheme.primary else (glass.customIconTint ?: MaterialTheme.colorScheme.onSurfaceVariant)
                                        )
                                    }
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    AnimatedVisibility(
                        visible = isTabLoading,
                        enter = fadeIn(tween(140, easing = AetherMotion.EaseOut)),
                        exit = fadeOut(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut))
                    ) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .testTag("tab_switch_loading_bar"),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        )
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        NavHost(
                            navController = navController,
                            startDestination = FilesRoute,
                            enterTransition = {
                                fadeIn(animationSpec = tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) +
                                    scaleIn(
                                        initialScale = 0.985f,
                                        animationSpec = tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)
                                    )
                            },
                            exitTransition = {
                                fadeOut(animationSpec = tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut))
                            },
                            popEnterTransition = {
                                fadeIn(animationSpec = tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) +
                                    scaleIn(
                                        initialScale = 0.985f,
                                        animationSpec = tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)
                                    )
                            },
                            popExitTransition = {
                                fadeOut(animationSpec = tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut))
                            }
                        ) {
                        composable<FilesRoute> {
                            FilesDashboardScreen(
                                files = pickerFilteredFiles,
                                totalFilteredCount = totalFilteredCount,
                                hasMoreFiles = hasMoreFiles,
                                recentFiles = recentFiles,
                                tags = tags,
                                customFolders = customFolders,
                                activeCustomFolderId = activeCustomFolderId,
                                activeSource = activeSource,
                                externalDiskRoots = externalDiskRoots,
                                mountedRoots = mountedRoots,
                                cloudConnections = cloudConnections,
                                browseTrail = browseTrail,
                                browserNodes = browserNodes,
                                isDirectoryLoading = isDirectoryLoading,
                                isScanning = isScanning,
                                isInitialHomeLoading = isInitialHomeLoading,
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
                                isPickerMode = pickerRequest.isActive,
                                isMediaPicker = pickerRequest.isMediaPicker,
                                allowMultiplePick = pickerRequest.allowMultiple,
                                maxPickCount = pickerRequest.maxPickCount,
                                pickerMimeFilter = pickerRequest.displayFilterLabel,
                                onPermissionRefresh = viewModel::refreshPermissionState,
                                onDismissPermissionRundown = viewModel::dismissPermissionRundown,
                                onPickerConfirmMultiple = onPickMultiple,
                                onPickerCancel = onCancelPick,
                                onOpenInAppMediaPicker = onOpenInAppMediaPicker,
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
                                onRescan = { viewModel.rescanStorage() },
                                onLoadMoreFiles = viewModel::loadMoreFiles,
                                onFileTap = { item, siblings ->
                                    when {
                                        pickerRequest.isActive && pickerRequest.allowMultiple -> {
                                            viewModel.toggleSelection(item.file.uriString, pickerRequest.maxPickCount)
                                        }
                                        pickerRequest.isActive -> onPickSingle(item.file)
                                        selectedUris.isNotEmpty() -> viewModel.toggleSelection(item.file.uriString)
                                        else -> viewModel.handleFileOrVaultTap(item, siblings)
                                    }
                                },
                                onFileLongPress = { item ->
                                    if (pickerRequest.isActive) {
                                        viewModel.toggleSelection(item.file.uriString, pickerRequest.maxPickCount)
                                    } else {
                                        viewModel.toggleSelection(item.file.uriString)
                                    }
                                },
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
                                onBatchCopyTo = {
                                    val uris = selectedUris.toList()
                                    if (uris.isNotEmpty()) destPickerRequest = uris to false
                                },
                                onBatchMoveTo = {
                                    val uris = selectedUris.toList()
                                    if (uris.isNotEmpty()) destPickerRequest = uris to true
                                },
                                onBatchZip = viewModel::batchCreateZip,
                                onBatchEncrypt = viewModel::batchEncryptSelected,
                                onBatchDelete = viewModel::batchDeleteSelected,
                                onOpenHelpCenter = { topic -> openHelpCenter(topic) },
                                onOpenMediaPickerGuide = { showMediaPickerGuide = true }
                            )
                        }
                        composable<VaultRoute> {
                            VaultScreen(
                                vaultFiles = vaultFiles,
                                isUnlocked = isVaultUnlocked,
                                isDecoySession = isDecoySession,
                                isTabActive = isOnVaultTab,
                                preferences = prefs,
                                onUnlockWithPin = viewModel::unlockVaultWithPin,
                                onUnlockBiometricSuccess = viewModel::unlockVaultWithBiometricSuccess,
                                onLockVault = viewModel::lockVault,
                                onSetVaultPin = viewModel::setVaultPin,
                                onClearVaultPin = viewModel::clearVaultPin,
                                onSetDecoyPin = viewModel::setDecoyPin,
                                onClearDecoyPin = viewModel::clearDecoyPin,
                                onSetAutoLockSeconds = viewModel::setVaultAutoLockSeconds,
                                onSetFlagSecureEnabled = viewModel::setVaultFlagSecureEnabled,
                                onSetBiometricEnabled = viewModel::setBiometricEnabled,
                                onImportToVault = { uri -> viewModel.importUri(uri, toVault = true) },
                                onOpenEncryptedContainerUri = { uri -> viewModel.inspectAndOpenExternalUri(uri) },
                                onCreateEncryptedNote = { name, body -> viewModel.createDocument(name, body, encryptToVault = true) },
                                onFileTap = { item ->
                                    if (pickerRequest.isActive) {
                                        onPickSingle(item.file)
                                    } else {
                                        viewModel.openPreview(item, vaultFiles)
                                    }
                                },
                                onDecryptToWorkspace = { uriString ->
                                    if (prefs.isVaultAuthRequired) {
                                        pendingVaultAction = ProtectedVaultAction.DecryptToWorkspace(uriString)
                                    } else {
                                        viewModel.decryptVaultItemToWorkspace(uriString)
                                    }
                                },
                                onUserInteraction = viewModel::notifyVaultInteraction,
                                onOpenHelpCenter = { topic -> openHelpCenter(topic) }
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
                                trustedLanPeers = prefs.trustedLanPeers,
                                dlnaStatus = dlnaStatus,
                                transferRecords = transferRecords,
                                nativeAd = if (!isProtectedAdFreeFlow && adsConsentState.canRequestAds) connectNativeAd else null,
                                onRequestNativeAd = { viewModel.preloadNativeAd(NativeAdPlacement.CONNECT) },
                                onSaveConnection = viewModel::saveCloudConnection,
                                onToggleConnectionE2ee = viewModel::updateCloudConnectionE2ee,
                                onDeleteConnection = viewModel::deleteCloudConnection,
                                onBrowseConnection = viewModel::browseCloudConnection,
                                onCloseRemoteBrowser = viewModel::closeRemoteBrowser,
                                onDownloadRemoteEntry = viewModel::downloadRemoteEntry,
                                onUploadLocalFile = viewModel::uploadFileToCloud,
                                onTriggerBackgroundSync = viewModel::triggerBackgroundSyncNow,
                                onToggleLanServer = viewModel::toggleLanServer,
                                onRegenerateLanPin = viewModel::regenerateLanPin,
                                onRegenerateLanQr = viewModel::regenerateLanQr,
                                onSendLanFile = viewModel::sendFileOverLan,
                                onSendLanBatchInteractive = viewModel::sendBatchOverLanInteractive,
                                onSendLanBatchQr = viewModel::sendBatchOverLanQr,
                                onCancelLanTransfer = viewModel::cancelActiveLanTransfer,
                                onRemoveTrustedLanPeer = viewModel::removeTrustedLanPeer,
                                onOpenHelpCenter = { topic -> openHelpCenter(topic) },
                                onToggleDlna = viewModel::toggleDlnaServer
                            )
                        }
                        composable<DashboardRoute> {
                            DashboardScreen(
                                health = storageHealth,
                                ioHistory = ioHistory,
                                isBenchmarkRunning = isBenchmarkRunning,
                                fragmentation = fragmentation,
                                isDefragmenting = isDefragmenting,
                                lastDefragResult = lastDefragResult,
                                duplicates = duplicates,
                                nativeAd = if (!isProtectedAdFreeFlow && adsConsentState.canRequestAds) dashboardNativeAd else null,
                                onRequestNativeAd = { viewModel.preloadNativeAd(NativeAdPlacement.DASHBOARD) },
                                onRunBenchmark = viewModel::runIoBenchmark,
                                onDefragment = viewModel::defragmentStorage,
                                onDeduplicateGroup = viewModel::deduplicateGroup,
                                onDeleteDuplicate = viewModel::deleteSingleDuplicate,
                                onRenameDuplicate = viewModel::renameFile,
                                onPreviewDuplicate = viewModel::openPreviewEntity,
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
                                onUpdateWidgetConfig = viewModel::updateWidgetConfig,
                                onSetItemsPerPage = viewModel::setItemsPerPage,
                                onOpenColorCustomizer = { showThemeCustomizer = true },
                                onOpenMediaPicker = {
                                    onOpenInAppMediaPicker()
                                    navigateToTab(FilesRoute)
                                },
                                onOpenMediaPickerGuide = { showMediaPickerGuide = true },
                                onOpenHelpCenter = { openHelpCenter(null) },
                                onReplayWelcomeTour = { showWelcomeReplay = true },
                                onOpenLegalDialog = { showLegalDialog = true },
                                adsConsentState = adsConsentState,
                                onManageAdPrivacy = {
                                    val activity = context as? Activity
                                    if (activity != null) {
                                        viewModel.showAdPrivacyOptions(activity)
                                    }
                                }
                            )
                        }
                    }
                    }
                    if (useNavRail) {
                        AnchoredAdaptiveBannerSlot(
                            adUnitId = viewModel.admobBannerUnitId,
                            isVisible = showAnchoredBanner,
                            canRequestAds = adsConsentState.canRequestAds,
                            isMobileAdsInitialized = adsConsentState.isMobileAdsInitialized
                        )
                    }
                }
            }
        }
        }

        if (isOnboardingOverlayActive) {
            val isReplayMode = showWelcomeReplay && !prefs.requiresInitialSetupGate
            BackHandler(enabled = isReplayMode) {
                showWelcomeReplay = false
            }
            OnboardingAndLegalScreen(
                isReplayOnly = isReplayMode,
                alreadyAcceptedLegal = !prefs.requiresInitialSetupGate,
                adsConsentState = adsConsentState,
                onManageAdPrivacy = {
                    (context as? Activity)?.let { viewModel.showAdPrivacyOptions(it) }
                },
                onAcceptAndEnter = {
                    viewModel.completeOnboardingAndLegal()
                    showWelcomeReplay = false
                },
                onDismissReplay = if (isReplayMode) ({ showWelcomeReplay = false }) else null
            )
        }
    }

    previewState?.let { preview ->
        FilePreviewDialog(
            preview = preview,
            siblings = previewSiblings,
            allTags = tags,
            onSelectSibling = { sibling ->
                viewModel.openPreview(sibling, previewSiblings)
            },
            onDismiss = viewModel::closePreview,
            onToggleTag = { tagId, attach ->
                viewModel.toggleTagOnFile(preview.file.file.uriString, tagId, attach)
            },
            onEncryptOrDecrypt = {
                if (preview.file.file.isEncrypted) {
                    val uriStr = preview.file.file.uriString
                    viewModel.closePreview()
                    if (prefs.isVaultAuthRequired) {
                        pendingVaultAction = ProtectedVaultAction.DecryptToWorkspace(uriStr)
                    } else {
                        viewModel.decryptVaultItemToWorkspace(uriStr)
                    }
                } else {
                    viewModel.encryptSingleFile(preview.file.file.uriString)
                    viewModel.closePreview()
                }
            },
            onExtractArchive = viewModel::extractPreviewArchive,
            onCompressZip = {
                val baseName = preview.file.file.displayName.substringBeforeLast('.')
                viewModel.compressSingleOrFolder(preview.file.file.uriString, "$baseName.zip")
                viewModel.closePreview()
            },
            onShareClick = {
                viewModel.requestShareItem(preview.file)
            },
            onRename = {
                renameTarget = preview.file.file.uriString to preview.file.file.displayName
            },
            onMakeCopy = {
                viewModel.makeFileCopy(preview.file.file.uriString)
            },
            onCopyTo = {
                destPickerRequest = listOf(preview.file.file.uriString) to false
            },
            onMoveTo = {
                destPickerRequest = listOf(preview.file.file.uriString) to true
            },
            onDelete = {
                viewModel.deleteSingleFile(preview.file.file.uriString)
                viewModel.closePreview()
            }
        )
    }

    if (showThemeCustomizer) {
        ThemeCustomizerOverlay(
            preferences = prefs,
            onSetCustomColor = viewModel::setCustomColor,
            onResetAllColors = viewModel::resetCustomColors,
            onDismiss = { showThemeCustomizer = false }
        )
    }

    renameTarget?.let { (uriStr, currentName) ->
        RenameFileDialog(
            currentName = currentName,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                viewModel.renameFile(uriStr, newName)
                renameTarget = null
            }
        )
    }

    destPickerRequest?.let { (targetUris, isMove) ->
        DestinationFolderPickerDialog(
            title = if (isMove) "Move ${targetUris.size} item(s) to" else "Copy ${targetUris.size} item(s) to",
            confirmLabel = if (isMove) "Move Here" else "Copy Here",
            loadRoots = viewModel::loadDestinationRoots,
            loadSubfolders = viewModel::loadDestinationSubfolders,
            createSubfolder = viewModel::createDestinationSubfolder,
            onDismiss = { destPickerRequest = null },
            onSelectDestination = { destPathOrUri, isSaf ->
                viewModel.copyOrMoveFiles(
                    uris = targetUris,
                    destPathOrUri = destPathOrUri,
                    isSafDest = isSaf,
                    move = isMove
                )
                destPickerRequest = null
            }
        )
    }

    pendingVaultAction?.let { action ->
        VaultAuthDialog(
            title = "Confirm Vault Decryption",
            subtitle = "Verify with Vault PIN or biometrics before decrypting this file",
            preferences = prefs,
            onVerifyPin = viewModel::verifyVaultPin,
            onSetNewPin = viewModel::setVaultPin,
            onSuccess = {
                pendingVaultAction = null
                when (action) {
                    is ProtectedVaultAction.DecryptToWorkspace -> viewModel.decryptVaultItemToWorkspace(action.uriString)
                }
            },
            onDismiss = { pendingVaultAction = null }
        )
    }

    VaultAndCryptoOverlays(
        viewModel = viewModel,
        prefs = prefs,
        isOnVaultTab = isOnVaultTab,
        isVaultUnlocked = isVaultUnlocked,
        isEncryptedPreviewOpen = previewState?.file?.file?.isEncrypted == true,
        externalViewUri = externalViewUri,
        onConsumedExternalViewUri = onConsumedExternalViewUri,
        onOpenHelpCenter = { topic -> openHelpCenter(topic) }
    )

    lanState.incomingRequest?.let { req ->
        IncomingLanTransferDialog(
            request = req,
            onRespond = { accepted, rememberPeer ->
                viewModel.respondToIncomingLanTransfer(
                    requestId = req.requestId,
                    accept = accepted,
                    rememberPeer = rememberPeer,
                    senderName = req.senderName,
                    peerFingerprint = req.peerFingerprint
                )
            }
        )
    }

    if (showHelpCenter) {
        HelpCenterDialog(
            initialTopicId = activeHelpTopic,
            onTriggerAction = { action ->
                showHelpCenter = false
                when (action) {
                    HelpQuickAction.OPEN_PICKER_GUIDE -> showMediaPickerGuide = true
                    HelpQuickAction.OPEN_CLOUD_TUTORIAL -> showCloudTutorialDialog = true
                    HelpQuickAction.REPLAY_WELCOME -> showWelcomeReplay = true
                    HelpQuickAction.OPEN_LEGAL_TERMS -> showLegalDialog = true
                }
            },
            onDismiss = { showHelpCenter = false }
        )
    }

    if (showMediaPickerGuide) {
        NativeMediaPickerGuideDialog(
            onOpenInAppMediaPicker = {
                showMediaPickerGuide = false
                onOpenInAppMediaPicker()
                navigateToTab(FilesRoute)
            },
            onDismiss = { showMediaPickerGuide = false }
        )
    }

    if (showCloudTutorialDialog) {
        CloudSyncTutorialDialog(
            onDismiss = { showCloudTutorialDialog = false }
        )
    }

    if (showLegalDialog) {
        LegalAndAdAgreementDialog(
            acceptedVersion = prefs.acceptedLegalVersion,
            acceptedAtEpochMs = prefs.legalAcceptedAtEpochMs,
            adsConsentState = adsConsentState,
            onManageAdPrivacy = {
                (context as? Activity)?.let { viewModel.showAdPrivacyOptions(it) }
            },
            onReplayWelcomeTour = {
                showLegalDialog = false
                showWelcomeReplay = true
            },
            onDismiss = { showLegalDialog = false }
        )
    }
}

@Composable
private fun VaultAndCryptoOverlays(
    viewModel: AetherViewModel,
    prefs: WorkspacePreferences,
    isOnVaultTab: Boolean,
    isVaultUnlocked: Boolean,
    isEncryptedPreviewOpen: Boolean,
    externalViewUri: Uri?,
    onConsumedExternalViewUri: () -> Unit,
    onOpenHelpCenter: (HelpTopicId) -> Unit
) {
    val context = LocalContext.current
    val shareTarget by viewModel.shareSheetTarget.collectAsStateWithLifecycle()
    val unlockTarget by viewModel.encryptedUnlockTarget.collectAsStateWithLifecycle()
    val decodedResult by viewModel.decodedPortableResult.collectAsStateWithLifecycle()
    val isDecoding by viewModel.isDecodingEncrypted.collectAsStateWithLifecycle()
    val decodeError by viewModel.decodeError.collectAsStateWithLifecycle()

    LaunchedEffect(externalViewUri) {
        val uri = externalViewUri ?: return@LaunchedEffect
        viewModel.inspectAndOpenExternalUri(uri)
        onConsumedExternalViewUri()
    }

    val shouldBlockScreenshots = prefs.vaultFlagSecureEnabled && (
        (isOnVaultTab && isVaultUnlocked) ||
            isEncryptedPreviewOpen ||
            unlockTarget != null ||
            shareTarget?.file?.isEncrypted == true
        )
    LaunchedEffect(shouldBlockScreenshots) {
        val activity = context as? Activity ?: return@LaunchedEffect
        if (shouldBlockScreenshots) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    shareTarget?.let { target ->
        SecureShareDialog(
            item = target,
            onPrepareDecryptedShare = viewModel::prepareDecryptedShareUri,
            onPrepareEncryptedShare = viewModel::preparePortableEncryptedShare,
            onOpenHelpCenter = onOpenHelpCenter,
            onDismiss = viewModel::dismissShareSheet
        )
    }

    unlockTarget?.let { target ->
        EncryptedUnlockDialog(
            target = target,
            decodedResult = decodedResult,
            isDecoding = isDecoding,
            errorMessage = decodeError,
            onUnlock = viewModel::unlockPortableContainer,
            onSaveToWorkspace = viewModel::saveDecodedToWorkspace,
            onImportToVault = viewModel::importDecodedToVault,
            onDismiss = viewModel::dismissEncryptedUnlock
        )
    }
}
