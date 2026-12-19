package com.example

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.zIndex
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.chrisbanes.haze.HazeState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.theme.CrystalMotion
import com.example.ui.theme.CrystalRadii
import com.example.ui.theme.CrystalSpacing
import com.example.ui.theme.CustomThemeOverrides
import com.example.ui.theme.LocalCrystalBottomInset
import com.example.ui.theme.LocalHazeState
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.crystalFloatingChrome
import com.example.ui.theme.pressScale
import com.example.ui.theme.rememberMorphingCornerShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

import androidx.compose.runtime.withFrameNanos

private sealed interface ProtectedVaultAction {
    data class DecryptToWorkspace(val uriString: String) : ProtectedVaultAction
}

private data class WidgetFileIntentRequest(
    val uriString: String,
    val action: String?,
    val token: Long = System.nanoTime()
)



@Serializable object FilesRoute
@Serializable object VaultRoute
@Serializable object ConnectRoute
@Serializable object DashboardRoute
@Serializable object SettingsRoute

internal data class NavTab(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

internal val TopTabs = listOf(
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

private fun extractWidgetFileRequest(intent: Intent?): WidgetFileIntentRequest? {
    val uriStr = intent?.getStringExtra("extra_file_uri")?.takeIf { it.isNotBlank() } ?: return null
    val action = intent.getStringExtra("extra_action")?.takeIf { it.isNotBlank() }
    return WidgetFileIntentRequest(uriString = uriStr, action = action)
}

/**
 * Single-activity Compose host for AetherFiles.
 *
 * Manages edge-to-edge immersive rendering, adaptive [NavigationBar]/[NavigationRail] switching,
 * first-launch onboarding/legal & UMP consent gates, `FLAG_SECURE` enforcement inside Vault
 * contexts, external `.aethervault` / encrypted `.zip` `ACTION_VIEW` handling, and system
 * share / APK installer launches.
 */
class MainActivity : FragmentActivity() {

    private var initialTabState by mutableStateOf<String?>(null)
    private var externalViewUriState by mutableStateOf<Uri?>(null)
    private var widgetFileRequestState by mutableStateOf<WidgetFileIntentRequest?>(null)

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
        externalViewUriState = extractExternalViewUri(intent)
        widgetFileRequestState = extractWidgetFileRequest(intent)

        setContent {
            val viewModel: AetherViewModel = viewModel()
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass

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

            val rootHazeState = remember { HazeState() }
            AetherFilesTheme(
                themeMode = prefs.themeMode,
                accentPreset = prefs.accentPreset,
                glassIntensity = prefs.glassIntensity,
                customOverrides = customOverrides
            ) {
                CompositionLocalProvider(LocalHazeState provides rootHazeState) {
                    AetherRootShell(
                        viewModel = viewModel,
                        widthSizeClass = widthSizeClass,
                        initialTab = initialTabState,
                        externalViewUri = externalViewUriState,
                        widgetFileRequest = widgetFileRequestState,
                        onConsumedExternalViewUri = { externalViewUriState = null },
                        onConsumedWidgetFileRequest = { widgetFileRequestState = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("extra_tab")?.let { initialTabState = it }
        extractExternalViewUri(intent)?.let { externalViewUriState = it }
        extractWidgetFileRequest(intent)?.let { widgetFileRequestState = it }
    }
}

@Composable
private fun AetherRootShell(
    viewModel: AetherViewModel,
    widthSizeClass: WindowWidthSizeClass,
    initialTab: String?,
    externalViewUri: Uri?,
    widgetFileRequest: WidgetFileIntentRequest?,
    onConsumedExternalViewUri: () -> Unit,
    onConsumedWidgetFileRequest: () -> Unit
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
    DisposableEffect(context) {
        val screenOffReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                    viewModel.onScreenTurnedOff()
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(screenOffReceiver) }
        }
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
    val remoteSubPath by viewModel.remoteSubPath.collectAsStateWithLifecycle()
    val inspectedRemoteDetails by viewModel.inspectedRemoteDetails.collectAsStateWithLifecycle()
    val generatedSshKey by viewModel.generatedSshKey.collectAsStateWithLifecycle()
    val candidateScopeFolders by viewModel.candidateScopeFolders.collectAsStateWithLifecycle()
    val lanScopedFiles by viewModel.lanScopedFiles.collectAsStateWithLifecycle()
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
            withFrameNanos { }
            delay(150L)
            viewModel.gatherAdConsentAndInit(activity)
        }
    }

    var renameTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var destPickerRequest by remember { mutableStateOf<Pair<List<String>, Boolean>?>(null) }
    var showThemeCustomizer by remember { mutableStateOf(false) }
    var showHelpCenter by remember { mutableStateOf(false) }
    var activeHelpTopic by remember { mutableStateOf<HelpTopicId?>(null) }
    var showLegalDialog by remember { mutableStateOf(false) }
    var showWelcomeReplay by remember { mutableStateOf(false) }
    var showCloudTutorialDialog by remember { mutableStateOf(false) }

    fun openHelpCenter(topicId: HelpTopicId?) {
        activeHelpTopic = topicId
        showHelpCenter = true
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.dismissBanner()
    }

    LaunchedEffect(initialTab) {
        when (initialTab) {
            "files" -> navController.navigate(FilesRoute) { launchSingleTop = true }
            "vault" -> navController.navigate(VaultRoute) { launchSingleTop = true }
            "health", "dashboard" -> navController.navigate(DashboardRoute) { launchSingleTop = true }
            "connect" -> navController.navigate(ConnectRoute) { launchSingleTop = true }
        }
    }

    LaunchedEffect(widgetFileRequest) {
        val req = widgetFileRequest ?: return@LaunchedEffect
        onConsumedWidgetFileRequest()
        viewModel.handleWidgetFileIntent(
            uriString = req.uriString,
            action = req.action,
            onNavigateToTab = { tab ->
                when (tab) {
                    "files" -> navController.navigate(FilesRoute) { launchSingleTop = true }
                    "vault" -> navController.navigate(VaultRoute) { launchSingleTop = true }
                    "health", "dashboard" -> navController.navigate(DashboardRoute) { launchSingleTop = true }
                    "connect" -> navController.navigate(ConnectRoute) { launchSingleTop = true }
                }
            },
            onRequestRename = { uriStr, currentName ->
                renameTarget = uriStr to currentName
            },
            onRequestVaultDecrypt = { uriStr ->
                pendingVaultAction = ProtectedVaultAction.DecryptToWorkspace(uriStr)
            }
        )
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
        externalViewUri == null) || showWelcomeReplay
    val isProtectedAdFreeFlow = isOnVaultTab ||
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
        val navBarBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val floatingBottomClearance = navBarBottomPad +
            (if (!useNavRail) 96.dp else 12.dp) +
            (if (showAnchoredBanner && !useNavRail) 54.dp else 0.dp)
        val railShape = RoundedCornerShape(CrystalRadii.dock)

        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                Box(modifier = Modifier.padding(bottom = floatingBottomClearance)) {
                    SnackbarHost(hostState = snackbarHostState)
                }
            }
        ) { _ ->
            CompositionLocalProvider(LocalCrystalBottomInset provides floatingBottomClearance) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.displayCutout)
                    ) {
                        if (useNavRail) {
                            NavigationRail(
                                containerColor = Color.Transparent,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .windowInsetsPadding(WindowInsets.navigationBars)
                                    .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
                                    .width(86.dp)
                                    .zIndex(2f)
                                    .crystalFloatingChrome(
                                        shape = railShape,
                                        cornerRadiusHint = CrystalRadii.dock
                                    )
                            ) {
                                val railItemColors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f),
                                    unselectedIconColor = glass.customIconTint ?: MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        TopTabs.forEach { tab ->
                            val selected = currentDest?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                colors = railItemColors,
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
                                            contentDescription = tab.label
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Clip
                                    )
                                },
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
                                if (glass.reducedMotion) {
                                    EnterTransition.None
                                } else {
                                    fadeIn(animationSpec = tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) +
                                        scaleIn(
                                            initialScale = 0.96f,
                                            animationSpec = CrystalMotion.windowScaleSpring(false)
                                        )
                                }
                            },
                            exitTransition = {
                                if (glass.reducedMotion) {
                                    ExitTransition.None
                                } else {
                                    fadeOut(animationSpec = tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseIn)) +
                                        scaleOut(
                                            targetScale = 0.985f,
                                            animationSpec = CrystalMotion.windowScaleSpring(false)
                                        )
                                }
                            },
                            popEnterTransition = {
                                if (glass.reducedMotion) {
                                    EnterTransition.None
                                } else {
                                    fadeIn(animationSpec = tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) +
                                        scaleIn(
                                            initialScale = 0.96f,
                                            animationSpec = CrystalMotion.windowScaleSpring(false)
                                        )
                                }
                            },
                            popExitTransition = {
                                if (glass.reducedMotion) {
                                    ExitTransition.None
                                } else {
                                    fadeOut(animationSpec = tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseIn))
                                }
                            }
                        ) {
                        composable<FilesRoute> {
                            FilesDashboardScreen(
                                files = files,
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
                                onPermissionRefresh = viewModel::refreshPermissionState,
                                onDismissPermissionRundown = viewModel::dismissPermissionRundown,
                                onSelectSource = viewModel::selectSource,
                                onNavigateIntoFolder = viewModel::navigateIntoFolder,
                                onNavigateToCrumb = viewModel::navigateToCrumb,
                                onNavigateUp = viewModel::navigateUpFolder,
                                onSearchChange = viewModel::setSearchQuery,
                                onSelectCategory = viewModel::selectCategory,
                                onSelectTag = viewModel::selectTagFilter,
                                onOpenCustomFolder = viewModel::openCustomFolder,
                                onReorderCustomFolders = viewModel::reorderCustomFolders,
                                onToggleLayoutMode = {
                                    val next = if (prefs.layoutMode == WorkspaceLayoutMode.LIST)
                                        WorkspaceLayoutMode.GRID else WorkspaceLayoutMode.LIST
                                    viewModel.setLayoutMode(next)
                                },
                                onRescan = { viewModel.rescanStorage() },
                                onLoadMoreFiles = viewModel::loadMoreFiles,
                                onFileTap = { item, siblings ->
                                    if (selectedUris.isNotEmpty()) {
                                        viewModel.toggleSelection(item.file.uriString)
                                    } else {
                                        viewModel.handleFileOrVaultTap(item, siblings)
                                    }
                                },
                                onFileLongPress = { item ->
                                    viewModel.toggleSelection(item.file.uriString)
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
                                onRetryRemote = { activeRemoteConn?.let { viewModel.browseCloudConnection(it) } },
                                onSelectAll = viewModel::selectAllVisible,
                                onClearSelection = viewModel::clearSelection,
                                onBatchShare = {
                                    val urisToShare = selectedUris.toList()
                                    if (urisToShare.size == 1) {
                                        navScope.launch {
                                            val singleItem = viewModel.resolveSingleItemForShare(urisToShare.first())
                                            if (singleItem != null) {
                                                viewModel.clearSelection()
                                                viewModel.requestShareItem(singleItem)
                                            }
                                        }
                                    } else if (urisToShare.size > 1) {
                                        navScope.launch {
                                            val payload = viewModel.prepareBatchShare(urisToShare)
                                            if (payload != null) {
                                                viewModel.clearSelection()
                                                val clip = ClipData.newUri(
                                                    context.contentResolver,
                                                    "AetherFiles",
                                                    payload.uris.first()
                                                ).apply {
                                                    payload.uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                                                }
                                                val shareIntent = if (payload.uris.size == 1) {
                                                    Intent(Intent.ACTION_SEND).apply {
                                                        type = payload.mimeType
                                                        putExtra(Intent.EXTRA_STREAM, payload.uris.first())
                                                        this.clipData = clip
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                } else {
                                                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                                        type = payload.mimeType
                                                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(payload.uris))
                                                        this.clipData = clip
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                }
                                                runCatching {
                                                    viewModel.suppressNextBackgroundLock()
                                                    context.startActivity(
                                                        Intent.createChooser(shareIntent, "Share ${payload.uris.size} file(s)")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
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
                                onBatchDelete = viewModel::batchDeleteSelected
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
                                    viewModel.openPreview(item, vaultFiles)
                                },
                                onDecryptToWorkspace = { uriString ->
                                    if (prefs.isVaultAuthRequired) {
                                        pendingVaultAction = ProtectedVaultAction.DecryptToWorkspace(uriString)
                                    } else {
                                        viewModel.decryptVaultItemToWorkspace(uriString)
                                    }
                                },
                                onUserInteraction = viewModel::notifyVaultInteraction,
                                onSuppressNextBackgroundLock = { viewModel.suppressNextBackgroundLock() },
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
                                preferences = prefs,
                                candidateScopeFolders = candidateScopeFolders,
                                lanScopedFiles = lanScopedFiles,
                                remoteSubPath = remoteSubPath,
                                inspectedRemoteDetails = inspectedRemoteDetails,
                                generatedSshKey = generatedSshKey,
                                nativeAd = if (!isProtectedAdFreeFlow && adsConsentState.canRequestAds) connectNativeAd else null,
                                onRequestNativeAd = { viewModel.preloadNativeAd(NativeAdPlacement.CONNECT) },
                                onSaveConnection = viewModel::saveCloudConnection,
                                onToggleConnectionE2ee = viewModel::updateCloudConnectionE2ee,
                                onDeleteConnection = viewModel::deleteCloudConnection,
                                onBrowseConnection = { conn -> viewModel.browseCloudConnection(conn) },
                                onBrowseRemoteSubfolder = viewModel::browseCloudSubfolder,
                                onNavigateUpRemote = viewModel::navigateUpRemote,
                                onCreateRemoteSubfolder = viewModel::createRemoteSubfolder,
                                onInspectRemoteEntry = viewModel::inspectRemoteEntry,
                                onDismissRemoteDetails = viewModel::dismissRemoteDetails,
                                onCloseRemoteBrowser = viewModel::closeRemoteBrowser,
                                onDownloadRemoteEntry = viewModel::downloadRemoteEntry,
                                onUploadLocalFile = viewModel::uploadFileToCloud,
                                onTriggerBackgroundSync = viewModel::triggerBackgroundSyncNow,
                                onSyncConnectionNow = viewModel::syncConnectionNow,
                                onUpdateConnectionSyncAndScope = viewModel::updateConnectionSyncAndScope,
                                onSaveConnectionSshKey = viewModel::saveConnectionSshKey,
                                onGenerateSshKey = viewModel::generateSshKeyPair,
                                onClearGeneratedSshKey = viewModel::clearGeneratedSshKey,
                                onToggleLanServer = viewModel::toggleLanServer,
                                onRegenerateLanPin = viewModel::regenerateLanPin,
                                onRegenerateLanQr = viewModel::regenerateLanQr,
                                onSendLanFile = viewModel::sendFileOverLan,
                                onSendLanBatchInteractive = viewModel::sendBatchOverLanInteractive,
                                onSendLanBatchQr = viewModel::sendBatchOverLanQr,
                                onCancelLanTransfer = viewModel::cancelActiveLanTransfer,
                                onRemoveTrustedLanPeer = viewModel::removeTrustedLanPeer,
                                onRenameTrustedLanPeer = viewModel::renameTrustedLanPeer,
                                onUpdateDlnaConfig = viewModel::updateDlnaConfig,
                                onUpdateLanConfig = viewModel::updateLanConfig,
                                onRegisterSafScopeTarget = viewModel::registerScopedSafTarget,
                                onSuppressNextBackgroundLock = { viewModel.suppressNextBackgroundLock() },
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

            if (!useNavRail) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .zIndex(2f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CrystalLiquidBottomNav(
                        tabs = TopTabs,
                        selectedIndex = TopTabs.indexOfFirst { currentDest?.hasRoute(it.route::class) == true }
                            .coerceAtLeast(0),
                        onSelectTab = { navigateToTab(it.route) }
                    )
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
            onInstallApk = {
                viewModel.installApk(preview.file.file)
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
            onDismiss = { pendingVaultAction = null },
            onSuppressNextBackgroundLock = { viewModel.suppressNextBackgroundLock() }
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
                    HelpQuickAction.OPEN_CLOUD_TUTORIAL -> showCloudTutorialDialog = true
                    HelpQuickAction.REPLAY_WELCOME -> showWelcomeReplay = true
                    HelpQuickAction.OPEN_LEGAL_TERMS -> showLegalDialog = true
                }
            },
            onDismiss = { showHelpCenter = false }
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
            onSuppressNextBackgroundLock = { viewModel.suppressNextBackgroundLock() },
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

/**
 * Floating detached Liquid Glass pill dock featuring a buoyant, elastic morphing capsule
 * indicator driven by M3E spatial springs and live backdrop refraction over scrolling content.
 */
@Composable
internal fun CrystalLiquidBottomNav(
    tabs: List<NavTab>,
    selectedIndex: Int,
    onSelectTab: (NavTab) -> Unit,
    navShape: RoundedCornerShape = RoundedCornerShape(CrystalRadii.pill)
) {
    val glass = LocalLiquidGlass.current
    val density = LocalDensity.current
    val safeIndex = selectedIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    val animatedIndexState = animateFloatAsState(
        targetValue = safeIndex.toFloat(),
        animationSpec = CrystalMotion.liquidTabSpring(glass.reducedMotion),
        label = "crystal_liquid_tab_index"
    )
    val isTraveling by remember(safeIndex) {
        androidx.compose.runtime.derivedStateOf {
            abs(safeIndex - animatedIndexState.value) > 0.12f
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CrystalSpacing.dockMargin, vertical = 10.dp)
            .crystalFloatingChrome(
                shape = navShape,
                cornerRadiusHint = CrystalRadii.dock
            )
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("crystal_liquid_bottom_nav")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
        ) {
            val totalWidthPx = with(density) { maxWidth.toPx() }
            val slotWidthPx = if (tabs.isNotEmpty()) totalWidthPx / tabs.size.toFloat() else totalWidthPx
            val pillWidthPx = with(density) { 64.dp.toPx() }.coerceAtMost((slotWidthPx - 4f).coerceAtLeast(36f))
            val pillWidthDp = with(density) { pillWidthPx.toDp() }
            val indicatorTopPx = with(density) { 2.dp.toPx() }
            val indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(
                alpha = if (glass.reducedTransparency) 1f else 0.86f
            )
            val indicatorBorder = glass.glassHighlight.copy(alpha = if (glass.isDark) 0.34f else 0.88f)
            val indicatorShape = rememberMorphingCornerShape(
                morphed = isTraveling,
                idleRadius = CrystalRadii.chipIdle,
                morphedRadius = CrystalRadii.badge
            )

            // Sliding translucent capsule indicator read solely in GPU graphicsLayer draw phase
            Box(
                modifier = Modifier
                    .width(pillWidthDp)
                    .height(34.dp)
                    .graphicsLayer {
                        val animIdx = animatedIndexState.value
                        val travelFraction = abs(safeIndex - animIdx).coerceIn(0f, 1f)
                        val wave = if (glass.reducedMotion) 0f else sin(travelFraction * PI).toFloat()
                        val slotStart = animIdx * slotWidthPx
                        translationX = slotStart + (slotWidthPx - pillWidthPx) * 0.5f
                        translationY = indicatorTopPx
                        scaleX = 1f + (wave * 0.18f)
                        scaleY = 1f - (wave * 0.06f)
                    }
                    .clip(indicatorShape)
                    .background(indicatorColor)
                    .border(0.85.dp, indicatorBorder, indicatorShape)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val selected = idx == safeIndex
                    val interactionSource = remember { MutableInteractionSource() }
                    val iconPopScaleState = animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1f,
                        animationSpec = CrystalMotion.spatialFloatSpec(glass.reducedMotion),
                        label = "nav_icon_scale_${tab.tag}"
                    )
                    val iconTint = when {
                        selected -> MaterialTheme.colorScheme.onPrimaryContainer
                        glass.customIconTint != null -> glass.customIconTint
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val labelColor = if (selected) {
                        MaterialTheme.colorScheme.onBackground
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .clip(com.example.ui.theme.CrystalShapes.Pill)
                            .pressScale(interactionSource = interactionSource)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = LocalIndication.current,
                                onClick = { onSelectTab(tab) }
                            )
                            .padding(vertical = 4.dp, horizontal = 1.dp)
                            .testTag(tab.tag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(32.dp)
                                .graphicsLayer {
                                    val s = iconPopScaleState.value
                                    scaleX = s
                                    scaleY = s
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = iconTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                letterSpacing = (-0.15).sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = labelColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
