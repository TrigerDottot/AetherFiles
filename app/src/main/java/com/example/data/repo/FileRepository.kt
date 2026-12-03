package com.example.data.repo

import android.Manifest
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
import com.example.security.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import java.util.zip.Deflater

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
    val smallFileRatioPercent: Int,
    val avgFileSizeBytes: Long,
    val maxDirectoryDepth: Int,
    val totalIndexedCount: Int,
    val scatterStatus: String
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
    val workspaceBytes: Long,
    val vaultBytes: Long,
    val cacheReclaimableBytes: Long,
    val duplicateReclaimableBytes: Long,
    val duplicateGroupCount: Int,
    val healthScore: Int,
    val healthStatus: String,
    val categoryStats: List<CategoryStorageStat>,
    val volumes: List<StorageVolumeInfo>
)

class FileRepository(
    private val context: Context,
    private val dao: AetherDao
) {
    val workspaceDir: File = File(context.filesDir, "workspace").apply { mkdirs() }
    val vaultDir: File = File(context.filesDir, "vault").apply { mkdirs() }
    val previewDir: File = File(context.filesDir, "decrypted_preview").apply { mkdirs() }

    fun observeAllFiles(includeHidden: Boolean): Flow<List<FileWithTags>> =
        dao.observeAllFilesWithTags(includeHidden)

    fun observeRecentFiles(limit: Int = 12): Flow<List<FileWithTags>> =
        dao.observeRecentFiles(limit)

    fun observeVaultFiles(): Flow<List<FileWithTags>> =
        dao.observeVaultFiles()

    fun observeTags(): Flow<List<TagEntity>> = dao.observeTags()

    fun observeCustomFolders(): Flow<List<CustomFolderWithCount>> = dao.observeCustomFolders()

    fun observeFilesInCustomFolder(folderId: Long): Flow<List<FileWithTags>> =
        dao.observeFilesInCustomFolder(folderId)

    fun observeMountedRoots(): Flow<List<MountedRootEntity>> = dao.observeMountedRoots()

    fun observeCloudConnections(): Flow<List<CloudConnectionEntity>> = dao.observeCloudConnections()

    fun observeTransferRecords(): Flow<List<TransferRecordEntity>> = dao.observeTransferRecords()

    fun observeCategoryStats(): Flow<List<CategoryStorageStat>> = dao.observeCategoryStats()

    fun observeDuplicates(): Flow<List<IndexedFileEntity>> = dao.observeDuplicateFiles()

    suspend fun initializeWorkspaceAndTags() = withContext(Dispatchers.IO) {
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
        if (!guideFile.exists() && workspaceDir.walkTopDown().none { it.isFile }) {
            guideFile.writeText(
                """
                # Welcome to AetherFiles
                
                - **Vault**: Hardware-backed Android Keystore AES-256-GCM encryption.
                - **External Storage**: Mount SD cards, USB OTG drives, or local folders via Storage Access Framework.
                - **Connect**: Sync over SFTP, WebDAV, Google Drive, OneDrive, iCloud, LAN E2EE, or DLNA Media Server.
                - **Gestures**: Swipe right/left on any file row for customizable quick actions.
                """.trimIndent()
            )
        }
        rescanAllSources()
    }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    suspend fun getDiscoverableExternalRoots(): List<ExternalRootDescriptor> = withContext(Dispatchers.IO) {
        if (!hasAllFilesAccess()) return@withContext emptyList()
        discoverExternalStorageRoots()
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
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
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
                val uuid = mountRoot.name.ifBlank { "mount" }.replace(Regex("[^a-zA-Z0-9._-]"), "_")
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
                val safeId = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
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

    suspend fun rescanAllSources(): IndexSyncStats = withContext(Dispatchers.IO) {
        val existingAll = dao.getAllFilesSnapshot().associateBy { it.uriString }
        val seenUris = HashSet<String>(existingAll.size + 128)
        val toUpsert = mutableListOf<IndexedFileEntity>()
        var addedCount = 0
        var updatedCount = 0
        val targetSources = mutableSetOf(
            "LOCAL_WORKSPACE:internal",
            "VAULT:vault"
        )
        val cappedDeviceSources = mutableSetOf<String>()

        // 1. Scan internal workspace incrementally
        val wsResult = scanDirectoryIncremental(
            root = workspaceDir,
            baseForRelative = workspaceDir,
            defaultParentLabel = "Workspace",
            sourceType = "LOCAL_WORKSPACE",
            sourceId = "internal",
            existingMap = existingAll,
            seenUris = seenUris,
            toUpsert = toUpsert,
            maxFiles = 4000
        )
        addedCount += wsResult.added
        updatedCount += wsResult.updated

        // 2. Scan primary & removable device external storage volumes when All Files Access is granted
        val activeDeviceSourceIds = mutableSetOf<String>()
        if (hasAllFilesAccess()) {
            val externalRoots = discoverExternalStorageRoots()
            externalRoots.forEach { ext ->
                activeDeviceSourceIds += ext.sourceId
                val devResult = scanDirectoryIncremental(
                    root = ext.rootDir,
                    baseForRelative = ext.rootDir,
                    defaultParentLabel = ext.label,
                    sourceType = "DEVICE_STORAGE",
                    sourceId = ext.sourceId,
                    existingMap = existingAll,
                    seenUris = seenUris,
                    toUpsert = toUpsert,
                    skipAndroidAppDirs = true,
                    maxFiles = 6000
                )
                addedCount += devResult.added
                updatedCount += devResult.updated
                val sourceKey = "DEVICE_STORAGE:${ext.sourceId}"
                targetSources += sourceKey
                if (devResult.hitCap) {
                    cappedDeviceSources += sourceKey
                }
            }
        }

        // 3. Scan encrypted vault incrementally (skip .meta sidecars)
        vaultDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".aethervault") }
            ?.forEach { file ->
                val uriStr = Uri.fromFile(file).toString()
                seenUris += uriStr
                val existing = existingAll[uriStr]
                if (existing != null && existing.lastModified > 0L) {
                    return@forEach
                }
                val meta = readVaultMeta(file)
                val originalName = meta?.displayName ?: existing?.displayName ?: file.name.removeSuffix(".aethervault")
                toUpsert += IndexedFileEntity(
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

        val urisToDelete = existingAll.values
            .filter { item ->
                val key = "${item.sourceType}:${item.sourceId}"
                when {
                    key in cappedDeviceSources -> {
                        val path = Uri.parse(item.uriString).path
                        path == null || !File(path).exists()
                    }
                    key in targetSources -> item.uriString !in seenUris
                    hasAllFilesAccess() && item.sourceType == "DEVICE_STORAGE" && item.sourceId !in activeDeviceSourceIds -> true
                    else -> false
                }
            }
            .map { it.uriString }

        dao.syncSourceFiles(toUpsert = toUpsert, urisToDelete = urisToDelete)

        // 4. Scan all persisted SAF external trees directly from DAO snapshot (no cold StateFlow race)
        var safTotal = 0
        var safAdded = 0
        var safUpdated = 0
        var safRemoved = 0
        dao.getMountedRootsSnapshot().forEach { root ->
            val stats = scanSafRootDetailed(root.treeUri, root.label)
            safAdded += stats.added
            safUpdated += stats.updated
            safRemoved += stats.removed
            safTotal += stats.total
        }

        IndexSyncStats(
            added = addedCount + safAdded,
            updated = updatedCount + safUpdated,
            removed = urisToDelete.size + safRemoved,
            total = seenUris.size + safTotal
        )
    }

    private data class DirScanStats(val added: Int, val updated: Int, val hitCap: Boolean)

    private fun scanDirectoryIncremental(
        root: File,
        baseForRelative: File,
        defaultParentLabel: String,
        sourceType: String,
        sourceId: String,
        existingMap: Map<String, IndexedFileEntity>,
        seenUris: MutableSet<String>,
        toUpsert: MutableList<IndexedFileEntity>,
        skipAndroidAppDirs: Boolean = false,
        maxFiles: Int = 5000,
        maxDepth: Int = 8
    ): DirScanStats {
        var scannedCount = 0
        var added = 0
        var updated = 0
        var hitCap = false
        val maxHashBytes = 4L * 1024L * 1024L

        // Priority queues: scan all user folders (DCIM, Download, Documents, Pictures, etc.)
        // thoroughly BEFORE descending into Android/media so app caches never starve user files.
        val primaryQueue = ArrayDeque<Pair<File, Int>>()
        val deferredAndroidQueue = ArrayDeque<Pair<File, Int>>()
        primaryQueue.addLast(root to 0)

        fun processQueue(queue: ArrayDeque<Pair<File, Int>>, isDeferredQueue: Boolean) {
            while (queue.isNotEmpty()) {
                if (scannedCount >= maxFiles) {
                    hitCap = true
                    break
                }
                val (dir, depth) = queue.removeFirst()
                val children = runCatching { dir.listFiles() }.getOrNull() ?: continue

                val files = mutableListOf<File>()
                val subDirs = mutableListOf<File>()
                children.forEach { child ->
                    if (child.isDirectory) subDirs += child else if (child.isFile) files += child
                }

                // Process files in this directory first
                files.forEach { file ->
                    if (scannedCount >= maxFiles) {
                        hitCap = true
                        return@forEach
                    }
                    val uriStr = Uri.fromFile(file).toString()
                    seenUris += uriStr
                    scannedCount++

                    val fileMod = file.lastModified()
                    val fileSize = file.length()
                    val prev = existingMap[uriStr]
                    if (prev != null &&
                        prev.lastModified == fileMod &&
                        prev.sizeBytes == fileSize &&
                        prev.sourceType == sourceType &&
                        prev.sourceId == sourceId &&
                        (prev.sha256Hash.isNotEmpty() || prev.isHiddenOrTemp || fileSize == 0L || fileSize > maxHashBytes)
                    ) {
                        return@forEach
                    }

                    val mime = MimeDetector.detectMime(file)
                    val relPath = runCatching { file.relativeTo(baseForRelative).path }.getOrDefault(file.name)
                    val hidden = MimeDetector.isHiddenOrTemp(file.name) ||
                        relPath.split(File.separatorChar).any { it.startsWith(".") }
                    val category = MimeDetector.categorize(mime, file.name, isEncrypted = false)
                    val hash = if (!hidden && fileSize in 1L..maxHashBytes) {
                        runCatching { file.inputStream().use { CryptoManager.sha256Hex(it) } }.getOrDefault("")
                    } else ""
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
                        sha256Hash = hash,
                        isEncrypted = false,
                        isStarred = prev?.isStarred ?: false,
                        isHiddenOrTemp = hidden
                    )
                    if (prev == null) added++ else updated++
                }

                if (depth < maxDepth && scannedCount < maxFiles) {
                    subDirs.sortBy { it.name.lowercase() }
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
        val toUpsert = mutableListOf<IndexedFileEntity>()
        var totalScanned = 0
        var added = 0
        var updated = 0
        val maxSafFiles = 2500
        val maxHashBytes = 4L * 1024L * 1024L

        fun walk(dir: DocumentFile, path: String, depth: Int) {
            if (depth > 6 || totalScanned >= maxSafFiles) return
            val children = runCatching { dir.listFiles() }.getOrNull() ?: return
            children.forEach { child ->
                if (totalScanned >= maxSafFiles) return@forEach
                val name = child.name ?: return@forEach
                if (child.isDirectory) {
                    if (!name.startsWith(".") && !name.equals("Android", ignoreCase = true)) {
                        walk(child, "$path/$name", depth + 1)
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
                    val hash = if (!hidden && size in 1L..maxHashBytes) {
                        runCatching {
                            context.contentResolver.openInputStream(child.uri)?.use {
                                CryptoManager.sha256Hex(it)
                            }
                        }.getOrNull().orEmpty()
                    } else ""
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
                        sha256Hash = hash,
                        isEncrypted = false,
                        isStarred = prev?.isStarred ?: false,
                        isHiddenOrTemp = hidden
                    )
                    if (prev == null) added++ else updated++
                }
            }
        }
        walk(root, rootLabel, 0)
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
    }

    suspend fun importUriToWorkspace(
        sourceUri: Uri,
        subFolder: String = "Documents",
        encryptToVault: Boolean = false
    ): IndexedFileEntity? = withContext(Dispatchers.IO) {
        val name = queryDisplayName(sourceUri) ?: "imported_${System.currentTimeMillis()}"
        val safeName = name.replace(Regex("[^a-zA-Z0-9._ -]"), "_")
        val mime = MimeDetector.detectMime(context, sourceUri, safeName)

        if (encryptToVault) {
            val destFile = File(vaultDir, "${UUID.randomUUID()}.aethervault")
            val plainSize = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                CryptoManager.encryptStreamToFile(input, destFile)
            } ?: return@withContext null

            val entity = IndexedFileEntity(
                uriString = Uri.fromFile(destFile).toString(),
                displayName = safeName,
                parentPath = "Encrypted Vault",
                sourceType = "VAULT",
                sourceId = "vault",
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
            val sanitized = folderName.trim().replace(Regex("[/\\\\]"), "_")
            val base = if (parentSubFolder.isBlank()) workspaceDir else File(workspaceDir, parentSubFolder)
            val dir = File(base, sanitized).apply { mkdirs() }
            dir
        }

    suspend fun createTextDocument(
        fileName: String,
        content: String,
        subFolder: String = "Documents",
        encryptToVault: Boolean = false
    ): IndexedFileEntity? = withContext(Dispatchers.IO) {
        val sanitized = fileName.trim().replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .ifBlank { "Note_${System.currentTimeMillis()}.md" }
        if (encryptToVault) {
            val dest = File(vaultDir, "${UUID.randomUUID()}.aethervault")
            val bytes = content.toByteArray(Charsets.UTF_8)
            bytes.inputStream().use { CryptoManager.encryptStreamToFile(it, dest) }
            val entity = IndexedFileEntity(
                uriString = Uri.fromFile(dest).toString(),
                displayName = sanitized,
                parentPath = "Encrypted Vault",
                sourceType = "VAULT",
                sourceId = "vault",
                mimeType = MimeDetector.detectByExtension(sanitized),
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

    suspend fun encryptFilesToVault(uris: List<String>, deleteOriginal: Boolean = true): Int =
        withContext(Dispatchers.IO) {
            var count = 0
            uris.forEach { uriStr ->
                val uri = Uri.parse(uriStr)
                val existingItem = dao.getFileByUri(uriStr)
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

                val destFile = File(vaultDir, "${UUID.randomUUID()}.aethervault")
                val plainSize = openInputStreamForUri(uri)?.use { input ->
                    CryptoManager.encryptStreamToFile(input, destFile)
                }
                if (plainSize == null || !destFile.exists() || destFile.length() == 0L) {
                    destFile.delete()
                    return@forEach
                }

                if (deleteOriginal) {
                    val deleted = deletePhysicalUri(uri)
                    val stillExistsOnDisk = localOrigFile?.exists() == true
                    if (!deleted || stillExistsOnDisk) {
                        // Roll back encrypted copy so we never create duplicate copies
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

                val attachedTags = dao.getTagIdsForFile(uriStr)
                val vaultUriStr = Uri.fromFile(destFile).toString()
                val vaultEntity = IndexedFileEntity(
                    uriString = vaultUriStr,
                    displayName = displayName,
                    parentPath = "Encrypted Vault",
                    sourceType = "VAULT",
                    sourceId = "vault",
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
                    dao.deleteFileByUri(uriStr)
                }
                dao.upsertFile(vaultEntity)
                attachedTags.forEach { tagId ->
                    dao.attachTag(FileTagCrossRef(vaultUriStr, tagId))
                }
                count++
            }
            count
        }

    suspend fun decryptVaultFileToWorkspace(uriString: String, removeVaultCopy: Boolean = true): File? =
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
                    CryptoManager.decryptFileToStream(vaultFile, out)
                }
            }.isSuccess
            if (!ok || !outFile.exists()) {
                outFile.delete()
                return@withContext null
            }

            val attachedTags = dao.getTagIdsForFile(uriString)
            if (removeVaultCopy) {
                vaultFile.delete()
                File(vaultDir, "${vaultFile.name}.meta").delete()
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
            attachedTags.forEach { tagId ->
                dao.attachTag(FileTagCrossRef(outUriStr, tagId))
            }
            outFile
        }

    suspend fun decryptForPreview(uriString: String): File? = withContext(Dispatchers.IO) {
        val item = dao.getFileByUri(uriString) ?: return@withContext null
        val vaultFile = Uri.parse(uriString).path?.let { File(it) } ?: return@withContext null
        if (!vaultFile.exists()) return@withContext null
        previewDir.mkdirs()
        val tempFile = File(previewDir, item.displayName)
        tempFile.outputStream().use { out ->
            CryptoManager.decryptFileToStream(vaultFile, out)
        }
        dao.touchLastAccessed(uriString)
        tempFile
    }

    fun clearDecryptedPreviews() {
        previewDir.listFiles()?.forEach { it.delete() }
    }

    suspend fun readTextPreview(uriString: String, maxChars: Int = 16_000): String? =
        withContext(Dispatchers.IO) {
            val item = dao.getFileByUri(uriString) ?: return@withContext null
            dao.touchLastAccessed(uriString)
            if (item.isEncrypted) {
                val temp = decryptForPreview(uriString) ?: return@withContext null
                return@withContext temp.readText(Charsets.UTF_8).take(maxChars)
            }
            openInputStreamForUri(Uri.parse(uriString))?.bufferedReader()?.use { reader ->
                val buf = CharArray(maxChars)
                val read = reader.read(buf)
                if (read > 0) String(buf, 0, read) else ""
            }
        }

    suspend fun readDocxPreview(uriString: String, maxChars: Int = 18_000): String? =
        withContext(Dispatchers.IO) {
            val item = dao.getFileByUri(uriString)
            val uri = if (item?.isEncrypted == true) {
                val dec = decryptForPreview(uriString) ?: return@withContext null
                Uri.fromFile(dec)
            } else {
                Uri.parse(uriString)
            }
            ArchiveManager.extractDocxPlainText(context, uri)?.take(maxChars)
        }

    suspend fun listArchiveEntries(uriString: String, fileName: String): List<ArchiveEntryInfo> =
        withContext(Dispatchers.IO) {
            val item = dao.getFileByUri(uriString)
            val targetUri = if (item?.isEncrypted == true) {
                val dec = decryptForPreview(uriString) ?: return@withContext emptyList()
                Uri.fromFile(dec).toString()
            } else {
                uriString
            }
            ArchiveManager.listEntries(context, targetUri, fileName)
        }

    suspend fun extractArchive(uriString: String, fileName: String, customTargetDir: File? = null): Result<Pair<File, Int>> =
        withContext(Dispatchers.IO) {
            val baseName = fileName.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._ -]"), "_").ifBlank { "Extracted" }
            val outDir = customTargetDir ?: resolveUniqueFile(File(workspaceDir, "Archives").apply { mkdirs() }, baseName)
            val item = dao.getFileByUri(uriString)
            val sourceUri = if (item?.isEncrypted == true) {
                val dec = decryptForPreview(uriString) ?: return@withContext Result.failure(IllegalStateException("Unable to decrypt archive"))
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
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
        val destZip = resolveUniqueFile(archivesDir, safeName)
        val pairs = uris.mapNotNull { uriStr ->
            val item = dao.getFileByUri(uriStr)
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

    suspend fun toggleStar(uriString: String, currentlyStarred: Boolean) {
        dao.setStarred(uriString, !currentlyStarred)
    }

    suspend fun createTag(name: String, colorHex: Long) {
        if (name.isBlank()) return
        dao.insertTag(TagEntity(name = name.trim(), colorHex = colorHex))
    }

    suspend fun toggleTagOnFiles(uris: List<String>, tagId: Long, attach: Boolean) {
        uris.forEach { uri ->
            if (attach) dao.attachTag(FileTagCrossRef(uri, tagId))
            else dao.detachTag(uri, tagId)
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
        uris.forEach { uri ->
            dao.addFileToCustomFolder(CustomFolderItemCrossRef(folderId, uri))
        }
    }

    suspend fun deleteCustomFolder(folderId: Long) {
        dao.deleteCustomFolder(folderId)
    }

    suspend fun cleanTempAndCache(): Long = withContext(Dispatchers.IO) {
        var reclaimed = 0L
        listOfNotNull(context.cacheDir, context.externalCacheDir, previewDir).forEach { dir ->
            dir.walkBottomUp().forEach { f ->
                if (f.isFile) {
                    reclaimed += f.length()
                    f.delete()
                }
            }
        }
        workspaceDir.walkTopDown().filter { it.isFile && MimeDetector.isHiddenOrTemp(it.name) }
            .forEach { f ->
                reclaimed += f.length()
                f.delete()
            }
        rescanAllSources()
        reclaimed
    }

    suspend fun computeStorageHealth(
        categoryStats: List<CategoryStorageStat>,
        duplicates: List<IndexedFileEntity>,
        mountedRoots: List<MountedRootEntity>
    ): StorageHealthSummary = withContext(Dispatchers.IO) {
        val dataStat = StatFs(Environment.getDataDirectory().path)
        val totalDevice = dataStat.totalBytes
        val availDevice = dataStat.availableBytes
        val usedDevice = (totalDevice - availDevice).coerceAtLeast(0L)

        val workspaceBytes = workspaceDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val vaultBytes = vaultDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val cacheBytes = (context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }) +
            (context.externalCacheDir?.walkTopDown()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L)

        val groupedDupes = duplicates.groupBy { it.sha256Hash }.filter { it.value.size > 1 }
        val duplicateReclaim = groupedDupes.values.sumOf { list ->
            list.drop(1).sumOf { it.sizeBytes }
        }

        val freeRatio = if (totalDevice > 0) availDevice.toDouble() / totalDevice.toDouble() else 1.0
        var score = 100
        if (freeRatio < 0.10) score -= 35 else if (freeRatio < 0.20) score -= 18
        if (duplicateReclaim > 50 * 1024 * 1024) score -= 15 else if (groupedDupes.isNotEmpty()) score -= 6
        if (cacheBytes > 25 * 1024 * 1024) score -= 10
        score = score.coerceIn(15, 100)

        val status = when {
            score >= 85 -> "Optimal"
            score >= 65 -> "Good"
            else -> "Attention Needed"
        }

        val volumes = collectStorageVolumes(mountedRoots)

        StorageHealthSummary(
            totalDeviceBytes = totalDevice,
            availableDeviceBytes = availDevice,
            usedDeviceBytes = usedDevice,
            workspaceBytes = workspaceBytes,
            vaultBytes = vaultBytes,
            cacheReclaimableBytes = cacheBytes,
            duplicateReclaimableBytes = duplicateReclaim,
            duplicateGroupCount = groupedDupes.size,
            healthScore = score,
            healthStatus = status,
            categoryStats = categoryStats,
            volumes = volumes
        )
    }

    private fun collectStorageVolumes(mountedRoots: List<MountedRootEntity>): List<StorageVolumeInfo> {
        val result = mutableListOf<StorageVolumeInfo>()
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
        val dataStat = StatFs(Environment.getDataDirectory().path)
        val discoveredRoots = if (hasAllFilesAccess()) discoverExternalStorageRoots() else emptyList()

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

                val (total, avail) = if (dirPath != null && dirPath.exists()) {
                    runCatching {
                        val s = StatFs(dirPath.path)
                        s.totalBytes to s.availableBytes
                    }.getOrElse {
                        if (vol.isPrimary) dataStat.totalBytes to dataStat.availableBytes else 0L to 0L
                    }
                } else if (vol.isPrimary) {
                    dataStat.totalBytes to dataStat.availableBytes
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
        return result
    }

    suspend fun browseLocalDirectory(dir: File, showHidden: Boolean): List<BrowserNode> =
        withContext(Dispatchers.IO) {
            if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
            val children = runCatching { dir.listFiles()?.toList() }.getOrNull() ?: return@withContext emptyList()
            val existingByUri = dao.getAllVisibleFilesSnapshot().associateBy { it.uriString }
            children.filter { file ->
                showHidden || (!file.name.startsWith(".") && !MimeDetector.isHiddenOrTemp(file.name))
            }.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
                .map { child ->
                    if (child.isDirectory) {
                        val subCount = child.listFiles()?.size ?: 0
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
                        val indexed = existingByUri[uriStr] ?: IndexedFileEntity(
                            uriString = uriStr,
                            displayName = child.name,
                            parentPath = child.parentFile?.name ?: "Storage",
                            sourceType = "DEVICE_STORAGE",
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
                        )
                        BrowserNode(
                            id = uriStr,
                            name = child.name,
                            isDirectory = false,
                            sizeBytes = child.length(),
                            lastModified = child.lastModified(),
                            mimeType = mime,
                            fileItem = FileWithTags(indexed, emptyList()),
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
            val existingByUri = dao.getAllVisibleFilesSnapshot().associateBy { it.uriString }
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
                        val indexed = existingByUri[uriStr] ?: IndexedFileEntity(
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
                        )
                        BrowserNode(
                            id = uriStr,
                            name = name,
                            isDirectory = false,
                            sizeBytes = child.length(),
                            lastModified = child.lastModified(),
                            mimeType = mime,
                            fileItem = FileWithTags(indexed, emptyList()),
                            documentUri = uriStr
                        )
                    }
                }
        }

    suspend fun listExistingDeviceFolders(): List<File> = withContext(Dispatchers.IO) {
        val dirs = mutableListOf<File>()
        workspaceDir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.let {
            dirs.addAll(it)
        }
        if (hasAllFilesAccess()) {
            discoverExternalStorageRoots().forEach { ext ->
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
        dirs.distinctBy { it.absolutePath }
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
        val visible = dao.getAllVisibleFilesSnapshot()
        val count = visible.size
        if (count == 0) {
            return@withContext FragmentationMetrics(
                fragmentationPercent = 4,
                smallFileRatioPercent = 0,
                avgFileSizeBytes = 0L,
                maxDirectoryDepth = 1,
                totalIndexedCount = 0,
                scatterStatus = "Clean"
            )
        }
        val smallFiles = visible.count { it.sizeBytes in 1L..16_384L }
        val smallRatio = ((smallFiles.toFloat() / count) * 100f).toInt().coerceIn(0, 100)
        val avgSize = visible.sumOf { it.sizeBytes } / count
        val maxDepth = visible.maxOfOrNull { it.parentPath.split('/').count { seg -> seg.isNotBlank() } } ?: 1
        val dataStat = StatFs(Environment.getDataDirectory().path)
        val usedRatio = if (dataStat.totalBytes > 0) {
            ((dataStat.totalBytes - dataStat.availableBytes).toFloat() / dataStat.totalBytes * 100f).toInt()
        } else 30

        val frag = ((smallRatio * 0.45f) + (usedRatio * 0.35f) + (maxDepth.coerceAtMost(8) * 2.5f))
            .toInt()
            .coerceIn(3, 96)
        val status = when {
            frag <= 25 -> "Contiguous"
            frag <= 55 -> "Moderate Scatter"
            else -> "High Scatter"
        }
        FragmentationMetrics(
            fragmentationPercent = frag,
            smallFileRatioPercent = smallRatio,
            avgFileSizeBytes = avgSize,
            maxDirectoryDepth = maxDepth,
            totalIndexedCount = count,
            scatterStatus = status
        )
    }

    fun getShareableUri(uriString: String, tempDecryptedFile: File? = null): Uri? {
        val targetFile = tempDecryptedFile ?: run {
            val parsed = Uri.parse(uriString)
            if (parsed.scheme == "file") parsed.path?.let { File(it) } else return parsed
        }
        return targetFile?.let {
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it)
            }.getOrNull()
        }
    }

    suspend fun resolvePickerResultUri(item: IndexedFileEntity): Uri? = withContext(Dispatchers.IO) {
        if (item.isEncrypted) {
            val decrypted = decryptForPreview(item.uriString) ?: return@withContext null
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
            val metaFile = File(vaultDir, "${vaultFile.name}.meta")
            metaFile.writeText(CryptoManager.encryptString(json))
        }
    }

    private fun readVaultMeta(vaultFile: File): VaultMeta? {
        return runCatching {
            val metaFile = File(vaultDir, "${vaultFile.name}.meta")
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
}
