package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.example.data.db.CustomFolderEntity
import com.example.data.db.CustomFolderWithCount
import com.example.data.prefs.WorkspacePreferences
import com.example.data.repo.BrowserNode
import com.example.data.repo.IoBenchmarkResult
import com.example.data.repo.StorageHealthSummary
import com.example.network.CloudProvider
import com.example.ui.BrowseCrumb
import com.example.ui.StorageSource
import com.example.ui.components.CrystalAccordionSection
import com.example.ui.components.DashboardLoadingSkeleton
import com.example.ui.components.HomeLoadingSkeleton
import com.example.ui.lumo.CrystalLumoTheme
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FilesDashboardScreen
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.AetherFilesTheme
import com.example.ui.theme.CatArchives
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocuments
import com.example.ui.theme.CatImages
import com.example.ui.theme.CatOther
import com.example.ui.theme.CatVault
import com.example.ui.theme.CatVideo
import com.example.ui.theme.CrystalAccessibility
import com.example.ui.theme.CrystalFrostWhite
import com.example.ui.theme.CrystalInk
import com.example.ui.theme.CrystalInkMuted
import com.example.ui.theme.CrystalTeal
import com.example.ui.theme.CustomThemeOverrides
import com.example.ui.theme.GlassIntensity
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SkyMist
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.resolvePresetVisualPalette
import com.example.ui.theme.wcagContrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class FolderNavigationAndTokensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun tokenContrastAndSurfaceSeparationMeetWcagRequirements() {
        val minContrast = CrystalAccessibility.MinTextContrastRatio
        assertTrue(wcagContrastRatio(CrystalInk, SkyMist) >= minContrast)
        assertTrue(wcagContrastRatio(CrystalInkMuted, CrystalFrostWhite) >= minContrast)
        assertTrue(wcagContrastRatio(CrystalTeal, CrystalFrostWhite) >= minContrast)
        assertTrue(wcagContrastRatio(StatusSuccess, CrystalFrostWhite) >= minContrast)
        assertTrue(wcagContrastRatio(StatusWarning, CrystalFrostWhite) >= minContrast)
        assertTrue(wcagContrastRatio(StatusError, CrystalFrostWhite) >= minContrast)

        listOf(
            CatDocuments,
            CatImages,
            CatVideo,
            CatAudio,
            CatArchives,
            CatVault,
            CatOther
        ).forEach { catColor ->
            assertTrue(wcagContrastRatio(catColor, PureWhite) >= minContrast)
        }

        var checkedSurfaceSeparation = false
        composeRule.setContent {
            AetherFilesTheme(themeMode = ThemeMode.LIGHT) {
                val glass = LocalLiquidGlass.current
                assertTrue(glass.dataSurface.alpha >= glass.glassSurface.alpha)
                assertTrue(glass.dataBorder.alpha <= glass.glassBorder.alpha)
                checkedSurfaceSeparation = true
            }
        }
        composeRule.waitForIdle()
        assertTrue(checkedSurfaceSeparation)
    }

    @Test
    fun allAccentPresetsHaveDistinctCausticsContrastAndCalibratedGlassOptics() {
        assertTrue(GlassIntensity.CRYSTAL.fillAlpha < GlassIntensity.SUBTLE.fillAlpha)
        assertTrue(GlassIntensity.SUBTLE.fillAlpha < GlassIntensity.FROSTED.fillAlpha)
        assertTrue(GlassIntensity.FROSTED.blurRadius > GlassIntensity.CRYSTAL.blurRadius)
        assertTrue(GlassIntensity.CRYSTAL.blurRadius > GlassIntensity.SUBTLE.blurRadius)
        assertTrue(GlassIntensity.CRYSTAL.refractionStrength > GlassIntensity.FROSTED.refractionStrength)
        assertTrue(GlassIntensity.FROSTED.noiseFactor > GlassIntensity.CRYSTAL.noiseFactor)

        val minContrast = CrystalAccessibility.MinTextContrastRatio
        listOf(false, true).forEach { isDark ->
            val signatures = AccentPreset.entries.map { preset ->
                val palette = resolvePresetVisualPalette(preset, darkTheme = isDark)
                assertEquals(isDark, palette.isDark)
                assertTrue(
                    "Low onBackground contrast for $preset (dark=$isDark)",
                    wcagContrastRatio(palette.onBackground, palette.canvasTop) >= minContrast
                )
                assertTrue(
                    "Low onSurface contrast for $preset (dark=$isDark)",
                    wcagContrastRatio(palette.onSurface, palette.surfaceBase) >= minContrast
                )
                assertTrue(
                    "Low onSurfaceVariant contrast for $preset (dark=$isDark)",
                    wcagContrastRatio(palette.onSurfaceVariant, palette.surfaceBase) >= minContrast
                )
                Triple(palette.canvasTop, palette.primary, palette.causticPrimary)
            }
            assertEquals(AccentPreset.entries.size, signatures.toSet().size)
        }
    }

    @Test
    fun lumoCrystalBridgeMatchesMaterialThemeAndCustomOverrides() {
        val customPrimary = Color(0xFF1D4ED8)
        val customBg = Color(0xFF0F172A)
        val customText = Color(0xFFF8FAFC)
        var verifiedDarkBridge = false

        composeRule.setContent {
            AetherFilesTheme(
                themeMode = ThemeMode.DARK,
                customOverrides = CustomThemeOverrides(
                    backgroundColor = customBg,
                    primaryColor = customPrimary,
                    textColor = customText
                )
            ) {
                val lumoColors = CrystalLumoTheme.colors
                val materialScheme = MaterialTheme.colorScheme
                assertEquals(materialScheme.primary, lumoColors.primary)
                assertEquals(materialScheme.background, lumoColors.background)
                assertEquals(materialScheme.onSurface, lumoColors.text)
                assertEquals(customPrimary, lumoColors.primary)
                assertEquals(customBg, lumoColors.background)
                assertEquals(customText, lumoColors.text)
                verifiedDarkBridge = true
            }
        }
        composeRule.waitForIdle()
        assertTrue(verifiedDarkBridge)
    }

    @Test
    fun openingFolderResetsScrollToTopAndPreservesCollapsedUpperDrawer() {
        val folderANodes = (0..29).map { idx ->
            val formatted = idx.toString().padStart(2, '0')
            BrowserNode(
                id = "node_a_$formatted",
                name = if (idx == 20) "FolderB" else "Node_A_$formatted",
                isDirectory = idx == 20,
                sizeBytes = if (idx == 20) 0L else 1024L,
                lastModified = 1_700_000_000_000L,
                mimeType = if (idx == 20) "inode/directory" else "text/plain",
                childCount = if (idx == 20) 30 else 0,
                localPath = "/tmp/folderA/$formatted"
            )
        }
        val folderBNodes = (0..29).map { idx ->
            val formatted = idx.toString().padStart(2, '0')
            BrowserNode(
                id = "node_b_$formatted",
                name = "Node_B_$formatted",
                isDirectory = false,
                sizeBytes = 2048L,
                lastModified = 1_700_000_000_000L,
                mimeType = "text/plain",
                localPath = "/tmp/folderA/FolderB/$formatted"
            )
        }

        var currentTrail by mutableStateOf(
            listOf(BrowseCrumb(idOrPath = "/tmp/folderA", label = "FolderA", isSafUri = false))
        )
        var currentNodes by mutableStateOf(folderANodes)

        composeRule.setContent {
            AetherFilesTheme(themeMode = ThemeMode.LIGHT) {
                FilesDashboardScreen(
                    files = emptyList(),
                    recentFiles = emptyList(),
                    tags = emptyList(),
                    customFolders = emptyList(),
                    activeCustomFolderId = null,
                    activeSource = StorageSource.InternalStorage,
                    mountedRoots = emptyList(),
                    cloudConnections = emptyList(),
                    browseTrail = currentTrail,
                    browserNodes = currentNodes,
                    isDirectoryLoading = false,
                    existingDeviceFolders = emptyList(),
                    activeRemoteConn = null,
                    remoteEntries = emptyList(),
                    isRemoteLoading = false,
                    selectedUris = emptySet(),
                    searchQuery = "",
                    selectedCategory = null,
                    selectedTagId = null,
                    preferences = WorkspacePreferences(),
                    storageHealth = null,
                    hasAllFilesPermission = true,
                    onPermissionRefresh = {},
                    onDismissPermissionRundown = {},
                    onSelectSource = {},
                    onNavigateIntoFolder = { node ->
                        if (node.name == "FolderB") {
                            currentTrail = currentTrail + BrowseCrumb("/tmp/folderA/FolderB", "FolderB", false)
                            currentNodes = folderBNodes
                        }
                    },
                    onNavigateToCrumb = {},
                    onNavigateUp = { false },
                    onSearchChange = {},
                    onSelectCategory = {},
                    onSelectTag = {},
                    onOpenCustomFolder = {},
                    onToggleLayoutMode = {},
                    onRescan = {},
                    onFileTap = { _, _ -> },
                    onFileLongPress = {},
                    onToggleStar = {},
                    onEncryptFile = {},
                    onImportMediaUri = {},
                    onImportDocumentUri = {},
                    onExploreSafUri = {},
                    onCreateDirectory = {},
                    onCreateDocument = { _, _ -> },
                    onCreateCustomFolder = { _, _, _ -> },
                    onLinkSafCustomFolder = {},
                    onCreateTag = { _, _ -> },
                    onAssignTagToFile = { _, _, _ -> },
                    onDownloadRemoteEntry = {},
                    onSelectAll = {},
                    onClearSelection = {},
                    onBatchTag = {},
                    onBatchAddToFolder = {},
                    onBatchZip = { _, _ -> },
                    onBatchEncrypt = {},
                    onBatchDelete = {}
                )
            }
        }

        // Scroll deeply down FolderA so the upper drawer collapses into compact header search button
        composeRule.onNodeWithTag("directory_browser_list").performTouchInput {
            swipeUp()
            swipeUp()
            swipeUp()
            swipeUp()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("header_search_btn").assertIsDisplayed()

        // Open FolderB (either by tapping FolderB or triggering navigation state update)
        composeRule.runOnUiThread {
            currentTrail = currentTrail + BrowseCrumb("/tmp/folderA/FolderB", "FolderB", false)
            currentNodes = folderBNodes
        }
        composeRule.waitForIdle()

        // FolderB MUST start cleanly at item 0 and preserve collapsed upper-drawer state
        composeRule.onNodeWithTag("file_row_Node_B_00").assertIsDisplayed()
        composeRule.onNodeWithText("Node_B_00").assertIsDisplayed()
        composeRule.onNodeWithTag("header_search_btn").assertIsDisplayed()
    }

    @Test
    fun liquidBottomNavDisplaysFullLabelsAndAccordionToggles() {
        composeRule.setContent {
            AetherFilesTheme(themeMode = ThemeMode.LIGHT) {
                var selectedIdx by remember { mutableStateOf(0) }
                var expanded by remember { mutableStateOf(false) }
                Column(modifier = Modifier.fillMaxSize()) {
                    CrystalAccordionSection(
                        title = "Diagnostics",
                        badgeText = "3 checks",
                        expanded = expanded,
                        onToggle = { expanded = !expanded },
                        headerTag = "test_accordion_header"
                    ) {
                        Text("Expanded diagnostics")
                    }
                    CrystalLiquidBottomNav(
                        tabs = TopTabs,
                        selectedIndex = selectedIdx,
                        onSelectTab = { tab -> selectedIdx = TopTabs.indexOf(tab) }
                    )
                }
            }
        }

        composeRule.onNodeWithText("Dashboard").assertIsDisplayed()
        composeRule.onNodeWithText("Connect").assertIsDisplayed()
        composeRule.onNodeWithText("Files").assertIsDisplayed()
        composeRule.onNodeWithText("Vault").assertIsDisplayed()
        composeRule.onNodeWithText("Studio").assertIsDisplayed()

        composeRule.onNodeWithText("Expanded diagnostics").assertDoesNotExist()
        composeRule.onNodeWithTag("test_accordion_header").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Expanded diagnostics").assertIsDisplayed()

        composeRule.onNodeWithText("Studio").performClick()
        composeRule.mainClock.advanceTimeBy(180)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Files").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.waitForIdle()
    }

    @Test
    fun loadingSkeletonsRenderWithComposeShimmerTags() {
        composeRule.setContent {
            AetherFilesTheme(themeMode = ThemeMode.LIGHT) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    HomeLoadingSkeleton()
                    DashboardLoadingSkeleton()
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_loading_skeleton")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_loading_skeleton")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun customFoldersModuleRendersReorderablePinsRow() {
        val sampleFolders = listOf(
            CustomFolderWithCount(
                folder = CustomFolderEntity(id = 11L, name = "Receipts", iconKey = "folder", colorHex = 0xFF38BDF8),
                itemCount = 4
            ),
            CustomFolderWithCount(
                folder = CustomFolderEntity(id = 22L, name = "Designs", iconKey = "folder", colorHex = 0xFFA78BFA),
                itemCount = 9
            )
        )

        composeRule.setContent {
            AetherFilesTheme(themeMode = ThemeMode.LIGHT) {
                FilesDashboardScreen(
                    files = emptyList(),
                    recentFiles = emptyList(),
                    tags = emptyList(),
                    customFolders = sampleFolders,
                    activeCustomFolderId = null,
                    activeSource = StorageSource.AllIndexed,
                    mountedRoots = emptyList(),
                    cloudConnections = emptyList(),
                    browseTrail = emptyList(),
                    browserNodes = emptyList(),
                    isDirectoryLoading = false,
                    existingDeviceFolders = emptyList(),
                    activeRemoteConn = null,
                    remoteEntries = emptyList(),
                    isRemoteLoading = false,
                    selectedUris = emptySet(),
                    searchQuery = "",
                    selectedCategory = null,
                    selectedTagId = null,
                    preferences = WorkspacePreferences(showStorageBanner = false, showRecentModule = false),
                    storageHealth = null,
                    hasAllFilesPermission = true,
                    onPermissionRefresh = {},
                    onDismissPermissionRundown = {},
                    onSelectSource = {},
                    onNavigateIntoFolder = {},
                    onNavigateToCrumb = {},
                    onNavigateUp = { false },
                    onSearchChange = {},
                    onSelectCategory = {},
                    onSelectTag = {},
                    onOpenCustomFolder = {},
                    onToggleLayoutMode = {},
                    onRescan = {},
                    onFileTap = { _, _ -> },
                    onFileLongPress = {},
                    onToggleStar = {},
                    onEncryptFile = {},
                    onImportMediaUri = {},
                    onImportDocumentUri = {},
                    onExploreSafUri = {},
                    onCreateDirectory = {},
                    onCreateDocument = { _, _ -> },
                    onCreateCustomFolder = { _, _, _ -> },
                    onLinkSafCustomFolder = {},
                    onCreateTag = { _, _ -> },
                    onAssignTagToFile = { _, _, _ -> },
                    onDownloadRemoteEntry = {},
                    onSelectAll = {},
                    onClearSelection = {},
                    onBatchTag = {},
                    onBatchAddToFolder = {},
                    onBatchZip = { _, _ -> },
                    onBatchEncrypt = {},
                    onBatchDelete = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("custom_folders_reorder_row").assertIsDisplayed()
        composeRule.onNodeWithTag("custom_folder_pin_11").assertIsDisplayed()
        composeRule.onNodeWithTag("custom_folder_pin_22").assertIsDisplayed()
    }

    @Test
    fun dashboardScreenRendersVicoIoTelemetryChartWhenExpanded() {
        val health = StorageHealthSummary(
            totalDeviceBytes = 128_000_000_000L,
            availableDeviceBytes = 48_000_000_000L,
            usedDeviceBytes = 80_000_000_000L,
            usedPercent = 62,
            workspaceBytes = 256_000_000L,
            vaultBytes = 12_000_000L,
            duplicateReclaimableBytes = 0L,
            duplicateGroupCount = 0,
            healthStatus = "Optimal",
            categoryStats = emptyList(),
            volumes = emptyList()
        )
        val ioHistory = listOf(
            IoBenchmarkResult(timestamp = 1000L, writeSpeedMbPs = 180f, readSpeedMbPs = 420f, randomAccessLatencyMs = 0.16f),
            IoBenchmarkResult(timestamp = 2000L, writeSpeedMbPs = 210f, readSpeedMbPs = 460f, randomAccessLatencyMs = 0.14f)
        )

        composeRule.setContent {
            AetherFilesTheme(themeMode = ThemeMode.LIGHT) {
                DashboardScreen(
                    health = health,
                    ioHistory = ioHistory,
                    isBenchmarkRunning = false,
                    fragmentation = null,
                    duplicates = emptyList(),
                    onRunBenchmark = {},
                    onDeduplicateGroup = {},
                    onExploreVolume = {},
                    onExploreSafUri = {},
                    onUnmountExternalTree = {},
                    modifier = Modifier.testTag("dashboard_lazy_list")
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_lazy_list").performScrollToNode(hasTestTag("vico_io_telemetry_chart"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vico_io_telemetry_chart").assertIsDisplayed()
    }

    @Test
    fun remoteProvidersAreRestrictedToSftpAndWebdavOnly() {
        assertEquals(
            setOf(CloudProvider.SFTP, CloudProvider.WEBDAV),
            CloudProvider.entries.toSet()
        )
    }
}
