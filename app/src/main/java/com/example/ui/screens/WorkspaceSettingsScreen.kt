package com.example.ui.screens

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ads.AdsConsentUiState
import com.example.data.prefs.SwipeGestureAction
import com.example.data.prefs.WorkspaceLayoutMode
import com.example.data.prefs.WorkspacePreferences
import com.example.ui.components.AetherBrandBadge
import com.example.ui.components.AetherSwitch
import com.example.ui.components.ContentSurfaceCard
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.SecondaryOutlineButton
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.GlassIntensity
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.ThemeMode
import com.example.widget.AetherWidgetReceiver
import kotlin.math.roundToInt

@Composable
fun WorkspaceSettingsScreen(
    preferences: WorkspacePreferences,
    hasAllFilesPermission: Boolean,
    onPermissionRefresh: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentPreset: (AccentPreset) -> Unit,
    onSetGlassIntensity: (GlassIntensity) -> Unit,
    onSetLayoutMode: (WorkspaceLayoutMode) -> Unit,
    onSetShowHidden: (Boolean) -> Unit,
    onUpdateModules: (Boolean, Boolean, Boolean) -> Unit,
    onSetGestures: (SwipeGestureAction, SwipeGestureAction) -> Unit,
    onUpdateWidgetConfig: (String, String, Int, Boolean) -> Unit,
    onSetItemsPerPage: (Int) -> Unit = {},
    onOpenColorCustomizer: () -> Unit = {},
    onOpenMediaPicker: () -> Unit = {},
    onOpenMediaPickerGuide: () -> Unit = {},
    onOpenHelpCenter: () -> Unit = {},
    onReplayWelcomeTour: () -> Unit = {},
    onOpenLegalDialog: () -> Unit = {},
    adsConsentState: AdsConsentUiState = AdsConsentUiState(),
    onManageAdPrivacy: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val iconTint = LocalLiquidGlass.current.customIconTint ?: MaterialTheme.colorScheme.primary
    var widgetSource by remember(preferences.widgetFolderSource) { mutableStateOf(preferences.widgetFolderSource) }
    var widgetMime by remember(preferences.widgetMimeFilter) { mutableStateOf(preferences.widgetMimeFilter) }
    var widgetLimit by remember(preferences.widgetRecentLimit) { mutableFloatStateOf(preferences.widgetRecentLimit.toFloat()) }
    var widgetHealth by remember(preferences.widgetShowStorageHealth) { mutableStateOf(preferences.widgetShowStorageHealth) }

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

    val chipColors = FilterChipDefaults.filterChipColors(
        labelColor = MaterialTheme.colorScheme.onSurface,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        selectedContainerColor = MaterialTheme.colorScheme.primary
    )

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "settings_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AetherBrandBadge(size = 44.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Workspace Studio",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Appearance, frosted glass translucency, gestures, and widgets",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Storage Permissions Status Card
        item(key = "permissions_section") {
            ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = iconTint)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "All Files Access",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (hasAllFilesPermission) "Granted for full device scanning" else "Restricted to Workspace",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (!hasAllFilesPermission) {
                        PrimaryCtaButton(onClick = { requestAllFilesAccess() }) {
                            Text("Grant")
                        }
                    } else {
                        SecondaryOutlineButton(onClick = { requestAllFilesAccess() }) {
                            Text("Manage")
                        }
                    }
                }
            }
        }

        // System File & Media Picker Capability Card
        item(key = "media_picker_section") {
            ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = iconTint)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "System File & Media Picker",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Browse your AetherFiles folders inside other apps instead of the flat Photo Picker",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryOutlineButton(
                            onClick = onOpenMediaPickerGuide,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_media_picker_guide_btn")
                        ) {
                            Text("Picker Guide")
                        }
                        PrimaryCtaButton(
                            onClick = onOpenMediaPicker,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_media_picker_btn")
                        ) {
                            Text("Test Picker")
                        }
                    }
                }
            }
        }

        // Help Center, Tutorials & Welcome Rundown
        item(key = "help_tutorials_section") {
            ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = iconTint)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Help Center & Tutorials",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Vault encryption, encrypted sharing, LAN QR/Match Code, Cloud & DLNA guides",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryCtaButton(
                            onClick = onOpenHelpCenter,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_help_center_btn")
                        ) {
                            Text("Help Center")
                        }
                        SecondaryOutlineButton(
                            onClick = onReplayWelcomeTour,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_replay_tour_btn")
                        ) {
                            Text("Welcome Tour")
                        }
                    }
                }
            }
        }

        // Theme & Liquid Glass Aesthetics
        item(key = "theme_section") {
            ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Palette, contentDescription = null, tint = iconTint)
                        Spacer(Modifier.width(8.dp))
                        Text("Liquid Glass & Theme", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    }

                    Text("Appearance mode", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                colors = chipColors,
                                shape = RoundedCornerShape(24.dp),
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Text("Accent palette", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccentPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = preferences.accentPreset == preset,
                                onClick = { onSetAccentPreset(preset) },
                                colors = chipColors,
                                shape = RoundedCornerShape(24.dp),
                                label = { Text(preset.label) }
                            )
                        }
                    }

                    Text("Glass translucency", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassIntensity.entries.forEach { intensity ->
                            FilterChip(
                                selected = preferences.glassIntensity == intensity,
                                onClick = { onSetGlassIntensity(intensity) },
                                colors = chipColors,
                                shape = RoundedCornerShape(24.dp),
                                label = { Text(intensity.label) }
                            )
                        }
                    }

                    PrimaryCtaButton(
                        onClick = onOpenColorCustomizer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_color_customizer_btn")
                    ) {
                        Icon(Icons.Filled.Palette, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (preferences.hasCustomColors) "Customize Colors Live (Custom Active)"
                            else "Customize Colors Live"
                        )
                    }
                }
            }
        }

        // Modular Workspace Layout
        item(key = "workspace_layout_section") {
            ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ViewModule, contentDescription = null, tint = iconTint)
                        Spacer(Modifier.width(8.dp))
                        Text("Workspace Modules", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WorkspaceLayoutMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.layoutMode == mode,
                                onClick = { onSetLayoutMode(mode) },
                                colors = chipColors,
                                shape = RoundedCornerShape(24.dp),
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Text("Initial page size", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(25, 50, 100, 200, 500).forEach { count ->
                            FilterChip(
                                selected = preferences.itemsPerPage == count,
                                onClick = { onSetItemsPerPage(count) },
                                colors = chipColors,
                                shape = RoundedCornerShape(24.dp),
                                label = { Text("$count") },
                                modifier = Modifier.testTag("page_size_$count")
                            )
                        }
                    }

                    ToggleRow("Recent Files Carousel", preferences.showRecentModule) {
                        onUpdateModules(it, preferences.showFoldersModule, preferences.showStorageBanner)
                    }
                    ToggleRow("Custom Folders Module", preferences.showFoldersModule) {
                        onUpdateModules(preferences.showRecentModule, it, preferences.showStorageBanner)
                    }
                    ToggleRow("Storage Health Ribbon", preferences.showStorageBanner) {
                        onUpdateModules(preferences.showRecentModule, preferences.showFoldersModule, it)
                    }
                    ToggleRow("Include Hidden & Temp Files", preferences.showHiddenFiles) {
                        onSetShowHidden(it)
                    }
                }
            }
        }

        // Gesture Shortcuts
        item(key = "gestures_section") {
            ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Swipe, contentDescription = null, tint = iconTint)
                        Spacer(Modifier.width(8.dp))
                        Text("Custom Swipe Gestures", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Text("Swipe right action", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SwipeGestureAction.entries.forEach { action ->
                            FilterChip(
                                selected = preferences.rightSwipeAction == action,
                                onClick = { onSetGestures(action, preferences.leftSwipeAction) },
                                colors = chipColors,
                                shape = RoundedCornerShape(24.dp),
                                label = { Text(action.label) }
                            )
                        }
                    }
                    Text("Swipe left action", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SwipeGestureAction.entries.forEach { action ->
                            FilterChip(
                                selected = preferences.leftSwipeAction == action,
                                onClick = { onSetGestures(preferences.rightSwipeAction, action) },
                                colors = chipColors,
                                shape = RoundedCornerShape(24.dp),
                                label = { Text(action.label) }
                            )
                        }
                    }
                }
            }
        }

        // Home Screen Widget Studio
        item(key = "widget_studio_section") {
            ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Widgets, contentDescription = null, tint = iconTint)
                        Spacer(Modifier.width(8.dp))
                        Text("Home Screen Widget Studio", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    }

                    Text("Folder source", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("All Workspace", "Documents", "Media", "Encrypted Vault").forEach { src ->
                            FilterChip(
                                selected = widgetSource == src,
                                onClick = { widgetSource = src },
                                colors = chipColors,
                                shape = RoundedCornerShape(24.dp),
                                label = { Text(src) }
                            )
                        }
                    }

                    Text("MIME category filter", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("ALL", "DOCUMENTS", "IMAGES", "VIDEO", "AUDIO", "ARCHIVES").forEach { mime ->
                            FilterChip(
                                selected = widgetMime == mime,
                                onClick = { widgetMime = mime },
                                colors = chipColors,
                                shape = RoundedCornerShape(24.dp),
                                label = { Text(mime) }
                            )
                        }
                    }

                    Text(
                        text = "Recent items shown: ${widgetLimit.roundToInt()}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = widgetLimit,
                        onValueChange = { widgetLimit = it },
                        valueRange = 1f..6f,
                        steps = 4
                    )

                    ToggleRow("Show Storage Health Bar", widgetHealth) { widgetHealth = it }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryCtaButton(
                            onClick = {
                                onUpdateWidgetConfig(widgetSource, widgetMime, widgetLimit.roundToInt(), widgetHealth)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("apply_widget_btn")
                        ) {
                            Text("Apply & Sync")
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            SecondaryOutlineButton(
                                onClick = {
                                    val awm = AppWidgetManager.getInstance(context)
                                    val provider = ComponentName(context, AetherWidgetReceiver::class.java)
                                    if (awm.isRequestPinAppWidgetSupported) {
                                        awm.requestPinAppWidget(provider, null, null)
                                    }
                                }
                            ) {
                                Text("Pin Widget")
                            }
                        }
                    }
                }
            }
        }

        // Legal, EULA & Ad Consent (UMP)
        item(key = "privacy_consent_section") {
            ContentSurfaceCard(shape = RoundedCornerShape(28.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Gavel, contentDescription = null, tint = iconTint)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Legal, EULA & Ad Consent",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (adsConsentState.isUsingTestIds) {
                                    "${adsConsentState.consentStatusLabel} (Google test ad units)"
                                } else {
                                    adsConsentState.consentStatusLabel
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryOutlineButton(
                            onClick = onOpenLegalDialog,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_legal_terms_btn")
                        ) {
                            Text("EULA & Terms")
                        }
                        if (adsConsentState.isPrivacyOptionsRequired) {
                            SecondaryOutlineButton(
                                onClick = onManageAdPrivacy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("manage_ad_privacy_btn")
                            ) {
                                Text("Ad Consent")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        AetherSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
