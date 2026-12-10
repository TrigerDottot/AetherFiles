package com.example.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.db.AetherDatabase
import com.example.data.db.TransferRecordEntity
import com.example.network.RemoteStorageService
import com.example.widget.AetherWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.TimeUnit

/**
 * WorkManager [CoroutineWorker] running periodic (15-minute) and on-demand parallel sync
 * across configured cloud/remote endpoints and refreshing the Glance home widget afterwards.
 */
class CloudSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Background Cloud Sync",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("AetherFiles Sync")
            .setContentText("Synchronizing linked devices and cloud endpoints")
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    override suspend fun doWork(): Result {
        val db = AetherDatabase.getInstance(applicationContext)
        val dao = db.aetherDao()
        val remoteService = RemoteStorageService()
        val connections = dao.getAutoSyncConnections()

        coroutineScope {
            connections.map { conn ->
                async(Dispatchers.IO) {
                    val result = remoteService.testAndList(conn)
                    result.onSuccess { entries ->
                        dao.updateCloudConnection(
                            conn.copy(
                                lastSyncedAt = System.currentTimeMillis(),
                                statusMessage = "Synced (${entries.size} remote items)"
                            )
                        )
                        dao.insertTransferRecord(
                            TransferRecordEntity(
                                direction = "SYNC",
                                fileName = "${conn.displayName} (${entries.size} items)",
                                sizeBytes = entries.sumOf { it.sizeBytes },
                                peerOrProvider = conn.provider,
                                isEncrypted = conn.hostOrEndpoint.startsWith("https") || conn.provider == "SFTP",
                                status = "Completed"
                            )
                        )
                    }.onFailure { err ->
                        dao.updateCloudConnection(
                            conn.copy(
                                statusMessage = "Sync failed: ${err.message?.take(60) ?: "Network error"}"
                            )
                        )
                    }
                }
            }.awaitAll()
        }

        runCatching { AetherWidget().updateAll(applicationContext) }
        return Result.success()
    }

    companion object {
        private const val CHANNEL_ID = "aether_sync_channel"
        private const val NOTIFICATION_ID = 4101
        private const val PERIODIC_WORK_NAME = "aether_periodic_cloud_sync"
        private const val ONETIME_WORK_NAME = "aether_immediate_cloud_sync"

        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<CloudSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun triggerImmediateSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<CloudSyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                ONETIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
