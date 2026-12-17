package com.example.widget

import android.app.usage.StorageStatsManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.unit.ColorProvider
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.MainActivity
import com.example.data.db.AetherDatabase
import com.example.data.db.IndexedFileEntity
import com.example.data.prefs.WorkspacePreferences
import com.example.data.prefs.WorkspacePreferencesRepository
import com.example.data.repo.FileRepository
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

val WidgetExtraTabKey = ActionParameters.Key<String>("extra_tab")
val WidgetExtraFileUriKey = ActionParameters.Key<String>("extra_file_uri")
val WidgetExtraActionKey = ActionParameters.Key<String>("extra_action")
val WidgetSelectedFileUriKey = ActionParameters.Key<String>("widget_selected_file_uri")

object WidgetPrefsKeys {
    val SELECTED_FILE_URI = stringPreferencesKey("selected_file_uri")
    val CONFIRM_DELETE_URI = stringPreferencesKey("confirm_delete_uri")
    val STATUS_MESSAGE = stringPreferencesKey("status_message")
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                remove(WidgetPrefsKeys.STATUS_MESSAGE)
                remove(WidgetPrefsKeys.CONFIRM_DELETE_URI)
            }
        }
        AetherWidget().update(context, glanceId)
    }
}

class SelectWidgetFileAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val uri = parameters[WidgetSelectedFileUriKey] ?: return
        withContext(Dispatchers.IO) {
            runCatching {
                AetherDatabase.getInstance(context).aetherDao().touchLastAccessed(uri)
            }
        }
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                this[WidgetPrefsKeys.SELECTED_FILE_URI] = uri
                remove(WidgetPrefsKeys.CONFIRM_DELETE_URI)
                remove(WidgetPrefsKeys.STATUS_MESSAGE)
            }
        }
        AetherWidget().update(context, glanceId)
    }
}

class CloseWidgetFileDetailsAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                remove(WidgetPrefsKeys.SELECTED_FILE_URI)
                remove(WidgetPrefsKeys.CONFIRM_DELETE_URI)
                remove(WidgetPrefsKeys.STATUS_MESSAGE)
            }
        }
        AetherWidget().update(context, glanceId)
    }
}

class ToggleWidgetDeleteConfirmAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val uri = parameters[WidgetSelectedFileUriKey]
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                if (uri.isNullOrBlank() || prefs[WidgetPrefsKeys.CONFIRM_DELETE_URI] == uri) {
                    remove(WidgetPrefsKeys.CONFIRM_DELETE_URI)
                } else {
                    this[WidgetPrefsKeys.CONFIRM_DELETE_URI] = uri
                }
                remove(WidgetPrefsKeys.STATUS_MESSAGE)
            }
        }
        AetherWidget().update(context, glanceId)
    }
}

class ConfirmDeleteWidgetFileAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val uri = parameters[WidgetSelectedFileUriKey] ?: return
        val deletedCount = withContext(Dispatchers.IO) {
            val dao = AetherDatabase.getInstance(context).aetherDao()
            FileRepository(context.applicationContext, dao).deleteFiles(listOf(uri))
        }
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                remove(WidgetPrefsKeys.CONFIRM_DELETE_URI)
                if (deletedCount > 0) {
                    remove(WidgetPrefsKeys.SELECTED_FILE_URI)
                    this[WidgetPrefsKeys.STATUS_MESSAGE] = "Deleted from workspace"
                } else {
                    this[WidgetPrefsKeys.STATUS_MESSAGE] = "Grant All Files Access in app to delete"
                }
            }
        }
        AetherWidget().updateAll(context)
    }
}

class EncryptWidgetFileAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val uri = parameters[WidgetSelectedFileUriKey] ?: return
        val workspacePrefs = WorkspacePreferencesRepository(context.applicationContext).preferences.first()
        if (workspacePrefs.isVaultAuthRequired) {
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    this[WidgetPrefsKeys.STATUS_MESSAGE] = "Open app to verify Vault PIN"
                }
            }
            AetherWidget().update(context, glanceId)
            return
        }
        val encryptedCount = withContext(Dispatchers.IO) {
            val dao = AetherDatabase.getInstance(context).aetherDao()
            FileRepository(context.applicationContext, dao).encryptFilesToVault(
                uris = listOf(uri),
                deleteOriginal = true,
                vaultScopeId = "vault",
                vaultDek = null
            )
        }
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                remove(WidgetPrefsKeys.CONFIRM_DELETE_URI)
                if (encryptedCount > 0) {
                    remove(WidgetPrefsKeys.SELECTED_FILE_URI)
                    this[WidgetPrefsKeys.STATUS_MESSAGE] = "Moved to Encrypted Vault"
                } else {
                    this[WidgetPrefsKeys.STATUS_MESSAGE] = "Unable to encrypt original file"
                }
            }
        }
        AetherWidget().updateAll(context)
    }
}

class AetherWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AetherWidget()
}

/**
 * Adaptive, theme-reactive Expressive Crystal home-screen widget built with Jetpack Glance.
 *
 * Mirrors the active app theme, accent preset, glass intensity, and 6-slot custom overrides,
 * displays a live storage gauge & recent workspace files, and opens an inline mini file details
 * card directly on the widget with preview artwork and Open, Rename, Share, Encrypt/Decrypt,
 * and two-tap Delete actions adapted across Compact, Medium, and Expanded widget sizes.
 */
class AetherWidget : GlanceAppWidget() {

    companion object {
        val COMPACT_SIZE = DpSize(180.dp, 110.dp)
        val MEDIUM_SIZE = DpSize(260.dp, 180.dp)
        val EXPANDED_SIZE = DpSize(320.dp, 260.dp)

        fun filterRecentFiles(
            allFiles: List<IndexedFileEntity>,
            prefs: WorkspacePreferences
        ): List<IndexedFileEntity> {
            return allFiles
                .filter { item ->
                    val matchesMime = prefs.widgetMimeFilter == "ALL" ||
                        item.category.equals(prefs.widgetMimeFilter, ignoreCase = true)
                    val matchesSource = prefs.widgetFolderSource == "All Workspace" ||
                        item.parentPath.contains(prefs.widgetFolderSource, ignoreCase = true) ||
                        (prefs.widgetFolderSource == "Encrypted Vault" && item.isEncrypted)
                    matchesMime && matchesSource
                }
                .sortedByDescending { it.lastAccessedAt }
                .take(prefs.widgetRecentLimit)
        }
    }

    override val stateDefinition = PreferencesGlanceStateDefinition

