package com.example.widget

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.MainActivity
import com.example.data.db.AetherDatabase
import com.example.data.db.IndexedFileEntity
import com.example.data.prefs.WorkspacePreferences
import com.example.data.prefs.WorkspacePreferencesRepository
import com.example.ui.components.formatBytes
import kotlinx.coroutines.flow.first

val WidgetExtraTabKey = ActionParameters.Key<String>("extra_tab")
val WidgetExtraFileUriKey = ActionParameters.Key<String>("extra_file_uri")

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        AetherWidget().update(context, glanceId)
    }
}

class AetherWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AetherWidget()
}

/**
 * Jetpack Glance home-screen widget displaying filtered recent files from Room alongside
 * a live device storage health bar and quick deep-links back into [MainActivity].
 */
class AetherWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = WorkspacePreferencesRepository(context).preferences.first()
        val dao = AetherDatabase.getInstance(context).aetherDao()
        val allFiles = dao.getAllVisibleFilesSnapshot()

        val filteredFiles = allFiles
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

        val (totalBytes, availBytes) = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val stats = context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
                stats.getTotalBytes(StorageManager.UUID_DEFAULT) to stats.getFreeBytes(StorageManager.UUID_DEFAULT)
            } else {
                val stat = StatFs(Environment.getDataDirectory().path)
                stat.totalBytes to stat.availableBytes
            }
        }.getOrElse {
            val stat = StatFs(Environment.getDataDirectory().path)
            stat.totalBytes to stat.availableBytes
        }
        val usedRatio = if (totalBytes > 0) ((totalBytes - availBytes).toFloat() / totalBytes).coerceIn(0f, 1f) else 0f

        provideContent {
            GlanceTheme {
                WidgetBody(
                    prefs = prefs,
                    files = filteredFiles,
                    availText = formatBytes(availBytes),
                    usedPercent = (usedRatio * 100).toInt()
                )
            }
        }
    }

    @Composable
    private fun WidgetBody(
        prefs: WorkspacePreferences,
        files: List<IndexedFileEntity>,
        availText: String,
        usedPercent: Int
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(22.dp)
                .padding(14.dp)
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "AetherFiles",
                        style = TextStyle(
                            color = GlanceTheme.colors.primary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "${prefs.widgetFolderSource} / ${prefs.widgetMimeFilter}",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    )
                }
                Box(
                    modifier = GlanceModifier
                        .background(GlanceTheme.colors.primaryContainer)
                        .cornerRadius(12.dp)
                        .clickable(actionRunCallback<RefreshWidgetAction>())
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Sync",
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimaryContainer,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }

            if (prefs.widgetShowStorageHealth) {
                Spacer(modifier = GlanceModifier.height(8.dp))
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(GlanceTheme.colors.surfaceVariant)
                        .cornerRadius(10.dp)
                        .clickable(
                            actionStartActivity<MainActivity>(
                                actionParametersOf(WidgetExtraTabKey to "health")
                            )
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Storage $usedPercent% used",
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurface,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Text(
                        text = "$availText free",
                        style = TextStyle(
                            color = GlanceTheme.colors.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            if (files.isEmpty()) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                        .clickable(actionStartActivity<MainActivity>()),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Tap to open AetherFiles workspace",
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp)
                    )
                }
            } else {
                files.forEach { file ->
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable(
                                actionStartActivity<MainActivity>(
                                    actionParametersOf(
                                        WidgetExtraTabKey to if (file.isEncrypted) "vault" else "files",
                                        WidgetExtraFileUriKey to file.uriString
                                    )
                                )
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = file.displayName,
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        Text(
                            text = formatBytes(file.sizeBytes),
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        )
                    }
                }
            }
        }
    }
}
