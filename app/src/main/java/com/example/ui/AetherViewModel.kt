package com.example.ui

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.os.Environment
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AetherFilesApp
import com.example.ads.AdsConsentUiState
import com.example.ads.NativeAdPlacement
import com.example.data.archive.ArchiveEntryInfo
import com.google.android.gms.ads.nativead.NativeAd
import com.example.data.db.CloudConnectionEntity
import com.example.data.db.CustomFolderWithCount
import com.example.data.db.FileWithTags
import com.example.data.db.IndexedFileEntity
import com.example.data.db.MountedRootEntity
import com.example.data.db.TagEntity
import com.example.data.db.TransferRecordEntity
import com.example.data.mime.FileCategory
import com.example.data.prefs.CustomColorSlot
import com.example.data.prefs.SwipeGestureAction
import com.example.data.prefs.WorkspaceLayoutMode
import com.example.data.prefs.WorkspacePreferences
import com.example.data.repo.BrowserNode
import com.example.data.repo.DefragmentationResult
import com.example.data.repo.DestinationFolderEntry
import com.example.data.repo.ExternalRootDescriptor
import com.example.data.repo.FragmentationMetrics
import com.example.data.repo.IoBenchmarkResult
import com.example.data.repo.StorageHealthSummary
import com.example.data.repo.StorageVolumeInfo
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.zip.Deflater

sealed interface StorageSource {
    val id: String
    val label: String

    data object AllIndexed : StorageSource {
        override val id: String = "all_indexed"
        override val label: String = "All Indexed"
    }

    data object Workspace : StorageSource {
        override val id: String = "workspace"
        override val label: String = "Workspace"
    }

    data object InternalStorage : StorageSource {
        override val id: String = "internal_storage"
        override val label: String = "Internal Memory"
    }

    data class ExternalDisk(val rootPath: String, override val label: String) : StorageSource {
        override val id: String = "disk:$rootPath"
    }

    data class SafVolume(val treeUri: String, override val label: String) : StorageSource {
        override val id: String = "saf:$treeUri"
    }

    data class CloudSource(val connection: CloudConnectionEntity) : StorageSource {
        override val id: String = "cloud:${connection.id}"
        override val label: String = connection.displayName
    }
}

data class BrowseCrumb(
    val idOrPath: String,
    val label: String,
    val isSafUri: Boolean
)

