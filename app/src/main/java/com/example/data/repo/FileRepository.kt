package com.example.data.repo

import android.Manifest
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import org.json.JSONObject
import com.example.data.archive.ArchiveEntryInfo
import com.example.data.archive.ArchiveManager
import com.example.data.db.AetherDao
import com.example.data.db.AetherDatabase
import com.example.data.db.CategoryStorageStat
import com.example.data.db.CloudConnectionEntity
import com.example.data.db.CustomFolderEntity
import com.example.data.db.CustomFolderItemCrossRef
import com.example.data.db.CustomFolderWithCount
import com.example.data.db.FileTagCrossRef
import com.example.data.db.FileWithTags
import com.example.data.db.IndexedFileEntity
import com.example.data.db.MountedRootEntity
import com.example.data.db.TagEntity
import com.example.data.db.TransferRecordEntity
import com.example.data.mime.FileCategory
import com.example.data.mime.MimeDetector
import com.example.data.prefs.ProtocolFolderTarget
import com.example.security.AetherFileFormat
import com.example.security.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import java.util.zip.Deflater
import javax.crypto.SecretKey

data class StorageVolumeInfo(
    val id: String,
    val label: String,
    val isRemovable: Boolean,
    val totalBytes: Long,
    val availableBytes: Long,
    val isMountedInApp: Boolean,
    val treeUri: String?,
    val rootPath: String? = null
)

data class BrowserNode(
    val id: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val mimeType: String,
    val childCount: Int = 0,
    val fileItem: FileWithTags? = null,
    val localPath: String? = null,
    val documentUri: String? = null
)

data class IoBenchmarkResult(
    val timestamp: Long = System.currentTimeMillis(),
    val writeSpeedMbPs: Float,
    val readSpeedMbPs: Float,
    val randomAccessLatencyMs: Float
)

data class FragmentationMetrics(
    val fragmentationPercent: Int,
    val dbFreelistPercent: Int,
    val smallFileRatioPercent: Int,
    val avgFileSizeBytes: Long,
    val maxDirectoryDepth: Int,
    val totalIndexedCount: Int,
    val scatterStatus: String
)

data class DefragmentationResult(
    val filesCompacted: Int,
    val orphanTempCleanedBytes: Long,
    val dbPagesFreed: Int,
    val beforePercent: Int,
    val afterPercent: Int
)

data class DestinationFolderEntry(
    val pathOrUri: String,
    val label: String,
    val isSafUri: Boolean
)

data class IndexSyncStats(
    val added: Int,
    val updated: Int,
    val removed: Int,
    val total: Int
)

data class ExternalRootDescriptor(
    val sourceId: String,
    val label: String,
    val rootDir: File,
    val isRemovable: Boolean
)

private data class VaultMeta(
    val displayName: String,
    val mimeType: String,
    val origDirPath: String?,
    val sha256Hash: String
)

data class StorageHealthSummary(
    val totalDeviceBytes: Long,
    val availableDeviceBytes: Long,
    val usedDeviceBytes: Long,
    val usedPercent: Int,
    val workspaceBytes: Long,
    val vaultBytes: Long,
    val duplicateReclaimableBytes: Long,
    val duplicateGroupCount: Int,
    val healthStatus: String,
    val categoryStats: List<CategoryStorageStat>,
    val volumes: List<StorageVolumeInfo>
)

enum class PortableExportFormat(val label: String, val extension: String) {
    AETHER_VAULT("AetherVault (.aethervault)", "aethervault"),
    AES_256_ZIP("AES-256 ZIP (.zip)", "zip")
}

enum class EncryptedContainerKind {
    AEF2_PORTABLE,
    AEF1_DEVICE_VAULT,
    AEF3_DEK_VAULT,
    AES_ENCRYPTED_ZIP,
    NOT_ENCRYPTED
}

data class DecodedPortableResult(
    val displayName: String,
    val mimeType: String,
    val extractedFiles: List<File>,
    val primaryFile: File,
    val shareableUri: Uri?,
    val textPreview: String?
)

/**
 * Core storage & security repository bridging local Workspace/Vault directories, external
 * shared storage, SAF document trees, Room indexing, I/O benchmarking, storage fragmentation
 * analysis, archive inspection, and hardware/PIN-backed file encryption.
 */