    override val sizeMode = SizeMode.Responsive(
        setOf(COMPACT_SIZE, MEDIUM_SIZE, EXPANDED_SIZE)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext
        val prefs = WorkspacePreferencesRepository(appContext).preferences.first()
        val dao = AetherDatabase.getInstance(appContext).aetherDao()
        val widgetPrefs: Preferences = runCatching {
            getAppWidgetState(appContext, PreferencesGlanceStateDefinition, id)
        }.getOrElse { androidx.datastore.preferences.core.emptyPreferences() }

        val selectedUri = widgetPrefs[WidgetPrefsKeys.SELECTED_FILE_URI]?.takeIf { it.isNotBlank() }
        val confirmDeleteUri = widgetPrefs[WidgetPrefsKeys.CONFIRM_DELETE_URI]
        val statusMessage = widgetPrefs[WidgetPrefsKeys.STATUS_MESSAGE]

        val allFiles = withContext(Dispatchers.IO) { dao.getAllVisibleFilesSnapshot() }
        val filteredFiles = filterRecentFiles(allFiles, prefs)

        val selectedFile = if (selectedUri != null) {
            allFiles.firstOrNull { it.uriString == selectedUri }
                ?: withContext(Dispatchers.IO) { dao.getFileByUri(selectedUri) }
        } else null

        val palette = resolveWidgetCrystalPalette(
            prefs = prefs,
            systemDark = isWidgetSystemDark(appContext),
            reducedTransparency = isWidgetReducedTransparency(appContext)
        )

        val (totalBytes, availBytes) = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val stats = appContext.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
                    stats.getTotalBytes(StorageManager.UUID_DEFAULT) to stats.getFreeBytes(StorageManager.UUID_DEFAULT)
                } else {
                    val stat = StatFs(Environment.getDataDirectory().path)
                    stat.totalBytes to stat.availableBytes
                }
            }.getOrElse {
                val stat = StatFs(Environment.getDataDirectory().path)
                stat.totalBytes to stat.availableBytes
            }
        }
        val usedRatio = if (totalBytes > 0) ((totalBytes - availBytes).toFloat() / totalBytes).coerceIn(0f, 1f) else 0f

        // Pre-render bounded bitmaps off the main thread before provideContent
        val backdropBitmap = withContext(Dispatchers.Default) {
            WidgetBitmapRenderer.renderCrystalBackdropBitmap(palette)
        }
        val meterBitmap = if (selectedFile == null && prefs.widgetShowStorageHealth) {
            withContext(Dispatchers.Default) {
                WidgetBitmapRenderer.renderStorageMeterBitmap(usedRatio, palette)
            }
        } else null
        val previewBitmap = if (selectedFile != null) {
            WidgetBitmapRenderer.decodeWidgetPreviewBitmap(appContext, selectedFile, palette, sizePx = 144)
        } else null

        provideContent {
            val widgetSize = LocalSize.current
            WidgetShell(
                widgetSize = widgetSize,
                prefs = prefs,
                palette = palette,
                backdropBitmap = backdropBitmap,
                meterBitmap = meterBitmap,
                files = filteredFiles,
                selectedFile = selectedFile,
                previewBitmap = previewBitmap,
                confirmDeleteUri = confirmDeleteUri,
                statusMessage = statusMessage,
                availText = formatBytes(availBytes),
                usedPercent = (usedRatio * 100).toInt()
            )
        }
    }

    @Composable
    private fun WidgetShell(
        widgetSize: DpSize,
        prefs: WorkspacePreferences,
        palette: WidgetCrystalPalette,
        backdropBitmap: Bitmap,
        meterBitmap: Bitmap?,
        files: List<IndexedFileEntity>,
        selectedFile: IndexedFileEntity?,
        previewBitmap: Bitmap?,
        confirmDeleteUri: String?,
        statusMessage: String?,
        availText: String,
        usedPercent: Int
    ) {
        val isCompact = widgetSize.height < 165.dp || widgetSize.width < 235.dp
        val isExpanded = widgetSize.height >= 245.dp && widgetSize.width >= 290.dp
        val outerPad = if (isCompact) 10.dp else 14.dp

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(24.dp)
        ) {
            Image(
                provider = ImageProvider(backdropBitmap),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxSize().cornerRadius(24.dp)
            )

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding(outerPad)
            ) {
                if (selectedFile != null && previewBitmap != null) {
                    MiniFileDetailsCard(
                        file = selectedFile,
                        previewBitmap = previewBitmap,
                        palette = palette,
                        requiresVaultAuth = prefs.isVaultAuthRequired,
                        isConfirmingDelete = confirmDeleteUri == selectedFile.uriString,
                        statusMessage = statusMessage,
                        isCompact = isCompact,
                        isExpanded = isExpanded
                    )
                } else {
                    RecentWorkspaceBody(
                        prefs = prefs,
                        palette = palette,
                        meterBitmap = meterBitmap,
                        files = files,
                        statusMessage = statusMessage,
                        availText = availText,
                        usedPercent = usedPercent,
                        isCompact = isCompact,
                        isExpanded = isExpanded
                    )
                }
            }
        }
    }

    @Composable
    private fun ColumnScope.RecentWorkspaceBody(
        prefs: WorkspacePreferences,
        palette: WidgetCrystalPalette,
        meterBitmap: Bitmap?,
        files: List<IndexedFileEntity>,
        statusMessage: String?,
        availText: String,
        usedPercent: Int,
        isCompact: Boolean,
        isExpanded: Boolean
    ) {
        val primaryColor = ColorProvider(palette.primary)
        val onSurface = ColorProvider(palette.onSurface)
        val onSurfaceVar = ColorProvider(palette.onSurfaceVariant)
        val pillBg = ColorProvider(palette.pillSurface)
        val cardElevated = ColorProvider(palette.cardElevated)
        val primaryContainer = ColorProvider(palette.primaryContainer)
        val onPrimaryContainer = ColorProvider(palette.onPrimaryContainer)

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity<MainActivity>())
            ) {
                Text(
                    text = "AetherFiles",
                    style = TextStyle(
                        color = primaryColor,
                        fontSize = if (isCompact) 14.sp else 16.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                if (!isCompact) {
                    Text(
                        text = "${prefs.widgetFolderSource} • ${prefs.widgetMimeFilter}",
                        style = TextStyle(color = onSurfaceVar, fontSize = 11.sp),
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = GlanceModifier
                    .background(primaryContainer)
                    .cornerRadius(999.dp)
                    .clickable(actionRunCallback<RefreshWidgetAction>())
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "Sync",
                    style = TextStyle(
                        color = onPrimaryContainer,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            if (!isCompact) {
                Spacer(modifier = GlanceModifier.width(6.dp))
                Box(
                    modifier = GlanceModifier
                        .background(pillBg)
                        .cornerRadius(999.dp)
                        .clickable(actionStartActivity<MainActivity>())
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Open",
                        style = TextStyle(
                            color = onSurface,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(primaryContainer)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = statusMessage,
                    style = TextStyle(
                        color = onPrimaryContainer,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }
        }

        if (prefs.widgetShowStorageHealth && meterBitmap != null) {
            Spacer(modifier = GlanceModifier.height(if (isCompact) 6.dp else 8.dp))
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(cardElevated)
                    .cornerRadius(14.dp)
                    .clickable(
                        actionStartActivity<MainActivity>(
                            actionParametersOf(WidgetExtraTabKey to "health")
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = if (isCompact) 5.dp else 7.dp)
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Storage $usedPercent% used",
                        style = TextStyle(
                            color = onSurface,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        modifier = GlanceModifier.defaultWeight(),
                        maxLines = 1
                    )
                    Text(
                        text = "$availText free",
                        style = TextStyle(
                            color = primaryColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
                if (!isCompact) {
                    Spacer(modifier = GlanceModifier.height(5.dp))
                    Image(
                        provider = ImageProvider(meterBitmap),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier.fillMaxWidth().height(6.dp).cornerRadius(999.dp)
                    )
                }
            }
        }

        Spacer(modifier = GlanceModifier.height(if (isCompact) 6.dp else 8.dp))

        val maxVisibleRows = when {
            isCompact -> 2
            isExpanded -> prefs.widgetRecentLimit.coerceIn(1, 6)
            else -> prefs.widgetRecentLimit.coerceIn(1, 4)
        }
        val displayFiles = files.take(maxVisibleRows)

        if (displayFiles.isEmpty()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .background(cardElevated)
                    .cornerRadius(16.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Tap to explore AetherFiles",
                    style = TextStyle(color = onSurfaceVar, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                )
            }
        } else {
            Column(
                modifier = GlanceModifier.fillMaxWidth().defaultWeight()
            ) {
                displayFiles.forEachIndexed { idx, file ->
                    if (idx > 0) Spacer(modifier = GlanceModifier.height(if (isCompact) 4.dp else 5.dp))
                    val badgeColor = WidgetBitmapRenderer.categoryAccentColor(file)
                    val badgeLabel = WidgetBitmapRenderer.categoryShortBadge(file)
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .background(cardElevated)
                            .cornerRadius(14.dp)
                            .clickable(
                                actionRunCallback<SelectWidgetFileAction>(
                                    actionParametersOf(WidgetSelectedFileUriKey to file.uriString)
                                )
                            )
                            .padding(horizontal = 10.dp, vertical = if (isCompact) 5.dp else 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .background(ColorProvider(badgeColor.copy(alpha = if (palette.isDark) 0.30f else 0.16f)))
                                .cornerRadius(8.dp)
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = badgeLabel,
                                style = TextStyle(
                                    color = ColorProvider(if (palette.isDark) palette.onSurface else badgeColor),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(
                                text = file.displayName,
                                style = TextStyle(
                                    color = onSurface,
                                    fontSize = if (isCompact) 11.sp else 12.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                            if (isExpanded) {
                                Text(
                                    text = "${file.parentPath} • ${formatTimestamp(file.lastModified)}",
                                    style = TextStyle(color = onSurfaceVar, fontSize = 10.sp),
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = formatBytes(file.sizeBytes),
                            style = TextStyle(color = onSurfaceVar, fontSize = 10.sp),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun ColumnScope.MiniFileDetailsCard(
        file: IndexedFileEntity,
        previewBitmap: Bitmap,
        palette: WidgetCrystalPalette,
        requiresVaultAuth: Boolean,
        isConfirmingDelete: Boolean,
        statusMessage: String?,
        isCompact: Boolean,
        isExpanded: Boolean
    ) {
        val primaryColor = ColorProvider(palette.primary)
        val onPrimary = ColorProvider(palette.onPrimary)
        val onSurface = ColorProvider(palette.onSurface)
        val onSurfaceVar = ColorProvider(palette.onSurfaceVariant)
        val pillBg = ColorProvider(palette.pillSurface)
        val cardElevated = ColorProvider(palette.cardElevated)
        val primaryContainer = ColorProvider(palette.primaryContainer)
        val onPrimaryContainer = ColorProvider(palette.onPrimaryContainer)
        val dangerBg = ColorProvider(palette.dangerBg)
        val dangerText = ColorProvider(palette.dangerText)
        val targetTab = if (file.isEncrypted) "vault" else "files"
        val badgeText = WidgetBitmapRenderer.categoryShortBadge(file)
        val previewSize = when {
            isCompact -> 46.dp
            isExpanded -> 82.dp
            else -> 64.dp
        }

        // Top navigation & dismiss header
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier
                    .background(pillBg)
                    .cornerRadius(999.dp)
                    .clickable(actionRunCallback<CloseWidgetFileDetailsAction>())
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (isCompact) "Back" else "Back to Files",
                    style = TextStyle(color = onSurface, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
            Spacer(modifier = GlanceModifier.width(6.dp))
            Box(
                modifier = GlanceModifier
                    .background(primaryContainer)
                    .cornerRadius(999.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (file.isEncrypted) "VAULT" else badgeText,
                    style = TextStyle(color = onPrimaryContainer, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
            Spacer(modifier = GlanceModifier.defaultWeight())
            Box(
                modifier = GlanceModifier
                    .background(pillBg)
                    .cornerRadius(999.dp)
                    .clickable(
                        actionStartActivity<MainActivity>(
                            actionParametersOf(
                                WidgetExtraTabKey to targetTab,
                                WidgetExtraFileUriKey to file.uriString,
                                WidgetExtraActionKey to "preview"
                            )
                        )
                    )
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "App",
                    style = TextStyle(color = onSurfaceVar, fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(if (isCompact) 6.dp else 8.dp))

        // Mini preview & metadata showcase card
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(cardElevated)
                .cornerRadius(18.dp)
                .clickable(
                    actionStartActivity<MainActivity>(
                        actionParametersOf(
                            WidgetExtraTabKey to targetTab,
                            WidgetExtraFileUriKey to file.uriString,
                            WidgetExtraActionKey to "preview"
                        )
                    )
                )
                .padding(if (isCompact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(previewBitmap),
                contentDescription = file.displayName,
                contentScale = ContentScale.Crop,
                modifier = GlanceModifier
                    .size(previewSize)
                    .cornerRadius(if (isCompact) 12.dp else 15.dp)
            )
            Spacer(modifier = GlanceModifier.width(if (isCompact) 8.dp else 10.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = file.displayName,
                    style = TextStyle(
                        color = onSurface,
                        fontSize = if (isCompact) 12.sp else 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = if (isCompact) 1 else 2
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = "${formatBytes(file.sizeBytes)} • ${file.mimeType.substringAfter('/')}",
                    style = TextStyle(color = onSurfaceVar, fontSize = 10.sp),
                    maxLines = 1
                )
                if (!isCompact) {
                    Text(
                        text = "${file.parentPath} • ${formatTimestamp(file.lastModified)}",
                        style = TextStyle(color = onSurfaceVar, fontSize = 10.sp),
                        maxLines = 1
                    )
                }
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(primaryContainer)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = statusMessage,
                    style = TextStyle(color = onPrimaryContainer, fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = GlanceModifier.defaultWeight())
        Spacer(modifier = GlanceModifier.height(6.dp))

        // Adaptive essential actions: Open, Rename, Share, Encrypt/Decrypt, Delete
        val encryptActionLabel = if (file.isEncrypted) {
            if (isCompact) "Dec" else "Decrypt"
        } else {
            if (isCompact) "Enc" else "Encrypt"
        }

        val encryptClickAction = if (!file.isEncrypted && !requiresVaultAuth) {
            actionRunCallback<EncryptWidgetFileAction>(
                actionParametersOf(WidgetSelectedFileUriKey to file.uriString)
            )
        } else {
            actionStartActivity<MainActivity>(
                actionParametersOf(
                    WidgetExtraTabKey to targetTab,
                    WidgetExtraFileUriKey to file.uriString,
                    WidgetExtraActionKey to if (file.isEncrypted) "decrypt" else "encrypt"
                )
            )
        }

        val openClick = actionStartActivity<MainActivity>(
            actionParametersOf(
                WidgetExtraTabKey to targetTab,
                WidgetExtraFileUriKey to file.uriString,
                WidgetExtraActionKey to "preview"
            )
        )
        val renameClick = actionStartActivity<MainActivity>(
            actionParametersOf(
                WidgetExtraTabKey to targetTab,
                WidgetExtraFileUriKey to file.uriString,
                WidgetExtraActionKey to "rename"
            )
        )
        val shareClick = actionStartActivity<MainActivity>(
            actionParametersOf(
                WidgetExtraTabKey to targetTab,
                WidgetExtraFileUriKey to file.uriString,
                WidgetExtraActionKey to "share"
            )
        )

        if (isCompact) {
            // Single sleek pill strip so all 5 functions fit compact 2x2/3x2 cells
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (isConfirmingDelete) {
                    WidgetActionPill(
                        label = "Confirm Delete",
                        bgColor = dangerBg,
                        textColor = dangerText,
                        modifier = GlanceModifier.defaultWeight(),
                        onClick = actionRunCallback<ConfirmDeleteWidgetFileAction>(
                            actionParametersOf(WidgetSelectedFileUriKey to file.uriString)
                        )
                    )
                    Spacer(modifier = GlanceModifier.width(5.dp))
                    WidgetActionPill(
                        label = "Cancel",
                        bgColor = pillBg,
                        textColor = onSurface,
                        modifier = GlanceModifier.defaultWeight(),
                        onClick = actionRunCallback<ToggleWidgetDeleteConfirmAction>(
                            actionParametersOf(WidgetSelectedFileUriKey to file.uriString)
                        )
                    )
                } else {
                    WidgetActionPill("Open", primaryColor, onPrimary, GlanceModifier.defaultWeight(), openClick, compact = true)
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    WidgetActionPill("Ren", pillBg, onSurface, GlanceModifier.defaultWeight(), renameClick, compact = true)
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    WidgetActionPill("Share", pillBg, onSurface, GlanceModifier.defaultWeight(), shareClick, compact = true)
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    WidgetActionPill(encryptActionLabel, primaryContainer, onPrimaryContainer, GlanceModifier.defaultWeight(), encryptClickAction, compact = true)
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    WidgetActionPill(
                        label = "Del",
                        bgColor = dangerBg,
                        textColor = dangerText,
                        modifier = GlanceModifier.defaultWeight(),
                        onClick = actionRunCallback<ToggleWidgetDeleteConfirmAction>(
                            actionParametersOf(WidgetSelectedFileUriKey to file.uriString)
                        ),
                        compact = true
                    )
                }
            }
        } else {
            // Medium & Expanded: two clean rows mirroring FilePreviewDialog actions
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                WidgetActionPill("Open", primaryColor, onPrimary, GlanceModifier.defaultWeight(), openClick)
                Spacer(modifier = GlanceModifier.width(6.dp))
                WidgetActionPill("Rename", pillBg, onSurface, GlanceModifier.defaultWeight(), renameClick)
                Spacer(modifier = GlanceModifier.width(6.dp))
                WidgetActionPill("Share", pillBg, onSurface, GlanceModifier.defaultWeight(), shareClick)
            }
            Spacer(modifier = GlanceModifier.height(6.dp))
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (isConfirmingDelete) {
                    WidgetActionPill(
                        label = "Confirm Delete",
                        bgColor = dangerBg,
                        textColor = dangerText,
                        modifier = GlanceModifier.defaultWeight(),
                        onClick = actionRunCallback<ConfirmDeleteWidgetFileAction>(
                            actionParametersOf(WidgetSelectedFileUriKey to file.uriString)
                        )
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    WidgetActionPill(
                        label = "Keep File",
                        bgColor = pillBg,
                        textColor = onSurface,
                        modifier = GlanceModifier.defaultWeight(),
                        onClick = actionRunCallback<ToggleWidgetDeleteConfirmAction>(
                            actionParametersOf(WidgetSelectedFileUriKey to file.uriString)
                        )
                    )
                } else {
                    WidgetActionPill(
                        label = encryptActionLabel,
                        bgColor = primaryContainer,
                        textColor = onPrimaryContainer,
                        modifier = GlanceModifier.defaultWeight(),
                        onClick = encryptClickAction
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    WidgetActionPill(
                        label = "Delete",
                        bgColor = dangerBg,
                        textColor = dangerText,
                        modifier = GlanceModifier.defaultWeight(),
                        onClick = actionRunCallback<ToggleWidgetDeleteConfirmAction>(
                            actionParametersOf(WidgetSelectedFileUriKey to file.uriString)
                        )
                    )
                }
            }
        }
    }

    @Composable
    private fun WidgetActionPill(
        label: String,
        bgColor: ColorProvider,
        textColor: ColorProvider,
        modifier: GlanceModifier,
        onClick: androidx.glance.action.Action,
        compact: Boolean = false
    ) {
        Box(
            modifier = modifier
                .background(bgColor)
                .cornerRadius(999.dp)
                .clickable(onClick)
                .padding(horizontal = if (compact) 4.dp else 10.dp, vertical = if (compact) 6.dp else 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = TextStyle(
                    color = textColor,
                    fontSize = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
    }
}