data class FilePreviewState(
    val file: FileWithTags,
    val textContent: String? = null,
    val localUri: Uri? = null,
    val isLoading: Boolean = false,
    val isPdf: Boolean = false,
    val isDocx: Boolean = false,
    val isAudio: Boolean = false,
    val isVideo: Boolean = false,
    val isArchive: Boolean = false,
    val archiveEntries: List<ArchiveEntryInfo> = emptyList(),
    val isExtracting: Boolean = false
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

    private val _activeSource = MutableStateFlow<StorageSource>(StorageSource.AllIndexed)
    val activeSource: StateFlow<StorageSource> = _activeSource.asStateFlow()

    private val _browseTrail = MutableStateFlow<List<BrowseCrumb>>(emptyList())
    val browseTrail: StateFlow<List<BrowseCrumb>> = _browseTrail.asStateFlow()

    private val _browserNodes = MutableStateFlow<List<BrowserNode>>(emptyList())
    val browserNodes: StateFlow<List<BrowserNode>> = _browserNodes.asStateFlow()

    private val _isDirectoryLoading = MutableStateFlow(false)
    val isDirectoryLoading: StateFlow<Boolean> = _isDirectoryLoading.asStateFlow()

    private val _existingDeviceFolders = MutableStateFlow<List<File>>(emptyList())
    val existingDeviceFolders: StateFlow<List<File>> = _existingDeviceFolders.asStateFlow()

    private val _externalDiskRoots = MutableStateFlow<List<ExternalRootDescriptor>>(emptyList())
    val externalDiskRoots: StateFlow<List<ExternalRootDescriptor>> = _externalDiskRoots.asStateFlow()

    private val scanMutex = Mutex()
    private var isInitialBootComplete = false

    private val _ioBenchmarkHistory = MutableStateFlow<List<IoBenchmarkResult>>(emptyList())
    val ioBenchmarkHistory: StateFlow<List<IoBenchmarkResult>> = _ioBenchmarkHistory.asStateFlow()

    private val _isBenchmarkRunning = MutableStateFlow(false)
    val isBenchmarkRunning: StateFlow<Boolean> = _isBenchmarkRunning.asStateFlow()

    private val _fragmentationMetrics = MutableStateFlow<FragmentationMetrics?>(null)
    val fragmentationMetrics: StateFlow<FragmentationMetrics?> = _fragmentationMetrics.asStateFlow()

    private val _isDefragmenting = MutableStateFlow(false)
    val isDefragmenting: StateFlow<Boolean> = _isDefragmenting.asStateFlow()

    private val _lastDefragResult = MutableStateFlow<DefragmentationResult?>(null)
    val lastDefragResult: StateFlow<DefragmentationResult?> = _lastDefragResult.asStateFlow()

    private val _selectedUris = MutableStateFlow<Set<String>>(emptySet())
    val selectedUris: StateFlow<Set<String>> = _selectedUris.asStateFlow()

    private val _isVaultUnlocked = MutableStateFlow(false)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _previewState = MutableStateFlow<FilePreviewState?>(null)
    val previewState: StateFlow<FilePreviewState?> = _previewState.asStateFlow()

    private val _previewSiblings = MutableStateFlow<List<FileWithTags>>(emptyList())
    val previewSiblings: StateFlow<List<FileWithTags>> = _previewSiblings.asStateFlow()

    private var previewLoadJob: Job? = null

    private val _pageMultiplier = MutableStateFlow(1)

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _activeRemoteConn = MutableStateFlow<CloudConnectionEntity?>(null)
    val activeRemoteConn: StateFlow<CloudConnectionEntity?> = _activeRemoteConn.asStateFlow()

    private val _remoteEntries = MutableStateFlow<List<RemoteEntry>>(emptyList())
    val remoteEntries: StateFlow<List<RemoteEntry>> = _remoteEntries.asStateFlow()

    private val _isRemoteLoading = MutableStateFlow(false)
    val isRemoteLoading: StateFlow<Boolean> = _isRemoteLoading.asStateFlow()

    private val _hasAllFilesPermission = MutableStateFlow(repo.hasAllFilesAccess())
    val hasAllFilesPermission: StateFlow<Boolean> = _hasAllFilesPermission.asStateFlow()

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

    val adsConsentState: StateFlow<AdsConsentUiState> = app.adMobCoordinator.uiState
    val dashboardNativeAd: StateFlow<NativeAd?> = app.adMobCoordinator.dashboardNativeAd
    val connectNativeAd: StateFlow<NativeAd?> = app.adMobCoordinator.connectNativeAd
    val admobBannerUnitId: String get() = app.adMobCoordinator.bannerUnitId

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val filteredFiles: StateFlow<List<FileWithTags>> = combine(
        preferences,
        _searchQuery,
        _selectedCategory,
        _selectedTagId,
        _pageMultiplier
    ) { pref, query, cat, tagId, mult ->
        PagedQueryParams(
            includeHidden = pref.showHiddenFiles,
            category = cat,
            tagId = tagId,
            query = query,
            limit = (pref.itemsPerPage * mult).coerceAtLeast(20)
        )
    }.flatMapLatest { p ->
        repo.observePagedFiles(p.includeHidden, p.category, p.tagId, p.query, p.limit)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val totalFilteredCount: StateFlow<Int> = combine(
        preferences,
        _searchQuery,
        _selectedCategory,
        _selectedTagId
    ) { pref, query, cat, tagId ->
        PagedQueryParams(pref.showHiddenFiles, cat, tagId, query, pref.itemsPerPage)
    }.flatMapLatest { p ->
        repo.observeFilteredFileCount(p.includeHidden, p.category, p.tagId, p.query)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val hasMoreFiles: StateFlow<Boolean> = combine(
        filteredFiles,
        totalFilteredCount,
        _activeCustomFolderId
    ) { list, total, customFolderId ->
        customFolderId == null && list.size < total
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeFolderFiles: StateFlow<List<FileWithTags>> = _activeCustomFolderId.flatMapLatest { folderId ->
        if (folderId == null) filteredFiles else repo.observeFilesInCustomFolder(folderId)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val storageHealth: StateFlow<StorageHealthSummary?> = combine(
        repo.observeCategoryStats(),
        duplicates,
        mountedRoots
    ) { stats, dupes, mounts ->
        repo.computeStorageHealth(stats, dupes, mounts)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        // Fast cold-start path: initialize tags/folders & repair OOXML rows immediately without blocking UI on storage walk
        viewModelScope.launch {
            repo.ensureWorkspaceReadyFast()
            _hasAllFilesPermission.value = repo.hasAllFilesAccess()
            isInitialBootComplete = true
        }
        // Delay heavy indexing, external root discovery, and I/O benchmark until after initial frame + cached rows render
        viewModelScope.launch {
            delay(1600L)
            scanMutex.withLock {
                _isScanning.value = true
                try {
                    repo.rescanAllSources()
                    _externalDiskRoots.value = repo.getDiscoverableExternalRoots().filter { it.isRemovable }
                    _existingDeviceFolders.value = repo.listExistingDeviceFolders()
                    _fragmentationMetrics.value = repo.computeFragmentationMetrics()
                } finally {
                    _isScanning.value = false
                }
            }
            runIoBenchmarkInternal()
            refreshWidget()
        }
    }

    fun loadMoreFiles() {
        if (hasMoreFiles.value) {
            _pageMultiplier.value += 1
        }
    }

    fun refreshPermissionState() {
        val granted = repo.hasAllFilesAccess()
        val changed = granted != _hasAllFilesPermission.value
        _hasAllFilesPermission.value = granted
        if (!isInitialBootComplete && !changed) return
        viewModelScope.launch {
            val newDisks = repo.getDiscoverableExternalRoots().filter { it.isRemovable }
            val disksChanged = newDisks.map { it.sourceId } != _externalDiskRoots.value.map { it.sourceId }
            _externalDiskRoots.value = newDisks
            _existingDeviceFolders.value = repo.listExistingDeviceFolders()
            if ((changed && granted) || (isInitialBootComplete && granted && disksChanged && !scanMutex.isLocked)) {
                rescanStorage(force = false)
            }
        }
    }

    fun dismissPermissionRundown() {
        viewModelScope.launch {
            prefsRepo.setPermissionRundownDismissed(true)
        }
    }

    suspend fun resolvePickerUri(item: IndexedFileEntity): Uri? {
        return repo.resolvePickerResultUri(item)
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
        _pageMultiplier.value = 1
    }

    fun selectCategory(cat: FileCategory?) {
        _selectedCategory.value = if (_selectedCategory.value == cat) null else cat
        _pageMultiplier.value = 1
    }

    fun selectTagFilter(tagId: Long?) {
        _selectedTagId.value = if (_selectedTagId.value == tagId) null else tagId
        _pageMultiplier.value = 1
    }

    // Source Picker & Hierarchical Folder Navigation
    fun selectSource(source: StorageSource) {
        _activeCustomFolderId.value = null
        _selectedUris.value = emptySet()
        _activeSource.value = source

        when (source) {
            StorageSource.AllIndexed -> {
                _browseTrail.value = emptyList()
                _browserNodes.value = emptyList()
                closeRemoteBrowser()
            }

            StorageSource.Workspace -> {
                closeRemoteBrowser()
                val root = BrowseCrumb(repo.workspaceDir.absolutePath, "Workspace", isSafUri = false)
                _browseTrail.value = listOf(root)
                loadCrumbDirectory(root)
            }

            StorageSource.InternalStorage -> {
                closeRemoteBrowser()
                val extDir = if (repo.hasAllFilesAccess()) {
                    Environment.getExternalStorageDirectory()
                } else {
                    repo.workspaceDir
                }
                val label = if (repo.hasAllFilesAccess()) "Internal Memory" else "App Memory"
                val root = BrowseCrumb(extDir.absolutePath, label, isSafUri = false)
                _browseTrail.value = listOf(root)
                loadCrumbDirectory(root)
            }

            is StorageSource.ExternalDisk -> {
                closeRemoteBrowser()
                val diskDir = File(source.rootPath)
                val target = if (diskDir.exists() && diskDir.isDirectory) diskDir else repo.workspaceDir
                val root = BrowseCrumb(target.absolutePath, source.label, isSafUri = false)
                _browseTrail.value = listOf(root)
                loadCrumbDirectory(root)
            }

            is StorageSource.SafVolume -> {
                closeRemoteBrowser()
                val root = BrowseCrumb(source.treeUri, source.label, isSafUri = true)
                _browseTrail.value = listOf(root)
                loadCrumbDirectory(root)
            }

            is StorageSource.CloudSource -> {
                _browseTrail.value = emptyList()
                _browserNodes.value = emptyList()
                browseCloudConnection(source.connection)
            }
        }
    }

    fun exploreVolume(vol: StorageVolumeInfo) {
        when {
            vol.treeUri != null -> selectSource(StorageSource.SafVolume(vol.treeUri, vol.label))
            vol.rootPath != null && vol.isRemovable -> selectSource(StorageSource.ExternalDisk(vol.rootPath, vol.label))
            vol.rootPath != null -> {
                _activeCustomFolderId.value = null
                _selectedUris.value = emptySet()
                _activeSource.value = StorageSource.InternalStorage
                closeRemoteBrowser()
                val rootFile = File(vol.rootPath)
                val target = if (rootFile.exists() && rootFile.isDirectory) rootFile else repo.workspaceDir
                val root = BrowseCrumb(target.absolutePath, vol.label, isSafUri = false)
                _browseTrail.value = listOf(root)
                loadCrumbDirectory(root)
            }
            else -> selectSource(StorageSource.InternalStorage)
        }
    }

    fun navigateIntoFolder(node: BrowserNode) {
        if (!node.isDirectory) return
        val crumb = when {
            node.localPath != null -> BrowseCrumb(node.localPath, node.name, isSafUri = false)
            node.documentUri != null -> BrowseCrumb(node.documentUri, node.name, isSafUri = true)
            else -> return
        }
        _browseTrail.value = _browseTrail.value + crumb
        loadCrumbDirectory(crumb)
    }

    fun navigateToCrumb(index: Int) {
        val current = _browseTrail.value
        if (index !in current.indices) return
        val next = current.take(index + 1)
        _browseTrail.value = next
        loadCrumbDirectory(next.last())
    }

    fun navigateUpFolder(): Boolean {
        val trail = _browseTrail.value
        if (trail.size > 1) {
            val next = trail.dropLast(1)
            _browseTrail.value = next
            loadCrumbDirectory(next.last())
            return true
        }
        if (_activeCustomFolderId.value != null) {
            openCustomFolder(null)
            return true
        }
        if (_activeSource.value != StorageSource.AllIndexed) {
            selectSource(StorageSource.AllIndexed)
            return true
        }
        return false
    }

    private fun loadCrumbDirectory(crumb: BrowseCrumb) {
        viewModelScope.launch {
            _isDirectoryLoading.value = true
            val showHidden = preferences.value.showHiddenFiles
            _browserNodes.value = if (crumb.isSafUri) {
                repo.browseSafDirectory(Uri.parse(crumb.idOrPath), showHidden)
            } else {
                repo.browseLocalDirectory(File(crumb.idOrPath), showHidden)
            }
            _isDirectoryLoading.value = false
        }
    }

    private fun refreshActiveDirectoryIfOpen() {
        val tail = _browseTrail.value.lastOrNull() ?: return
        loadCrumbDirectory(tail)
    }

    fun openCustomFolder(folderId: Long?) {
        _activeCustomFolderId.value = folderId
        if (folderId == null) {
            if (_activeSource.value == StorageSource.AllIndexed) {
                _browseTrail.value = emptyList()
                _browserNodes.value = emptyList()
            }
            return
        }
        val folder = customFolders.value.firstOrNull { it.folder.id == folderId }?.folder ?: return
        val linked = folder.linkedPathOrUri
        if (!linked.isNullOrBlank()) {
            val isSaf = linked.startsWith("content://")
            val crumb = BrowseCrumb(linked, folder.name, isSafUri = isSaf)
            _browseTrail.value = listOf(crumb)
            loadCrumbDirectory(crumb)
        } else {
            _browseTrail.value = emptyList()
            _browserNodes.value = emptyList()
        }
    }

    fun toggleSelection(uriString: String, maxSelectionCount: Int = Int.MAX_VALUE) {
        val current = _selectedUris.value
        if (uriString in current) {
            _selectedUris.value = current - uriString
        } else if (current.size >= maxSelectionCount) {
            _statusBanner.value = "Selection limit reached ($maxSelectionCount max)"
        } else {
            _selectedUris.value = current + uriString
        }
    }

    fun clearSelection() {
        _selectedUris.value = emptySet()
    }

    fun selectAllVisible() {
        val trail = _browseTrail.value
        val visible = if (trail.isNotEmpty()) {
            _browserNodes.value.mapNotNull { it.fileItem?.file?.uriString ?: it.localPath?.let { p -> Uri.fromFile(File(p)).toString() } }.toSet()
        } else {
            activeFolderFiles.value.map { it.file.uriString }.toSet()
        }
        _selectedUris.value = visible
    }

    fun rescanStorage(force: Boolean = false) {
        if (!force && scanMutex.isLocked) return
        viewModelScope.launch {
            if (!force && scanMutex.isLocked) return@launch
            scanMutex.withLock {
                _isScanning.value = true
                try {
                    val stats = repo.rescanAllSources()
                    _externalDiskRoots.value = repo.getDiscoverableExternalRoots().filter { it.isRemovable }
                    _existingDeviceFolders.value = repo.listExistingDeviceFolders()
                    _fragmentationMetrics.value = repo.computeFragmentationMetrics()
                    refreshActiveDirectoryIfOpen()
                    refreshWidget()
                    _statusBanner.value = "Index synced: +${stats.added} new, ${stats.updated} updated (${stats.total} files)"
                } finally {
                    _isScanning.value = false
                }
            }
        }
    }

    fun importUri(uri: Uri, toVault: Boolean = false) {
        viewModelScope.launch {
            val imported = repo.importUriToWorkspace(uri, encryptToVault = toVault)
            if (imported != null) {
                refreshActiveDirectoryIfOpen()
                refreshWidget()
                _statusBanner.value = if (toVault) {
                    "Encrypted ${imported.displayName} into Vault"
                } else {
                    "Imported ${imported.displayName}"
                }
            }
        }
    }

    fun mountExternalTree(treeUri: Uri, exploreImmediately: Boolean = false) {
        viewModelScope.launch {
            val count = repo.mountSafTree(treeUri)
            refreshWidget()
            val label = mountedRoots.value.firstOrNull { it.treeUri == treeUri.toString() }?.label ?: "External Storage"
            _statusBanner.value = "Ready to explore $label ($count files indexed)"
            if (exploreImmediately) {
                selectSource(StorageSource.SafVolume(treeUri.toString(), label))
            }
        }
    }

    fun unmountExternalTree(treeUri: String) {
        viewModelScope.launch {
            if ((_activeSource.value as? StorageSource.SafVolume)?.treeUri == treeUri) {
                selectSource(StorageSource.AllIndexed)
            }
            repo.unmountSafRoot(treeUri)
            refreshWidget()
            _statusBanner.value = "External storage disconnected"
        }
    }

    fun createFolder(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val tail = _browseTrail.value.lastOrNull()
            if (tail != null && !tail.isSafUri) {
                val base = File(tail.idOrPath)
                if (base.canWrite()) {
                    File(base, name.trim().replace(Regex("[/\\\\]"), "_")).mkdirs()
                    refreshActiveDirectoryIfOpen()
                    _statusBanner.value = "Created folder '$name'"
                    return@launch
                }
            }
            repo.createFolder(name)
            refreshActiveDirectoryIfOpen()
            _statusBanner.value = "Created folder '$name'"
        }
    }

    fun createDocument(name: String, content: String, encryptToVault: Boolean) {
        viewModelScope.launch {
            val doc = repo.createTextDocument(name, content, encryptToVault = encryptToVault)
            if (doc != null) {
                refreshActiveDirectoryIfOpen()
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
            refreshActiveDirectoryIfOpen()
            _fragmentationMetrics.value = repo.computeFragmentationMetrics()
            refreshWidget()
            _statusBanner.value = if (count > 0) {
                "Deleted $count item(s)"
            } else {
                "Could not delete file — grant All Files Access or check permissions"
            }
        }
    }

    fun deleteSingleFile(uriString: String) {
        viewModelScope.launch {
            val count = repo.deleteFiles(listOf(uriString))
            refreshActiveDirectoryIfOpen()
            _fragmentationMetrics.value = repo.computeFragmentationMetrics()
            refreshWidget()
            _statusBanner.value = if (count > 0) {
                "Deleted $count item(s)"
            } else {
                "Could not delete file — grant All Files Access or check permissions"
            }
        }
    }

    fun renameFile(uriString: String, newName: String) {
        viewModelScope.launch {
            val res = repo.renameFile(uriString, newName)
            res.onSuccess { updated ->
                refreshActiveDirectoryIfOpen()
                _fragmentationMetrics.value = repo.computeFragmentationMetrics()
                refreshWidget()
                val prev = _previewState.value
                if (prev != null && prev.file.file.uriString == uriString) {
                    openPreview(FileWithTags(file = updated, tags = prev.file.tags))
                }
                _statusBanner.value = "Renamed to ${updated.displayName}"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to rename file"
            }
        }
    }

    fun makeFileCopy(uriString: String) {
        viewModelScope.launch {
            val res = repo.makeFileCopy(uriString)
            res.onSuccess { copied ->
                refreshActiveDirectoryIfOpen()
                _fragmentationMetrics.value = repo.computeFragmentationMetrics()
                refreshWidget()
                _statusBanner.value = "Created copy ${copied.displayName}"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to make copy"
            }
        }
    }

    fun copyOrMoveFiles(
        uris: List<String>,
        destPathOrUri: String,
        isSafDest: Boolean,
        move: Boolean
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val res = repo.copyOrMoveFiles(uris, destPathOrUri, isSafDest, move)
            res.onSuccess { count ->
                _selectedUris.value = emptySet()
                val prev = _previewState.value
                if (move && prev != null && prev.file.file.uriString in uris) {
                    closePreview()
                }
                refreshActiveDirectoryIfOpen()
                _fragmentationMetrics.value = repo.computeFragmentationMetrics()
                refreshWidget()
                _statusBanner.value = if (count > 0) {
                    "${if (move) "Moved" else "Copied"} $count item(s)"
                } else {
                    "No items ${if (move) "moved" else "copied"}"
                }
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Transfer failed"
            }
        }
    }

    suspend fun loadDestinationRoots(): List<DestinationFolderEntry> = repo.listDestinationRoots()

    suspend fun loadDestinationSubfolders(pathOrUri: String, isSaf: Boolean): List<DestinationFolderEntry> =
        repo.listDestinationSubfolders(pathOrUri, isSaf)

    suspend fun createDestinationSubfolder(
        parentPathOrUri: String,
        isSaf: Boolean,
        name: String
    ): DestinationFolderEntry? = repo.createDestinationSubfolder(parentPathOrUri, isSaf, name)

    fun batchEncryptSelected() {
        val targets = _selectedUris.value.toList()
        if (targets.isEmpty()) return
        viewModelScope.launch {
            val count = repo.encryptFilesToVault(targets, deleteOriginal = true)
            _selectedUris.value = emptySet()
            refreshActiveDirectoryIfOpen()
            refreshWidget()
            _statusBanner.value = if (count > 0) {
                "Moved $count file(s) to AES-256 Encrypted Vault"
            } else {
                "Unable to move selected files to Vault (cannot remove original)"
            }
        }
    }

    fun encryptSingleFile(uriString: String) {
        viewModelScope.launch {
            val count = repo.encryptFilesToVault(listOf(uriString), deleteOriginal = true)
            if (count > 0) {
                refreshActiveDirectoryIfOpen()
                refreshWidget()
                _statusBanner.value = "Moved to AES-256 Encrypted Vault"
            } else {
                _statusBanner.value = "Unable to move file to Vault (cannot remove original)"
            }
        }
    }

    fun decryptVaultItemToWorkspace(uriString: String) {
        viewModelScope.launch {
            val out = repo.decryptVaultFileToWorkspace(uriString, removeVaultCopy = true)
            if (out != null) {
                refreshActiveDirectoryIfOpen()
                refreshWidget()
                _statusBanner.value = "Decrypted ${out.name} to ${out.parentFile?.name ?: "Documents"}"
            } else {
                _statusBanner.value = "Unable to decrypt file from Vault"
            }
        }
    }

    fun batchCreateZip(archiveName: String, compressionLevel: Int = Deflater.DEFAULT_COMPRESSION) {
        val targets = _selectedUris.value.toList()
        if (targets.isEmpty()) return
        viewModelScope.launch {
            val zip = repo.createZipArchive(
                uris = targets,
                archiveName = archiveName.ifBlank { "Bundle_${System.currentTimeMillis()}" },
                compressionLevel = compressionLevel
            )
            _selectedUris.value = emptySet()
            if (zip != null) {
                refreshActiveDirectoryIfOpen()
                refreshWidget()
                _statusBanner.value = "Compressed to Archives/${zip.name}"
            } else {
                _statusBanner.value = "Unable to compress selected files"
            }
        }
    }

    fun compressSingleOrFolder(uriString: String, name: String, level: Int = Deflater.DEFAULT_COMPRESSION) {
        viewModelScope.launch {
            val zip = repo.createZipArchive(listOf(uriString), name, level)
            if (zip != null) {
                refreshActiveDirectoryIfOpen()
                refreshWidget()
                _statusBanner.value = "Compressed to Archives/${zip.name}"
            }
        }
    }

    fun extractPreviewArchive() {
        val current = _previewState.value ?: return
        viewModelScope.launch {
            _previewState.value = current.copy(isExtracting = true)
            val tail = _browseTrail.value.lastOrNull()
            val targetDir = if (tail != null && !tail.isSafUri) {
                val base = File(tail.idOrPath)
                if (base.canWrite()) {
                    val folderName = current.file.file.displayName.substringBeforeLast('.')
                        .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                        .ifBlank { "Extracted" }
                    File(base, folderName)
                } else null
            } else null

            val res = repo.extractArchive(
                uriString = current.file.file.uriString,
                fileName = current.file.file.displayName,
                customTargetDir = targetDir
            )
            _previewState.value = current.copy(isExtracting = false)
            res.onSuccess { (dir, count) ->
                refreshActiveDirectoryIfOpen()
                refreshWidget()
                _statusBanner.value = "Extracted $count item(s) to ${dir.name}"
            }.onFailure { err ->
                _statusBanner.value = "Extract failed: ${err.message}"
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

    fun createCustomFolder(name: String, colorHex: Long, linkedPathOrUri: String? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.createCustomFolder(name, "folder", colorHex, linkedPathOrUri)
            _statusBanner.value = if (linkedPathOrUri != null) {
                "Linked folder '$name' to Custom Folders"
            } else {
                "Created custom folder '$name'"
            }
        }
    }

    fun linkSafTreeAsCustomFolder(treeUri: Uri) {
        viewModelScope.launch {
            val count = repo.mountSafTree(treeUri)
            val label = mountedRoots.value.firstOrNull { it.treeUri == treeUri.toString() }?.label ?: "Linked Folder"
            repo.createCustomFolder(label, "folder", 0xFFCA0013, treeUri.toString())
            _statusBanner.value = "Linked '$label' ($count files)"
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

    fun openPreviewEntity(entity: IndexedFileEntity, siblings: List<IndexedFileEntity> = emptyList()) {
        val wrapped = FileWithTags(entity, emptyList())
        val wrappedSiblings = siblings.map { FileWithTags(it, emptyList()) }
        openPreview(wrapped, wrappedSiblings)
    }

    fun openPreview(item: FileWithTags, siblings: List<FileWithTags> = emptyList()) {
        val orderedSiblings = when {
            siblings.isEmpty() -> _previewSiblings.value.takeIf { list ->
                list.any { it.file.uriString == item.file.uriString }
            } ?: listOf(item)
            siblings.any { it.file.uriString == item.file.uriString } -> siblings
            else -> listOf(item) + siblings
        }
        _previewSiblings.value = orderedSiblings

        previewLoadJob?.cancel()
        previewLoadJob = viewModelScope.launch {
            val mime = item.file.mimeType.lowercase()
            val name = item.file.displayName.lowercase()
            val isPdf = mime == "application/pdf" || name.endsWith(".pdf")
            val isDocx = name.endsWith(".docx") || name.endsWith(".odt") ||
                mime.contains("wordprocessingml") || mime.contains("opendocument.text")
            val isAudio = mime.startsWith("audio/")
            val isVideo = mime.startsWith("video/")
            val isArchive = !isDocx && (
                name.endsWith(".zip") || name.endsWith(".rar") || name.endsWith(".7z") ||
                    mime == "application/zip" || mime.contains("rar")
                )
            val isText = mime.startsWith("text/") ||
                mime == "application/json" ||
                item.file.category == FileCategory.CODE.name ||
                name.endsWith(".md") || name.endsWith(".log") || name.endsWith(".csv") || name.endsWith(".xml")

            _previewState.value = FilePreviewState(
                file = item,
                isLoading = true,
                isPdf = isPdf,
                isDocx = isDocx,
                isAudio = isAudio,
                isVideo = isVideo,
                isArchive = isArchive
            )

            val text = when {
                isDocx -> repo.readDocxPreview(item.file.uriString)
                isText -> repo.readTextPreview(item.file.uriString)
                else -> null
            }

            val shareUri = if (item.file.isEncrypted) {
                val dec = repo.decryptForPreview(item.file.uriString)
                dec?.let { repo.getShareableUri(item.file.uriString, it) }
            } else {
                repo.getShareableUri(item.file.uriString)
            }

            val archiveEntries = if (isArchive) {
                repo.listArchiveEntries(item.file.uriString, item.file.displayName)
            } else emptyList()

            _previewState.value = FilePreviewState(
                file = item,
                textContent = text,
                localUri = shareUri,
                isLoading = false,
                isPdf = isPdf,
                isDocx = isDocx,
                isAudio = isAudio,
                isVideo = isVideo,
                isArchive = isArchive,
                archiveEntries = archiveEntries
            )
        }
    }

    fun closePreview() {
        previewLoadJob?.cancel()
        _previewState.value = null
        _previewSiblings.value = emptyList()
        repo.clearDecryptedPreviews()
    }

    // I/O Benchmark & Fragmentation
    fun runIoBenchmark() {
        if (_isBenchmarkRunning.value) return
        viewModelScope.launch {
            runIoBenchmarkInternal()
        }
    }

    private suspend fun runIoBenchmarkInternal() {
        _isBenchmarkRunning.value = true
        val res = repo.runStorageIoBenchmark()
        _ioBenchmarkHistory.value = (_ioBenchmarkHistory.value + res).takeLast(10)
        _fragmentationMetrics.value = repo.computeFragmentationMetrics()
        _isBenchmarkRunning.value = false
    }

    // Vault Locking
    fun verifyVaultPin(pin: String): Boolean {
        val pref = preferences.value
        if (!pref.hasVaultPin) return false
        return CryptoManager.hashPasscode(pin, pref.vaultPasscodeSalt) == pref.vaultPasscodeHash
    }

    fun unlockVaultWithBiometricSuccess() {
        _isVaultUnlocked.value = true
    }

    fun unlockVaultWithPin(pin: String): Boolean {
        val pref = preferences.value
        if (!pref.hasVaultPin) {
            return false
        }
        val valid = CryptoManager.hashPasscode(pin, pref.vaultPasscodeSalt) == pref.vaultPasscodeHash
        if (valid) _isVaultUnlocked.value = true
        return valid
    }

    fun lockVault() {
        if (preferences.value.isVaultAuthRequired) {
            _isVaultUnlocked.value = false
        }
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
            if (!preferences.value.biometricEnabled) {
                _isVaultUnlocked.value = true
            }
            _statusBanner.value = "Vault PIN removed"
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setBiometricEnabled(enabled)
            if (!enabled && !preferences.value.hasVaultPin) {
                _isVaultUnlocked.value = true
            }
        }
    }

    // Storage Defragmentation & Duplicate Resolution
    fun defragmentStorage() {
        if (_isDefragmenting.value) return
        viewModelScope.launch {
            _isDefragmenting.value = true
            try {
                val result = repo.defragmentStorage()
                _lastDefragResult.value = result
                _fragmentationMetrics.value = repo.computeFragmentationMetrics()
                refreshActiveDirectoryIfOpen()
                refreshWidget()
                _statusBanner.value = "Defragmented: ${result.filesCompacted} file(s) compacted, ${result.dbPagesFreed} index pages freed"
            } finally {
                _isDefragmenting.value = false
            }
        }
    }

    fun deduplicateGroup(items: List<IndexedFileEntity>) {
        if (items.size <= 1) return
        val toDelete = items.drop(1).map { it.uriString }
        viewModelScope.launch {
            val deleted = repo.deleteFiles(toDelete)
            refreshActiveDirectoryIfOpen()
            _fragmentationMetrics.value = repo.computeFragmentationMetrics()
            refreshWidget()
            _statusBanner.value = "Removed $deleted duplicate file(s)"
        }
    }

    fun deleteSingleDuplicate(uriString: String) {
        viewModelScope.launch {
            val deleted = repo.deleteFiles(listOf(uriString))
            refreshActiveDirectoryIfOpen()
            _fragmentationMetrics.value = repo.computeFragmentationMetrics()
            refreshWidget()
            _statusBanner.value = if (deleted > 0) {
                "Deleted duplicate copy"
            } else {
                "Could not delete file — check storage access permissions"
            }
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
            if ((_activeSource.value as? StorageSource.CloudSource)?.connection?.id == id) {
                selectSource(StorageSource.AllIndexed)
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
    fun setItemsPerPage(count: Int) = viewModelScope.launch {
        prefsRepo.setItemsPerPage(count)
        _pageMultiplier.value = 1
    }
    fun setCustomColor(slot: CustomColorSlot, argb: Long?) = viewModelScope.launch {
        prefsRepo.setCustomColor(slot, argb)
    }
    fun resetCustomColors() = viewModelScope.launch { prefsRepo.resetCustomColors() }
    fun setShowHiddenFiles(show: Boolean) = viewModelScope.launch {
        prefsRepo.setShowHiddenFiles(show)
        refreshActiveDirectoryIfOpen()
    }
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

    fun gatherAdConsentAndInit(activity: Activity) {
        app.adMobCoordinator.gatherConsentAndInitialize(activity)
    }

    fun preloadNativeAd(placement: NativeAdPlacement) {
        app.adMobCoordinator.preloadNativeAdIfNeeded(placement)
    }

    fun showAdPrivacyOptions(activity: Activity) {
        app.adMobCoordinator.showPrivacyOptionsForm(activity) { err ->
            if (err != null) {
                _statusBanner.value = "Privacy form error: $err"
            } else {
                _statusBanner.value = "Ad privacy preferences updated"
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        app.adMobCoordinator.clearCachedAds()
    }

    private suspend fun refreshWidget() {
        runCatching { AetherWidget().updateAll(app) }
    }
}

private data class PagedQueryParams(
    val includeHidden: Boolean,
    val category: FileCategory?,
    val tagId: Long?,
    val query: String,
    val limit: Int
)
