package com.example.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.prefs.SwipeGestureAction
import com.example.data.prefs.WorkspaceLayoutMode
import com.example.data.prefs.WorkspacePreferences
import com.example.ui.components.GlassCard
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.GlassIntensity
import com.example.ui.theme.ThemeMode
import com.example.widget.AetherWidgetReceiver
import kotlin.math.roundToInt

@Composable
fun WorkspaceSettingsScreen(
    preferences: WorkspacePreferences,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentPreset: (AccentPreset) -> Unit,
    onSetGlassIntensity: (GlassIntensity) -> Unit,
    onSetLayoutMode: (WorkspaceLayoutMode) -> Unit,
    onSetShowHidden: (Boolean) -> Unit,
    onUpdateModules: (Boolean, Boolean, Boolean) -> Unit,
    onSetGestures: (SwipeGestureAction, SwipeGestureAction) -> Unit,
    onUpdateWidgetConfig: (String, String, Int, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var widgetSource by remember(preferences.widgetFolderSource) { mutableStateOf(preferences.widgetFolderSource) }
    var widgetMime by remember(preferences.widgetMimeFilter) { mutableStateOf(preferences.widgetMimeFilter) }
    var widgetLimit by remember(preferences.widgetRecentLimit) { mutableFloatStateOf(preferences.widgetRecentLimit.toFloat()) }
    var widgetHealth by remember(preferences.widgetShowStorageHealth) { mutableStateOf(preferences.widgetShowStorageHealth) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "settings_header") {
            Text(
                text = "Workspace & Personalization",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        // Liquid Glass Theme Engine
        item(key = "theme_section") {
            GlassCard(shape = RoundedCornerShape(22.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Liquid Glass & Theme", style = MaterialTheme.typography.titleMedium)
                    }

                    Text("Appearance Mode", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Text("Accent Palette", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccentPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = preferences.accentPreset == preset,
                                onClick = { onSetAccentPreset(preset) },
                                label = { Text(preset.label) }
                            )
                        }
                    }

                    Text("Glass Translucency", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassIntensity.entries.forEach { intensity ->
                            FilterChip(
                                selected = preferences.glassIntensity == intensity,
                                onClick = { onSetGlassIntensity(intensity) },
                                label = { Text(intensity.label) }
                            )
                        }
                    }
                }
            }
        }

        // Modular Workspace Layout
        item(key = "workspace_layout_section") {
            GlassCard(shape = RoundedCornerShape(22.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ViewModule, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(8.dp))
                        Text("Workspace Modules", style = MaterialTheme.typography.titleMedium)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WorkspaceLayoutMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.layoutMode == mode,
                                onClick = { onSetLayoutMode(mode) },
                                label = { Text(mode.label) }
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
            GlassCard(shape = RoundedCornerShape(22.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Swipe, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.width(8.dp))
                        Text("Custom Swipe Gestures", style = MaterialTheme.typography.titleMedium)
                    }
                    Text("Swipe Right Action", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SwipeGestureAction.entries.forEach { action ->
                            FilterChip(
                                selected = preferences.rightSwipeAction == action,
                                onClick = { onSetGestures(action, preferences.leftSwipeAction) },
                                label = { Text(action.label) }
                            )
                        }
                    }
                    Text("Swipe Left Action", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SwipeGestureAction.entries.forEach { action ->
                            FilterChip(
                                selected = preferences.leftSwipeAction == action,
                                onClick = { onSetGestures(preferences.rightSwipeAction, action) },
                                label = { Text(action.label) }
                            )
                        }
                    }
                }
            }
        }

        // Home Screen Widget Studio
        item(key = "widget_studio_section") {
            GlassCard(shape = RoundedCornerShape(22.dp), elevated = true) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Widgets, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Home Screen Widget Studio", style = MaterialTheme.typography.titleMedium)
                    }

                    Text("Folder Source", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("All Workspace", "Documents", "Media", "Encrypted Vault").forEach { src ->
                            FilterChip(
                                selected = widgetSource == src,
                                onClick = { widgetSource = src },
                                label = { Text(src) }
                            )
                        }
                    }

                    Text("MIME Category Filter", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("ALL", "DOCUMENTS", "IMAGES", "VIDEO", "AUDIO", "ARCHIVES").forEach { mime ->
                            FilterChip(
                                selected = widgetMime == mime,
                                onClick = { widgetMime = mime },
                                label = { Text(mime) }
                            )
                        }
                    }

                    Text("Recent Items Shown: ${widgetLimit.roundToInt()}", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = widgetLimit,
                        onValueChange = { widgetLimit = it },
                        valueRange = 1f..6f,
                        steps = 4
                    )

                    ToggleRow("Show Storage Health Bar", widgetHealth) { widgetHealth = it }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onUpdateWidgetConfig(widgetSource, widgetMime, widgetLimit.roundToInt(), widgetHealth)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("apply_widget_btn")
                        ) {
                            Text("Apply & Sync Widget")
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            OutlinedButton(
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
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
