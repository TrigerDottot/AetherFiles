package com.example.ui

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.os.Environment
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AetherFilesApp
import coil.imageLoader
import coil.request.ImageRequest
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
import com.example.data.mime.ApkInstallResult
import com.example.data.mime.ApkMetadata
import com.example.data.mime.ApkMetadataHelper
import com.example.data.mime.FileCategory
import com.example.data.prefs.CustomColorSlot
import com.example.data.prefs.FolderScopeResolver
import com.example.data.prefs.FolderTargetKind
import com.example.data.prefs.HomeScreenSnapshot
import com.example.data.prefs.HomeScreenSnapshotCache
import com.example.data.prefs.ProtocolFolderTarget
import com.example.data.prefs.ProtocolScopeMode
import com.example.data.prefs.SshAuthMode
import com.example.data.prefs.SwipeGestureAction
import com.example.data.prefs.SyncConflictPolicy
import com.example.data.prefs.SyncDirection
import com.example.data.prefs.TrustedLanPeer
import com.example.data.prefs.WorkspaceLayoutMode
import com.example.data.prefs.WorkspacePreferences
import com.example.data.repo.BrowserNode
import com.example.data.repo.DecodedPortableResult
import com.example.data.repo.DefragmentationResult
import com.example.data.repo.DestinationFolderEntry
import com.example.data.repo.EncryptedContainerKind
import com.example.data.repo.ExternalRootDescriptor
import com.example.data.repo.FragmentationMetrics
import com.example.data.repo.IoBenchmarkResult
import com.example.data.repo.PortableExportFormat
import com.example.data.repo.StorageHealthSummary
import com.example.data.repo.StorageVolumeInfo
import com.example.network.CloudProvider
import com.example.network.DlnaMediaService
import com.example.network.DlnaServerStatus
import com.example.network.GeneratedSshKey
import com.example.network.LanQrPayload
import com.example.network.LanSendItem
import com.example.network.LanTransferState
import com.example.network.RemoteEntry
import com.example.network.RemoteEntryDetails
import com.example.network.SshKeyManager
import com.example.network.SshKeyType
import com.example.security.AetherFileFormat
import com.example.security.CryptoManager
import com.example.sync.CloudSyncWorker
import com.example.sync.TwoWaySyncEngine
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.GlassIntensity
import com.example.ui.theme.ThemeMode
import com.example.widget.AetherWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.zip.Deflater
import javax.crypto.SecretKey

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
    val isApk: Boolean = false,
    val apkMetadata: ApkMetadata? = null,
    val archiveEntries: List<ArchiveEntryInfo> = emptyList(),
    val isExtracting: Boolean = false
)

enum class VaultSessionScope(val sourceId: String) {
    LOCKED("vault"),
    REAL("vault"),
    DECOY("vault_decoy")
}

data class EncryptedUnlockTarget(
    val uri: Uri,
    val displayName: String,
    val kind: EncryptedContainerKind
)

data class BatchSharePayload(
    val uris: List<Uri>,
    val mimeType: String,
    val skippedCount: Int
)

/**
 * Reactive workspace state holder for AetherFiles.
 *
 * Coordinates instant cold-start rendering via [HomeScreenSnapshotCache], two-phase storage
 * indexing (`rescanHomescreenDiff` followed by throttled `passiveScanRemainingStorage`),
 * paginated Room queries, batch file operations & sharing, Vault/Decoy session lifecycle,
 * APK metadata inspection/installation, SFTP/WebDAV mounts, and plug-and-play LAN E2EE transfers.
 */
class AetherViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AetherFilesApp
    private val repo = app.fileRepository
    private val prefsRepo = app.prefsRepository
    private val homeSnapshotCache = HomeScreenSnapshotCache(application)
    private val dao = app.database.aetherDao()
    private val remoteService = app.remoteStorageService
    private val lanManager = app.lanTransferManager

    val preferences: StateFlow<WorkspacePreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, WorkspacePreferences())

    private val _isPreferencesLoaded = MutableStateFlow(false)
    val isPreferencesLoaded: StateFlow<Boolean> = _isPreferencesLoaded.asStateFlow()

    private val _homeSnapshot = MutableStateFlow<HomeScreenSnapshot?>(null)
    private val _snapshotLoaded = MutableStateFlow(false)
    private val _hasLiveFilesEmitted = MutableStateFlow(false)
    private val _hasLiveTagsEmitted = MutableStateFlow(false)
    private val _hasLiveFoldersEmitted = MutableStateFlow(false)
    private val _hasLiveRecentEmitted = MutableStateFlow(false)
    private val _hasLiveStorageEmitted = MutableStateFlow(false)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    @OptIn(FlowPreview::class)
    private val debouncedSearchQuery: StateFlow<String> = _searchQuery
        .debounce { q -> if (q.isBlank()) 0L else 35L }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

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
    private var passiveScanJob: Job? = null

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

    private val _vaultSessionScope = MutableStateFlow(VaultSessionScope.LOCKED)
    val isDecoySession: StateFlow<Boolean> = _vaultSessionScope
        .map { it == VaultSessionScope.DECOY }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    @Volatile
    private var activeVaultDek: SecretKey? = null
    private var pendingDekJob: Job? = null
    private var autoLockJob: Job? = null
    private var backgroundedAtMs: Long = 0L
    @Volatile
    private var suppressBackgroundLockUntilMs: Long = 0L

    private val _shareSheetTarget = MutableStateFlow<FileWithTags?>(null)
    val shareSheetTarget: StateFlow<FileWithTags?> = _shareSheetTarget.asStateFlow()

    private val _encryptedUnlockTarget = MutableStateFlow<EncryptedUnlockTarget?>(null)
    val encryptedUnlockTarget: StateFlow<EncryptedUnlockTarget?> = _encryptedUnlockTarget.asStateFlow()

    private val _decodedPortableResult = MutableStateFlow<DecodedPortableResult?>(null)
    val decodedPortableResult: StateFlow<DecodedPortableResult?> = _decodedPortableResult.asStateFlow()

    private val _isDecodingEncrypted = MutableStateFlow(false)
    val isDecodingEncrypted: StateFlow<Boolean> = _isDecodingEncrypted.asStateFlow()

    private val _decodeError = MutableStateFlow<String?>(null)
    val decodeError: StateFlow<String?> = _decodeError.asStateFlow()

    private val _previewState = MutableStateFlow<FilePreviewState?>(null)
    val previewState: StateFlow<FilePreviewState?> = _previewState.asStateFlow()

    private val _previewSiblings = MutableStateFlow<List<FileWithTags>>(emptyList())
    val previewSiblings: StateFlow<List<FileWithTags>> = _previewSiblings.asStateFlow()

    private var previewLoadJob: Job? = null
    private var widgetRefreshJob: Job? = null

    private val _pageMultiplier = MutableStateFlow(1)

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _activeRemoteConn = MutableStateFlow<CloudConnectionEntity?>(null)
    val activeRemoteConn: StateFlow<CloudConnectionEntity?> = _activeRemoteConn.asStateFlow()

    private val _remoteEntries = MutableStateFlow<List<RemoteEntry>>(emptyList())
    val remoteEntries: StateFlow<List<RemoteEntry>> = _remoteEntries.asStateFlow()

    private val _remoteSubPath = MutableStateFlow("")
    val remoteSubPath: StateFlow<String> = _remoteSubPath.asStateFlow()

    private val _inspectedRemoteDetails = MutableStateFlow<RemoteEntryDetails?>(null)
    val inspectedRemoteDetails: StateFlow<RemoteEntryDetails?> = _inspectedRemoteDetails.asStateFlow()

    private val _generatedSshKey = MutableStateFlow<GeneratedSshKey?>(null)
    val generatedSshKey: StateFlow<GeneratedSshKey?> = _generatedSshKey.asStateFlow()

    private val _isRemoteLoading = MutableStateFlow(false)
    val isRemoteLoading: StateFlow<Boolean> = _isRemoteLoading.asStateFlow()

    private val _hasAllFilesPermission = MutableStateFlow(repo.hasAllFilesAccess())
    val hasAllFilesPermission: StateFlow<Boolean> = _hasAllFilesPermission.asStateFlow()

    private val liveTagsFlow = repo.observeTags()
        .onEach { _hasLiveTagsEmitted.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tags: StateFlow<List<TagEntity>> = combine(
        liveTagsFlow,
        _homeSnapshot,
        _hasLiveTagsEmitted
    ) { live, snap, hasLive ->
        if (hasLive || snap == null) live else snap.toTags()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val pinnedFolderOrderFlow = preferences
        .map { it.pinnedFolderOrder }
        .distinctUntilChanged()

    private val liveCustomFoldersFlow = combine(
        repo.observeCustomFolders().onEach { _hasLiveFoldersEmitted.value = true },
        pinnedFolderOrderFlow
    ) { folders, order ->
        applyPinnedFolderOrder(folders, order)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customFolders: StateFlow<List<CustomFolderWithCount>> = combine(
        liveCustomFoldersFlow,
        _homeSnapshot,
        _hasLiveFoldersEmitted,
        pinnedFolderOrderFlow
    ) { live, snap, hasLive, order ->
        val base = if (hasLive || snap == null) live else snap.toCustomFoldersWithCount()
        applyPinnedFolderOrder(base, order)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val liveRecentFilesFlow = repo.observeRecentFiles(10)
        .onEach { _hasLiveRecentEmitted.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentFiles: StateFlow<List<FileWithTags>> = combine(
        liveRecentFilesFlow,
        _homeSnapshot,
        _hasLiveRecentEmitted
    ) { live, snap, hasLive ->
        if (hasLive || snap == null) live else snap.toRecentFilesWithTags(snap.toTags().associateBy { it.id })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val vaultFiles: StateFlow<List<FileWithTags>> = combine(
        _vaultSessionScope,
        preferences.map { it.isVaultAuthRequired }.distinctUntilChanged()
    ) { scope, authRequired -> scope to authRequired }
        .flatMapLatest { (scope, authRequired) ->
            if (scope == VaultSessionScope.LOCKED && authRequired) {
                flowOf(emptyList())
            } else {
                repo.observeVaultFiles(scope.sourceId)
            }
        }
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

    val candidateScopeFolders: StateFlow<List<ProtocolFolderTarget>> = combine(
        customFolders,
        mountedRoots
    ) { folders, mounts ->
        repo.listCandidateScopeFolders(folders, mounts)
    }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val lanScopedFiles: StateFlow<List<FileWithTags>> = combine(
        dao.observeAllFilesWithTags(includeHidden = false),
        preferences.map { it.lanShareScopeMode to it.lanSharedFolders }.distinctUntilChanged()
    ) { allWithTags, (scopeMode, targets) ->
        Triple(allWithTags, scopeMode, targets)
    }.map { (allWithTags, scopeMode, targets) ->
        if (scopeMode == ProtocolScopeMode.ALL) {
            allWithTags.filter { !it.file.isEncrypted }
        } else {
            val refs = dao.getAllCustomFolderItemRefsSnapshot()
                .groupBy({ it.folderId }, { it.uriString })
                .mapValues { it.value.toSet() }
            val matcher = FolderScopeResolver.compileMatcher(
                mode = scopeMode,
                targets = targets,
                customFolderMemberUris = refs,
                excludeEncrypted = true
            )
            allWithTags.filter { matcher.matches(it.file) }
        }
    }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adsConsentState: StateFlow<AdsConsentUiState> = app.adMobCoordinator.uiState
    val dashboardNativeAd: StateFlow<NativeAd?> = app.adMobCoordinator.dashboardNativeAd
    val connectNativeAd: StateFlow<NativeAd?> = app.adMobCoordinator.connectNativeAd
    val admobBannerUnitId: String get() = app.adMobCoordinator.bannerUnitId

    private val queryPrefsFlow = preferences
        .map { it.showHiddenFiles to it.itemsPerPage }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val liveFilteredFiles: StateFlow<List<FileWithTags>> = combine(
        queryPrefsFlow,
        debouncedSearchQuery,
        _selectedCategory,
        _selectedTagId,
        _pageMultiplier
    ) { (showHidden, itemsPerPage), query, cat, tagId, mult ->
        PagedQueryParams(
            includeHidden = showHidden,
            category = cat,
            tagId = tagId,
            query = query,
            limit = (itemsPerPage * mult).coerceAtLeast(20)
        )
    }.flatMapLatest { p ->
        repo.observePagedFiles(p.includeHidden, p.category, p.tagId, p.query, p.limit)
            .onEach { _hasLiveFilesEmitted.value = true }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val filteredFiles: StateFlow<List<FileWithTags>> = combine(
        liveFilteredFiles,
        _homeSnapshot,
        _hasLiveFilesEmitted,
        debouncedSearchQuery,
        _selectedCategory,
        _selectedTagId
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val live = arr[0] as List<FileWithTags>
        val snap = arr[1] as HomeScreenSnapshot?
        val hasLive = arr[2] as Boolean
        val query = arr[3] as String
        val cat = arr[4] as FileCategory?
        val tagId = arr[5] as Long?
        val isUnfilteredHome = query.isBlank() && cat == null && tagId == null
        if (hasLive || snap == null || !isUnfilteredHome) {
            live
        } else {
            snap.toFilesWithTags(snap.toTags().associateBy { it.id })
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val liveTotalFilteredCount: StateFlow<Int> = combine(
        queryPrefsFlow,
        debouncedSearchQuery,
        _selectedCategory,
        _selectedTagId
    ) { (showHidden, itemsPerPage), query, cat, tagId ->
        PagedQueryParams(showHidden, cat, tagId, query, itemsPerPage)
    }.flatMapLatest { p ->
        repo.observeFilteredFileCount(p.includeHidden, p.category, p.tagId, p.query)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalFilteredCount: StateFlow<Int> = combine(
        liveTotalFilteredCount,
        _homeSnapshot,
        _hasLiveFilesEmitted,
        debouncedSearchQuery,
        _selectedCategory,
        _selectedTagId
    ) { arr ->
        val liveCount = arr[0] as Int
        val snap = arr[1] as HomeScreenSnapshot?
        val hasLive = arr[2] as Boolean
        val query = arr[3] as String
        val cat = arr[4] as FileCategory?
        val tagId = arr[5] as Long?
        if (hasLive || snap == null || query.isNotBlank() || cat != null || tagId != null) {
            liveCount
        } else {
            snap.totalIndexedCount
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val hasMoreFiles: StateFlow<Boolean> = combine(
        filteredFiles,
        totalFilteredCount,
        _activeCustomFolderId
    ) { list, total, customFolderId ->
        customFolderId == null && list.size < total
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeFolderFiles: StateFlow<List<FileWithTags>> = _activeCustomFolderId.flatMapLatest { folderId ->
        if (folderId == null) filteredFiles else repo.observeFilesInCustomFolder(folderId)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @OptIn(FlowPreview::class)
    private val liveStorageHealth: StateFlow<StorageHealthSummary?> = combine(
        repo.observeCategoryStats().distinctUntilChanged(),
        duplicates,
        mountedRoots
    ) { stats, dupes, mounts ->
        Triple(stats, dupes, mounts)
    }
        .distinctUntilChanged()
        .debounce(120L)
        .map { (stats, dupes, mounts) -> repo.computeStorageHealth(stats, dupes, mounts) }
        .flowOn(Dispatchers.IO)
        .onEach { _hasLiveStorageEmitted.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val storageHealth: StateFlow<StorageHealthSummary?> = combine(
        liveStorageHealth,
        _homeSnapshot,
        _hasLiveStorageEmitted
    ) { live, snap, hasLive ->
        if (hasLive && live != null) live else (live ?: snap?.toStorageHealthSummary())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val isInitialHomeLoading: StateFlow<Boolean> = combine(
        _snapshotLoaded,
        _homeSnapshot,
        _hasLiveFilesEmitted
    ) { snapLoaded, snap, liveEmitted ->
        !liveEmitted && (!snapLoaded || snap == null)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    init {
        app.activeRealVaultDekProvider = {
            if (_vaultSessionScope.value == VaultSessionScope.REAL) activeVaultDek else null
        }
        lanManager.onFilesReceivedListener = {
            viewModelScope.launch {
                repo.rescanAllSources()
                refreshWidget()
            }
        }
        // Hydrate cached home snapshot immediately before Room queries & disk scans settle
        viewModelScope.launch {
            val loaded = homeSnapshotCache.load()
            _homeSnapshot.value = loaded
            _snapshotLoaded.value = true
        }
        // Persist refreshed home screen snapshot whenever unfiltered live data settles
        viewModelScope.launch {
            @OptIn(FlowPreview::class)
            combine(
                liveFilteredFiles,
                liveTotalFilteredCount,
                liveRecentFilesFlow,
                liveCustomFoldersFlow,
                liveTagsFlow,
                liveStorageHealth,
                debouncedSearchQuery,
                _selectedCategory,
                _selectedTagId
            ) { arr ->
                @Suppress("UNCHECKED_CAST")
                val files = arr[0] as List<FileWithTags>
                val total = arr[1] as Int
                @Suppress("UNCHECKED_CAST")
                val recent = arr[2] as List<FileWithTags>
                @Suppress("UNCHECKED_CAST")
                val folders = arr[3] as List<CustomFolderWithCount>
                @Suppress("UNCHECKED_CAST")
                val tagList = arr[4] as List<TagEntity>
                val health = arr[5] as StorageHealthSummary?
                val query = arr[6] as String
                val cat = arr[7] as FileCategory?
                val tagId = arr[8] as Long?
                if (_hasLiveFilesEmitted.value && query.isBlank() && cat == null && tagId == null) {
                    HomeScreenSnapshot.fromLive(
                        totalIndexedCount = total,
                        files = files,
                        recentFiles = recent,
                        customFolders = folders,
                        tags = tagList,
                        storageHealth = health
                    )
                } else null
            }
                .debounce(800L)
                .flowOn(Dispatchers.IO)
                .collect { snap ->
                    if (snap != null) {
                        homeSnapshotCache.save(snap)
                    }
                }
        }
        // Sync Vault session state cleanly when persisted preferences arrive
        viewModelScope.launch {
            prefsRepo.preferences.collect { pref ->
                _isPreferencesLoaded.value = true
                lanManager.updateTrustedFingerprints(
                    fingerprints = pref.trustedLanPeers.map { it.publicKeyFingerprint }.toSet(),
                    autoAcceptTrusted = pref.lanAutoAcceptTrustedPeers
                )
                if (!pref.isVaultAuthRequired) {
                    _isVaultUnlocked.value = true
                    _vaultSessionScope.value = VaultSessionScope.REAL
                    if (activeVaultDek == null && pref.realDekKeystoreWrapped.isNotBlank()) {
                        activeVaultDek = withContext(Dispatchers.IO) {
                            CryptoManager.unwrapDekWithMasterKey(pref.realDekKeystoreWrapped)
                                ?.let { CryptoManager.dekToSecretKey(it) }
                        }
                    }
                } else if (!_isVaultUnlocked.value) {
                    _vaultSessionScope.value = VaultSessionScope.LOCKED
                }
            }
        }
        // Fast cold-start path: initialize tags/folders & repair OOXML rows immediately without blocking UI on storage walk
        viewModelScope.launch {
            repo.ensureWorkspaceReadyFast()
            _hasAllFilesPermission.value = repo.hasAllFilesAccess()
            isInitialBootComplete = true
        }
        // Phase 1 (Immediate): Check ONLY files shown on the homescreen for diffs,
        // then kick off Phase 2 passive background scan for remaining storage.
        viewModelScope.launch {
            delay(450L)
            val homescreenUris = collectHomescreenUris()
            scanMutex.withLock {
                _isScanning.value = true
                try {
                    repo.rescanHomescreenDiff(homescreenUris)
                    _externalDiskRoots.value = repo.getDiscoverableExternalRoots().filter { it.isRemovable }
                    _existingDeviceFolders.value = repo.listExistingDeviceFolders()
                } finally {
                    _isScanning.value = false
                }
            }
            schedulePassiveRemainingStorageScan(alreadyFreshUris = homescreenUris.toSet(), initialDelayMs = 1500L)
        }
    }

    private fun collectHomescreenUris(): List<String> {
        val snapMap = _homeSnapshot.value?.let { snap ->
            snap.files.map { it.uriString } + snap.recentFiles.map { it.uriString }
        }.orEmpty()
        val liveMain = liveFilteredFiles.value.map { it.file.uriString }
        val liveRecent = recentFiles.value.map { it.file.uriString }
        return (liveMain + liveRecent + snapMap).distinct()
    }

    private fun schedulePassiveRemainingStorageScan(
        alreadyFreshUris: Set<String>,
        initialDelayMs: Long = 1400L
    ) {
        passiveScanJob?.cancel()
        passiveScanJob = viewModelScope.launch {
            if (initialDelayMs > 0L) delay(initialDelayMs)
            scanMutex.withLock {
                try {
                    repo.passiveScanRemainingStorage(alreadyFreshUris = alreadyFreshUris)
                    _externalDiskRoots.value = repo.getDiscoverableExternalRoots().filter { it.isRemovable }
                    _existingDeviceFolders.value = repo.listExistingDeviceFolders()
                    _fragmentationMetrics.value = repo.computeFragmentationMetrics()
                } catch (_: Throwable) {
                }
            }
            runIoBenchmarkInternal()
            refreshWidget()
        }
    }

    private fun currentVaultScopeForWrites(): String {
        return if (_vaultSessionScope.value == VaultSessionScope.DECOY) {
            VaultSessionScope.DECOY.sourceId
        } else {
            VaultSessionScope.REAL.sourceId
        }
    }

    private suspend fun resolveActiveOrWriteDek(sourceId: String = currentVaultScopeForWrites()): SecretKey? {
        pendingDekJob?.join()
        if (sourceId == VaultSessionScope.DECOY.sourceId) {
            return activeVaultDek
        }
        if (_vaultSessionScope.value == VaultSessionScope.REAL && activeVaultDek != null) {
            return activeVaultDek
        }
        val wrapped = preferences.value.realDekKeystoreWrapped
        if (wrapped.isNotBlank()) {
            return withContext(Dispatchers.IO) {
                CryptoManager.unwrapDekWithMasterKey(wrapped)?.let { CryptoManager.dekToSecretKey(it) }
            }
        }
        return null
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

    suspend fun resolveShareableUri(item: IndexedFileEntity): Uri? {
        val dek = if (item.isEncrypted) resolveActiveOrWriteDek(item.sourceId) else null
        return repo.resolveShareableFileUri(item, dek)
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
        passiveScanJob?.cancel()
        viewModelScope.launch {
            if (!force && scanMutex.isLocked) return@launch
            val homescreenUris = collectHomescreenUris()
            scanMutex.withLock {
                _isScanning.value = true
                try {
                    val homeStats = repo.rescanHomescreenDiff(homescreenUris)
                    _externalDiskRoots.value = repo.getDiscoverableExternalRoots().filter { it.isRemovable }
                    _existingDeviceFolders.value = repo.listExistingDeviceFolders()
                    refreshActiveDirectoryIfOpen()
                    refreshWidget()
                    _statusBanner.value = "Homescreen synced (+${homeStats.added} new, ${homeStats.updated} updated). Indexing rest passively..."
                } finally {
                    _isScanning.value = false
                }
            }
            schedulePassiveRemainingStorageScan(alreadyFreshUris = homescreenUris.toSet(), initialDelayMs = 450L)
        }
    }

    fun importUri(uri: Uri, toVault: Boolean = false) {
        viewModelScope.launch {
            val scopeId = currentVaultScopeForWrites()
            val dek = if (toVault) resolveActiveOrWriteDek(scopeId) else null
            val imported = repo.importUriToWorkspace(
                sourceUri = uri,
                encryptToVault = toVault,
                vaultScopeId = scopeId,
                vaultDek = dek
            )
            if (imported != null) {
                refreshActiveDirectoryIfOpen()
                refreshWidget()
                notifyVaultInteraction()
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
                    File(base, name.trim().replace(REGEX_SLASHES, "_")).mkdirs()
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
            val scopeId = currentVaultScopeForWrites()
            val dek = if (encryptToVault) resolveActiveOrWriteDek(scopeId) else null
            val doc = repo.createTextDocument(
                fileName = name,
                content = content,
                encryptToVault = encryptToVault,
                vaultScopeId = scopeId,
                vaultDek = dek
            )
            if (doc != null) {
                refreshActiveDirectoryIfOpen()
                refreshWidget()
                notifyVaultInteraction()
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
            val scopeId = currentVaultScopeForWrites()
            val dek = resolveActiveOrWriteDek(scopeId)
            val count = repo.encryptFilesToVault(targets, deleteOriginal = true, vaultScopeId = scopeId, vaultDek = dek)
            _selectedUris.value = emptySet()
            refreshActiveDirectoryIfOpen()
            refreshWidget()
            notifyVaultInteraction()
            _statusBanner.value = if (count > 0) {
                "Moved $count file(s) to AES-256 Encrypted Vault"
            } else {
                "Unable to move selected files to Vault (cannot remove original)"
            }
        }
    }

    fun encryptSingleFile(uriString: String) {
        viewModelScope.launch {
            val scopeId = currentVaultScopeForWrites()
            val dek = resolveActiveOrWriteDek(scopeId)
            val count = repo.encryptFilesToVault(listOf(uriString), deleteOriginal = true, vaultScopeId = scopeId, vaultDek = dek)
            if (count > 0) {
                refreshActiveDirectoryIfOpen()
                refreshWidget()
                notifyVaultInteraction()
                _statusBanner.value = "Moved to AES-256 Encrypted Vault"
            } else {
                _statusBanner.value = "Unable to move file to Vault (cannot remove original)"
            }
        }
    }

    fun decryptVaultItemToWorkspace(uriString: String) {
        viewModelScope.launch {
            val scopeId = currentVaultScopeForWrites()
            val dek = resolveActiveOrWriteDek(scopeId)
            val out = repo.decryptVaultFileToWorkspace(uriString, removeVaultCopy = true, vaultDek = dek)
            if (out != null) {
                refreshActiveDirectoryIfOpen()
                refreshWidget()
                notifyVaultInteraction()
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
                        .replace(REGEX_SAFE_FILENAME, "_")
                        .ifBlank { "Extracted" }
                    File(base, folderName)
                } else null
            } else null

            val dek = if (current.file.file.isEncrypted) resolveActiveOrWriteDek(current.file.file.sourceId) else null
            val res = repo.extractArchive(
                uriString = current.file.file.uriString,
                fileName = current.file.file.displayName,
                customTargetDir = targetDir,
                vaultDek = dek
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

    fun reorderCustomFolders(orderedIds: List<Long>) {
        viewModelScope.launch {
            prefsRepo.setPinnedFolderOrder(orderedIds)
            scheduleWidgetRefresh()
        }
    }

    private fun applyPinnedFolderOrder(
        folders: List<CustomFolderWithCount>,
        order: List<Long>
    ): List<CustomFolderWithCount> {
        if (order.isEmpty() || folders.size <= 1) return folders
        val rankById = order.withIndex().associate { it.value to it.index }
        return folders.sortedWith(compareBy { rankById[it.folder.id] ?: Int.MAX_VALUE })
    }

    fun openPreviewEntity(entity: IndexedFileEntity, siblings: List<IndexedFileEntity> = emptyList()) {
        val wrapped = FileWithTags(entity, emptyList())
        val wrappedSiblings = siblings.map { FileWithTags(it, emptyList()) }
        handleFileOrVaultTap(wrapped, wrappedSiblings)
    }

    fun handleFileOrVaultTap(item: FileWithTags, siblings: List<FileWithTags> = emptyList()) {
        val nameLower = item.file.displayName.lowercase()
        val mimeLower = item.file.mimeType.lowercase()
        val maybeEncryptedContainer = !item.file.isEncrypted && (
            nameLower.endsWith(".aethervault") ||
                nameLower.endsWith(".zip") ||
                mimeLower == "application/zip" ||
                mimeLower == "application/x-zip-compressed" ||
                mimeLower == "application/vnd.aethervault"
            )
        if (!maybeEncryptedContainer) {
            openPreview(item, siblings)
            return
        }
        viewModelScope.launch {
            val uri = Uri.parse(item.file.uriString)
            val kind = repo.inspectEncryptedContainer(uri, item.file.displayName)
            when (kind) {
                EncryptedContainerKind.AEF2_PORTABLE,
                EncryptedContainerKind.AES_ENCRYPTED_ZIP -> {
                    _decodedPortableResult.value = null
                    _decodeError.value = null
                    _encryptedUnlockTarget.value = EncryptedUnlockTarget(uri, item.file.displayName, kind)
                }
                EncryptedContainerKind.AEF1_DEVICE_VAULT,
                EncryptedContainerKind.AEF3_DEK_VAULT -> {
                    _statusBanner.value = "This container is bound to a device Vault"
                }
                EncryptedContainerKind.NOT_ENCRYPTED -> {
                    openPreview(item, siblings)
                }
            }
        }
    }

    fun inspectAndOpenExternalUri(uri: Uri, displayNameHint: String? = null) {
        viewModelScope.launch {
            val kind = repo.inspectEncryptedContainer(uri, displayNameHint)
            when (kind) {
                EncryptedContainerKind.AEF2_PORTABLE,
                EncryptedContainerKind.AES_ENCRYPTED_ZIP -> {
                    _decodedPortableResult.value = null
                    _decodeError.value = null
                    val label = displayNameHint
                        ?: uri.lastPathSegment?.substringAfterLast('/')
                        ?: "Encrypted Container"
                    _encryptedUnlockTarget.value = EncryptedUnlockTarget(uri, label, kind)
                }
                EncryptedContainerKind.AEF1_DEVICE_VAULT,
                EncryptedContainerKind.AEF3_DEK_VAULT -> {
                    _statusBanner.value = "This file is encrypted for an originating device Vault and cannot be unlocked directly."
                }
                EncryptedContainerKind.NOT_ENCRYPTED -> {
                    _statusBanner.value = "Selected file does not contain portable AetherFiles encryption"
                }
            }
        }
    }

    fun unlockPortableContainer(passphrase: String) {
        val target = _encryptedUnlockTarget.value ?: return
        viewModelScope.launch {
            _isDecodingEncrypted.value = true
            _decodeError.value = null
            val res = repo.decodePortableToPreview(target.uri, passphrase)
            _isDecodingEncrypted.value = false
            res.onSuccess { decoded ->
                _decodedPortableResult.value = decoded
            }.onFailure { err ->
                val raw = err.message.orEmpty()
                _decodeError.value = when {
                    raw.contains("Wrong password", ignoreCase = true) ||
                        raw.contains("AEADBadTagException", ignoreCase = true) ||
                        raw.contains("mac check", ignoreCase = true) -> "Incorrect password or keyword"
                    raw.isNotBlank() -> raw
                    else -> "Incorrect password or unreadable encrypted container"
                }
            }
        }
    }

    fun saveDecodedToWorkspace() {
        val decoded = _decodedPortableResult.value ?: return
        viewModelScope.launch {
            val saved = repo.saveDecodedFilesToWorkspace(decoded.extractedFiles)
            dismissEncryptedUnlock()
            refreshActiveDirectoryIfOpen()
            refreshWidget()
            _statusBanner.value = "Saved ${saved.size} unlocked file(s) to Workspace/Unlocked"
        }
    }

    fun importDecodedToVault() {
        val decoded = _decodedPortableResult.value ?: return
        viewModelScope.launch {
            val scopeId = currentVaultScopeForWrites()
            val dek = resolveActiveOrWriteDek(scopeId)
            val count = repo.importDecodedFilesToVault(decoded.extractedFiles, scopeId, dek)
            dismissEncryptedUnlock()
            refreshWidget()
            notifyVaultInteraction()
            _statusBanner.value = "Encrypted $count unlocked file(s) into Vault"
        }
    }

    fun dismissEncryptedUnlock() {
        _encryptedUnlockTarget.value = null
        _decodedPortableResult.value = null
        _isDecodingEncrypted.value = false
        _decodeError.value = null
        repo.clearDecryptedPreviews()
    }

    fun requestShareItem(item: FileWithTags) {
        _shareSheetTarget.value = item
        notifyVaultInteraction()
    }

    fun dismissShareSheet() {
        _shareSheetTarget.value = null
    }

    suspend fun prepareDecryptedShareUri(item: IndexedFileEntity): Uri? {
        val dek = if (item.isEncrypted) resolveActiveOrWriteDek(item.sourceId) else null
        return repo.resolveShareableFileUri(item, dek)
    }

    suspend fun resolveSingleItemForShare(uriString: String): FileWithTags? {
        val cached = activeFolderFiles.value.firstOrNull { it.file.uriString == uriString }
            ?: vaultFiles.value.firstOrNull { it.file.uriString == uriString }
            ?: filteredFiles.value.firstOrNull { it.file.uriString == uriString }
        if (cached != null) return cached

        val node = _browserNodes.value.firstOrNull {
            it.fileItem?.file?.uriString == uriString ||
                it.localPath?.let { path -> Uri.fromFile(File(path)).toString() } == uriString
        }
        if (node != null) {
            if (node.isDirectory) {
                _statusBanner.value = "Folders cannot be shared directly. Compress to ZIP or select files inside."
                return null
            }
            if (node.fileItem != null) return node.fileItem
            val localFile = node.localPath?.let { File(it) }
            if (localFile != null && localFile.isFile) {
                return buildAdHocFileWithTags(localFile, node.mimeType)
            }
        }

        val fromDb = withContext(Dispatchers.IO) { dao.getFileByUri(uriString) }
        if (fromDb != null) return FileWithTags(fromDb, emptyList())

        val parsed = runCatching { Uri.parse(uriString) }.getOrNull()
        val localPath = if (parsed?.scheme == "file") parsed.path else null
        val localFile = localPath?.let { File(it) }
        if (localFile != null && localFile.isDirectory) {
            _statusBanner.value = "Folders cannot be shared directly. Compress to ZIP or select files inside."
            return null
        }
        if (localFile != null && localFile.isFile) {
            return buildAdHocFileWithTags(localFile, null)
        }
        return null
    }

    /**
     * Resolves a collection of selected [uriStrings] into shareable `content://` URIs
     * (`FileProvider`) and computes their common MIME type for `Intent.ACTION_SEND_MULTIPLE`.
     * Directories and locked Vault files that cannot be decrypted are skipped cleanly.
     */
    suspend fun prepareBatchShare(uriStrings: Collection<String>): BatchSharePayload? {
        if (uriStrings.isEmpty()) return null
        val indexedLookup = (activeFolderFiles.value + vaultFiles.value + filteredFiles.value)
            .associateBy { it.file.uriString }
        val nodeLookup = _browserNodes.value.associateBy { node ->
            node.fileItem?.file?.uriString ?: node.localPath?.let { Uri.fromFile(File(it)).toString() } ?: node.id
        }

        val resolvedUris = mutableListOf<Uri>()
        val resolvedMimes = mutableListOf<String>()
        var skipped = 0

        for (uriStr in uriStrings) {
            val node = nodeLookup[uriStr]
            if (node?.isDirectory == true) {
                skipped++
                continue
            }
            val parsed = runCatching { Uri.parse(uriStr) }.getOrNull()
            if (parsed?.scheme == "file") {
                val f = parsed.path?.let { File(it) }
                if (f != null && f.isDirectory) {
                    skipped++
                    continue
                }
            }

            val knownEntity = indexedLookup[uriStr]?.file
                ?: node?.fileItem?.file
                ?: withContext(Dispatchers.IO) { dao.getFileByUri(uriStr) }
                ?: if (parsed?.scheme == "file") {
                    parsed.path?.let { File(it) }?.takeIf { it.isFile }?.let { buildAdHocFileWithTags(it, node?.mimeType).file }
                } else null

            val shareUri = if (knownEntity != null) {
                val dek = if (knownEntity.isEncrypted) resolveActiveOrWriteDek(knownEntity.sourceId) else null
                repo.resolveShareableFileUri(knownEntity, dek)
            } else {
                repo.getShareableUri(uriStr)
            }

            if (shareUri != null) {
                resolvedUris += shareUri
                resolvedMimes += knownEntity?.mimeType ?: "*/*"
            } else {
                skipped++
            }
        }

        if (resolvedUris.isEmpty()) {
            _statusBanner.value = "No shareable files selected (folders or locked Vault items cannot be shared)."
            return null
        }

        val commonMime = when {
            resolvedMimes.all { it.startsWith("image/") } -> "image/*"
            resolvedMimes.all { it.startsWith("video/") } -> "video/*"
            resolvedMimes.all { it.startsWith("audio/") } -> "audio/*"
            else -> "*/*"
        }
        if (skipped > 0) {
            _statusBanner.value = "Prepared ${resolvedUris.size} file(s) for sharing ($skipped skipped)."
        }
        return BatchSharePayload(uris = resolvedUris, mimeType = commonMime, skippedCount = skipped)
    }

    private fun buildAdHocFileWithTags(file: File, explicitMime: String?): FileWithTags {
        val ext = file.extension.lowercase()
        val mime = explicitMime?.takeIf { it.isNotBlank() && it != "*/*" }
            ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "*/*"
        val category = when {
            mime.startsWith("image/") -> FileCategory.IMAGES
            mime.startsWith("video/") -> FileCategory.VIDEO
            mime.startsWith("audio/") -> FileCategory.AUDIO
            mime == "application/pdf" || ext in setOf("doc", "docx", "txt", "md", "rtf", "odt", "csv") -> FileCategory.DOCUMENTS
            ext in setOf("zip", "rar", "7z", "tar", "gz") -> FileCategory.ARCHIVES
            ext in setOf("kt", "java", "py", "js", "ts", "json", "xml", "html", "css", "sh") -> FileCategory.CODE
            else -> FileCategory.OTHER
        }
        val entity = IndexedFileEntity(
            uriString = Uri.fromFile(file).toString(),
            displayName = file.name,
            parentPath = file.parentFile?.name ?: "Storage",
            sourceType = "LOCAL_WORKSPACE",
            sourceId = "local",
            mimeType = mime,
            category = category.name,
            sizeBytes = file.length(),
            lastModified = file.lastModified(),
            lastAccessedAt = file.lastModified(),
            sha256Hash = "",
            isEncrypted = false,
            isStarred = false,
            isHiddenOrTemp = file.name.startsWith(".")
        )
        return FileWithTags(entity, emptyList())
    }

    suspend fun preparePortableEncryptedShare(
        uriString: String,
        format: PortableExportFormat,
        passphrase: String
    ): Result<Uri> {
        val item = dao.getFileByUri(uriString)
        val dek = if (item?.isEncrypted == true) resolveActiveOrWriteDek(item.sourceId) else null
        val fileResult = repo.exportPortableEncryptedFile(uriString, format, passphrase, dek)
        return fileResult.mapCatching { exported ->
            repo.getShareableUri("", exported) ?: error("Unable to prepare shareable URI")
        }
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
        if (item.file.isEncrypted) notifyVaultInteraction()

        previewLoadJob?.cancel()
        previewLoadJob = viewModelScope.launch {
            val dek = if (item.file.isEncrypted) resolveActiveOrWriteDek(item.file.sourceId) else null
            val mime = item.file.mimeType.lowercase()
            val name = item.file.displayName.lowercase()
            val isPdf = mime == "application/pdf" || name.endsWith(".pdf")
            val isDocx = name.endsWith(".docx") || name.endsWith(".odt") ||
                mime.contains("wordprocessingml") || mime.contains("opendocument.text")
            val isAudio = mime.startsWith("audio/")
            val isVideo = mime.startsWith("video/")
            val isApk = !item.file.isEncrypted && ApkMetadataHelper.isApkFile(item.file.mimeType, item.file.displayName)
            val isArchive = !isDocx && !isApk && (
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
                isArchive = isArchive,
                isApk = isApk
            )

            val text = when {
                isDocx -> repo.readDocxPreview(item.file.uriString, vaultDek = dek)
                isText -> repo.readTextPreview(item.file.uriString, vaultDek = dek)
                else -> null
            }

            val shareUri = if (item.file.isEncrypted) {
                val dec = repo.decryptForPreview(item.file.uriString, dek)
                dec?.let { repo.getShareableUri(item.file.uriString, it) }
            } else {
                repo.getShareableUri(item.file.uriString)
            }

            val apkMetadata = if (isApk) {
                ApkMetadataHelper.loadApkMetadata(app, item.file.uriString, item.file.sizeBytes, item.file.lastModified)
            } else null

            val archiveEntries = if (isArchive) {
                repo.listArchiveEntries(item.file.uriString, item.file.displayName, vaultDek = dek)
            } else emptyList()

            if (mime.startsWith("image/") && shareUri != null) {
                withContext(Dispatchers.IO) {
                    withTimeoutOrNull(1800L) {
                        val req = ImageRequest.Builder(app)
                            .data(shareUri)
                            .size(1280)
                            .build()
                        app.imageLoader.execute(req)
                    }
                }
            }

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
                isApk = isApk,
                apkMetadata = apkMetadata,
                archiveEntries = archiveEntries
            )
        }
    }

    fun installApk(item: IndexedFileEntity) {
        viewModelScope.launch {
            val shareUri = resolveShareableUri(item)
            when (val res = ApkMetadataHelper.launchNativeApkInstaller(app, item.uriString, shareUri)) {
                ApkInstallResult.Launched -> Unit
                ApkInstallResult.PermissionSettingsOpened -> {
                    _statusBanner.value = "Allow 'Install unknown apps' for AetherFiles, then tap Install again."
                }
                is ApkInstallResult.Failed -> {
                    _statusBanner.value = "Unable to launch package installer: ${res.reason}"
                }
            }
        }
    }

    fun closePreview() {
        previewLoadJob?.cancel()
        _previewState.value = null
        _previewSiblings.value = emptyList()
        repo.clearDecryptedPreviews()
    }

    /**
     * Resolves a file deep-linked from the Glance home-screen widget and dispatches the
     * requested action (`preview`, `rename`, `share`, `encrypt`, `decrypt`) while enforcing
     * Vault authentication whenever encrypted items are protected.
     */
    fun handleWidgetFileIntent(
        uriString: String,
        action: String?,
        onNavigateToTab: (String) -> Unit,
        onRequestRename: (String, String) -> Unit,
        onRequestVaultDecrypt: (String) -> Unit
    ) {
        viewModelScope.launch {
            val item = resolveWidgetFileItem(uriString)
            if (item == null) {
                _statusBanner.value = "Selected file is no longer available"
                scheduleWidgetRefresh(delayMs = 0L)
                return@launch
            }
            val currentPrefs = preferences.value
            val normalizedAction = action?.lowercase()?.ifBlank { "preview" } ?: "preview"
            if (item.file.isEncrypted) {
                onNavigateToTab("vault")
                val locked = currentPrefs.isVaultAuthRequired && !_isVaultUnlocked.value
                if (normalizedAction == "decrypt") {
                    if (currentPrefs.isVaultAuthRequired) {
                        onRequestVaultDecrypt(item.file.uriString)
                    } else {
                        decryptVaultItemToWorkspace(item.file.uriString)
                    }
                    return@launch
                }
                if (locked) {
                    _statusBanner.value = "Unlock Vault to access ${item.file.displayName}"
                    return@launch
                }
                val siblings = vaultFiles.value.ifEmpty { listOf(item) }
                when (normalizedAction) {
                    "rename" -> {
                        openPreview(item, siblings)
                        onRequestRename(item.file.uriString, item.file.displayName)
                    }
                    "share" -> {
                        openPreview(item, siblings)
                        requestShareItem(item)
                    }
                    else -> openPreview(item, siblings)
                }
            } else {
                onNavigateToTab("files")
                val siblings = activeFolderFiles.value.ifEmpty { filteredFiles.value }.ifEmpty { listOf(item) }
                when (normalizedAction) {
                    "rename" -> {
                        openPreview(item, siblings)
                        onRequestRename(item.file.uriString, item.file.displayName)
                    }
                    "share" -> {
                        openPreview(item, siblings)
                        requestShareItem(item)
                    }
                    "encrypt" -> encryptSingleFile(item.file.uriString)
                    else -> handleFileOrVaultTap(item, siblings)
                }
            }
        }
    }

    private suspend fun resolveWidgetFileItem(uriString: String): FileWithTags? {
        val resolved = resolveSingleItemForShare(uriString) ?: return null
        if (resolved.tags.isNotEmpty()) return resolved
        val dbWithTags = withContext(Dispatchers.IO) {
            dao.getFilesWithTagsByUris(listOf(resolved.file.uriString)).firstOrNull()
        }
        return dbWithTags ?: resolved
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

    // Vault Locking, DEK Wrapping, Decoy Mode & Auto-Lock
    fun notifyVaultInteraction() {
        autoLockJob?.cancel()
        val pref = preferences.value
        if (_isVaultUnlocked.value && pref.isVaultAuthRequired && pref.vaultAutoLockSeconds > 0) {
            autoLockJob = viewModelScope.launch {
                delay(pref.vaultAutoLockSeconds * 1000L)
                lockVault()
            }
        }
    }

    fun onVaultTabLeft() {
        val pref = preferences.value
        if (!pref.isVaultAuthRequired) return
        if (pref.vaultAutoLockSeconds == 0) {
            lockVault()
        } else {
            notifyVaultInteraction()
        }
    }

    fun suppressNextBackgroundLock(durationMs: Long = 30_000L) {
        suppressBackgroundLockUntilMs = System.currentTimeMillis() + durationMs
    }

    fun onScreenTurnedOff() {
        suppressBackgroundLockUntilMs = 0L
        backgroundedAtMs = 0L
        if (preferences.value.isVaultAuthRequired) {
            lockVault()
        }
    }

    fun onAppBackgrounded() {
        val now = System.currentTimeMillis()
        if (now <= suppressBackgroundLockUntilMs) {
            return
        }
        backgroundedAtMs = now
        val pref = preferences.value
        if (pref.isVaultAuthRequired && pref.vaultAutoLockSeconds == 0) {
            lockVault()
        }
    }

    fun onAppResumed() {
        refreshPermissionState()
        val now = System.currentTimeMillis()
        val wasSuppressed = now <= suppressBackgroundLockUntilMs
        suppressBackgroundLockUntilMs = 0L
        val pref = preferences.value
        val bgAt = backgroundedAtMs
        backgroundedAtMs = 0L
        if (wasSuppressed && bgAt == 0L) {
            notifyVaultInteraction()
            return
        }
        if (_isVaultUnlocked.value && pref.isVaultAuthRequired && bgAt > 0L) {
            val elapsedMs = now - bgAt
            if (elapsedMs >= pref.vaultAutoLockSeconds * 1000L) {
                lockVault()
            } else {
                notifyVaultInteraction()
            }
        }
    }

    fun verifyVaultPin(pin: String): Boolean {
        val pref = preferences.value
        if (!pref.hasVaultPin) return false
        return CryptoManager.hashPasscode(pin, pref.vaultPasscodeSalt) == pref.vaultPasscodeHash
    }

    fun unlockVaultWithBiometricSuccess() {
        val pref = preferences.value
        _vaultSessionScope.value = VaultSessionScope.REAL
        _isVaultUnlocked.value = true
        pendingDekJob?.cancel()
        pendingDekJob = viewModelScope.launch(Dispatchers.IO) {
            val resolvedKey = if (pref.realDekKeystoreWrapped.isNotBlank()) {
                CryptoManager.unwrapDekWithMasterKey(pref.realDekKeystoreWrapped)
                    ?.let { CryptoManager.dekToSecretKey(it) }
            } else {
                null
            }
            activeVaultDek = resolvedKey
            if (resolvedKey != null) {
                val promoted = repo.promotePendingVaultEntries(resolvedKey)
                if (promoted > 0) {
                    _statusBanner.value = "Sealed $promoted staged LAN file(s) into PIN Vault"
                }
            }
        }
        notifyVaultInteraction()
    }

    fun unlockVaultWithPin(pin: String): Boolean {
        val pref = preferences.value
        if (pref.hasVaultPin && CryptoManager.hashPasscode(pin, pref.vaultPasscodeSalt) == pref.vaultPasscodeHash) {
            _vaultSessionScope.value = VaultSessionScope.REAL
            _isVaultUnlocked.value = true
            pendingDekJob?.cancel()
            pendingDekJob = viewModelScope.launch(Dispatchers.IO) {
                val unwrapped = if (pref.wrappedRealDek.isNotBlank() && pref.realPinKdfSalt.isNotBlank()) {
                    CryptoManager.unwrapDekWithPassphrase(pref.wrappedRealDek, pin, pref.realPinKdfSalt)
                } else {
                    null
                }
                val resolvedKey = if (unwrapped != null) {
                    CryptoManager.dekToSecretKey(unwrapped)
                } else {
                    // Seamless one-time upgrade of legacy PIN-only Vault to PIN-wrapped DEK
                    val newRaw = prefsRepo.setVaultPinAndWrapDek(pin, existingRawDek = null)
                    val newKey = CryptoManager.dekToSecretKey(newRaw)
                    repo.migrateVaultFilesToKey(VaultSessionScope.REAL.sourceId, oldDek = null, newDek = newKey)
                    newKey
                }
                activeVaultDek = resolvedKey
                val promoted = repo.promotePendingVaultEntries(resolvedKey)
                if (promoted > 0) {
                    _statusBanner.value = "Sealed $promoted staged LAN file(s) into PIN Vault"
                }
            }
            notifyVaultInteraction()
            return true
        }
        if (pref.hasDecoyPin && CryptoManager.hashPasscode(pin, pref.decoyPasscodeSalt) == pref.decoyPasscodeHash) {
            _vaultSessionScope.value = VaultSessionScope.DECOY
            _isVaultUnlocked.value = true
            pendingDekJob?.cancel()
            pendingDekJob = viewModelScope.launch(Dispatchers.IO) {
                val unwrapped = CryptoManager.unwrapDekWithPassphrase(pref.wrappedDecoyDek, pin, pref.decoyPinKdfSalt)
                activeVaultDek = unwrapped?.let { CryptoManager.dekToSecretKey(it) }
            }
            notifyVaultInteraction()
            return true
        }
        return false
    }

    fun lockVault() {
        autoLockJob?.cancel()
        pendingDekJob?.cancel()
        if (preferences.value.isVaultAuthRequired) {
            _isVaultUnlocked.value = false
            _vaultSessionScope.value = VaultSessionScope.LOCKED
            activeVaultDek?.let { key -> runCatching { key.destroy() } }
            activeVaultDek = null
        }
        if (_previewState.value?.file?.file?.isEncrypted == true) {
            _previewState.value = null
            _previewSiblings.value = emptyList()
        }
        repo.clearDecryptedPreviews()
        repo.clearShareExports()
    }

    fun setVaultPin(pin: String) {
        if (pin.length < 4) return
        val pref = preferences.value
        if (pref.hasDecoyPin && CryptoManager.hashPasscode(pin, pref.decoyPasscodeSalt) == pref.decoyPasscodeHash) {
            _statusBanner.value = "Vault PIN cannot match your Decoy Vault PIN"
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            pendingDekJob?.join()
            val existingRawDek = pref.realDekKeystoreWrapped.takeIf { it.isNotBlank() }
                ?.let { CryptoManager.unwrapDekWithMasterKey(it) }
            val newRaw = prefsRepo.setVaultPinAndWrapDek(pin, existingRawDek)
            val newKey = CryptoManager.dekToSecretKey(newRaw)
            if (existingRawDek == null) {
                repo.migrateVaultFilesToKey(VaultSessionScope.REAL.sourceId, oldDek = null, newDek = newKey)
            }
            activeVaultDek = newKey
            _vaultSessionScope.value = VaultSessionScope.REAL
            _isVaultUnlocked.value = true
            withContext(Dispatchers.Main) { notifyVaultInteraction() }
            _statusBanner.value = "Vault PIN enabled with PBKDF2-wrapped encryption key"
        }
    }

    fun clearVaultPin() {
        viewModelScope.launch(Dispatchers.IO) {
            pendingDekJob?.join()
            val oldKey = resolveActiveOrWriteDek(VaultSessionScope.REAL.sourceId)
            repo.migrateVaultFilesToKey(VaultSessionScope.REAL.sourceId, oldDek = oldKey, newDek = null)
            prefsRepo.clearVaultPin()
            activeVaultDek = null
            if (!preferences.value.biometricEnabled) {
                _vaultSessionScope.value = VaultSessionScope.REAL
                _isVaultUnlocked.value = true
            }
            _statusBanner.value = "Vault PIN removed"
        }
    }

    fun setDecoyPin(pin: String) {
        if (pin.length < 4) return
        val pref = preferences.value
        if (pref.hasVaultPin && CryptoManager.hashPasscode(pin, pref.vaultPasscodeSalt) == pref.vaultPasscodeHash) {
            _statusBanner.value = "Decoy PIN must differ from your primary Vault PIN"
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val rawDecoy = prefsRepo.setDecoyPinAndWrapDek(pin)
            val newDecoyKey = CryptoManager.dekToSecretKey(rawDecoy)
            repo.migrateVaultFilesToKey(VaultSessionScope.DECOY.sourceId, oldDek = null, newDek = newDecoyKey)
            _statusBanner.value = "Decoy Vault PIN saved"
        }
    }

    fun clearDecoyPin() {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.clearDecoyPin()
            _statusBanner.value = "Decoy Vault PIN cleared"
        }
    }

    fun setVaultAutoLockSeconds(seconds: Int) {
        viewModelScope.launch {
            prefsRepo.setVaultAutoLockSeconds(seconds)
            notifyVaultInteraction()
        }
    }

    fun setVaultFlagSecureEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setVaultFlagSecureEnabled(enabled)
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setBiometricEnabled(enabled)
            if (!enabled && !preferences.value.hasVaultPin) {
                _vaultSessionScope.value = VaultSessionScope.REAL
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
        autoSync: Boolean,
        encryptBeforeUpload: Boolean = false,
        cloudPassphrase: String = ""
    ) {
        viewModelScope.launch {
            val encrypted = CryptoManager.encryptString(secret)
            val encryptedPass = if (cloudPassphrase.isNotBlank()) CryptoManager.encryptString(cloudPassphrase) else ""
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
                statusMessage = if (encryptBeforeUpload) "Configured (E2EE Upload)" else "Configured",
                encryptBeforeUpload = encryptBeforeUpload,
                encryptedCloudPassphrase = encryptedPass
            )
            dao.upsertCloudConnection(entity)
            _statusBanner.value = "Saved ${entity.displayName} connection"
        }
    }

    fun updateCloudConnectionE2ee(
        conn: CloudConnectionEntity,
        encryptBeforeUpload: Boolean,
        passphrase: String? = null
    ) {
        viewModelScope.launch {
            val encodedPass = if (passphrase != null) {
                if (passphrase.isBlank()) "" else CryptoManager.encryptString(passphrase)
            } else {
                conn.encryptedCloudPassphrase
            }
            dao.updateCloudConnection(
                conn.copy(
                    encryptBeforeUpload = encryptBeforeUpload,
                    encryptedCloudPassphrase = encodedPass,
                    statusMessage = if (encryptBeforeUpload) "E2EE Upload Enabled" else "Standard Transfer"
                )
            )
            _statusBanner.value = if (encryptBeforeUpload) {
                "Enabled client-side E2EE before upload for ${conn.displayName}"
            } else {
                "Disabled client-side E2EE upload for ${conn.displayName}"
            }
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

    fun browseCloudConnection(conn: CloudConnectionEntity, subPath: String = "") {
        viewModelScope.launch {
            _activeRemoteConn.value = conn
            _remoteSubPath.value = subPath.trim('/')
            _isRemoteLoading.value = true
            val res = remoteService.testAndList(conn, subPath)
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

    fun browseCloudSubfolder(entry: RemoteEntry) {
        val conn = _activeRemoteConn.value ?: return
        if (!entry.isDirectory) return
        val current = _remoteSubPath.value.trim('/')
        val next = if (current.isEmpty()) entry.name else "$current/${entry.name}"
        browseCloudConnection(conn, next)
    }

    fun navigateUpRemote() {
        val conn = _activeRemoteConn.value ?: return
        val current = _remoteSubPath.value.trim('/')
        if (current.isEmpty()) return
        val parent = current.substringBeforeLast('/', "")
        browseCloudConnection(conn, parent)
    }

    fun createRemoteSubfolder(folderName: String) {
        val conn = _activeRemoteConn.value ?: return
        viewModelScope.launch {
            _isRemoteLoading.value = true
            val res = remoteService.createRemoteDirectory(conn, _remoteSubPath.value, folderName)
            res.onSuccess {
                _statusBanner.value = "Created folder '$folderName' on ${conn.displayName}"
                browseCloudConnection(conn, _remoteSubPath.value)
            }.onFailure { err ->
                _isRemoteLoading.value = false
                _statusBanner.value = "Failed creating remote folder: ${err.message}"
            }
        }
    }

    fun inspectRemoteEntry(entry: RemoteEntry) {
        val conn = _activeRemoteConn.value ?: return
        viewModelScope.launch {
            _isRemoteLoading.value = true
            val res = remoteService.inspectRemoteEntry(conn, entry)
            _isRemoteLoading.value = false
            res.onSuccess { details ->
                _inspectedRemoteDetails.value = details
            }.onFailure { err ->
                _statusBanner.value = "Inspect failed: ${err.message}"
            }
        }
    }

    fun dismissRemoteDetails() {
        _inspectedRemoteDetails.value = null
    }

    fun generateSshKeyPair(type: SshKeyType, comment: String = "aetherfiles@android") {
        viewModelScope.launch(Dispatchers.Default) {
            val key = runCatching { SshKeyManager.generateSshKeyPair(type, comment) }
                .onFailure { _statusBanner.value = "SSH key generation failed: ${it.message}" }
                .getOrNull()
            _generatedSshKey.value = key
        }
    }

    fun clearGeneratedSshKey() {
        _generatedSshKey.value = null
    }

    fun saveConnectionSshKey(
        conn: CloudConnectionEntity,
        authMode: SshAuthMode,
        privateKeyPem: String,
        passphrase: String?
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            if (authMode == SshAuthMode.PASSWORD) {
                dao.updateCloudConnection(
                    conn.copy(
                        authMode = SshAuthMode.PASSWORD.name,
                        encryptedSshPrivateKey = "",
                        sshPublicKeyFingerprint = "",
                        statusMessage = "Password auth configured"
                    )
                )
                _statusBanner.value = "Switched ${conn.displayName} to password authentication"
                return@launch
            }
            val cleanPem = privateKeyPem.trim()
            if (cleanPem.isBlank() && conn.encryptedSshPrivateKey.isNotBlank()) {
                val nextSecret = if (!passphrase.isNullOrBlank()) {
                    CryptoManager.encryptString(passphrase)
                } else {
                    conn.encryptedSecret
                }
                dao.updateCloudConnection(
                    conn.copy(
                        authMode = SshAuthMode.SSH_KEY.name,
                        encryptedSecret = nextSecret,
                        statusMessage = "SSH Key auth active"
                    )
                )
                _statusBanner.value = "Updated SSH key settings for ${conn.displayName}"
                return@launch
            }
            val validation = SshKeyManager.validateAndInspectPrivateKey(cleanPem, passphrase)
            validation.onSuccess { fp ->
                val encKey = CryptoManager.encryptString(cleanPem)
                val encPass = if (passphrase.isNullOrBlank()) "" else CryptoManager.encryptString(passphrase)
                dao.updateCloudConnection(
                    conn.copy(
                        authMode = SshAuthMode.SSH_KEY.name,
                        encryptedSshPrivateKey = encKey,
                        sshPublicKeyFingerprint = fp,
                        encryptedSecret = encPass,
                        statusMessage = "SSH Key ready ($fp)"
                    )
                )
                _generatedSshKey.value = null
                _statusBanner.value = "SSH key sealed in Keystore for ${conn.displayName}"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Invalid SSH private key"
            }
        }
    }

    fun updateConnectionSyncAndScope(
        conn: CloudConnectionEntity,
        direction: SyncDirection,
        conflictPolicy: SyncConflictPolicy,
        scopeMode: ProtocolScopeMode,
        scopedFolders: List<ProtocolFolderTarget>,
        backupVaultEnabled: Boolean,
        e2eePassphraseOpt: String? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val nextPass = when {
                e2eePassphraseOpt == null -> conn.encryptedCloudPassphrase
                e2eePassphraseOpt.isBlank() -> ""
                else -> CryptoManager.encryptString(e2eePassphraseOpt)
            }
            if (backupVaultEnabled && nextPass.isBlank()) {
                _statusBanner.value = "Set an E2EE passphrase before enabling Vault backup"
                return@launch
            }
            dao.updateCloudConnection(
                conn.copy(
                    syncDirection = direction.name,
                    conflictPolicy = conflictPolicy.name,
                    scopeMode = scopeMode.name,
                    scopedFoldersJson = FolderScopeResolver.encodeTargets(scopedFolders),
                    backupVaultEnabled = backupVaultEnabled,
                    encryptedCloudPassphrase = nextPass,
                    statusMessage = "${direction.label} • ${scopeMode.label}"
                )
            )
            _statusBanner.value = "Updated sync rules for ${conn.displayName}"
        }
    }

    fun syncConnectionNow(conn: CloudConnectionEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val engine = TwoWaySyncEngine(
                context = app,
                database = app.database,
                prefsRepo = prefsRepo,
                remoteService = remoteService,
                fileRepo = repo,
                activeVaultDekProvider = app.activeRealVaultDekProvider
            )
            _statusBanner.value = "Syncing ${conn.displayName}..."
            val res = engine.syncConnection(conn)
            res.onSuccess { summary ->
                dao.updateCloudConnection(
                    conn.copy(
                        lastSyncedAt = System.currentTimeMillis(),
                        statusMessage = summary.formatStatus()
                    )
                )
                refreshWidget()
                _statusBanner.value = "${conn.displayName}: ${summary.formatStatus()}"
            }.onFailure { err ->
                dao.updateCloudConnection(
                    conn.copy(statusMessage = "Sync failed: ${err.message?.take(60) ?: "Error"}")
                )
                _statusBanner.value = "Sync failed: ${err.message}"
            }
        }
    }

    fun updateDlnaConfig(
        scopeMode: ProtocolScopeMode,
        selectedFolders: List<ProtocolFolderTarget>,
        allowVideo: Boolean,
        allowAudio: Boolean,
        allowImages: Boolean,
        serverName: String
    ) {
        viewModelScope.launch {
            prefsRepo.updateDlnaConfig(
                scopeMode = scopeMode,
                selectedFolders = selectedFolders,
                allowVideo = allowVideo,
                allowAudio = allowAudio,
                allowImages = allowImages,
                serverName = serverName
            )
            DlnaMediaService.refreshIfRunning(app)
            _statusBanner.value = "DLNA sharing rules updated"
        }
    }

    fun updateLanConfig(
        shareScopeMode: ProtocolScopeMode,
        sharedFolders: List<ProtocolFolderTarget>,
        inboxFolder: ProtocolFolderTarget?,
        autoSealToVault: Boolean,
        autoAcceptTrustedPeers: Boolean
    ) {
        viewModelScope.launch {
            prefsRepo.updateLanConfig(
                shareScopeMode = shareScopeMode,
                sharedFolders = sharedFolders,
                inboxFolder = inboxFolder,
                autoSealToVault = autoSealToVault,
                autoAcceptTrustedPeers = autoAcceptTrustedPeers
            )
            _statusBanner.value = "LAN sharing & inbox preferences updated"
        }
    }

    fun renameTrustedLanPeer(fingerprint: String, newName: String) {
        viewModelScope.launch {
            prefsRepo.renameTrustedLanPeer(fingerprint, newName)
        }
    }

    suspend fun registerScopedSafTarget(treeUri: Uri): ProtocolFolderTarget? {
        return withContext(Dispatchers.IO) {
            repo.takePersistableSafReadWrite(treeUri)
            val doc = androidx.documentfile.provider.DocumentFile.fromTreeUri(app, treeUri) ?: return@withContext null
            val label = doc.name?.takeIf { it.isNotBlank() } ?: "External Folder"
            repo.mountSafTree(treeUri)
            ProtocolFolderTarget(
                id = "saf:$treeUri",
                kind = FolderTargetKind.SAF_TREE,
                pathOrUri = treeUri.toString(),
                label = "SAF: $label"
            )
        }
    }

    fun closeRemoteBrowser() {
        _activeRemoteConn.value = null
        _remoteEntries.value = emptyList()
        _remoteSubPath.value = ""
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
                val isAef2 = withContext(Dispatchers.IO) {
                    destFile.exists() &&
                        destFile.inputStream().use { CryptoManager.inspectFormat(it) } == AetherFileFormat.AEF2_PORTABLE_PASSPHRASE
                }
                if (isAef2) {
                    val savedPass = CryptoManager.decryptString(conn.encryptedCloudPassphrase)
                    val decRes = if (savedPass.isNotBlank()) {
                        repo.tryDecryptDownloadedCloudFile(destFile, savedPass)
                    } else {
                        Result.failure(IllegalStateException("Passphrase required"))
                    }
                    decRes.onSuccess { plainFile ->
                        dao.insertTransferRecord(
                            TransferRecordEntity(
                                direction = "DOWNLOAD",
                                fileName = plainFile.name,
                                sizeBytes = plainFile.length(),
                                peerOrProvider = conn.displayName,
                                isEncrypted = true,
                                status = "Downloaded & Decrypted"
                            )
                        )
                        repo.rescanAllSources()
                        refreshWidget()
                        _statusBanner.value = "Downloaded & decrypted ${plainFile.name} to CloudDownloads"
                    }.onFailure {
                        dao.insertTransferRecord(
                            TransferRecordEntity(
                                direction = "DOWNLOAD",
                                fileName = entry.name,
                                sizeBytes = destFile.length(),
                                peerOrProvider = conn.displayName,
                                isEncrypted = true,
                                status = "Downloaded (Locked)"
                            )
                        )
                        repo.rescanAllSources()
                        refreshWidget()
                        _decodedPortableResult.value = null
                        _decodeError.value = null
                        _encryptedUnlockTarget.value = EncryptedUnlockTarget(
                            uri = Uri.fromFile(destFile),
                            displayName = destFile.name,
                            kind = EncryptedContainerKind.AEF2_PORTABLE
                        )
                    }
                } else {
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
                }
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
            if (conn.encryptBeforeUpload) {
                val pass = CryptoManager.decryptString(conn.encryptedCloudPassphrase)
                if (pass.isBlank()) {
                    _statusBanner.value = "Configure an E2EE passphrase on ${conn.displayName} before encrypted upload"
                    return@launch
                }
                val staged = runCatching {
                    repo.stageEncryptedForCloudUpload(
                        localFile = localFile,
                        displayName = fileEntity.displayName,
                        mimeType = fileEntity.mimeType,
                        passphrase = pass
                    )
                }.getOrElse { err ->
                    _statusBanner.value = "Encryption staging failed: ${err.message}"
                    return@launch
                }
                try {
                    val res = remoteService.uploadFile(conn, staged, "application/octet-stream")
                    res.onSuccess {
                        dao.insertTransferRecord(
                            TransferRecordEntity(
                                direction = "UPLOAD",
                                fileName = "${fileEntity.displayName}.aethervault",
                                sizeBytes = staged.length(),
                                peerOrProvider = conn.displayName,
                                isEncrypted = true,
                                status = "Uploaded (E2EE)"
                            )
                        )
                        _statusBanner.value = "Encrypted & uploaded ${fileEntity.displayName} to ${conn.displayName}"
                    }.onFailure {
                        _statusBanner.value = "Upload failed: ${it.message}"
                    }
                } finally {
                    staged.delete()
                }
            } else {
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
    }

    /** Enqueues an immediate one-shot [CloudSyncWorker] run across auto-sync SFTP/WebDAV mounts. */
    fun triggerBackgroundSyncNow() {
        CloudSyncWorker.triggerImmediateSync(app)
        _statusBanner.value = "Background SFTP / WebDAV sync queued"
    }

    // LAN E2EE & DLNA
    fun toggleLanServer() {
        if (lanState.value.isServerRunning) lanManager.stopLanNode()
        else lanManager.startLanNode()
    }

    fun regenerateLanPin() = lanManager.regeneratePin()

    fun regenerateLanQr() = lanManager.regenerateQrSession()

    fun respondToIncomingLanTransfer(
        requestId: String,
        accept: Boolean,
        rememberPeer: Boolean,
        senderName: String,
        peerFingerprint: String
    ) {
        lanManager.respondToIncomingTransfer(requestId, accept)
        if (accept && rememberPeer && peerFingerprint.isNotBlank()) {
            viewModelScope.launch {
                prefsRepo.rememberTrustedLanPeer(
                    TrustedLanPeer(
                        peerId = peerFingerprint,
                        deviceName = senderName,
                        publicKeyFingerprint = peerFingerprint,
                        lastPairedAtMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun removeTrustedLanPeer(fingerprint: String) {
        viewModelScope.launch {
            prefsRepo.removeTrustedLanPeer(fingerprint)
        }
    }

    fun cancelActiveLanTransfer() {
        lanManager.cancelActiveTransfer()
    }

    fun sendBatchOverLanInteractive(
        host: String,
        port: Int,
        peerDisplayName: String,
        fileEntities: List<IndexedFileEntity>
    ) {
        viewModelScope.launch {
            val sendItems = fileEntities.mapNotNull { entity ->
                val f = Uri.parse(entity.uriString).path?.let { File(it) }
                if (f != null && f.exists()) LanSendItem(f, entity.displayName) else null
            }
            if (sendItems.isEmpty()) {
                _statusBanner.value = "Select local file(s) to send over LAN"
                return@launch
            }
            val res = lanManager.sendEncryptedBatchInteractive(host, port, peerDisplayName, sendItems)
            res.onSuccess {
                _statusBanner.value = "Sent ${sendItems.size} file(s) via ECDH E2EE"
            }.onFailure { err ->
                _statusBanner.value = "LAN transfer failed: ${err.message}"
            }
        }
    }

    fun sendBatchOverLanQr(
        qrPayload: LanQrPayload,
        fileEntities: List<IndexedFileEntity>
    ) {
        viewModelScope.launch {
            val sendItems = fileEntities.mapNotNull { entity ->
                val f = Uri.parse(entity.uriString).path?.let { File(it) }
                if (f != null && f.exists()) LanSendItem(f, entity.displayName) else null
            }
            if (sendItems.isEmpty()) {
                _statusBanner.value = "Select local file(s) to send over LAN"
                return@launch
            }
            val res = lanManager.sendEncryptedBatchViaQr(qrPayload, sendItems)
            res.onSuccess {
                _statusBanner.value = "Sent ${sendItems.size} file(s) via QR E2EE"
            }.onFailure { err ->
                _statusBanner.value = "QR transfer failed: ${err.message}"
            }
        }
    }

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
        val st = dlnaStatus.value
        if (st.isRunning || st.isInitializing) {
            DlnaMediaService.stop(app)
        } else {
            DlnaMediaService.start(app)
        }
    }

    // Preferences & Workspace Customization
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch {
        prefsRepo.setThemeMode(mode)
        scheduleWidgetRefresh()
    }

    fun setAccentPreset(preset: AccentPreset) = viewModelScope.launch {
        prefsRepo.setAccentPreset(preset)
        scheduleWidgetRefresh()
    }

    fun setGlassIntensity(intensity: GlassIntensity) = viewModelScope.launch {
        prefsRepo.setGlassIntensity(intensity)
        scheduleWidgetRefresh()
    }

    fun setLayoutMode(mode: WorkspaceLayoutMode) = viewModelScope.launch { prefsRepo.setLayoutMode(mode) }
    fun setItemsPerPage(count: Int) = viewModelScope.launch {
        prefsRepo.setItemsPerPage(count)
        _pageMultiplier.value = 1
    }

    fun setCustomColor(slot: CustomColorSlot, argb: Long?) = viewModelScope.launch {
        prefsRepo.setCustomColor(slot, argb)
        scheduleWidgetRefresh(delayMs = 240L)
    }

    fun resetCustomColors() = viewModelScope.launch {
        prefsRepo.resetCustomColors()
        scheduleWidgetRefresh()
    }
    fun setShowHiddenFiles(show: Boolean) = viewModelScope.launch {
        prefsRepo.setShowHiddenFiles(show)
        refreshActiveDirectoryIfOpen()
    }
    fun updateModules(recent: Boolean, folders: Boolean, banner: Boolean) =
        viewModelScope.launch { prefsRepo.updateModuleVisibility(recent, folders, banner) }
    fun setGestureActions(right: SwipeGestureAction, left: SwipeGestureAction) =
        viewModelScope.launch { prefsRepo.setGestureActions(right, left) }

    fun completeOnboardingAndLegal() = viewModelScope.launch {
        prefsRepo.completeOnboardingAndLegal(adAcknowledged = true)
    }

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
        app.activeRealVaultDekProvider = null
        app.adMobCoordinator.clearCachedAds()
    }

    private fun scheduleWidgetRefresh(delayMs: Long = 160L) {
        widgetRefreshJob?.cancel()
        widgetRefreshJob = viewModelScope.launch(Dispatchers.IO) {
            if (delayMs > 0L) delay(delayMs)
            refreshWidget()
        }
    }

    private suspend fun refreshWidget() {
        withContext(Dispatchers.IO) {
            runCatching { AetherWidget().updateAll(app) }
        }
    }

    private companion object {
        val REGEX_SLASHES = Regex("[/\\\\]")
        val REGEX_SAFE_FILENAME = Regex("[^a-zA-Z0-9._ -]")
    }
}

private data class PagedQueryParams(
    val includeHidden: Boolean,
    val category: FileCategory?,
    val tagId: Long?,
    val query: String,
    val limit: Int
)