class FileRepository(
    private val context: Context,
    private val dao: AetherDao
) {
    val workspaceDir: File = File(context.filesDir, "workspace").apply { mkdirs() }
    val vaultDir: File = File(context.filesDir, "vault").apply { mkdirs() }
    val decoyVaultDir: File = File(context.filesDir, "vault_decoy").apply { mkdirs() }
    val previewDir: File = File(context.filesDir, "decrypted_preview").apply { mkdirs() }
    val shareExportDir: File = File(context.cacheDir, "secure_shares").apply { mkdirs() }

    private val storageCacheTtlMs = 15_000L
    @Volatile private var cachedExternalRoots: List<ExternalRootDescriptor>? = null
    @Volatile private var cachedExternalRootsAtMs: Long = 0L
    @Volatile private var cachedExternalRootsPerm: Boolean? = null
    @Volatile private var cachedPrimaryBytes: Pair<Long, Long>? = null
    @Volatile private var cachedPrimaryBytesAtMs: Long = 0L
    @Volatile private var cachedDeviceFolders: List<File>? = null
    @Volatile private var cachedDeviceFoldersAtMs: Long = 0L
    @Volatile private var cachedVolumes: List<StorageVolumeInfo>? = null
    @Volatile private var cachedVolumesKey: String = ""
    @Volatile private var cachedVolumesAtMs: Long = 0L

    fun invalidateStorageCache() {
        cachedExternalRoots = null
        cachedPrimaryBytes = null
        cachedDeviceFolders = null
        cachedVolumes = null
    }

    private companion object {
        val REGEX_SAFE_ID = Regex("[^a-zA-Z0-9._-]")
        val REGEX_SAFE_FILENAME = Regex("[^a-zA-Z0-9._ -]")
        val REGEX_SLASHES = Regex("[/\\\\]")

        fun hasHiddenPathSegment(path: String): Boolean {
            var start = 0
            val len = path.length
            val sep = File.separatorChar
            while (start < len) {
                if (path[start] == '.') return true
                val next = path.indexOf(sep, start)
                if (next < 0) return false
                start = next + 1
            }
            return false
        }

        fun countNonBlankSegments(path: String): Int {
            var count = 0
            var inSeg = false
            for (i in path.indices) {
                val ch = path[i]
                if (ch == '/') {
                    inSeg = false
                } else if (!ch.isWhitespace() && !inSeg) {
                    inSeg = true
                    count++
                }
            }
            return count
        }
    }

    private fun vaultDirForScope(sourceId: String): File =
        if (sourceId == "vault_decoy") decoyVaultDir else vaultDir

    fun observeAllFiles(includeHidden: Boolean): Flow<List<FileWithTags>> =
        dao.observeAllFilesWithTags(includeHidden)

    fun observePagedFiles(
        includeHidden: Boolean,
        category: FileCategory?,
        tagId: Long?,
        query: String,
        limit: Int
    ): Flow<List<FileWithTags>> {
        val catName = category?.name
        val cleanQuery = query.trim()
        return if (tagId == null) {
            dao.observeFilteredPagedFilesWithTags(includeHidden, catName, cleanQuery, limit)
        } else {
            dao.observeTagFilteredPagedFiles(includeHidden, tagId, catName, cleanQuery, limit)
        }
    }

    fun observeFilteredFileCount(
        includeHidden: Boolean,
        category: FileCategory?,
        tagId: Long?,
        query: String
    ): Flow<Int> {
        val catName = category?.name
        val cleanQuery = query.trim()
        return if (tagId == null) {
            dao.observeFilteredFileCount(includeHidden, catName, cleanQuery)
        } else {
            dao.observeTagFilteredFileCount(includeHidden, tagId, catName, cleanQuery)
        }
    }

    fun observeRecentFiles(limit: Int = 12): Flow<List<FileWithTags>> =
        dao.observeRecentFiles(limit)

    fun observeVaultFiles(sourceId: String = "vault"): Flow<List<FileWithTags>> =
        dao.observeVaultFiles(sourceId)

    fun observeTags(): Flow<List<TagEntity>> = dao.observeTags()

    fun observeCustomFolders(): Flow<List<CustomFolderWithCount>> = dao.observeCustomFolders()

    fun observeFilesInCustomFolder(folderId: Long): Flow<List<FileWithTags>> =
        dao.observeFilesInCustomFolder(folderId)

    fun observeMountedRoots(): Flow<List<MountedRootEntity>> = dao.observeMountedRoots()

    fun observeCloudConnections(): Flow<List<CloudConnectionEntity>> = dao.observeCloudConnections()

    fun observeTransferRecords(): Flow<List<TransferRecordEntity>> = dao.observeTransferRecords()

    fun observeCategoryStats(): Flow<List<CategoryStorageStat>> = dao.observeCategoryStats()

    fun observeDuplicates(): Flow<List<IndexedFileEntity>> = dao.observeDuplicateFiles()

    suspend fun ensureWorkspaceReadyFast() = withContext(Dispatchers.IO) {
        if (dao.countTags() == 0) {
            dao.insertTags(
                listOf(
                    TagEntity(name = "Work", colorHex = 0xFF38BDF8),
                    TagEntity(name = "Finance", colorHex = 0xFF34D399),
                    TagEntity(name = "Personal", colorHex = 0xFFA78BFA),
                    TagEntity(name = "Urgent", colorHex = 0xFFF43F5E),
                    TagEntity(name = "Archive", colorHex = 0xFFFBBF24)
                )
            )
        }
        val docsDir = File(workspaceDir, "Documents").apply { mkdirs() }
        File(workspaceDir, "Media").mkdirs()
        File(workspaceDir, "Archives").mkdirs()
        val guideFile = File(docsDir, "AetherFiles_QuickStart.md")
        if (!guideFile.exists() && workspaceDir.listFiles()?.all { it.isDirectory && it.list()?.isEmpty() == true } == true) {
            guideFile.writeText(
                """
                # Welcome to AetherFiles
                
                - **Vault**: Hardware-backed Android Keystore AES-256-GCM encryption.
                - **External Storage**: Mount SD cards, USB OTG drives, or local folders via Storage Access Framework.
                - **Connect**: Sync over SFTP, WebDAV, LAN E2EE, or DLNA Media Server.
                - **Gestures**: Swipe right/left on any file row for customizable quick actions.
                """.trimIndent()
            )
        }
        repairMisclassifiedOfficeRows()
    }

    suspend fun repairMisclassifiedOfficeRows() = withContext(Dispatchers.IO) {
        val wrong = dao.getMisclassifiedZipOfficeFiles()
        if (wrong.isEmpty()) return@withContext
        val fixed = wrong.map { row ->
            val fixedMime = MimeDetector.detectByExtension(row.displayName)
            val fixedCategory = MimeDetector.categorize(fixedMime, row.displayName, row.isEncrypted)
            row.copy(mimeType = fixedMime, category = fixedCategory.name)
        }
        dao.upsertFiles(fixed)
    }

    suspend fun initializeWorkspaceAndTags() = withContext(Dispatchers.IO) {
        ensureWorkspaceReadyFast()
        rescanAllSources()
    }

    /**
     * Phase 1 (Foreground/Immediate): Checks ONLY the files displayed on the homescreen
     * (plus shallow workspace/vault roots if needed) for differences — modified timestamps/sizes,
     * MIME repairs, or deleted entries — without walking external device storage.
     */
    suspend fun rescanHomescreenDiff(displayedUris: List<String>): IndexSyncStats = withContext(Dispatchers.IO) {
        repairMisclassifiedOfficeRows()
        val uniqueDisplayed = displayedUris.distinct()
        val existingByUri = if (uniqueDisplayed.isEmpty()) {
            emptyMap()
        } else {
            uniqueDisplayed.chunked(400)
                .flatMap { dao.getFilesByUris(it) }
                .associateBy { it.uriString }
        }

        val toUpsert = ArrayList<IndexedFileEntity>(uniqueDisplayed.size + 24)
        val urisToDelete = ArrayList<String>()
        val checkedUris = HashSet<String>(uniqueDisplayed.size + 32)
        var added = 0
        var updated = 0

        // 1. Diff every file currently displayed on the homescreen
        uniqueDisplayed.forEach { uriStr ->
            checkedUris += uriStr
            val parsed = Uri.parse(uriStr)
            val prev = existingByUri[uriStr]
            if (prev?.isEncrypted == true || uriStr.endsWith(".aethervault")) {
                val f = parsed.path?.let { File(it) }
                if (f != null && !f.exists()) {
                    urisToDelete += uriStr
                }
                return@forEach
            }

            if (parsed.scheme == "file" || parsed.scheme == null) {
                val localFile = parsed.path?.let { File(it) }
                if (localFile == null || !localFile.exists() || !localFile.isFile) {
                    urisToDelete += uriStr
                    return@forEach
                }
                val mod = localFile.lastModified()
                val size = localFile.length()
                val detectedMime = MimeDetector.detectMime(localFile)
                val needsUpdate = prev == null ||
                    prev.lastModified != mod ||
                    prev.sizeBytes != size ||
                    (detectedMime != "application/octet-stream" && prev.mimeType != detectedMime)
                if (needsUpdate) {
                    val hidden = MimeDetector.isHiddenOrTemp(localFile.name)
                    val category = MimeDetector.categorize(detectedMime, localFile.name, false)
                    val parentLabel = prev?.parentPath ?: localFile.parentFile?.name ?: "Files"
                    toUpsert += IndexedFileEntity(
                        uriString = uriStr,
                        displayName = localFile.name,
                        parentPath = parentLabel,
                        sourceType = prev?.sourceType ?: if (localFile.absolutePath.startsWith(workspaceDir.absolutePath)) "LOCAL_WORKSPACE" else "DEVICE_STORAGE",
                        sourceId = prev?.sourceId ?: "internal",
                        mimeType = detectedMime,
                        category = category.name,
                        sizeBytes = size,
                        lastModified = mod,
                        lastAccessedAt = prev?.lastAccessedAt ?: mod,
                        sha256Hash = if (prev != null && prev.sizeBytes == size && prev.lastModified == mod) prev.sha256Hash else "",
                        isEncrypted = false,
                        isStarred = prev?.isStarred ?: false,
                        isHiddenOrTemp = hidden
                    )
                    if (prev == null) added++ else updated++
                }
            } else if (parsed.scheme == "content") {
                val doc = runCatching { DocumentFile.fromSingleUri(context, parsed) }.getOrNull()
                if (doc != null && !doc.exists()) {
                    urisToDelete += uriStr
                    return@forEach
                }
                if (doc != null && doc.isFile && prev != null) {
                    val mod = doc.lastModified()
                    val size = doc.length()
                    val name = doc.name ?: prev.displayName
                    val detectedMime = MimeDetector.detectMime(context, parsed, name)
                    if (prev.lastModified != mod || prev.sizeBytes != size || prev.mimeType != detectedMime) {
                        toUpsert += prev.copy(
                            displayName = name,
                            mimeType = detectedMime,
                            category = MimeDetector.categorize(detectedMime, name, false).name,
                            sizeBytes = size,
                            lastModified = mod
                        )
                        updated++
                    }
                }
            }
        }

        // 2. Quick shallow diff on app-local Workspace (depth 2) so newly created/added workspace items show immediately
        val wsExisting = dao.getFilesForSourceSnapshot("LOCAL_WORKSPACE", "internal").associateBy { it.uriString }
        val wsSeen = HashSet<String>(wsExisting.size + 16)
        val wsUpsert = ArrayList<IndexedFileEntity>(16)
        val wsStats = scanDirectoryIncremental(
            root = workspaceDir,
            baseForRelative = workspaceDir,
            defaultParentLabel = "Workspace",
            sourceType = "LOCAL_WORKSPACE",
            sourceId = "internal",
            existingMap = wsExisting,
            seenUris = wsSeen,
            toUpsert = wsUpsert,
            maxFiles = 150,
            maxDepth = 2
        )
        wsUpsert.forEach { entity ->
            if (entity.uriString !in checkedUris) {
                toUpsert += entity
            }
        }
        added += wsStats.added
        updated += wsStats.updated
        if (!wsStats.hitCap) {
            wsExisting.keys
                .filter { it !in wsSeen && it !in urisToDelete }
                .forEach { staleUri ->
                    val path = Uri.parse(staleUri).path
                    if (path == null || !File(path).exists()) {
                        urisToDelete += staleUri
                    }
                }
        }

        dao.syncSourceFiles(toUpsert = toUpsert, urisToDelete = urisToDelete.distinct())
        IndexSyncStats(
            added = added,
            updated = updated,
            removed = urisToDelete.size,
            total = (checkedUris.size + wsSeen.size).coerceAtLeast(wsSeen.size)
        )
    }

    /**
     * Phase 2 (Passive Background): Gently scans remaining non-homescreen storage with
     * cooperative yields and small delays between directories plus chunked Room commits
     * so foreground scrolling and interactions remain responsive and low-overhead.
     */
    suspend fun passiveScanRemainingStorage(
        alreadyFreshUris: Set<String> = emptySet(),
        throttleDelayMs: Long = 22L
    ): IndexSyncStats = withContext(Dispatchers.IO) {
        invalidateStorageCache()
        val existingAll = dao.getAllFilesSnapshot().associateBy { it.uriString }
        val mountedRootsSnapshot = dao.getMountedRootsSnapshot()
        val hasAccess = hasAllFilesAccess()
        val externalRoots = if (hasAccess) discoverExternalStorageRoots() else emptyList()

        val seenUris = HashSet<String>(existingAll.size + 128)
        val pendingBatch = ArrayList<IndexedFileEntity>(120)
        val targetSources = HashSet<String>()
        val cappedDeviceSources = HashSet<String>()
        val activeDeviceSourceIds = HashSet<String>()
        var addedCount = 0
        var updatedCount = 0

        suspend fun flushBatchIfNeeded(force: Boolean = false) {
            if (pendingBatch.size >= 100 || (force && pendingBatch.isNotEmpty())) {
                dao.upsertFiles(pendingBatch.toList())
                pendingBatch.clear()
                yield()
            }
        }

        // Workspace remaining depth
        targetSources += "LOCAL_WORKSPACE:internal"
        val wsStats = scanDirectoryIncremental(
            root = workspaceDir,
            baseForRelative = workspaceDir,
            defaultParentLabel = "Workspace",
            sourceType = "LOCAL_WORKSPACE",
            sourceId = "internal",
            existingMap = existingAll,
            seenUris = seenUris,
            toUpsert = pendingBatch,
            skipUnchangedUris = alreadyFreshUris,
            maxFiles = 2500,
            throttleDelayMs = throttleDelayMs,
            onDirectoryBatch = { flushBatchIfNeeded(false) }
        )
        addedCount += wsStats.added
        updatedCount += wsStats.updated
        flushBatchIfNeeded(true)

        // Vault sync
        targetSources += "VAULT:vault"
        vaultDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".aethervault") }
            ?.forEach { file ->
                val uriStr = Uri.fromFile(file).toString()
                seenUris += uriStr
                val existing = existingAll[uriStr]
                if (existing == null || existing.lastModified <= 0L) {
                    val meta = readVaultMeta(file)
                    val originalName = meta?.displayName ?: existing?.displayName ?: file.name.removeSuffix(".aethervault")
                    pendingBatch += IndexedFileEntity(
                        uriString = uriStr,
                        displayName = originalName,
                        parentPath = "Encrypted Vault",
                        sourceType = "VAULT",
                        sourceId = "vault",
                        mimeType = meta?.mimeType ?: existing?.mimeType ?: "application/x-aether-vault",
                        category = FileCategory.VAULT.name,
                        sizeBytes = existing?.sizeBytes ?: file.length(),
                        lastModified = file.lastModified(),
                        lastAccessedAt = existing?.lastAccessedAt ?: file.lastModified(),
                        sha256Hash = meta?.sha256Hash ?: existing?.sha256Hash ?: "",
                        isEncrypted = true,
                        isStarred = existing?.isStarred ?: false,
                        isHiddenOrTemp = false
                    )
                    addedCount++
                }
            }
        flushBatchIfNeeded(true)

        // External storage roots walked sequentially & gently
        externalRoots.forEach { ext ->
            yield()
            val key = "DEVICE_STORAGE:${ext.sourceId}"
            targetSources += key
            activeDeviceSourceIds += ext.sourceId
            val devSeen = HashSet<String>(256)
            val devStats = scanDirectoryIncremental(
                root = ext.rootDir,
                baseForRelative = ext.rootDir,
                defaultParentLabel = ext.label,
                sourceType = "DEVICE_STORAGE",
                sourceId = ext.sourceId,
                existingMap = existingAll,
                seenUris = devSeen,
                toUpsert = pendingBatch,
                skipUnchangedUris = alreadyFreshUris,
                skipAndroidAppDirs = true,
                maxFiles = 3000,
                throttleDelayMs = throttleDelayMs,
                onDirectoryBatch = { flushBatchIfNeeded(false) }
            )
            seenUris.addAll(devSeen)
            addedCount += devStats.added
            updatedCount += devStats.updated
            if (devStats.hitCap) {
                cappedDeviceSources += key
            }
            flushBatchIfNeeded(true)
        }

        val urisToDelete = existingAll.values
            .filter { item ->
                val key = "${item.sourceType}:${item.sourceId}"
                when {
                    key in cappedDeviceSources -> {
                        val path = Uri.parse(item.uriString).path
                        path == null || !File(path).exists()
                    }
                    key in targetSources -> item.uriString !in seenUris
                    hasAccess && item.sourceType == "DEVICE_STORAGE" && item.sourceId !in activeDeviceSourceIds -> true
                    else -> false
                }
            }
            .map { it.uriString }

        if (urisToDelete.isNotEmpty()) {
            dao.syncSourceFiles(toUpsert = emptyList(), urisToDelete = urisToDelete)
        }

        var safTotal = 0
        var safAdded = 0
        var safUpdated = 0
        var safRemoved = 0
        mountedRootsSnapshot.forEach { root ->
            yield()
            if (throttleDelayMs > 0L) delay(throttleDelayMs)
            val stats = scanSafRootDetailed(root.treeUri, root.label)
            safAdded += stats.added
            safUpdated += stats.updated
            safRemoved += stats.removed
            safTotal += stats.total
        }

        // Light duplicate hashing pass strictly for remaining size collisions
        computePendingDuplicateHashes(maxCandidates = 80)

        IndexSyncStats(
            added = addedCount + safAdded,
            updated = updatedCount + safUpdated,
            removed = urisToDelete.size + safRemoved,
            total = seenUris.size + safTotal
        )
    }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    suspend fun getDiscoverableExternalRoots(): List<ExternalRootDescriptor> = withContext(Dispatchers.IO) {
        val granted = hasAllFilesAccess()
        if (!granted) {
            cachedExternalRoots = emptyList()
            cachedExternalRootsPerm = false
            return@withContext emptyList()
        }
        val now = System.currentTimeMillis()
        val cached = cachedExternalRoots
        if (cached != null && cachedExternalRootsPerm == true && (now - cachedExternalRootsAtMs) < storageCacheTtlMs) {
            return@withContext cached
        }
        val discovered = discoverExternalStorageRoots()
        cachedExternalRoots = discovered
        cachedExternalRootsPerm = true
        cachedExternalRootsAtMs = now
        discovered
    }

    private fun File.isBrowsableDirectory(): Boolean {
        if (!exists() || !isDirectory) return false
        return canRead() || runCatching { listFiles() != null }.getOrDefault(false)
    }

    private fun discoverExternalStorageRoots(): List<ExternalRootDescriptor> {
        val result = mutableListOf<ExternalRootDescriptor>()
        val seenCanonical = HashSet<String>()

        fun addRoot(sourceId: String, label: String, dir: File?, isRemovable: Boolean) {
            if (dir == null || !dir.isBrowsableDirectory()) return
            val canon = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
            if (seenCanonical.add(canon)) {
                result += ExternalRootDescriptor(
                    sourceId = sourceId,
                    label = label,
                    rootDir = dir,
                    isRemovable = isRemovable
                )
            }
        }

        // 1. Primary shared external storage (/storage/emulated/0)
        val primaryExt = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
        addRoot(
            sourceId = "external_primary",
            label = "Internal Memory",
            dir = primaryExt,
            isRemovable = false
        )

        // 2. StorageManager volumes (includes SD cards & USB OTG on API 30+)
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
        if (sm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            sm.storageVolumes.forEachIndexed { idx, vol ->
                val dir = vol.directory ?: return@forEachIndexed
                val desc = vol.getDescription(context)
                    ?.takeIf { it.isNotBlank() }
                    ?: if (vol.isPrimary) "Internal Memory" else "SD Card"
                val rawUuid = (vol.uuid ?: if (vol.isPrimary) "primary" else "vol_$idx")
                    .replace(REGEX_SAFE_ID, "_")
                val sid = if (vol.isPrimary) "external_primary" else "external_$rawUuid"
                addRoot(
                    sourceId = sid,
                    label = desc,
                    dir = dir,
                    isRemovable = vol.isRemovable || !vol.isPrimary
                )
            }
        }

        // 3. Fallback via getExternalFilesDirs(null) for API 24-29 & OTG/SD mounts
        runCatching { context.getExternalFilesDirs(null) }.getOrNull()?.forEach { appExtDir ->
            if (appExtDir == null) return@forEach
            val path = appExtDir.absolutePath
            val markerIdx = path.indexOf("/Android/data/")
            if (markerIdx > 0) {
                val mountRoot = File(path.substring(0, markerIdx))
                val uuid = mountRoot.name.ifBlank { "mount" }.replace(REGEX_SAFE_ID, "_")
                addRoot(
                    sourceId = "external_$uuid",
                    label = "External ($uuid)",
                    dir = mountRoot,
                    isRemovable = true
                )
            }
        }

        // 4. Direct /storage mount scan fallback for readable removable media
        runCatching { File("/storage").listFiles() }.getOrNull()?.forEach { mount ->
            val name = mount.name
            if (mount.isDirectory &&
                !name.startsWith(".") &&
                !name.equals("emulated", ignoreCase = true) &&
                !name.equals("self", ignoreCase = true)
            ) {
                val safeId = name.replace(REGEX_SAFE_ID, "_")
                addRoot(
                    sourceId = "external_$safeId",
                    label = "External ($name)",
                    dir = mount,
                    isRemovable = true
                )
            }
        }

        return result
    }

    private data class PartitionScanOutcome(
        val seenUris: Set<String>,
        val toUpsert: List<IndexedFileEntity>,
        val added: Int,
        val updated: Int,
        val sourceKey: String,
        val deviceSourceId: String? = null,
        val hitCap: Boolean = false
    )

    suspend fun rescanAllSources(): IndexSyncStats = withContext(Dispatchers.IO) {
        invalidateStorageCache()
        val existingAll = dao.getAllFilesSnapshot().associateBy { it.uriString }
        val mountedRootsSnapshot = dao.getMountedRootsSnapshot()
        val hasAccess = hasAllFilesAccess()
        val externalRoots = if (hasAccess) discoverExternalStorageRoots() else emptyList()

        val (localOutcomes, safOutcomes) = coroutineScope {
            val wsDeferred = async(Dispatchers.IO) {
                val localSeen = HashSet<String>(128)
                val localUpsert = ArrayList<IndexedFileEntity>(128)
                val wsResult = scanDirectoryIncremental(
                    root = workspaceDir,
                    baseForRelative = workspaceDir,
                    defaultParentLabel = "Workspace",
                    sourceType = "LOCAL_WORKSPACE",
                    sourceId = "internal",
                    existingMap = existingAll,
                    seenUris = localSeen,
                    toUpsert = localUpsert,
                    maxFiles = 2500
                )
                PartitionScanOutcome(
                    seenUris = localSeen,
                    toUpsert = localUpsert,
                    added = wsResult.added,
                    updated = wsResult.updated,
                    sourceKey = "LOCAL_WORKSPACE:internal"
                )
            }

            val extDeferreds = externalRoots.map { ext ->
                async(Dispatchers.IO) {
                    val localSeen = HashSet<String>(256)
                    val localUpsert = ArrayList<IndexedFileEntity>(256)
                    val devResult = scanDirectoryIncremental(
                        root = ext.rootDir,
                        baseForRelative = ext.rootDir,
                        defaultParentLabel = ext.label,
                        sourceType = "DEVICE_STORAGE",
                        sourceId = ext.sourceId,
                        existingMap = existingAll,
                        seenUris = localSeen,
                        toUpsert = localUpsert,
                        skipAndroidAppDirs = true,
                        maxFiles = 3000
                    )
                    PartitionScanOutcome(
                        seenUris = localSeen,
                        toUpsert = localUpsert,
                        added = devResult.added,
                        updated = devResult.updated,
                        sourceKey = "DEVICE_STORAGE:${ext.sourceId}",
                        deviceSourceId = ext.sourceId,
                        hitCap = devResult.hitCap
                    )
                }
            }

            val vaultDeferred = async(Dispatchers.IO) {
                val localSeen = HashSet<String>(64)
                val localUpsert = ArrayList<IndexedFileEntity>(64)
                var vaultAdded = 0
                vaultDir.listFiles()
                    ?.filter { it.isFile && it.name.endsWith(".aethervault") }
                    ?.forEach { file ->
                        val uriStr = Uri.fromFile(file).toString()
                        localSeen += uriStr
                        val existing = existingAll[uriStr]
                        if (existing != null && existing.lastModified > 0L) {
                            return@forEach
                        }
                        val meta = readVaultMeta(file)
                        val originalName = meta?.displayName ?: existing?.displayName ?: file.name.removeSuffix(".aethervault")
                        localUpsert += IndexedFileEntity(
                            uriString = uriStr,
                            displayName = originalName,
                            parentPath = "Encrypted Vault",
                            sourceType = "VAULT",
                            sourceId = "vault",
                            mimeType = meta?.mimeType ?: existing?.mimeType ?: "application/x-aether-vault",
                            category = FileCategory.VAULT.name,
                            sizeBytes = existing?.sizeBytes ?: file.length(),
                            lastModified = file.lastModified(),
                            lastAccessedAt = existing?.lastAccessedAt ?: file.lastModified(),
                            sha256Hash = meta?.sha256Hash ?: existing?.sha256Hash ?: "",
                            isEncrypted = true,
                            isStarred = existing?.isStarred ?: false,
                            isHiddenOrTemp = false
                        )
                        vaultAdded++
                    }
                PartitionScanOutcome(
                    seenUris = localSeen,
                    toUpsert = localUpsert,
                    added = vaultAdded,
                    updated = 0,
                    sourceKey = "VAULT:vault"
                )
            }

            val safDeferreds = mountedRootsSnapshot.map { root ->
                async(Dispatchers.IO) {
                    scanSafRootDetailed(root.treeUri, root.label)
                }
            }

            val allLocal = listOf(wsDeferred, vaultDeferred) + extDeferreds
            allLocal.awaitAll() to safDeferreds.awaitAll()
        }

        val seenUris = HashSet<String>(existingAll.size + 128)
        val toUpsert = ArrayList<IndexedFileEntity>(256)
        val targetSources = HashSet<String>(localOutcomes.size + 2)
        val cappedDeviceSources = HashSet<String>()
        val activeDeviceSourceIds = HashSet<String>()
        var addedCount = 0
        var updatedCount = 0

        localOutcomes.forEach { outcome ->
            seenUris.addAll(outcome.seenUris)
            toUpsert.addAll(outcome.toUpsert)
            addedCount += outcome.added
            updatedCount += outcome.updated
            targetSources += outcome.sourceKey
            outcome.deviceSourceId?.let { activeDeviceSourceIds += it }
            if (outcome.hitCap) {
                cappedDeviceSources += outcome.sourceKey
            }
        }

        val urisToDelete = existingAll.values
            .filter { item ->
                val key = "${item.sourceType}:${item.sourceId}"
                when {
                    key in cappedDeviceSources -> {
                        val path = Uri.parse(item.uriString).path
                        path == null || !File(path).exists()
                    }
                    key in targetSources -> item.uriString !in seenUris
                    hasAccess && item.sourceType == "DEVICE_STORAGE" && item.sourceId !in activeDeviceSourceIds -> true
                    else -> false
                }
            }
            .map { it.uriString }

        dao.syncSourceFiles(toUpsert = toUpsert, urisToDelete = urisToDelete)

        var safTotal = 0
        var safAdded = 0
        var safUpdated = 0
        var safRemoved = 0
        safOutcomes.forEach { stats ->
            safAdded += stats.added
            safUpdated += stats.updated
            safRemoved += stats.removed
            safTotal += stats.total
        }

        // Phase 2 lazy duplicate hashing strictly for files sharing identical byte size
        computePendingDuplicateHashes(maxCandidates = 250)

        IndexSyncStats(
            added = addedCount + safAdded,
            updated = updatedCount + safUpdated,
            removed = urisToDelete.size + safRemoved,
            total = seenUris.size + safTotal
        )
    }

    private suspend fun computePendingDuplicateHashes(maxCandidates: Int = 250) {
        val candidates = dao.getPendingDuplicateCandidates(
            maxBytes = 32L * 1024L * 1024L,
            limit = maxCandidates
        )
        if (candidates.isEmpty()) return

        val updated = ArrayList<IndexedFileEntity>(candidates.size)
        for (item in candidates) {
            val hash = openInputStreamForUri(Uri.parse(item.uriString))?.use {
                CryptoManager.sha256Hex(it)
            }.orEmpty()
            if (hash.isNotEmpty()) {
                updated += item.copy(sha256Hash = hash)
            }
        }
        if (updated.isNotEmpty()) {
            dao.upsertFiles(updated)
        }
    }

    private data class DirScanStats(val added: Int, val updated: Int, val hitCap: Boolean)

    private suspend fun scanDirectoryIncremental(
        root: File,
        baseForRelative: File,
        defaultParentLabel: String,
        sourceType: String,
        sourceId: String,
        existingMap: Map<String, IndexedFileEntity>,
        seenUris: MutableSet<String>,
        toUpsert: MutableList<IndexedFileEntity>,
        skipUnchangedUris: Set<String> = emptySet(),
        skipAndroidAppDirs: Boolean = false,
        maxFiles: Int = 3000,
        maxDepth: Int = 7,
        throttleDelayMs: Long = 0L,
        onDirectoryBatch: (suspend () -> Unit)? = null
    ): DirScanStats {
        var scannedCount = 0
        var added = 0
        var updated = 0
        var hitCap = false
        val seenDirs = HashSet<String>(128)

        // Priority queues: scan user folders (DCIM, Download, Documents, Pictures, etc.)
        // BEFORE descending into Android/media so app caches never starve user files.
        val primaryQueue = ArrayDeque<Pair<File, Int>>()
        val deferredAndroidQueue = ArrayDeque<Pair<File, Int>>()
        primaryQueue.addLast(root to 0)

        suspend fun processQueue(queue: ArrayDeque<Pair<File, Int>>, isDeferredQueue: Boolean) {
            var dirStep = 0
            while (queue.isNotEmpty()) {
                if (scannedCount >= maxFiles) {
                    hitCap = true
                    break
                }
                val (dir, depth) = queue.removeFirst()
                val canonDir = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                if (!seenDirs.add(canonDir)) continue
                val children = runCatching { dir.listFiles() }.getOrNull() ?: continue

                val files = mutableListOf<File>()
                val subDirs = mutableListOf<File>()
                children.forEach { child ->
                    if (child.isDirectory) subDirs += child else if (child.isFile) files += child
                }

                // Metadata-only index pass (hashing runs lazily in Phase 2 for size collisions)
                files.forEach { file ->
                    if (scannedCount >= maxFiles) {
                        hitCap = true
                        return@forEach
                    }
                    val uriStr = Uri.fromFile(file).toString()
                    seenUris += uriStr
                    scannedCount++

                    if (uriStr in skipUnchangedUris && existingMap.containsKey(uriStr)) {
                        return@forEach
                    }

                    val fileMod = file.lastModified()
                    val fileSize = file.length()
                    val prev = existingMap[uriStr]
                    if (prev != null &&
                        prev.lastModified == fileMod &&
                        prev.sizeBytes == fileSize &&
                        prev.sourceType == sourceType &&
                        prev.sourceId == sourceId
                    ) {
                        return@forEach
                    }

                    val mime = MimeDetector.detectMime(file)
                    val relPath = runCatching { file.relativeTo(baseForRelative).path }.getOrDefault(file.name)
                    val hidden = MimeDetector.isHiddenOrTemp(file.name) || hasHiddenPathSegment(relPath)
                    val category = MimeDetector.categorize(mime, file.name, isEncrypted = false)
                    val relParent = file.parentFile?.let { p ->
                        runCatching { p.relativeToOrSelf(baseForRelative).path }.getOrNull()
                    }?.takeIf { it.isNotEmpty() && it != "." } ?: defaultParentLabel

                    toUpsert += IndexedFileEntity(
                        uriString = uriStr,
                        displayName = file.name,
                        parentPath = relParent,
                        sourceType = sourceType,
                        sourceId = sourceId,
                        mimeType = mime,
                        category = category.name,
                        sizeBytes = fileSize,
                        lastModified = fileMod,
                        lastAccessedAt = prev?.lastAccessedAt ?: fileMod,
                        sha256Hash = prev?.sha256Hash ?: "",
                        isEncrypted = false,
                        isStarred = prev?.isStarred ?: false,
                        isHiddenOrTemp = hidden
                    )
                    if (prev == null) added++ else updated++
                }

                if (depth < maxDepth && scannedCount < maxFiles) {
                    subDirs.sortWith { a, b -> a.name.compareTo(b.name, ignoreCase = true) }
                    subDirs.forEach { sub ->
                        val name = sub.name
                        if (skipAndroidAppDirs) {
                            if (name.startsWith(".") || name.equals("LOST.DIR", ignoreCase = true)) {
                                return@forEach
                            }
                            val rel = runCatching { sub.relativeToOrSelf(baseForRelative).path }.getOrDefault(name)
                            if (rel.equals("Android/data", ignoreCase = true) ||
                                rel.equals("Android/obb", ignoreCase = true)
                            ) {
                                return@forEach
                            }
                            if (!isDeferredQueue && (rel.equals("Android", ignoreCase = true) ||
                                    rel.startsWith("Android/", ignoreCase = true))
                            ) {
                                deferredAndroidQueue.addLast(sub to (depth + 1))
                                return@forEach
                            }
                        }
                        queue.addLast(sub to (depth + 1))
                    }
                }

                onDirectoryBatch?.invoke()
                if (throttleDelayMs > 0L) {
                    dirStep++
                    if (dirStep % 3 == 0) {
                        delay(throttleDelayMs)
                    } else {
                        yield()
                    }
                }
            }
        }

        processQueue(primaryQueue, isDeferredQueue = false)
        if (scannedCount < maxFiles && deferredAndroidQueue.isNotEmpty()) {
            processQueue(deferredAndroidQueue, isDeferredQueue = true)
        }
        return DirScanStats(added = added, updated = updated, hitCap = hitCap)
    }

    suspend fun mountSafTree(treeUri: Uri): Int = withContext(Dispatchers.IO) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
        val docTree = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext 0
        val label = docTree.name ?: "External Volume"
        val uriStr = treeUri.toString()
        val isRemovable = !uriStr.contains("primary", ignoreCase = true)
        dao.upsertMountedRoot(
            MountedRootEntity(
                treeUri = uriStr,
                label = label,
                volumeUuid = treeUri.lastPathSegment ?: label,
                isRemovable = isRemovable
            )
        )
        invalidateStorageCache()
        scanSafRoot(docTree, uriStr, label).total
    }

    suspend fun rescanSafRoot(treeUriString: String): Int = withContext(Dispatchers.IO) {
        val uri = Uri.parse(treeUriString)
        val docTree = DocumentFile.fromTreeUri(context, uri) ?: return@withContext 0
        scanSafRoot(docTree, treeUriString, docTree.name ?: "External").total
    }

    private suspend fun scanSafRootDetailed(treeUriString: String, fallbackLabel: String): IndexSyncStats {
        val uri = Uri.parse(treeUriString)
        val docTree = DocumentFile.fromTreeUri(context, uri)
            ?: return IndexSyncStats(0, 0, 0, 0)
        return scanSafRoot(docTree, treeUriString, docTree.name ?: fallbackLabel)
    }

    private suspend fun scanSafRoot(root: DocumentFile, rootId: String, rootLabel: String): IndexSyncStats {
        val existingMap = dao.getFilesForSourceSnapshot("SAF_EXTERNAL", rootId).associateBy { it.uriString }
        val seenUris = HashSet<String>(existingMap.size + 32)
        val seenDirUris = HashSet<String>(64)
        val toUpsert = mutableListOf<IndexedFileEntity>()
        var totalScanned = 0
        var added = 0
        var updated = 0
        val maxSafFiles = 800
        val maxDepth = 4

        data class SafEntry(val doc: DocumentFile, val path: String, val depth: Int)
        val queue = ArrayDeque<SafEntry>()
        queue.addLast(SafEntry(root, rootLabel, 0))

        while (queue.isNotEmpty() && totalScanned < maxSafFiles) {
            val (dir, path, depth) = queue.removeFirst()
            if (!seenDirUris.add(dir.uri.toString())) continue
            val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
            children.forEach { child ->
                if (totalScanned >= maxSafFiles) return@forEach
                val name = child.name ?: return@forEach
                if (child.isDirectory) {
                    if (depth < maxDepth && !name.startsWith(".") && !name.equals("Android", ignoreCase = true)) {
                        queue.addLast(SafEntry(child, "$path/$name", depth + 1))
                    }
                } else if (child.isFile) {
                    val uriStr = child.uri.toString()
                    seenUris += uriStr
                    totalScanned++
                    val size = child.length()
                    val mod = child.lastModified()
                    val prev = existingMap[uriStr]
                    if (prev != null && prev.lastModified == mod && prev.sizeBytes == size) {
                        return@forEach
                    }

                    val mime = MimeDetector.detectMime(context, child.uri, name)
                    val hidden = MimeDetector.isHiddenOrTemp(name)
                    toUpsert += IndexedFileEntity(
                        uriString = uriStr,
                        displayName = name,
                        parentPath = path,
                        sourceType = "SAF_EXTERNAL",
                        sourceId = rootId,
                        mimeType = mime,
                        category = MimeDetector.categorize(mime, name, false).name,
                        sizeBytes = size,
                        lastModified = mod,
                        lastAccessedAt = prev?.lastAccessedAt ?: mod,
                        sha256Hash = prev?.sha256Hash ?: "",
                        isEncrypted = false,
                        isStarred = prev?.isStarred ?: false,
                        isHiddenOrTemp = hidden
                    )
                    if (prev == null) added++ else updated++
                }
            }
        }
        val urisToDelete = if (totalScanned < maxSafFiles) {
            existingMap.keys.filter { it !in seenUris }
        } else {
            emptyList()
        }
        dao.syncSourceFiles(toUpsert = toUpsert, urisToDelete = urisToDelete)
        return IndexSyncStats(
            added = added,
            updated = updated,
            removed = urisToDelete.size,
            total = totalScanned
        )
    }

    suspend fun unmountSafRoot(treeUri: String) = withContext(Dispatchers.IO) {
        dao.deleteFilesForSource("SAF_EXTERNAL", treeUri)
        dao.deleteMountedRoot(treeUri)
        invalidateStorageCache()
    }

    suspend fun importUriToWorkspace(
        sourceUri: Uri,
        subFolder: String = "Documents",
        encryptToVault: Boolean = false,
        vaultScopeId: String = "vault",
        vaultDek: SecretKey? = null
    ): IndexedFileEntity? = withContext(Dispatchers.IO) {
        val name = queryDisplayName(sourceUri) ?: "imported_${System.currentTimeMillis()}"
        val safeName = name.replace(REGEX_SAFE_FILENAME, "_")
        val mime = MimeDetector.detectMime(context, sourceUri, safeName)

        if (encryptToVault) {
            val targetVaultDir = vaultDirForScope(vaultScopeId)
            val destFile = File(targetVaultDir, "${UUID.randomUUID()}.aethervault")
            val plainSize = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                CryptoManager.encryptStreamToFile(input, destFile, vaultDek)
            } ?: return@withContext null

            writeVaultMeta(
                vaultFile = destFile,
                meta = VaultMeta(
                    displayName = safeName,
                    mimeType = mime,
                    origDirPath = null,
                    sha256Hash = ""
                )
            )
            val entity = IndexedFileEntity(
                uriString = Uri.fromFile(destFile).toString(),
                displayName = safeName,
                parentPath = "Encrypted Vault",
                sourceType = "VAULT",
                sourceId = vaultScopeId,
                mimeType = mime,
                category = FileCategory.VAULT.name,
                sizeBytes = plainSize,
                lastModified = System.currentTimeMillis(),
                lastAccessedAt = System.currentTimeMillis(),
                sha256Hash = "",
                isEncrypted = true,
                isStarred = false,
                isHiddenOrTemp = false
            )
            dao.upsertFile(entity)
            return@withContext entity
        } else {
            val targetDir = File(workspaceDir, subFolder).apply { mkdirs() }
            val destFile = resolveUniqueFile(targetDir, safeName)
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext null
            rescanAllSources()
            return@withContext dao.getFileByUri(Uri.fromFile(destFile).toString())
        }
    }

    suspend fun createFolder(folderName: String, parentSubFolder: String = ""): File =
        withContext(Dispatchers.IO) {
            val sanitized = folderName.trim().replace(REGEX_SLASHES, "_")
            val base = if (parentSubFolder.isBlank()) workspaceDir else File(workspaceDir, parentSubFolder)
            val dir = File(base, sanitized).apply { mkdirs() }
            dir
        }

    suspend fun createTextDocument(
        fileName: String,
        content: String,
        subFolder: String = "Documents",
        encryptToVault: Boolean = false,
        vaultScopeId: String = "vault",
        vaultDek: SecretKey? = null
    ): IndexedFileEntity? = withContext(Dispatchers.IO) {
        val sanitized = fileName.trim().replace(REGEX_SAFE_FILENAME, "_")
            .ifBlank { "Note_${System.currentTimeMillis()}.md" }
        if (encryptToVault) {
            val targetVaultDir = vaultDirForScope(vaultScopeId)
            val dest = File(targetVaultDir, "${UUID.randomUUID()}.aethervault")
            val bytes = content.toByteArray(Charsets.UTF_8)
            bytes.inputStream().use { CryptoManager.encryptStreamToFile(it, dest, vaultDek) }
            val mime = MimeDetector.detectByExtension(sanitized)
            writeVaultMeta(
                vaultFile = dest,
                meta = VaultMeta(
                    displayName = sanitized,
                    mimeType = mime,
                    origDirPath = null,
                    sha256Hash = ""
                )
            )
            val entity = IndexedFileEntity(
                uriString = Uri.fromFile(dest).toString(),
                displayName = sanitized,
                parentPath = "Encrypted Vault",
                sourceType = "VAULT",
                sourceId = vaultScopeId,
                mimeType = mime,
                category = FileCategory.VAULT.name,
                sizeBytes = bytes.size.toLong(),
                lastModified = System.currentTimeMillis(),
                lastAccessedAt = System.currentTimeMillis(),
                sha256Hash = "",
                isEncrypted = true,
                isStarred = false,
                isHiddenOrTemp = false
            )
            dao.upsertFile(entity)
            entity
        } else {
            val dir = File(workspaceDir, subFolder).apply { mkdirs() }
            val dest = resolveUniqueFile(dir, sanitized)
            dest.writeText(content)
            rescanAllSources()
            dao.getFileByUri(Uri.fromFile(dest).toString())
        }
    }

    suspend fun encryptFilesToVault(
        uris: List<String>,
        deleteOriginal: Boolean = true,
        vaultScopeId: String = "vault",
        vaultDek: SecretKey? = null
    ): Int =
        withContext(Dispatchers.IO) {
            if (uris.isEmpty()) return@withContext 0
            val targetVaultDir = vaultDirForScope(vaultScopeId)
            val existingByUri = uris.chunked(400)
                .flatMap { dao.getFilesByUris(it) }
                .associateBy { it.uriString }
            val tagsByUri = uris.chunked(400)
                .flatMap { dao.getTagRefsForFiles(it) }
                .groupBy({ it.uriString }, { it.tagId })

            val vaultEntitiesToUpsert = ArrayList<IndexedFileEntity>(uris.size)
            val origUrisToDelete = ArrayList<String>(uris.size)
            val newTagRefs = ArrayList<FileTagCrossRef>()
            var count = 0

            uris.forEach { uriStr ->
                val uri = Uri.parse(uriStr)
                val existingItem = existingByUri[uriStr]
                if (existingItem?.isEncrypted == true) return@forEach

                val localOrigFile = if (uri.scheme == "file" || uri.scheme == null) {
                    uri.path?.let { File(it) }
                } else null
                if (localOrigFile?.isDirectory == true) return@forEach

                val displayName = existingItem?.displayName
                    ?: localOrigFile?.name
                    ?: queryDisplayName(uri)
                    ?: return@forEach
                val mimeType = existingItem?.mimeType
                    ?: localOrigFile?.let { MimeDetector.detectMime(it) }
                    ?: MimeDetector.detectMime(context, uri, displayName)
                val origHash = existingItem?.sha256Hash?.takeIf { it.isNotEmpty() }
                    ?: openInputStreamForUri(uri)?.use { CryptoManager.sha256Hex(it) }.orEmpty()

                val destFile = File(targetVaultDir, "${UUID.randomUUID()}.aethervault")
                val plainSize = openInputStreamForUri(uri)?.use { input ->
                    CryptoManager.encryptStreamToFile(input, destFile, vaultDek)
                }
                if (plainSize == null || !destFile.exists() || destFile.length() == 0L) {
                    destFile.delete()
                    return@forEach
                }

                if (deleteOriginal) {
                    val deleted = deletePhysicalUri(uri)
                    val stillExistsOnDisk = localOrigFile?.exists() == true
                    if (!deleted || stillExistsOnDisk) {
                        destFile.delete()
                        return@forEach
                    }
                }

                val origDirPath = localOrigFile?.parentFile?.absolutePath
                writeVaultMeta(
                    vaultFile = destFile,
                    meta = VaultMeta(
                        displayName = displayName,
                        mimeType = mimeType,
                        origDirPath = origDirPath,
                        sha256Hash = origHash
                    )
                )

                val vaultUriStr = Uri.fromFile(destFile).toString()
                vaultEntitiesToUpsert += IndexedFileEntity(
                    uriString = vaultUriStr,
                    displayName = displayName,
                    parentPath = "Encrypted Vault",
                    sourceType = "VAULT",
                    sourceId = vaultScopeId,
                    mimeType = mimeType,
                    category = FileCategory.VAULT.name,
                    sizeBytes = plainSize,
                    lastModified = System.currentTimeMillis(),
                    lastAccessedAt = System.currentTimeMillis(),
                    sha256Hash = origHash,
                    isEncrypted = true,
                    isStarred = existingItem?.isStarred ?: false,
                    isHiddenOrTemp = false
                )
                if (deleteOriginal) {
                    origUrisToDelete += uriStr
                }
                tagsByUri[uriStr].orEmpty().forEach { tagId ->
                    newTagRefs += FileTagCrossRef(vaultUriStr, tagId)
                }
                count++
            }

            if (origUrisToDelete.isNotEmpty() || vaultEntitiesToUpsert.isNotEmpty()) {
                dao.syncSourceFiles(toUpsert = vaultEntitiesToUpsert, urisToDelete = origUrisToDelete)
            }
            if (newTagRefs.isNotEmpty()) {
                newTagRefs.chunked(450).forEach { dao.attachTags(it) }
            }
            count
        }

    /**
     * Migrates hardware-key (`AEF1`) or previously-sealed Vault files in [vaultScopeId]
     * to a newly activated PIN-wrapped DEK (`AEF3`) or back to hardware Keystore (`null`).
     */
    suspend fun migrateVaultFilesToKey(
        vaultScopeId: String = "vault",
        oldDek: SecretKey?,
        newDek: SecretKey?
    ): Int = withContext(Dispatchers.IO) {
        val rows = dao.getFilesForSourceSnapshot("VAULT", vaultScopeId)
        var migrated = 0
        rows.forEach { entity ->
            val src = Uri.parse(entity.uriString).path?.let { File(it) } ?: return@forEach
            if (!src.exists()) return@forEach
            val tmpPlain = File(previewDir.apply { mkdirs() }, "rekey_${UUID.randomUUID()}.tmp")
            val tmpEnc = File(src.parentFile, "${src.name}.rekey")
            try {
                tmpPlain.outputStream().use { out ->
                    CryptoManager.decryptFileToStream(src, out, oldDek)
                }
                tmpPlain.inputStream().use { input ->
                    CryptoManager.encryptStreamToFile(input, tmpEnc, newDek)
                }
                if (tmpEnc.exists() && tmpEnc.length() > 0L) {
                    if (src.delete() && tmpEnc.renameTo(src)) {
                        migrated++
                    }
                }
            } catch (_: Throwable) {
                tmpEnc.delete()
            } finally {
                tmpPlain.delete()
                if (tmpEnc.exists()) tmpEnc.delete()
            }
        }
        migrated
    }

    suspend fun decryptVaultFileToWorkspace(
        uriString: String,
        removeVaultCopy: Boolean = true,
        vaultDek: SecretKey? = null
    ): File? =
        withContext(Dispatchers.IO) {
            val item = dao.getFileByUri(uriString) ?: return@withContext null
            val vaultFile = Uri.parse(uriString).path?.let { File(it) } ?: return@withContext null
            if (!vaultFile.exists()) return@withContext null

            val meta = readVaultMeta(vaultFile)
            val fallbackDocs = File(workspaceDir, "Documents").apply { mkdirs() }
            val restoredDir = meta?.origDirPath?.let { File(it) }
                ?.takeIf { it.exists() && it.isDirectory && it.canWrite() }
                ?: fallbackDocs

            val targetName = meta?.displayName ?: item.displayName
            val outFile = resolveUniqueFile(restoredDir, targetName)
            val ok = runCatching {
                outFile.outputStream().use { out ->
                    CryptoManager.decryptFileToStream(vaultFile, out, vaultDek)
                }
            }.isSuccess
            if (!ok || !outFile.exists()) {
                outFile.delete()
                return@withContext null
            }

            val attachedTags = dao.getTagIdsForFile(uriString)
            if (removeVaultCopy) {
                vaultFile.delete()
                File(vaultFile.parentFile ?: vaultDir, "${vaultFile.name}.meta").delete()
                dao.deleteFileByUri(uriString)
            }

            val outUriStr = Uri.fromFile(outFile).toString()
            val mime = MimeDetector.detectMime(outFile)
            val inWorkspace = outFile.canonicalPath.startsWith(workspaceDir.canonicalPath)
            val relParent = if (inWorkspace) {
                outFile.parentFile?.relativeToOrSelf(workspaceDir)?.path?.ifBlank { "Workspace" } ?: "Workspace"
            } else {
                outFile.parentFile?.name ?: "Device Storage"
            }
            val restoredEntity = IndexedFileEntity(
                uriString = outUriStr,
                displayName = outFile.name,
                parentPath = relParent,
                sourceType = if (inWorkspace) "LOCAL_WORKSPACE" else "DEVICE_STORAGE",
                sourceId = if (inWorkspace) "internal" else "external_primary",
                mimeType = mime,
                category = MimeDetector.categorize(mime, outFile.name, isEncrypted = false).name,
                sizeBytes = outFile.length(),
                lastModified = outFile.lastModified(),
                lastAccessedAt = System.currentTimeMillis(),
                sha256Hash = meta?.sha256Hash?.takeIf { it.isNotEmpty() }
                    ?: runCatching { outFile.inputStream().use { CryptoManager.sha256Hex(it) } }.getOrDefault(""),
                isEncrypted = false,
                isStarred = item.isStarred,
                isHiddenOrTemp = false
            )
            dao.upsertFile(restoredEntity)
            if (attachedTags.isNotEmpty()) {
                dao.attachTags(attachedTags.map { tagId -> FileTagCrossRef(outUriStr, tagId) })
            }
            outFile
        }

    suspend fun decryptForPreview(uriString: String, vaultDek: SecretKey? = null): File? = withContext(Dispatchers.IO) {
        val item = dao.getFileByUri(uriString) ?: return@withContext null
        val vaultFile = Uri.parse(uriString).path?.let { File(it) } ?: return@withContext null
        if (!vaultFile.exists()) return@withContext null
        previewDir.mkdirs()
        val tempFile = File(previewDir, item.displayName)
        runCatching {
            tempFile.outputStream().use { out ->
                CryptoManager.decryptFileToStream(vaultFile, out, vaultDek)
            }
        }.onFailure {
            tempFile.delete()
            return@withContext null
        }
        dao.touchLastAccessed(uriString)
        tempFile
    }

    fun clearDecryptedPreviews() {
        previewDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    fun clearShareExports() {
        shareExportDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    suspend fun readTextPreview(
        uriString: String,
        maxChars: Int = 16_000,
        vaultDek: SecretKey? = null
    ): String? =
        withContext(Dispatchers.IO) {
            val item = dao.getFileByUri(uriString)
            if (item != null) {
                dao.touchLastAccessed(uriString)
            }
            if (item?.isEncrypted == true) {
                val temp = decryptForPreview(uriString, vaultDek) ?: return@withContext null
                return@withContext temp.readText(Charsets.UTF_8).take(maxChars)
            }
            openInputStreamForUri(Uri.parse(uriString))?.bufferedReader()?.use { reader ->
                val buf = CharArray(maxChars)
                val read = reader.read(buf)
                if (read > 0) String(buf, 0, read) else ""
            }
        }

    suspend fun readDocxPreview(
        uriString: String,
        maxChars: Int = 18_000,
        vaultDek: SecretKey? = null
    ): String? =
        withContext(Dispatchers.IO) {
            val item = dao.getFileByUri(uriString)
            val uri = if (item?.isEncrypted == true) {
                val dec = decryptForPreview(uriString, vaultDek) ?: return@withContext null
                Uri.fromFile(dec)
            } else {
                Uri.parse(uriString)
            }
            ArchiveManager.extractDocxPlainText(context, uri)?.take(maxChars)
        }

    suspend fun listArchiveEntries(
        uriString: String,
        fileName: String,
        vaultDek: SecretKey? = null
    ): List<ArchiveEntryInfo> =
        withContext(Dispatchers.IO) {
            val item = dao.getFileByUri(uriString)
            val targetUri = if (item?.isEncrypted == true) {
                val dec = decryptForPreview(uriString, vaultDek) ?: return@withContext emptyList()
                Uri.fromFile(dec).toString()
            } else {
                uriString
            }
            ArchiveManager.listEntries(context, targetUri, fileName)
        }

    suspend fun extractArchive(
        uriString: String,
        fileName: String,
        customTargetDir: File? = null,
        vaultDek: SecretKey? = null
    ): Result<Pair<File, Int>> =
        withContext(Dispatchers.IO) {
            val baseName = fileName.substringBeforeLast('.').replace(REGEX_SAFE_FILENAME, "_").ifBlank { "Extracted" }
            val outDir = customTargetDir ?: resolveUniqueFile(File(workspaceDir, "Archives").apply { mkdirs() }, baseName)
            val item = dao.getFileByUri(uriString)
            val sourceUri = if (item?.isEncrypted == true) {
                val dec = decryptForPreview(uriString, vaultDek)
                    ?: return@withContext Result.failure(IllegalStateException("Unable to decrypt archive"))
                Uri.fromFile(dec).toString()
            } else {
                uriString
            }
            val result = ArchiveManager.extractArchive(context, sourceUri, fileName, outDir)
            if (result.isSuccess) {
                rescanAllSources()
                Result.success(outDir to result.getOrDefault(0))
            } else {
                Result.failure(result.exceptionOrNull() ?: IllegalStateException("Extraction failed"))
            }
        }

    suspend fun createZipArchive(
        uris: List<String>,
        archiveName: String,
        compressionLevel: Int = Deflater.DEFAULT_COMPRESSION
    ): File? = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext null
        val archivesDir = File(workspaceDir, "Archives").apply { mkdirs() }
        val safeName = (if (archiveName.endsWith(".zip", true)) archiveName else "$archiveName.zip")
            .replace(REGEX_SAFE_FILENAME, "_")
        val destZip = resolveUniqueFile(archivesDir, safeName)
        val existingByUri = uris.chunked(400)
            .flatMap { dao.getFilesByUris(it) }
            .associateBy { it.uriString }
        val pairs = uris.mapNotNull { uriStr ->
            val item = existingByUri[uriStr]
            if (item != null && !item.isEncrypted) {
                item.displayName to Uri.parse(uriStr)
            } else {
                val uri = Uri.parse(uriStr)
                val local = if (uri.scheme == "file") uri.path?.let { File(it) } else null
                when {
                    local != null && local.exists() -> local.name to uri
                    uri.scheme == "content" -> (queryDisplayName(uri) ?: "item_${System.currentTimeMillis()}") to uri
                    else -> null
                }
            }
        }
        if (pairs.isEmpty()) return@withContext null
        val res = ArchiveManager.compressFilesToZip(context, pairs, destZip, compressionLevel)
        if (res.isSuccess) {
            rescanAllSources()
            destZip
        } else null
    }

    suspend fun deleteFiles(uris: List<String>): Int = withContext(Dispatchers.IO) {
        val deletedUris = mutableListOf<String>()
        uris.forEach { uriStr ->
            if (deletePhysicalUri(Uri.parse(uriStr))) {
                deletedUris += uriStr
            }
        }
        if (deletedUris.isNotEmpty()) {
            dao.deleteFilesByUris(deletedUris)
        }
        deletedUris.size
    }

    suspend fun renameFile(uriString: String, newName: String): Result<IndexedFileEntity> =
        withContext(Dispatchers.IO) {
            val cleanName = newName.trim().replace(REGEX_SLASHES, "_")
            if (cleanName.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Enter a valid filename"))
            }
            val parsed = Uri.parse(uriString)
            val existing = dao.getFileByUri(uriString)

            if (existing?.isEncrypted == true && parsed.scheme == "file") {
                val vaultFile = parsed.path?.let { File(it) }
                    ?: return@withContext Result.failure(IllegalStateException("Vault file not found"))
                val prevMeta = readVaultMeta(vaultFile)
                writeVaultMeta(
                    vaultFile = vaultFile,
                    meta = VaultMeta(
                        displayName = cleanName,
                        mimeType = MimeDetector.detectByExtension(cleanName),
                        origDirPath = prevMeta?.origDirPath,
                        sha256Hash = prevMeta?.sha256Hash ?: existing.sha256Hash
                    )
                )
                val updated = existing.copy(
                    displayName = cleanName,
                    mimeType = MimeDetector.detectByExtension(cleanName),
                    lastModified = System.currentTimeMillis()
                )
                dao.upsertFile(updated)
                return@withContext Result.success(updated)
            }

            if (parsed.scheme == "file" || parsed.scheme == null) {
                val srcFile = parsed.path?.let { File(it) }
                    ?: return@withContext Result.failure(IllegalStateException("Invalid file path"))
                if (!srcFile.exists()) {
                    return@withContext Result.failure(IllegalStateException("Source file does not exist"))
                }
                val parent = srcFile.parentFile
                    ?: return@withContext Result.failure(IllegalStateException("Cannot resolve parent directory"))
                val targetFile = File(parent, cleanName)
                if (targetFile.exists() && targetFile.absolutePath != srcFile.absolutePath) {
                    return@withContext Result.failure(IllegalStateException("A file named '$cleanName' already exists"))
                }
                val renamedOk = if (srcFile.absolutePath == targetFile.absolutePath) {
                    true
                } else {
                    srcFile.renameTo(targetFile) || runCatching {
                        srcFile.inputStream().use { input ->
                            targetFile.outputStream().use { output -> input.copyTo(output) }
                        }
                        if (targetFile.exists()) srcFile.delete() else false
                    }.getOrDefault(false)
                }
                if (!renamedOk) {
                    return@withContext Result.failure(IllegalStateException("Permission denied renaming file"))
                }

                val newUriStr = Uri.fromFile(targetFile).toString()
                val newMime = MimeDetector.detectMime(targetFile)
                val newEntity = (existing ?: buildAdHocEntity(targetFile, parent.name)).copy(
                    uriString = newUriStr,
                    displayName = targetFile.name,
                    mimeType = newMime,
                    category = MimeDetector.categorize(newMime, targetFile.name, false).name,
                    sizeBytes = targetFile.length(),
                    lastModified = targetFile.lastModified()
                )
                migrateFileDatabaseRefs(oldUri = uriString, newEntity = newEntity)
                Result.success(newEntity)
            } else {
                val renamedUri = runCatching {
                    DocumentsContract.renameDocument(context.contentResolver, parsed, cleanName)
                }.getOrNull() ?: return@withContext Result.failure(IllegalStateException("Unable to rename external file"))

                val newUriStr = renamedUri.toString()
                val doc = DocumentFile.fromSingleUri(context, renamedUri)
                val finalName = doc?.name ?: cleanName
                val newMime = MimeDetector.detectMime(context, renamedUri, finalName)
                val newEntity = (existing ?: IndexedFileEntity(
                    uriString = newUriStr,
                    displayName = finalName,
                    parentPath = "External",
                    sourceType = "SAF_EXTERNAL",
                    sourceId = "saf",
                    mimeType = newMime,
                    category = MimeDetector.categorize(newMime, finalName, false).name,
                    sizeBytes = doc?.length() ?: 0L,
                    lastModified = System.currentTimeMillis(),
                    lastAccessedAt = System.currentTimeMillis(),
                    sha256Hash = "",
                    isEncrypted = false,
                    isStarred = false,
                    isHiddenOrTemp = MimeDetector.isHiddenOrTemp(finalName)
                )).copy(
                    uriString = newUriStr,
                    displayName = finalName,
                    mimeType = newMime,
                    category = MimeDetector.categorize(newMime, finalName, false).name,
                    lastModified = System.currentTimeMillis()
                )
                migrateFileDatabaseRefs(oldUri = uriString, newEntity = newEntity)
                Result.success(newEntity)
            }
        }

    suspend fun makeFileCopy(uriString: String): Result<IndexedFileEntity> =
        withContext(Dispatchers.IO) {
            val parsed = Uri.parse(uriString)
            val existing = dao.getFileByUri(uriString)
            if (existing?.isEncrypted == true) {
                return@withContext Result.failure(IllegalStateException("Decrypt a Vault file before duplicating"))
            }

            if (parsed.scheme == "file" || parsed.scheme == null) {
                val srcFile = parsed.path?.let { File(it) }
                    ?: return@withContext Result.failure(IllegalStateException("Invalid file path"))
                if (!srcFile.exists() || srcFile.isDirectory) {
                    return@withContext Result.failure(IllegalStateException("File not found"))
                }
                val parent = srcFile.parentFile
                    ?: return@withContext Result.failure(IllegalStateException("Parent folder unavailable"))
                val base = srcFile.nameWithoutExtension
                val ext = srcFile.extension
                val desiredCopy = if (ext.isNotEmpty()) "${base}_copy.$ext" else "${srcFile.name}_copy"
                val destFile = resolveUniqueFile(parent, desiredCopy)
                val copiedOk = runCatching {
                    srcFile.inputStream().use { input ->
                        destFile.outputStream().use { output -> input.copyTo(output, 128 * 1024) }
                    }
                    true
                }.getOrDefault(false)
                if (!copiedOk || !destFile.exists()) {
                    destFile.delete()
                    return@withContext Result.failure(IllegalStateException("Could not write copy in ${parent.name}"))
                }
                val copyEntity = buildAdHocEntity(destFile, existing?.parentPath ?: parent.name).copy(
                    sha256Hash = existing?.sha256Hash.orEmpty(),
                    sourceType = existing?.sourceType ?: inferSourceType(destFile),
                    sourceId = existing?.sourceId ?: "internal"
                )
                dao.upsertFile(copyEntity)
                Result.success(copyEntity)
            } else {
                val doc = DocumentFile.fromSingleUri(context, parsed)
                    ?: return@withContext Result.failure(IllegalStateException("Cannot access document"))
                val parentUri = doc.parentFile?.uri ?: run {
                    // Fallback copy into Workspace/Documents when parent tree isn't exposed
                    val wsDocs = File(workspaceDir, "Documents").apply { mkdirs() }
                    val name = doc.name ?: "copy_${System.currentTimeMillis()}"
                    val destFile = resolveUniqueFile(wsDocs, "Copy_$name")
                    openInputStreamForUri(parsed)?.use { input ->
                        destFile.outputStream().use { out -> input.copyTo(out) }
                    } ?: return@withContext Result.failure(IllegalStateException("Failed reading document"))
                    val wsEntity = buildAdHocEntity(destFile, "Documents")
                    dao.upsertFile(wsEntity)
                    return@withContext Result.success(wsEntity)
                }
                val parentDoc = DocumentFile.fromTreeUri(context, parentUri)
                    ?: return@withContext Result.failure(IllegalStateException("Parent folder not writable"))
                val name = doc.name ?: "file"
                val base = name.substringBeforeLast('.')
                val ext = name.substringAfterLast('.', "")
                val desired = if (ext.isNotEmpty() && base != name) "${base}_copy.$ext" else "${name}_copy"
                val mime = existing?.mimeType ?: MimeDetector.detectMime(context, parsed, name)
                val created = parentDoc.createFile(mime, desired)
                    ?: return@withContext Result.failure(IllegalStateException("Permission denied creating copy"))
                val wrote = runCatching {
                    openInputStreamForUri(parsed)?.use { input ->
                        context.contentResolver.openOutputStream(created.uri)?.use { out ->
                            input.copyTo(out, 128 * 1024)
                        }
                    } != null
                }.getOrDefault(false)
                if (!wrote) {
                    created.delete()
                    return@withContext Result.failure(IllegalStateException("Failed copying document stream"))
                }
                val copyEntity = IndexedFileEntity(
                    uriString = created.uri.toString(),
                    displayName = created.name ?: desired,
                    parentPath = existing?.parentPath ?: (parentDoc.name ?: "External"),
                    sourceType = existing?.sourceType ?: "SAF_EXTERNAL",
                    sourceId = existing?.sourceId ?: parentUri.toString(),
                    mimeType = mime,
                    category = MimeDetector.categorize(mime, created.name ?: desired, false).name,
                    sizeBytes = created.length(),
                    lastModified = System.currentTimeMillis(),
                    lastAccessedAt = System.currentTimeMillis(),
                    sha256Hash = existing?.sha256Hash.orEmpty(),
                    isEncrypted = false,
                    isStarred = false,
                    isHiddenOrTemp = false
                )
                dao.upsertFile(copyEntity)
                Result.success(copyEntity)
            }
        }

    suspend fun copyOrMoveFiles(
        uris: List<String>,
        destPathOrSafUri: String,
        isSafDest: Boolean,
        move: Boolean
    ): Result<Int> = withContext(Dispatchers.IO) {
        var successCount = 0
        val safParentDoc = if (isSafDest) {
            val u = Uri.parse(destPathOrSafUri)
            DocumentFile.fromTreeUri(context, u) ?: DocumentFile.fromSingleUri(context, u)
        } else null
        val localDestDir = if (!isSafDest) File(destPathOrSafUri) else null

        if (isSafDest && (safParentDoc == null || !safParentDoc.isDirectory)) {
            return@withContext Result.failure(IllegalStateException("Selected destination folder is unavailable"))
        }
        if (!isSafDest && (localDestDir == null || !localDestDir.exists() || !localDestDir.isDirectory || !localDestDir.canWrite())) {
            return@withContext Result.failure(IllegalStateException("Destination folder is not writable"))
        }

        val existingByUri = uris.chunked(400)
            .flatMap { dao.getFilesByUris(it) }
            .associateBy { it.uriString }

        for (uriStr in uris) {
            val parsed = Uri.parse(uriStr)
            val existing = existingByUri[uriStr]
            if (existing?.isEncrypted == true) continue

            val srcFile = if (parsed.scheme == "file" || parsed.scheme == null) parsed.path?.let { File(it) } else null
            if (srcFile?.isDirectory == true) continue

            val fileName = existing?.displayName ?: srcFile?.name ?: queryDisplayName(parsed) ?: "file_${System.currentTimeMillis()}"
            val mime = existing?.mimeType
                ?: srcFile?.let { MimeDetector.detectMime(it) }
                ?: MimeDetector.detectMime(context, parsed, fileName)

            if (!isSafDest && localDestDir != null) {
                if (srcFile != null && srcFile.parentFile?.canonicalPath == localDestDir.canonicalPath) {
                    // Same folder: skip on move, make unique copy on copy
                    if (move) continue
                }
                val destFile = resolveUniqueFile(localDestDir, fileName)
                val wrote = runCatching {
                    openInputStreamForUri(parsed)?.use { input ->
                        destFile.outputStream().use { out -> input.copyTo(out, 128 * 1024) }
                    } != null && destFile.exists()
                }.getOrDefault(false)
                if (!wrote) {
                    destFile.delete()
                    continue
                }
                val newEntity = buildAdHocEntity(destFile, localDestDir.name).copy(
                    sha256Hash = existing?.sha256Hash.orEmpty(),
                    isStarred = if (move) existing?.isStarred == true else false,
                    sourceType = inferSourceType(destFile)
                )
                if (move) {
                    if (deletePhysicalUri(parsed)) {
                        migrateFileDatabaseRefs(oldUri = uriStr, newEntity = newEntity)
                    } else {
                        dao.upsertFile(newEntity)
                    }
                } else {
                    dao.upsertFile(newEntity)
                }
                successCount++
            } else if (isSafDest && safParentDoc != null) {
                val created = safParentDoc.createFile(mime, fileName) ?: continue
                val wrote = runCatching {
                    openInputStreamForUri(parsed)?.use { input ->
                        context.contentResolver.openOutputStream(created.uri)?.use { out ->
                            input.copyTo(out, 128 * 1024)
                        }
                    } != null
                }.getOrDefault(false)
                if (!wrote) {
                    created.delete()
                    continue
                }
                val newEntity = IndexedFileEntity(
                    uriString = created.uri.toString(),
                    displayName = created.name ?: fileName,
                    parentPath = safParentDoc.name ?: "External",
                    sourceType = "SAF_EXTERNAL",
                    sourceId = destPathOrSafUri,
                    mimeType = mime,
                    category = MimeDetector.categorize(mime, created.name ?: fileName, false).name,
                    sizeBytes = existing?.sizeBytes ?: created.length(),
                    lastModified = System.currentTimeMillis(),
                    lastAccessedAt = System.currentTimeMillis(),
                    sha256Hash = existing?.sha256Hash.orEmpty(),
                    isEncrypted = false,
                    isStarred = if (move) existing?.isStarred == true else false,
                    isHiddenOrTemp = false
                )
                if (move) {
                    if (deletePhysicalUri(parsed)) {
                        migrateFileDatabaseRefs(oldUri = uriStr, newEntity = newEntity)
                    } else {
                        dao.upsertFile(newEntity)
                    }
                } else {
                    dao.upsertFile(newEntity)
                }
                successCount++
            }
        }
        Result.success(successCount)
    }

    suspend fun listDestinationRoots(): List<DestinationFolderEntry> = withContext(Dispatchers.IO) {
        val entries = mutableListOf(
            DestinationFolderEntry(workspaceDir.absolutePath, "Workspace", isSafUri = false)
        )
        if (hasAllFilesAccess()) {
            discoverExternalStorageRoots().forEach { root ->
                entries += DestinationFolderEntry(root.rootDir.absolutePath, root.label, isSafUri = false)
            }
        }
        dao.getMountedRootsSnapshot().forEach { saf ->
            entries += DestinationFolderEntry(saf.treeUri, saf.label, isSafUri = true)
        }
        entries
    }

    suspend fun listDestinationSubfolders(pathOrUri: String, isSaf: Boolean): List<DestinationFolderEntry> =
        withContext(Dispatchers.IO) {
            if (!isSaf) {
                val dir = File(pathOrUri)
                if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
                runCatching { dir.listFiles() }.getOrNull().orEmpty()
                    .filter { it.isDirectory && !it.name.startsWith(".") }
                    .sortedBy { it.name.lowercase() }
                    .map { DestinationFolderEntry(it.absolutePath, it.name, isSafUri = false) }
            } else {
                val u = Uri.parse(pathOrUri)
                val doc = DocumentFile.fromTreeUri(context, u) ?: return@withContext emptyList()
                doc.listFiles()
                    .filter { it.isDirectory && !(it.name ?: "").startsWith(".") }
                    .sortedBy { (it.name ?: "").lowercase() }
                    .mapNotNull { sub ->
                        val label = sub.name ?: return@mapNotNull null
                        DestinationFolderEntry(sub.uri.toString(), label, isSafUri = true)
                    }
            }
        }

    suspend fun createDestinationSubfolder(
        parentPathOrUri: String,
        isSaf: Boolean,
        folderName: String
    ): DestinationFolderEntry? = withContext(Dispatchers.IO) {
        val clean = folderName.trim().replace(REGEX_SLASHES, "_")
        if (clean.isBlank()) return@withContext null
        if (!isSaf) {
            val base = File(parentPathOrUri)
            if (!base.canWrite()) return@withContext null
            val target = File(base, clean).apply { mkdirs() }
            if (target.exists() && target.isDirectory) {
                DestinationFolderEntry(target.absolutePath, target.name, isSafUri = false)
            } else null
        } else {
            val doc = DocumentFile.fromTreeUri(context, Uri.parse(parentPathOrUri)) ?: return@withContext null
            val sub = doc.createDirectory(clean) ?: return@withContext null
            DestinationFolderEntry(sub.uri.toString(), sub.name ?: clean, isSafUri = true)
        }
    }

    private suspend fun migrateFileDatabaseRefs(oldUri: String, newEntity: IndexedFileEntity) {
        val tagIds = dao.getTagIdsForFile(oldUri)
        if (oldUri != newEntity.uriString) {
            dao.deleteFileByUri(oldUri)
        }
        dao.upsertFile(newEntity)
        if (tagIds.isNotEmpty()) {
            dao.attachTags(tagIds.map { tid -> FileTagCrossRef(newEntity.uriString, tid) })
        }
        if (oldUri != newEntity.uriString) {
            dao.updateCustomFolderItemUri(oldUri, newEntity.uriString)
        }
    }

    private fun inferSourceType(file: File): String {
        val isWs = runCatching { file.canonicalPath.startsWith(workspaceDir.canonicalPath) }.getOrDefault(false)
        return if (isWs) "LOCAL_WORKSPACE" else "DEVICE_STORAGE"
    }

    private fun buildAdHocEntity(file: File, fallbackParent: String): IndexedFileEntity {
        val isWs = runCatching { file.canonicalPath.startsWith(workspaceDir.canonicalPath) }.getOrDefault(false)
        val relParent = if (isWs) {
            file.parentFile?.let { p ->
                runCatching { p.relativeToOrSelf(workspaceDir).path }.getOrNull()
            }?.takeIf { it.isNotEmpty() && it != "." } ?: "Workspace"
        } else {
            file.parentFile?.name ?: fallbackParent
        }
        val mime = MimeDetector.detectMime(file)
        return IndexedFileEntity(
            uriString = Uri.fromFile(file).toString(),
            displayName = file.name,
            parentPath = relParent,
            sourceType = if (isWs) "LOCAL_WORKSPACE" else "DEVICE_STORAGE",
            sourceId = if (isWs) "internal" else "external_primary",
            mimeType = mime,
            category = MimeDetector.categorize(mime, file.name, false).name,
            sizeBytes = file.length(),
            lastModified = file.lastModified(),
            lastAccessedAt = System.currentTimeMillis(),
            sha256Hash = "",
            isEncrypted = false,
            isStarred = false,
            isHiddenOrTemp = MimeDetector.isHiddenOrTemp(file.name)
        )
    }

    suspend fun toggleStar(uriString: String, currentlyStarred: Boolean) {
        dao.setStarred(uriString, !currentlyStarred)
    }

    suspend fun createTag(name: String, colorHex: Long) {
        if (name.isBlank()) return
        dao.insertTag(TagEntity(name = name.trim(), colorHex = colorHex))
    }

    suspend fun toggleTagOnFiles(uris: List<String>, tagId: Long, attach: Boolean) {
        if (uris.isEmpty()) return
        if (attach) {
            uris.map { FileTagCrossRef(it, tagId) }.chunked(450).forEach { dao.attachTags(it) }
        } else {
            uris.chunked(450).forEach { dao.detachTagFromFiles(it, tagId) }
        }
    }

    suspend fun createCustomFolder(
        name: String,
        iconKey: String,
        colorHex: Long,
        linkedPathOrUri: String? = null
    ): Long {
        return dao.insertCustomFolder(
            CustomFolderEntity(
                name = name.trim(),
                iconKey = iconKey,
                colorHex = colorHex,
                linkedPathOrUri = linkedPathOrUri
            )
        )
    }

    suspend fun addFilesToCustomFolder(folderId: Long, uris: List<String>) {
        if (uris.isEmpty()) return
        uris.map { CustomFolderItemCrossRef(folderId, it) }
            .chunked(450)
            .forEach { dao.addFilesToCustomFolderBatch(it) }
    }

    suspend fun deleteCustomFolder(folderId: Long) {
        dao.deleteCustomFolder(folderId)
    }

    private fun readPrimaryDeviceStorageBytes(): Pair<Long, Long> {
        val now = System.currentTimeMillis()
        val cached = cachedPrimaryBytes
        if (cached != null && (now - cachedPrimaryBytesAtMs) < storageCacheTtlMs) {
            return cached
        }
        val computed = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val stats = context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
                val total = stats.getTotalBytes(StorageManager.UUID_DEFAULT)
                val free = stats.getFreeBytes(StorageManager.UUID_DEFAULT)
                if (total > 0L) return@runCatching total to free
            }
            val dataStat = StatFs(Environment.getDataDirectory().path)
            dataStat.totalBytes to dataStat.availableBytes
        }.getOrElse {
            val dataStat = StatFs(Environment.getDataDirectory().path)
            dataStat.totalBytes to dataStat.availableBytes
        }
        cachedPrimaryBytes = computed
        cachedPrimaryBytesAtMs = now
        return computed
    }

    private fun querySqlitePageStats(): Pair<Int, Int> {
        return runCatching {
            val db = AetherDatabase.getInstance(context).openHelper.readableDatabase
            val pageCount = db.query("PRAGMA page_count;").use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
            val freelistCount = db.query("PRAGMA freelist_count;").use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
            pageCount to freelistCount
        }.getOrDefault(0 to 0)
    }

    suspend fun defragmentStorage(): DefragmentationResult = withContext(Dispatchers.IO) {
        val beforeMetrics = computeFragmentationMetrics()
        var compactedCount = 0
        var orphanCleaned = 0L

        // 1. Clean orphaned leftover preview/temp fragments outside user archives/docs
        listOfNotNull(previewDir).forEach { dir ->
            dir.walkBottomUp().forEach { f ->
                if (f.isFile) {
                    orphanCleaned += f.length()
                    f.delete()
                }
            }
        }

        // 2. Contiguously rewrite workspace files <= 32 MB through buffered sequential writes + fsync
        val maxRewriteBytes = 32L * 1024L * 1024L
        val buffer = ByteArray(128 * 1024)
        workspaceDir.walkTopDown()
            .filter { it.isFile && !it.name.endsWith(".defrag_tmp") && it.length() in 1L..maxRewriteBytes }
            .forEach { target ->
                val tmp = File(target.parentFile, "${target.name}.defrag_tmp")
                val origMod = target.lastModified()
                val ok = runCatching {
                    target.inputStream().use { input ->
                        java.io.FileOutputStream(tmp).use { fos ->
                            var n = input.read(buffer)
                            while (n != -1) {
                                fos.write(buffer, 0, n)
                                n = input.read(buffer)
                            }
                            fos.flush()
                            runCatching { fos.fd.sync() }
                        }
                    }
                    tmp.length() == target.length()
                }.getOrDefault(false)

                if (ok) {
                    if (tmp.renameTo(target)) {
                        target.setLastModified(origMod)
                        compactedCount++
                    } else {
                        tmp.delete()
                    }
                } else {
                    tmp.delete()
                }
            }

        // 3. Defragment & vacuum the encrypted SQLite index database
        val (_, freeBefore) = querySqlitePageStats()
        runCatching {
            val db = AetherDatabase.getInstance(context).openHelper.writableDatabase
            db.execSQL("PRAGMA wal_checkpoint(TRUNCATE);")
            db.execSQL("VACUUM;")
        }
        val (_, freeAfter) = querySqlitePageStats()
        val pagesFreed = (freeBefore - freeAfter).coerceAtLeast(0)

        rescanAllSources()
        val afterMetrics = computeFragmentationMetrics()
        DefragmentationResult(
            filesCompacted = compactedCount,
            orphanTempCleanedBytes = orphanCleaned,
            dbPagesFreed = pagesFreed,
            beforePercent = beforeMetrics.fragmentationPercent,
            afterPercent = afterMetrics.fragmentationPercent
        )
    }

    suspend fun computeStorageHealth(
        categoryStats: List<CategoryStorageStat>,
        duplicates: List<IndexedFileEntity>,
        mountedRoots: List<MountedRootEntity>
    ): StorageHealthSummary = withContext(Dispatchers.IO) {
        val (totalDevice, availDevice) = readPrimaryDeviceStorageBytes()
        val usedDevice = (totalDevice - availDevice).coerceAtLeast(0L)
        val usedPercent = if (totalDevice > 0L) {
            ((usedDevice.toDouble() / totalDevice.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else 0

        val workspaceBytes = workspaceDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val vaultBytes = vaultDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

        val groupedDupes = duplicates.groupBy { it.sha256Hash }.filter { it.value.size > 1 }
        val duplicateReclaim = groupedDupes.values.sumOf { list ->
            list.drop(1).sumOf { it.sizeBytes }
        }

        val status = when {
            usedPercent >= 90 -> "Low Free Space"
            usedPercent >= 78 -> "Monitor Capacity"
            else -> "Balanced"
        }

        val volumes = collectStorageVolumes(mountedRoots)

        StorageHealthSummary(
            totalDeviceBytes = totalDevice,
            availableDeviceBytes = availDevice,
            usedDeviceBytes = usedDevice,
            usedPercent = usedPercent,
            workspaceBytes = workspaceBytes,
            vaultBytes = vaultBytes,
            duplicateReclaimableBytes = duplicateReclaim,
            duplicateGroupCount = groupedDupes.size,
            healthStatus = status,
            categoryStats = categoryStats,
            volumes = volumes
        )
    }

    private fun collectStorageVolumes(mountedRoots: List<MountedRootEntity>): List<StorageVolumeInfo> {
        val cacheKey = "${hasAllFilesAccess()}|${mountedRoots.joinToString(",") { it.treeUri }}"
        val now = System.currentTimeMillis()
        val cached = cachedVolumes
        if (cached != null && cachedVolumesKey == cacheKey && (now - cachedVolumesAtMs) < storageCacheTtlMs) {
            return cached
        }
        val result = mutableListOf<StorageVolumeInfo>()
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
        val (primaryTotal, primaryAvail) = readPrimaryDeviceStorageBytes()
        val discoveredRoots = if (hasAllFilesAccess()) {
            val cachedRoots = cachedExternalRoots
            if (cachedRoots != null && cachedExternalRootsPerm == true && (now - cachedExternalRootsAtMs) < storageCacheTtlMs) {
                cachedRoots
            } else {
                discoverExternalStorageRoots().also {
                    cachedExternalRoots = it
                    cachedExternalRootsPerm = true
                    cachedExternalRootsAtMs = now
                }
            }
        } else emptyList()

        if (sm != null) {
            sm.storageVolumes.forEachIndexed { index, vol ->
                val desc = vol.getDescription(context) ?: if (vol.isPrimary) "Internal Storage" else "External Drive"
                val uuid = vol.uuid ?: if (vol.isPrimary) "primary" else "ext_$index"
                val mounted = mountedRoots.firstOrNull {
                    it.volumeUuid.contains(uuid, ignoreCase = true) ||
                        (vol.isPrimary && it.treeUri.contains("primary", ignoreCase = true))
                }
                val dirFromApi30 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) vol.directory else null
                val fallbackRoot = discoveredRoots.firstOrNull { root ->
                    if (vol.isPrimary) !root.isRemovable
                    else root.isRemovable && (root.sourceId.contains(uuid, ignoreCase = true) || root.rootDir.name.equals(uuid, ignoreCase = true))
                }?.rootDir
                val dirPath = dirFromApi30?.takeIf { it.exists() }
                    ?: fallbackRoot?.takeIf { it.exists() }
                    ?: if (vol.isPrimary) Environment.getExternalStorageDirectory().takeIf { it.exists() } else null

                val (total, avail) = if (vol.isPrimary) {
                    primaryTotal to primaryAvail
                } else if (dirPath != null && dirPath.exists()) {
                    runCatching {
                        val s = StatFs(dirPath.path)
                        s.totalBytes to s.availableBytes
                    }.getOrDefault(0L to 0L)
                } else {
                    0L to 0L
                }
                val rootPath = dirPath?.absolutePath
                result += StorageVolumeInfo(
                    id = uuid,
                    label = desc,
                    isRemovable = vol.isRemovable,
                    totalBytes = total,
                    availableBytes = avail,
                    isMountedInApp = mounted != null || rootPath != null,
                    treeUri = mounted?.treeUri,
                    rootPath = rootPath
                )
            }
        }
        // Include any physical external roots not returned by StorageManager
        discoveredRoots.forEach { ext ->
            val extPath = ext.rootDir.absolutePath
            if (result.none { it.rootPath == extPath }) {
                val (total, avail) = runCatching {
                    val s = StatFs(extPath)
                    s.totalBytes to s.availableBytes
                }.getOrDefault(0L to 0L)
                result += StorageVolumeInfo(
                    id = ext.sourceId,
                    label = ext.label,
                    isRemovable = ext.isRemovable,
                    totalBytes = total,
                    availableBytes = avail,
                    isMountedInApp = true,
                    treeUri = null,
                    rootPath = extPath
                )
            }
        }
        // Include any SAF mounted roots that weren't matched to StorageVolume
        mountedRoots.forEach { root ->
            if (result.none { it.treeUri == root.treeUri }) {
                result += StorageVolumeInfo(
                    id = root.treeUri,
                    label = root.label,
                    isRemovable = root.isRemovable,
                    totalBytes = 0L,
                    availableBytes = 0L,
                    isMountedInApp = true,
                    treeUri = root.treeUri,
                    rootPath = null
                )
            }
        }
        cachedVolumes = result
        cachedVolumesKey = cacheKey
        cachedVolumesAtMs = now
        return result
    }

    suspend fun browseLocalDirectory(dir: File, showHidden: Boolean): List<BrowserNode> =
        withContext(Dispatchers.IO) {
            if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
            val children = runCatching { dir.listFiles()?.toList() }.getOrNull() ?: return@withContext emptyList()
            val childUris = children.filter { it.isFile }.map { Uri.fromFile(it).toString() }
            val existingWithTagsByUri = childUris.chunked(400)
                .flatMap { dao.getFilesWithTagsByUris(it) }
                .associateBy { it.file.uriString }
            children.filter { file ->
                showHidden || (!file.name.startsWith(".") && !MimeDetector.isHiddenOrTemp(file.name))
            }.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
                .map { child ->
                    if (child.isDirectory) {
                        val subCount = runCatching { child.listFiles()?.size }.getOrNull() ?: 0
                        BrowserNode(
                            id = child.absolutePath,
                            name = child.name,
                            isDirectory = true,
                            sizeBytes = 0L,
                            lastModified = child.lastModified(),
                            mimeType = "inode/directory",
                            childCount = subCount,
                            localPath = child.absolutePath
                        )
                    } else {
                        val uriStr = Uri.fromFile(child).toString()
                        val mime = MimeDetector.detectMime(child)
                        val fileWithTags = existingWithTagsByUri[uriStr] ?: FileWithTags(
                            IndexedFileEntity(
                                uriString = uriStr,
                                displayName = child.name,
                                parentPath = child.parentFile?.name ?: "Storage",
                                sourceType = inferSourceType(child),
                                sourceId = "external_primary",
                                mimeType = mime,
                                category = MimeDetector.categorize(mime, child.name, false).name,
                                sizeBytes = child.length(),
                                lastModified = child.lastModified(),
                                lastAccessedAt = child.lastModified(),
                                sha256Hash = "",
                                isEncrypted = false,
                                isStarred = false,
                                isHiddenOrTemp = MimeDetector.isHiddenOrTemp(child.name)
                            ),
                            emptyList()
                        )
                        BrowserNode(
                            id = uriStr,
                            name = child.name,
                            isDirectory = false,
                            sizeBytes = child.length(),
                            lastModified = child.lastModified(),
                            mimeType = mime,
                            fileItem = fileWithTags,
                            localPath = child.absolutePath
                        )
                    }
                }
        }

    suspend fun browseSafDirectory(docOrTreeUri: Uri, showHidden: Boolean): List<BrowserNode> =
        withContext(Dispatchers.IO) {
            val doc = DocumentFile.fromTreeUri(context, docOrTreeUri)
                ?: DocumentFile.fromSingleUri(context, docOrTreeUri)
                ?: return@withContext emptyList()
            val children = doc.listFiles().toList()
            val childUris = children.filter { it.isFile }.map { it.uri.toString() }
            val existingWithTagsByUri = childUris.chunked(400)
                .flatMap { dao.getFilesWithTagsByUris(it) }
                .associateBy { it.file.uriString }
            children.filter { child ->
                val name = child.name ?: return@filter false
                showHidden || (!name.startsWith(".") && !MimeDetector.isHiddenOrTemp(name))
            }.sortedWith(compareBy<DocumentFile>({ !it.isDirectory }, { (it.name ?: "").lowercase() }))
                .mapNotNull { child ->
                    val name = child.name ?: return@mapNotNull null
                    val uriStr = child.uri.toString()
                    if (child.isDirectory) {
                        BrowserNode(
                            id = uriStr,
                            name = name,
                            isDirectory = true,
                            sizeBytes = 0L,
                            lastModified = child.lastModified(),
                            mimeType = "inode/directory",
                            documentUri = uriStr
                        )
                    } else {
                        val mime = MimeDetector.detectMime(context, child.uri, name)
                        val fileWithTags = existingWithTagsByUri[uriStr] ?: FileWithTags(
                            IndexedFileEntity(
                                uriString = uriStr,
                                displayName = name,
                                parentPath = doc.name ?: "External",
                                sourceType = "SAF_EXTERNAL",
                                sourceId = docOrTreeUri.toString(),
                                mimeType = mime,
                                category = MimeDetector.categorize(mime, name, false).name,
                                sizeBytes = child.length(),
                                lastModified = child.lastModified(),
                                lastAccessedAt = child.lastModified(),
                                sha256Hash = "",
                                isEncrypted = false,
                                isStarred = false,
                                isHiddenOrTemp = MimeDetector.isHiddenOrTemp(name)
                            ),
                            emptyList()
                        )
                        BrowserNode(
                            id = uriStr,
                            name = name,
                            isDirectory = false,
                            sizeBytes = child.length(),
                            lastModified = child.lastModified(),
                            mimeType = mime,
                            fileItem = fileWithTags,
                            documentUri = uriStr
                        )
                    }
                }
        }

    suspend fun listExistingDeviceFolders(): List<File> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = cachedDeviceFolders
        if (cached != null && (now - cachedDeviceFoldersAtMs) < storageCacheTtlMs) {
            return@withContext cached
        }
        val dirs = mutableListOf<File>()
        workspaceDir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.let {
            dirs.addAll(it)
        }
        if (hasAllFilesAccess()) {
            val extRoots = getDiscoverableExternalRoots()
            extRoots.forEach { ext ->
                runCatching { ext.rootDir.listFiles() }.getOrNull()
                    ?.filter {
                        it.isDirectory &&
                            !it.name.startsWith(".") &&
                            !it.name.equals("Android", ignoreCase = true) &&
                            !it.name.equals("LOST.DIR", ignoreCase = true)
                    }
                    ?.sortedBy { it.name.lowercase() }
                    ?.let { dirs.addAll(it) }
            }
        }
        val result = dirs.distinctBy { it.absolutePath }
        cachedDeviceFolders = result
        cachedDeviceFoldersAtMs = now
        result
    }

    suspend fun runStorageIoBenchmark(): IoBenchmarkResult = withContext(Dispatchers.IO) {
        val benchFile = File(context.cacheDir, "aether_io_bench.tmp")
        val payloadSize = 4 * 1024 * 1024 // 4 MB
        val chunk = ByteArray(64 * 1024) { idx -> (idx % 251).toByte() }
        var writeMbPs = 0f
        var readMbPs = 0f
        var latencyMs = 1.2f
        try {
            val wStart = System.nanoTime()
            java.io.FileOutputStream(benchFile).use { fos ->
                repeat(payloadSize / chunk.size) {
                    fos.write(chunk)
                }
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            val wElapsedSec = ((System.nanoTime() - wStart).coerceAtLeast(1_000_000L)) / 1_000_000_000.0
            writeMbPs = (4.0 / wElapsedSec).toFloat().coerceIn(5f, 2500f)

            val rStart = System.nanoTime()
            val readBuf = ByteArray(64 * 1024)
            benchFile.inputStream().use { fis ->
                while (fis.read(readBuf) != -1) {
                    // sequential read pass
                }
            }
            val rElapsedSec = ((System.nanoTime() - rStart).coerceAtLeast(500_000L)) / 1_000_000_000.0
            readMbPs = (4.0 / rElapsedSec).toFloat().coerceIn(10f, 4500f)

            val latStart = System.nanoTime()
            RandomAccessFile(benchFile, "r").use { raf ->
                val offsets = longArrayOf(0L, 1_048_576L, 2_621_440L, 3_670_016L)
                offsets.forEach { pos ->
                    raf.seek(pos)
                    raf.read()
                }
            }
            latencyMs = ((System.nanoTime() - latStart) / 4_000_000.0).toFloat().coerceIn(0.05f, 80f)
        } finally {
            benchFile.delete()
        }
        IoBenchmarkResult(
            writeSpeedMbPs = writeMbPs,
            readSpeedMbPs = readMbPs,
            randomAccessLatencyMs = latencyMs
        )
    }

    suspend fun computeFragmentationMetrics(): FragmentationMetrics = withContext(Dispatchers.IO) {
        val agg = dao.getFragmentationAggregate()
        val count = agg.fileCount
        val (pageCount, freelistCount) = querySqlitePageStats()
        val dbFreelistPct = if (pageCount > 0) {
            ((freelistCount.toFloat() / pageCount) * 100f).toInt().coerceIn(0, 100)
        } else 0

        if (count == 0) {
            return@withContext FragmentationMetrics(
                fragmentationPercent = dbFreelistPct,
                dbFreelistPercent = dbFreelistPct,
                smallFileRatioPercent = 0,
                avgFileSizeBytes = 0L,
                maxDirectoryDepth = 1,
                totalIndexedCount = 0,
                scatterStatus = if (dbFreelistPct == 0) "Contiguous" else "Database Scatter"
            )
        }
        val smallRatio = ((agg.smallFileCount.toFloat() / count) * 100f).toInt().coerceIn(0, 100)
        val avgSize = agg.totalBytes / count
        val distinctParents = dao.getDistinctVisibleParentPaths()
        var maxDepth = 1
        for (p in distinctParents) {
            val d = countNonBlankSegments(p)
            if (d > maxDepth) maxDepth = d
        }
        val orphanPreviewBytes = previewDir.listFiles()?.count { it.isFile } ?: 0

        // Composite directly from measured database page slack + small-file scatter + temp orphans
        val frag = ((dbFreelistPct * 0.50f) + (smallRatio * 0.35f) + (orphanPreviewBytes.coerceAtMost(15) * 1f))
            .toInt()
            .coerceIn(0, 100)
        val status = when {
            frag <= 20 -> "Contiguous"
            frag <= 50 -> "Moderate Scatter"
            else -> "High Scatter"
        }
        FragmentationMetrics(
            fragmentationPercent = frag,
            dbFreelistPercent = dbFreelistPct,
            smallFileRatioPercent = smallRatio,
            avgFileSizeBytes = avgSize,
            maxDirectoryDepth = maxDepth,
            totalIndexedCount = count,
            scatterStatus = status
        )
    }

    suspend fun exportPortableEncryptedFile(
        uriString: String,
        format: PortableExportFormat,
        passphrase: String,
        vaultDek: SecretKey? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        val chars = passphrase.toCharArray()
        var tempDecrypted: File? = null
        try {
            runCatching {
                require(chars.isNotEmpty()) { "Passphrase is required" }
                val uri = Uri.parse(uriString)
                val item = dao.getFileByUri(uriString)
                val displayName = (item?.displayName ?: queryDisplayName(uri) ?: "shared_file")
                    .replace(REGEX_SAFE_FILENAME, "_")
                val mime = item?.mimeType ?: MimeDetector.detectMime(context, uri, displayName)
                val plainFile: File = if (item?.isEncrypted == true) {
                    val dec = decryptForPreview(uriString, vaultDek)
                        ?: error("Could not unlock Vault file for export")
                    tempDecrypted = dec
                    dec
                } else if (uri.scheme == "file" || uri.scheme == null) {
                    val direct = uri.path?.let { File(it) }
                    if (direct != null && direct.exists() && direct.isFile) {
                        direct
                    } else {
                        error("Source file not accessible")
                    }
                } else {
                    val copy = File(shareExportDir.apply { mkdirs() }, "src_${UUID.randomUUID()}_$displayName")
                    tempDecrypted = copy
                    openInputStreamForUri(uri)?.use { input ->
                        copy.outputStream().use { out -> input.copyTo(out) }
                    } ?: error("Unable to open file stream")
                    copy
                }

                shareExportDir.mkdirs()
                when (format) {
                    PortableExportFormat.AETHER_VAULT -> {
                        val dest = resolveUniqueFile(shareExportDir, "$displayName.aethervault")
                        plainFile.inputStream().use { input ->
                            CryptoManager.encryptPortableToFile(
                                input = input,
                                destFile = dest,
                                passphrase = chars,
                                originalName = displayName,
                                mimeType = mime,
                                originalSizeBytes = plainFile.length()
                            )
                        }
                        dest
                    }

                    PortableExportFormat.AES_256_ZIP -> {
                        val base = displayName.substringBeforeLast('.').ifBlank { displayName }
                        val dest = resolveUniqueFile(shareExportDir, "${base}_locked.zip")
                        ArchiveManager.createEncryptedAesZip(
                            sourceFiles = listOf(plainFile to displayName),
                            destZip = dest,
                            password = chars
                        ).getOrThrow()
                    }
                }
            }
        } finally {
            chars.fill('\u0000')
            tempDecrypted?.let { temp ->
                if (temp.parentFile == shareExportDir) {
                    temp.delete()
                }
            }
        }
    }

    suspend fun inspectEncryptedContainer(uri: Uri, displayNameHint: String? = null): EncryptedContainerKind =
        withContext(Dispatchers.IO) {
            val fmt = openInputStreamForUri(uri)?.use { CryptoManager.inspectFormat(it) }
                ?: AetherFileFormat.UNKNOWN
            when (fmt) {
                AetherFileFormat.AEF2_PORTABLE_PASSPHRASE -> return@withContext EncryptedContainerKind.AEF2_PORTABLE
                AetherFileFormat.AEF1_KEYSTORE -> return@withContext EncryptedContainerKind.AEF1_DEVICE_VAULT
                AetherFileFormat.AEF3_VAULT_DEK -> return@withContext EncryptedContainerKind.AEF3_DEK_VAULT
                AetherFileFormat.UNKNOWN -> Unit
            }
            val name = (displayNameHint ?: queryDisplayName(uri) ?: "").lowercase()
            if (name.endsWith(".zip") || ArchiveManager.isZipEncrypted(context, uri)) {
                if (ArchiveManager.isZipEncrypted(context, uri)) {
                    return@withContext EncryptedContainerKind.AES_ENCRYPTED_ZIP
                }
            }
            EncryptedContainerKind.NOT_ENCRYPTED
        }

    suspend fun decodePortableToPreview(
        uri: Uri,
        passphrase: String
    ): Result<DecodedPortableResult> = withContext(Dispatchers.IO) {
        val chars = passphrase.toCharArray()
        try {
            runCatching {
                require(chars.isNotEmpty()) { "Enter the password or keyword" }
                val kind = inspectEncryptedContainer(uri)
                val decodeSessionDir = File(previewDir.apply { mkdirs() }, "decoded_${UUID.randomUUID()}").apply { mkdirs() }
                when (kind) {
                    EncryptedContainerKind.AEF2_PORTABLE -> {
                        var destFile: File? = null
                        val meta = openInputStreamForUri(uri)?.use { input ->
                            CryptoManager.decryptPortableStream(input, chars) { meta ->
                                val out = resolveUniqueFile(decodeSessionDir, meta.displayName)
                                destFile = out
                                out.outputStream().buffered()
                            }
                        } ?: error("Unable to open encrypted container")
                        val primary = destFile ?: error("Decoded file missing")
                        val text = extractQuickTextPreview(primary, meta.mimeType)
                        DecodedPortableResult(
                            displayName = meta.displayName,
                            mimeType = meta.mimeType,
                            extractedFiles = listOf(primary),
                            primaryFile = primary,
                            shareableUri = getShareableUri("", primary),
                            textPreview = text
                        )
                    }

                    EncryptedContainerKind.AES_ENCRYPTED_ZIP -> {
                        val extracted = ArchiveManager.decryptAesZipToDir(
                            context = context,
                            uri = uri,
                            password = chars,
                            targetDir = decodeSessionDir
                        ).getOrThrow()
                        val primary = extracted.firstOrNull() ?: error("Encrypted archive contained no files")
                        val mime = MimeDetector.detectMime(primary)
                        val text = if (extracted.size == 1) extractQuickTextPreview(primary, mime) else null
                        DecodedPortableResult(
                            displayName = if (extracted.size == 1) primary.name else "${extracted.size} Unlocked Files",
                            mimeType = mime,
                            extractedFiles = extracted,
                            primaryFile = primary,
                            shareableUri = getShareableUri("", primary),
                            textPreview = text
                        )
                    }

                    EncryptedContainerKind.AEF1_DEVICE_VAULT,
                    EncryptedContainerKind.AEF3_DEK_VAULT -> {
                        error("This file uses device-bound Vault encryption and must be unlocked from the originating Vault")
                    }

                    EncryptedContainerKind.NOT_ENCRYPTED -> {
                        error("This file is not encrypted with a password")
                    }
                }
            }
        } finally {
            chars.fill('\u0000')
        }
    }

    private fun extractQuickTextPreview(file: File, mimeType: String): String? {
        if (!file.exists() || !file.isFile) return null
        val isText = mimeType.startsWith("text/") ||
            mimeType == "application/json" ||
            mimeType == "application/xml" ||
            file.extension.lowercase() in setOf("txt", "md", "csv", "json", "xml", "log", "kt", "java", "py", "yaml")
        if (!isText) return null
        return runCatching {
            file.bufferedReader().use { reader ->
                val buf = CharArray(12_000)
                val count = reader.read(buf)
                if (count > 0) String(buf, 0, count) else ""
            }
        }.getOrNull()
    }

    suspend fun saveDecodedFilesToWorkspace(
        decodedFiles: List<File>,
        targetSubFolder: String = "Unlocked"
    ): List<IndexedFileEntity> = withContext(Dispatchers.IO) {
        val targetDir = File(workspaceDir, targetSubFolder).apply { mkdirs() }
        val saved = mutableListOf<IndexedFileEntity>()
        decodedFiles.forEach { src ->
            if (src.exists() && src.isFile) {
                val dest = resolveUniqueFile(targetDir, src.name)
                src.inputStream().use { input ->
                    dest.outputStream().use { out -> input.copyTo(out) }
                }
                val mime = MimeDetector.detectMime(dest)
                val entity = IndexedFileEntity(
                    uriString = Uri.fromFile(dest).toString(),
                    displayName = dest.name,
                    parentPath = targetSubFolder,
                    sourceType = "LOCAL_WORKSPACE",
                    sourceId = "internal",
                    mimeType = mime,
                    category = MimeDetector.categorize(mime, dest.name, false).name,
                    sizeBytes = dest.length(),
                    lastModified = dest.lastModified(),
                    lastAccessedAt = System.currentTimeMillis(),
                    sha256Hash = runCatching { dest.inputStream().use { CryptoManager.sha256Hex(it) } }.getOrDefault(""),
                    isEncrypted = false,
                    isStarred = false,
                    isHiddenOrTemp = false
                )
                saved += entity
            }
        }
        if (saved.isNotEmpty()) {
            dao.upsertFiles(saved)
        }
        saved
    }

    suspend fun importDecodedFilesToVault(
        decodedFiles: List<File>,
        vaultScopeId: String,
        vaultDek: SecretKey?
    ): Int = withContext(Dispatchers.IO) {
        val uris = decodedFiles.filter { it.exists() && it.isFile }.map { Uri.fromFile(it).toString() }
        encryptFilesToVault(
            uris = uris,
            deleteOriginal = false,
            vaultScopeId = vaultScopeId,
            vaultDek = vaultDek
        )
    }

    suspend fun stageEncryptedForCloudUpload(
        localFile: File,
        displayName: String,
        mimeType: String,
        passphrase: String
    ): File = withContext(Dispatchers.IO) {
        val chars = passphrase.toCharArray()
        try {
            require(chars.isNotEmpty()) { "Cloud E2EE passphrase is required" }
            shareExportDir.mkdirs()
            val stagedName = if (displayName.endsWith(".aethervault", ignoreCase = true)) {
                displayName
            } else {
                "$displayName.aethervault"
            }
            val stagedFile = resolveUniqueFile(shareExportDir, stagedName)
            localFile.inputStream().use { input ->
                CryptoManager.encryptPortableToFile(
                    input = input,
                    destFile = stagedFile,
                    passphrase = chars,
                    originalName = displayName,
                    mimeType = mimeType,
                    originalSizeBytes = localFile.length()
                )
            }
            stagedFile
        } finally {
            chars.fill('\u0000')
        }
    }

    suspend fun tryDecryptDownloadedCloudFile(
        downloadedFile: File,
        passphrase: String
    ): Result<File> = withContext(Dispatchers.IO) {
        val chars = passphrase.toCharArray()
        try {
            runCatching {
                val fmt = downloadedFile.inputStream().use { CryptoManager.inspectFormat(it) }
                if (fmt != AetherFileFormat.AEF2_PORTABLE_PASSPHRASE) {
                    return@runCatching downloadedFile
                }
                require(chars.isNotEmpty()) { "Cloud E2EE passphrase required to decrypt ${downloadedFile.name}" }
                val targetDir = downloadedFile.parentFile ?: File(workspaceDir, "CloudDownloads").apply { mkdirs() }
                var outFile: File? = null
                downloadedFile.inputStream().use { input ->
                    CryptoManager.decryptPortableStream(input, chars) { meta ->
                        val dest = resolveUniqueFile(targetDir, meta.displayName)
                        outFile = dest
                        dest.outputStream().buffered()
                    }
                }
                val decrypted = outFile ?: error("Decryption produced no output")
                downloadedFile.delete()
                decrypted
            }
        } finally {
            chars.fill('\u0000')
        }
    }

    fun getShareableUri(uriString: String, tempDecryptedFile: File? = null): Uri? {
        val targetFile = tempDecryptedFile ?: run {
            val parsed = Uri.parse(uriString)
            if (parsed.scheme == "file" || parsed.scheme == null) {
                parsed.path?.let { File(it) }
            } else {
                return parsed
            }
        }
        return targetFile?.let { file ->
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrElse {
                Uri.fromFile(file)
            }
        }
    }

    /**
     * Resolves an [IndexedFileEntity] into a shareable `content://` URI via `FileProvider`.
     * Encrypted Vault files are decrypted into transient share storage using [vaultDek] first.
     */
    suspend fun resolveShareableFileUri(
        item: IndexedFileEntity,
        vaultDek: SecretKey? = null
    ): Uri? = withContext(Dispatchers.IO) {
        if (item.isEncrypted) {
            val decrypted = decryptForPreview(item.uriString, vaultDek) ?: return@withContext null
            getShareableUri(item.uriString, decrypted)
        } else {
            getShareableUri(item.uriString)
        }
    }

    fun openInputStreamForUri(uri: Uri) = runCatching {
        if (uri.scheme == "file") {
            uri.path?.let { File(it).inputStream() }
        } else {
            context.contentResolver.openInputStream(uri)
        }
    }.getOrNull()

    private fun writeVaultMeta(vaultFile: File, meta: VaultMeta) {
        runCatching {
            val json = JSONObject().apply {
                put("displayName", meta.displayName)
                put("mimeType", meta.mimeType)
                put("origDirPath", meta.origDirPath ?: "")
                put("sha256Hash", meta.sha256Hash)
            }.toString()
            val metaFile = File(vaultFile.parentFile ?: vaultDir, "${vaultFile.name}.meta")
            metaFile.writeText(CryptoManager.encryptString(json))
        }
    }

    private fun readVaultMeta(vaultFile: File): VaultMeta? {
        return runCatching {
            val metaFile = File(vaultFile.parentFile ?: vaultDir, "${vaultFile.name}.meta")
            if (!metaFile.exists()) return null
            val decrypted = CryptoManager.decryptString(metaFile.readText())
            val obj = JSONObject(decrypted)
            VaultMeta(
                displayName = obj.optString("displayName").ifBlank { vaultFile.name.removeSuffix(".aethervault") },
                mimeType = obj.optString("mimeType").ifBlank { "application/octet-stream" },
                origDirPath = obj.optString("origDirPath").takeIf { it.isNotBlank() },
                sha256Hash = obj.optString("sha256Hash")
            )
        }.getOrNull()
    }

    private fun deletePhysicalUri(uri: Uri): Boolean {
        return runCatching {
            if (uri.scheme == "file" || uri.scheme == null) {
                val path = uri.path ?: return@runCatching false
                val file = File(path)
                if (!file.exists()) return@runCatching true
                val deleted = if (file.isDirectory) file.deleteRecursively() else file.delete()
                if (deleted || !file.exists()) {
                    if (file.name.endsWith(".aethervault")) {
                        File(file.parentFile, "${file.name}.meta").delete()
                    }
                    true
                } else {
                    false
                }
            } else {
                val docContractOk = runCatching {
                    DocumentsContract.deleteDocument(context.contentResolver, uri)
                }.getOrDefault(false)
                if (docContractOk) return@runCatching true

                val dfOk = runCatching {
                    DocumentFile.fromSingleUri(context, uri)?.delete() ?: false
                }.getOrDefault(false)
                if (dfOk) return@runCatching true

                runCatching {
                    context.contentResolver.delete(uri, null, null) > 0
                }.getOrDefault(false)
            }
        }.getOrDefault(false)
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }

    private fun resolveUniqueFile(dir: File, desiredName: String): File {
        var candidate = File(dir, desiredName)
        if (!candidate.exists()) return candidate
        val base = desiredName.substringBeforeLast('.')
        val ext = desiredName.substringAfterLast('.', "")
        var idx = 1
        while (candidate.exists()) {
            val next = if (ext.isNotEmpty() && base != desiredName) "${base}_($idx).$ext" else "${desiredName}_($idx)"
            candidate = File(dir, next)
            idx++
        }
        return candidate
    }

    /**
     * Takes persistent read+write OS URI permissions on a newly scoped SAF folder tree so DLNA,
     * SFTP/WebDAV sync, and LAN sharing survive device reboots.
     */
    fun takePersistableSafReadWrite(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(treeUri, flags) }
            .onFailure {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
    }

    /**
     * Returns all candidate folders (Workspace subdirectories, custom folders, and SAF mounted roots)
     * formatted as [ProtocolFolderTarget] options for independent per-protocol sharing rules.
     */
    suspend fun listCandidateScopeFolders(
        customFolders: List<CustomFolderWithCount>,
        mountedRoots: List<MountedRootEntity>
    ): List<ProtocolFolderTarget> = withContext(Dispatchers.IO) {
        val targets = mutableListOf<ProtocolFolderTarget>()
        workspaceDir.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.sortedBy { it.name.lowercase() }
            ?.forEach { dir ->
                targets += ProtocolFolderTarget(
                    id = "ws:${dir.name}",
                    kind = com.example.data.prefs.FolderTargetKind.WORKSPACE_DIR,
                    pathOrUri = dir.absolutePath,
                    label = "Workspace / ${dir.name}"
                )
            }
        customFolders.forEach { entry ->
            val f = entry.folder
            targets += ProtocolFolderTarget(
                id = "custom:${f.id}",
                kind = com.example.data.prefs.FolderTargetKind.CUSTOM_FOLDER,
                pathOrUri = f.linkedPathOrUri.orEmpty(),
                label = f.name,
                customFolderId = f.id
            )
        }
        mountedRoots.forEach { root ->
            targets += ProtocolFolderTarget(
                id = "saf:${root.treeUri}",
                kind = com.example.data.prefs.FolderTargetKind.SAF_TREE,
                pathOrUri = root.treeUri,
                label = "SAF: ${root.label}"
            )
        }
        targets.distinctBy { it.id }
    }

    /**
     * Encrypts a freshly received LAN transfer [plainFile] directly into the primary encrypted Vault.
     * When the PIN-wrapped `AEF3` Vault is locked ([activeRealDek] == null and [isPinProtected] == true),
     * seals immediately using hardware Keystore `AEF1` and flags `pendingVaultPromotion = true` so
     * [promotePendingVaultEntries] re-wraps the entry into `AEF3` on the next real Vault unlock.
     */
    suspend fun sealIncomingLanFileToVault(
        plainFile: File,
        displayName: String,
        activeRealDek: SecretKey?,
        isPinProtected: Boolean
    ): IndexedFileEntity? = withContext(Dispatchers.IO) {
        if (!plainFile.exists() || !plainFile.isFile) return@withContext null
        val targetVaultDir = vaultDir.apply { mkdirs() }
        val destFile = File(targetVaultDir, "${UUID.randomUUID()}.aethervault")
        val mime = MimeDetector.detectMime(plainFile).takeIf { it != "application/octet-stream" }
            ?: MimeDetector.detectByExtension(displayName)
        val origHash = runCatching { plainFile.inputStream().use { CryptoManager.sha256Hex(it) } }.getOrDefault("")
        val needsPromotion = activeRealDek == null && isPinProtected
        val useDek = if (needsPromotion) null else activeRealDek

        val plainSize = runCatching {
            plainFile.inputStream().use { input ->
                CryptoManager.encryptStreamToFile(input, destFile, useDek)
            }
        }.getOrNull() ?: return@withContext null

        if (!destFile.exists() || destFile.length() == 0L) {
            destFile.delete()
            return@withContext null
        }

        writeVaultMeta(
            vaultFile = destFile,
            meta = VaultMeta(
                displayName = displayName,
                mimeType = mime,
                origDirPath = null,
                sha256Hash = origHash
            )
        )
        plainFile.delete()

        val entity = IndexedFileEntity(
            uriString = Uri.fromFile(destFile).toString(),
            displayName = displayName,
            parentPath = "Encrypted Vault",
            sourceType = "VAULT",
            sourceId = "vault",
            mimeType = mime,
            category = FileCategory.VAULT.name,
            sizeBytes = plainSize,
            lastModified = System.currentTimeMillis(),
            lastAccessedAt = System.currentTimeMillis(),
            sha256Hash = origHash,
            isEncrypted = true,
            isStarred = false,
            isHiddenOrTemp = false,
            pendingVaultPromotion = needsPromotion
        )
        dao.upsertFile(entity)
        entity
    }

    /**
     * Atomically promotes any Keystore-staged (`AEF1`, `pendingVaultPromotion = true`) LAN auto-seal
     * items into the active real Vault `AEF3` DEK scope. Never exposed to `vault_decoy`.
     */
    suspend fun promotePendingVaultEntries(realDek: SecretKey): Int = withContext(Dispatchers.IO) {
        val pending = dao.getPendingVaultPromotionFiles()
        if (pending.isEmpty()) return@withContext 0
        var promoted = 0
        pending.forEach { entity ->
            val src = Uri.parse(entity.uriString).path?.let { File(it) } ?: return@forEach
            if (!src.exists()) {
                dao.deleteFileByUri(entity.uriString)
                return@forEach
            }
            val tmpPlain = File(previewDir.apply { mkdirs() }, "promote_${UUID.randomUUID()}.tmp")
            val tmpEnc = File(src.parentFile, "${src.name}.promote")
            try {
                tmpPlain.outputStream().use { out ->
                    CryptoManager.decryptFileToStream(src, out, vaultDek = null)
                }
                tmpPlain.inputStream().use { input ->
                    CryptoManager.encryptStreamToFile(input, tmpEnc, vaultDek = realDek)
                }
                if (tmpEnc.exists() && tmpEnc.length() > 0L && src.delete() && tmpEnc.renameTo(src)) {
                    dao.upsertFile(entity.copy(pendingVaultPromotion = false, lastModified = System.currentTimeMillis()))
                    promoted++
                }
            } catch (_: Throwable) {
                tmpEnc.delete()
            } finally {
                tmpPlain.delete()
                if (tmpEnc.exists()) tmpEnc.delete()
            }
        }
        promoted
    }

    /**
     * Decrypts a Vault entry in-memory/ephemeral staging and re-seals it into an `AEF2` portable
     * `.aethervault` container at [destFile] for zero-knowledge remote SFTP/WebDAV Vault backup.
     */
    suspend fun stageVaultEntryForPortableBackup(
        entity: IndexedFileEntity,
        vaultDek: SecretKey?,
        passphrase: String,
        destFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        if (passphrase.isEmpty()) return@withContext false
        val src = Uri.parse(entity.uriString).path?.let { File(it) } ?: return@withContext false
        if (!src.exists()) return@withContext false
        val tmpPlain = File(previewDir.apply { mkdirs() }, "vbackup_${UUID.randomUUID()}.tmp")
        val chars = passphrase.toCharArray()
        try {
            val effectiveDek = if (entity.pendingVaultPromotion) null else vaultDek
            tmpPlain.outputStream().use { out ->
                CryptoManager.decryptFileToStream(src, out, effectiveDek)
            }
            tmpPlain.inputStream().use { input ->
                CryptoManager.encryptPortableToFile(
                    input = input,
                    destFile = destFile,
                    passphrase = chars,
                    originalName = entity.displayName,
                    mimeType = entity.mimeType,
                    originalSizeBytes = tmpPlain.length()
                )
            }
            destFile.exists() && destFile.length() > 0L
        } catch (_: Throwable) {
            destFile.delete()
            false
        } finally {
            chars.fill('\u0000')
            tmpPlain.delete()
        }
    }
}
