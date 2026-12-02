package com.example

import android.app.Application
import com.example.data.db.AetherDatabase
import com.example.data.prefs.WorkspacePreferencesRepository
import com.example.data.repo.FileRepository
import com.example.network.LanTransferManager
import com.example.network.RemoteStorageService
import com.example.sync.CloudSyncWorker
import java.io.File

class AetherFilesApp : Application() {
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
        )
        CloudSyncWorker.schedulePeriodicSync(this)
    }
}
