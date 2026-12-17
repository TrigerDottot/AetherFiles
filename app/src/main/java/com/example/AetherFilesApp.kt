package com.example

import android.app.Application
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.example.ads.AdMobCoordinator
import com.example.data.db.AetherDatabase
import com.example.data.mime.MimeDetector
import com.example.data.prefs.FolderTargetKind
import com.example.data.prefs.WorkspacePreferences
import com.example.data.prefs.WorkspacePreferencesRepository
import com.example.data.repo.FileRepository
import com.example.network.LanTransferManager
import com.example.network.RemoteStorageService
import com.example.sync.CloudSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import javax.crypto.SecretKey

/**
 * Application entry point and lightweight service locator for AetherFiles.
 *
 * Initializes the Room [AetherDatabase], [FileRepository], [WorkspacePreferencesRepository],
 * [RemoteStorageService], [LanTransferManager], and [AdMobCoordinator], and schedules
 * periodic SFTP/WebDAV background synchronization via [CloudSyncWorker] on a background dispatcher.
 */
class AetherFilesApp : Application() {
    private val appBackgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: AetherDatabase
        private set
    lateinit var fileRepository: FileRepository
        private set
    lateinit var prefsRepository: WorkspacePreferencesRepository
        private set
    lateinit var remoteStorageService: RemoteStorageService
        private set
    lateinit var lanTransferManager: LanTransferManager
        private set
    lateinit var adMobCoordinator: AdMobCoordinator
        private set

    @Volatile
    var activeRealVaultDekProvider: (() -> SecretKey?)? = null

    override fun onCreate() {
        super.onCreate()
        database = AetherDatabase.getInstance(this)
        fileRepository = FileRepository(this, database.aetherDao())
        prefsRepository = WorkspacePreferencesRepository(this)
        remoteStorageService = RemoteStorageService()
        lanTransferManager = LanTransferManager(
            context = this,
            dao = database.aetherDao(),
            inboxDir = File(fileRepository.workspaceDir, "LAN_Inbox")
        ).apply {
            onRouteReceivedFile = { tempFile, displayName ->
                routeReceivedLanFile(tempFile, displayName)
            }
        }
        adMobCoordinator = AdMobCoordinator(this)
        appBackgroundScope.launch {
            CloudSyncWorker.schedulePeriodicSync(this@AetherFilesApp)
        }
    }

    private suspend fun routeReceivedLanFile(tempFile: File, displayName: String): String? {
        val prefs = runCatching { prefsRepository.preferences.first() }.getOrDefault(WorkspacePreferences())
        if (prefs.lanAutoSealToVault) {
            val sealed = fileRepository.sealIncomingLanFileToVault(
                plainFile = tempFile,
                displayName = displayName,
                activeRealDek = activeRealVaultDekProvider?.invoke(),
                isPinProtected = prefs.hasVaultPin
            )
            if (sealed != null) return "Vault: ${sealed.displayName}"
        }

        val customInbox = prefs.lanInboxFolder ?: return null
        return when (customInbox.kind) {
            FolderTargetKind.SAF_TREE -> {
                val treeUri = runCatching { Uri.parse(customInbox.pathOrUri) }.getOrNull() ?: return null
                val parent = DocumentFile.fromTreeUri(this, treeUri) ?: return null
                val mime = MimeDetector.detectByExtension(displayName)
                val created = parent.createFile(mime, displayName) ?: return null
                val copied = runCatching {
                    tempFile.inputStream().use { input ->
                        contentResolver.openOutputStream(created.uri)?.use { out -> input.copyTo(out) }
                    } != null
                }.getOrDefault(false)
                if (copied) {
                    tempFile.delete()
                    "${customInbox.label}/$displayName"
                } else {
                    created.delete()
                    null
                }
            }

            FolderTargetKind.WORKSPACE_DIR,
            FolderTargetKind.DEVICE_DIR -> {
                val dir = File(customInbox.pathOrUri).apply { mkdirs() }
                if (!dir.exists() || !dir.isDirectory || !dir.canWrite()) return null
                var dest = File(dir, displayName)
                if (dest.exists()) {
                    val base = dest.nameWithoutExtension
                    val ext = dest.extension.let { if (it.isNotEmpty()) ".$it" else "" }
                    dest = File(dir, "${base}_${System.currentTimeMillis() % 10_000}$ext")
                }
                if (tempFile.renameTo(dest)) {
                    "${dir.name}/${dest.name}"
                } else {
                    tempFile.copyTo(dest, overwrite = true)
                    tempFile.delete()
                    "${dir.name}/${dest.name}"
                }
            }

            FolderTargetKind.CUSTOM_FOLDER -> {
                val targetPath = customInbox.pathOrUri.trim()
                if (targetPath.startsWith("content://")) {
                    val treeUri = runCatching { Uri.parse(targetPath) }.getOrNull() ?: return null
                    val parent = DocumentFile.fromTreeUri(this, treeUri) ?: return null
                    val mime = MimeDetector.detectByExtension(displayName)
                    val created = parent.createFile(mime, displayName) ?: return null
                    val copied = runCatching {
                        tempFile.inputStream().use { input ->
                            contentResolver.openOutputStream(created.uri)?.use { out -> input.copyTo(out) }
                        } != null
                    }.getOrDefault(false)
                    if (copied) {
                        tempFile.delete()
                        "${customInbox.label}/$displayName"
                    } else {
                        created.delete()
                        null
                    }
                } else if (targetPath.isNotEmpty()) {
                    val dir = File(targetPath).apply { mkdirs() }
                    if (!dir.exists() || !dir.isDirectory || !dir.canWrite()) return null
                    val dest = File(dir, displayName)
                    tempFile.copyTo(dest, overwrite = true)
                    tempFile.delete()
                    "${dir.name}/$displayName"
                } else {
                    null
                }
            }
        }
    }
}
