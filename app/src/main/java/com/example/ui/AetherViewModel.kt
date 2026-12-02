package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AetherFilesApp
import com.example.data.db.CloudConnectionEntity
import com.example.data.db.CustomFolderWithCount
import com.example.data.db.FileWithTags
import com.example.data.db.IndexedFileEntity
import com.example.data.db.MountedRootEntity
import com.example.data.db.TagEntity
import com.example.data.db.TransferRecordEntity
import com.example.data.mime.FileCategory
import com.example.data.prefs.SwipeGestureAction
import com.example.data.prefs.WorkspaceLayoutMode
import com.example.data.prefs.WorkspacePreferences
import com.example.data.repo.StorageHealthSummary
import com.example.network.CloudProvider
import com.example.network.DlnaMediaService
import com.example.network.DlnaServerStatus
import com.example.network.LanTransferState
import com.example.network.RemoteEntry
import com.example.security.CryptoManager
import com.example.sync.CloudSyncWorker
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.GlassIntensity
import com.example.ui.theme.ThemeMode
import com.example.widget.AetherWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class FilePreviewState(
    val file: FileWithTags,
    val textContent: String? = null,
    val localUri: Uri? = null,
    val isLoading: Boolean = false
)

class AetherViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AetherFilesApp
    private val repo = app.fileRepository
    private val prefsRepo = app.prefsRepository
    private val dao = app.database.aetherDao()
    private val remoteService = app.remoteStorageService
    private val lanManager = app.lanTransferManager

    val preferences: StateFlow<WorkspacePreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, WorkspacePreferences())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<FileCategory?>(null)
    val selectedCategory: StateFlow<FileCategory?> = _selectedCategory.asStateFlow()

    private val _selectedTagId = MutableStateFlow<Long?>(null)
    val selectedTagId: StateFlow<Long?> = _selectedTagId.asStateFlow()

    private val _activeCustomFolderId = MutableStateFlow<Long?>(null)
    val activeCustomFolderId: StateFlow<Long?> = _activeCustomFolderId.asStateFlow()

    private val _selectedUris = MutableStateFlow<Set<String>>(emptySet())
    val selectedUris: StateFlow<Set<String>> = _selectedUris.asStateFlow()

    private val _isVaultUnlocked = MutableStateFlow(false)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _previewState = MutableStateFlow<FilePreviewState?>(null)
    val previewState: StateFlow<FilePreviewState?> = _previewState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _activeRemoteConn = MutableStateFlow<CloudConnectionEntity?>(null)
    val activeRemoteConn: StateFlow<CloudConnectionEntity?> = _activeRemoteConn.asStateFlow()

    private val _remoteEntries = MutableStateFlow<List<RemoteEntry>>(emptyList())
    val remoteEntries: StateFlow<List<RemoteEntry>> = _remoteEntries.asStateFlow()

    private val _isRemoteLoading = MutableStateFlow(false)
    val isRemoteLoading: StateFlow<Boolean> = _isRemoteLoading.asStateFlow()

    val tags: StateFlow<List<TagEntity>> = repo.observeTags()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customFolders: StateFlow<List<CustomFolderWithCount>> = repo.observeCustomFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentFiles: StateFlow<List<FileWithTags>> = repo.observeRecentFiles(10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vaultFiles: StateFlow<List<FileWithTags>> = repo.observeVaultFiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mountedRoots: StateFlow<List<MountedRootEntity>> = repo.observeMountedRoots()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cloudConnections: StateFlow<List<CloudConnectionEntity>> = repo.observeCloudConnections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val transferRecords: StateFlow<List<TransferRecordEntity>> = repo.observeTransferRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val duplicates: StateFlow<List<IndexedFileEntity>> = repo.observeDuplicates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val lanState: StateFlow<LanTransferState> = lanManager.state
    val dlnaStatus: StateFlow<DlnaServerStatus> = DlnaMediaService.status

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val rawFilesFlow = preferences.flatMapLatest { pref ->
        repo.observeAllFiles(pref.showHiddenFiles)
    }

    val filteredFiles: StateFlow<List<FileWithTags>> = combine(
        rawFilesFlow,
        _searchQuery,
        _selectedCategory,
        _selectedTagId,
        _activeCustomFolderId
    ) { files, query, cat, tagId, folderId ->
        files.filter { item ->
            if (item.file.isEncrypted) return@filter false
            val matchesQuery = query.isBlank() ||
                item.file.displayName.contains(query, ignoreCase = true) ||
                item.file.mimeType.contains(query, ignoreCase = true) ||
                item.tags.any { it.name.contains(query, ignoreCase = true) }
            val matchesCat = cat == null || item.file.category == cat.name
            val matchesTag = tagId == null || item.tags.any { it.id == tagId }
            matchesQuery && matchesCat && matchesTag
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeFolderFiles: StateFlow<List<FileWithTags>> = _activeCustomFolderId.flatMapLatest { folderId ->
        if (folderId == null) filteredFiles else repo.observeFilesInCustomFolder(folderId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val storageHealth: StateFlow<StorageHealthSummary?> = combine(
        repo.observeCategoryStats(),
        duplicates,
        mountedRoots
    ) { stats, dupes, mounts ->
        repo.computeStorageHealth(stats, dupes, mounts)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        viewModelScope.launch {
            repo.initializeWorkspaceAndTags()
            refreshWidget()
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun selectCategory(cat: FileCategory?) {
        _selectedCategory.value = if (_selectedCategory.value == cat) null else cat
    }

    fun selectTagFilter(tagId: Long?) {
        _selectedTagId.value = if (_selectedTagId.value == tagId) null else tagId
    }

    fun openCustomFolder(folderId: Long?) {
        _activeCustomFolderId.value = folderId
    }

    fun toggleSelection(uriString: String) {
        val current = _selectedUris.value
        _selectedUris.value = if (uriString in current) current - uriString else current + uriString
    }

    fun clearSelection() {
        _selectedUris.value = emptySet()
    }

    fun selectAllVisible() {
        val visible = activeFolderFiles.value.map { it.file.uriString }.toSet()
        _selectedUris.value = visible
    }

    fun rescanStorage() {
        viewModelScope.launch {
            repo.rescanAllSources()
            mountedRoots.value.forEach { repo.rescanSafRoot(it.treeUri) }
            refreshWidget()
            _statusBanner.value = "Storage index refreshed"
        }
    }

    fun importUri(uri: Uri, toVault: Boolean = false) {
        viewModelScope.launch {
            val imported = repo.importUriToWorkspace(uri, encryptToVault = toVault)
            if (imported != null) {
                refreshWidget()
                _statusBanner.value = if (toVault) {
                    "Encrypted ${imported.displayName} into Vault"
                } else {
                    "Imported ${imported.displayName}"
                }
            }
        }
    }

    fun mountExternalTree(treeUri: Uri) {
        viewModelScope.launch {
            val count = repo.mountSafTree(treeUri)
            refreshWidget()
            _statusBanner.value = "Mounted external storage ($count files indexed)"
        }
    }

    fun unmountExternalTree(treeUri: String) {
        viewModelScope.launch {
            repo.unmountSafRoot(treeUri)
            refreshWidget()
            _statusBanner.value = "External storage unmounted"
        }
    }

    fun createFolder(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.createFolder(name)
            _statusBanner.value = "Created folder '$name'"
        }
    }

    fun createDocument(name: String, content: String, encryptToVault: Boolean) {
        viewModelScope.launch {
            val doc = repo.createTextDocument(name, content, encryptToVault = encryptToVault)
            if (doc != null) {
                refreshWidget()
                _statusBanner.value = if (encryptToVault) {
                    "Encrypted '${doc.displayName}' saved to Vault"
                } else {
                    "Created '${doc.displayName}'"
                }
            }
        }
    }

    fun toggleStar(item: FileWithTags) {
        viewModelScope.launch {
            repo.toggleStar(item.file.uriString, item.file.isStarred)
        }
    }

    fun batchDeleteSelected() {
        val targets = _selectedUris.value.toList()
        if (targets.isEmpty()) return
        viewModelScope.launch {
            val count = repo.deleteFiles(targets)
            _selectedUris.value = emptySet()
            refreshWidget()
            _statusBanner.value = "Deleted $count item(s)"
        }
    }

    fun deleteSingleFile(uriString: String) {
        viewModelScope.launch {
            repo.deleteFiles(listOf(uriString))
            refreshWidget()
            _statusBanner.value = "File removed"
        }
    }

    fun batchEncryptSelected() {
        val targets = _selectedUris.value.toList()
        if (targets.isEmpty()) return
        viewModelScope.launch {
            val count = repo.encryptFilesToVault(targets, deleteOriginal = true)
            _selectedUris.value = emptySet()
            refreshWidget()
            _statusBanner.value = "AES-256 encrypted $count file(s) into Vault"
        }
    }

    fun encryptSingleFile(uriString: String) {
        viewModelScope.launch {
            val count = repo.encryptFilesToVault(listOf(uriString), deleteOriginal = true)
            if (count > 0) {
                refreshWidget()
                _statusBanner.value = "Moved to AES-256 Encrypted Vault"
            }
        }
    }

    fun decryptVaultItemToWorkspace(uriString: String) {
        viewModelScope.launch {
            val out = repo.decryptVaultFileToWorkspace(uriString, removeVaultCopy = false)
            if (out != null) {
                refreshWidget()
                _statusBanner.value = "Decrypted copy saved to Documents/${out.name}"
            }
        }
    }

    fun batchCreateZip(archiveName: String) {
        val targets = _selectedUris.value.toList()
        if (targets.isEmpty()) return
        viewModelScope.launch {
            val zip = repo.createZipArchive(targets, archiveName.ifBlank { "Bundle_${System.currentTimeMillis()}" })
            _selectedUris.value = emptySet()
            if (zip != null) {
                refreshWidget()
                _statusBanner.value = "Created archive ${zip.name}"
            }
        }
    }

    fun batchAssignTag(tagId: Long) {
        val targets = _selectedUris.value.toList()
        if (targets.isEmpty()) return
        viewModelScope.launch {
            repo.toggleTagOnFiles(targets, tagId, attach = true)
            _selectedUris.value = emptySet()
            _statusBanner.value = "Tagged ${targets.size} file(s)"
        }
    }

    fun toggleTagOnFile(uriString: String, tagId: Long, attach: Boolean) {
        viewModelScope.launch {
            repo.toggleTagOnFiles(listOf(uriString), tagId, attach)
        }
    }

    fun createTag(name: String, colorHex: Long) {
        viewModelScope.launch { repo.createTag(name, colorHex) }
    }

    fun createCustomFolder(name: String, colorHex: Long) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.createCustomFolder(name, "folder", colorHex)
            _statusBanner.value = "Created custom folder '$name'"
        }
    }

    fun addSelectedToCustomFolder(folderId: Long) {
        val targets = _selectedUris.value.toList()
        if (targets.isEmpty()) return
        viewModelScope.launch {
            repo.addFilesToCustomFolder(folderId, targets)
            _selectedUris.value = emptySet()
            _statusBanner.value = "Added ${targets.size} file(s) to custom folder"
        }
    }

    fun deleteCustomFolder(folderId: Long) {
        viewModelScope.launch {
            if (_activeCustomFolderId.value == folderId) _activeCustomFolderId.value = null
            repo.deleteCustomFolder(folderId)
        }
    }

    fun openPreview(item: FileWithTags) {
        viewModelScope.launch {
            _previewState.value = FilePreviewState(file = item, isLoading = true)
            val isText = item.file.mimeType.startsWith("text/") ||
                item.file.mimeType == "application/json" ||
                item.file.category == FileCategory.CODE.name
            val text = if (isText) repo.readTextPreview(item.file.uriString) else null
            val shareUri = if (item.file.isEncrypted) {
                val dec = repo.decryptForPreview(item.file.uriString)
                dec?.let { repo.getShareableUri(item.file.uriString, it) }
            } else {
                repo.getShareableUri(item.file.uriString)
            }
            _previewState.value = FilePreviewState(
                file = item,
                textContent = text,
                localUri = shareUri,
                isLoading = false
            )
        }
    }

    fun closePreview() {
        _previewState.value = null
        repo.clearDecryptedPreviews()
    }

    // Vault Locking
    fun unlockVaultWithBiometricSuccess() {
        _isVaultUnlocked.value = true
    }

    fun unlockVaultWithPin(pin: String): Boolean {
        val pref = preferences.value
        if (!pref.hasVaultPin) {
            _isVaultUnlocked.value = true
            return true
        }
        val valid = CryptoManager.hashPasscode(pin, pref.vaultPasscodeSalt) == pref.vaultPasscodeHash
        if (valid) _isVaultUnlocked.value = true
        return valid
    }

    fun lockVault() {
        _isVaultUnlocked.value = false
        repo.clearDecryptedPreviews()
    }

    fun setVaultPin(pin: String) {
        viewModelScope.launch {
            prefsRepo.setVaultPin(pin)
            _isVaultUnlocked.value = true
            _statusBanner.value = "Vault PIN enabled"
        }
    }

    fun clearVaultPin() {
        viewModelScope.launch {
            prefsRepo.clearVaultPin()
            _statusBanner.value = "Vault PIN removed"
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBiometricEnabled(enabled) }
    }

    // Storage Optimization
    fun cleanCacheAndTemp() {
        viewModelScope.launch {
            val freed = repo.cleanTempAndCache()
            _statusBanner.value = "Cleaned ${com.example.ui.components.formatBytes(freed)} of temp & cache files"
        }
    }

    fun deduplicateGroup(items: List<IndexedFileEntity>) {
        if (items.size <= 1) return
        val toDelete = items.drop(1).map { it.uriString }
        viewModelScope.launch {
            val deleted = repo.deleteFiles(toDelete)
            refreshWidget()
            _statusBanner.value = "Removed $deleted duplicate file(s)"
        }
    }

    // Cloud & SFTP / WebDAV
    fun saveCloudConnection(
        provider: CloudProvider,
        displayName: String,
        hostOrEndpoint: String,
        port: Int,
        username: String,
        secret: String,
        remotePath: String,
        autoSync: Boolean
    ) {
        viewModelScope.launch {
            val encrypted = CryptoManager.encryptString(secret)
            val entity = CloudConnectionEntity(
                provider = provider.name,
                displayName = displayName.ifBlank { provider.label },
                hostOrEndpoint = hostOrEndpoint.trim(),
                port = port,
                username = username.trim(),
                encryptedSecret = encrypted,
                remoteRootPath = remotePath.ifBlank { "/" },
                autoSyncEnabled = autoSync,
                syncIntervalMinutes = 15,
                lastSyncedAt = 0L,
                statusMessage = "Configured"
            )
            dao.upsertCloudConnection(entity)
            _statusBanner.value = "Saved ${entity.displayName} connection"
        }
    }

    fun deleteCloudConnection(id: Long) {
        viewModelScope.launch {
            if (_activeRemoteConn.value?.id == id) {
                _activeRemoteConn.value = null
                _remoteEntries.value = emptyList()
            }
            dao.deleteCloudConnection(id)
        }
    }

    fun browseCloudConnection(conn: CloudConnectionEntity) {
        viewModelScope.launch {
            _activeRemoteConn.value = conn
            _isRemoteLoading.value = true
            val res = remoteService.testAndList(conn)
            _isRemoteLoading.value = false
            res.onSuccess { entries ->
                _remoteEntries.value = entries
                dao.updateCloudConnection(
                    conn.copy(
                        lastSyncedAt = System.currentTimeMillis(),
                        statusMessage = "Connected (${entries.size} items)"
                    )
                )
            }.onFailure { err ->
                _remoteEntries.value = emptyList()
                dao.updateCloudConnection(
                    conn.copy(statusMessage = "Error: ${err.message?.take(60) ?: "Failed"}")
                )
                _statusBanner.value = "Connection error: ${err.message}"
            }
        }
    }

    fun closeRemoteBrowser() {
        _activeRemoteConn.value = null
        _remoteEntries.value = emptyList()
    }

    fun downloadRemoteEntry(entry: RemoteEntry) {
        val conn = _activeRemoteConn.value ?: return
        viewModelScope.launch {
            val destDir = File(repo.workspaceDir, "CloudDownloads").apply { mkdirs() }
            val destFile = File(destDir, entry.name)
            _isRemoteLoading.value = true
            val res = remoteService.downloadEntry(conn, entry, destFile)
            _isRemoteLoading.value = false
            res.onSuccess {
                dao.insertTransferRecord(
                    TransferRecordEntity(
                        direction = "DOWNLOAD",
                        fileName = entry.name,
                        sizeBytes = destFile.length(),
                        peerOrProvider = conn.displayName,
                        isEncrypted = conn.hostOrEndpoint.startsWith("https") || conn.provider == "SFTP",
                        status = "Downloaded"
                    )
                )
                repo.rescanAllSources()
                refreshWidget()
                _statusBanner.value = "Downloaded ${entry.name} to CloudDownloads"
            }.onFailure {
                _statusBanner.value = "Download failed: ${it.message}"
            }
        }
    }

    fun uploadFileToCloud(conn: CloudConnectionEntity, fileEntity: IndexedFileEntity) {
        viewModelScope.launch {
            val localFile = Uri.parse(fileEntity.uriString).path?.let { File(it) }
            if (localFile == null || !localFile.exists()) {
                _statusBanner.value = "Select a local workspace file to upload"
                return@launch
            }
            val res = remoteService.uploadFile(conn, localFile, fileEntity.mimeType)
            res.onSuccess {
                dao.insertTransferRecord(
                    TransferRecordEntity(
                        direction = "UPLOAD",
                        fileName = fileEntity.displayName,
                        sizeBytes = fileEntity.sizeBytes,
                        peerOrProvider = conn.displayName,
                        isEncrypted = true,
                        status = "Uploaded"
                    )
                )
                _statusBanner.value = "Uploaded ${fileEntity.displayName} to ${conn.displayName}"
            }.onFailure {
                _statusBanner.value = "Upload failed: ${it.message}"
            }
        }
    }

    fun triggerBackgroundSyncNow() {
        CloudSyncWorker.triggerImmediateSync(app)
        _statusBanner.value = "Background cloud sync queued"
    }

    // LAN E2EE & DLNA
    fun toggleLanServer() {
        if (lanState.value.isServerRunning) lanManager.stopLanNode()
        else lanManager.startLanNode()
    }

    fun regenerateLanPin() = lanManager.regeneratePin()

    fun sendFileOverLan(host: String, port: Int, pin: String, fileEntity: IndexedFileEntity) {
        viewModelScope.launch {
            val file = Uri.parse(fileEntity.uriString).path?.let { File(it) }
            if (file == null || !file.exists()) {
                _statusBanner.value = "Select a local file to send over LAN"
                return@launch
            }
            val res = lanManager.sendEncryptedFile(host, port, pin, file, fileEntity.displayName)
            res.onSuccess {
                _statusBanner.value = "Sent ${fileEntity.displayName} with E2EE"
            }.onFailure {
                _statusBanner.value = "LAN transfer failed: ${it.message}"
            }
        }
    }

    fun toggleDlnaServer() {
        if (dlnaStatus.value.isRunning) {
            DlnaMediaService.stop(app)
        } else {
            DlnaMediaService.start(app)
        }
    }

    // Preferences & Workspace Customization
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun setAccentPreset(preset: AccentPreset) = viewModelScope.launch { prefsRepo.setAccentPreset(preset) }
    fun setGlassIntensity(intensity: GlassIntensity) = viewModelScope.launch { prefsRepo.setGlassIntensity(intensity) }
    fun setLayoutMode(mode: WorkspaceLayoutMode) = viewModelScope.launch { prefsRepo.setLayoutMode(mode) }
    fun setShowHiddenFiles(show: Boolean) = viewModelScope.launch { prefsRepo.setShowHiddenFiles(show) }
    fun updateModules(recent: Boolean, folders: Boolean, banner: Boolean) =
        viewModelScope.launch { prefsRepo.updateModuleVisibility(recent, folders, banner) }
    fun setGestureActions(right: SwipeGestureAction, left: SwipeGestureAction) =
        viewModelScope.launch { prefsRepo.setGestureActions(right, left) }

    fun updateWidgetConfig(source: String, mimeFilter: String, recentLimit: Int, showHealth: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateWidgetConfig(source, mimeFilter, recentLimit, showHealth)
            refreshWidget()
            _statusBanner.value = "Home Screen Widget updated"
        }
    }

    private suspend fun refreshWidget() {
        runCatching { AetherWidget().updateAll(app) }
    }
}
