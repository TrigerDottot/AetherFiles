package com.example.data.repo

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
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
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class StorageVolumeInfo(
    val id: String,
    val label: String,
    val isRemovable: Boolean,
    val totalBytes: Long,
    val availableBytes: Long,
    val isMountedInApp: Boolean,
    val treeUri: String?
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

    suspend fun rescanAllSources() = withContext(Dispatchers.IO) {
        val collected = mutableListOf<IndexedFileEntity>()

        // 1. Scan internal workspace
        scanDirectory(workspaceDir, sourceType = "LOCAL_WORKSPACE", sourceId = "internal", out = collected)

        // 2. Scan encrypted vault
        vaultDir.listFiles()?.filter { it.isFile }?.forEach { file ->
            val existing = dao.getFileByUri(Uri.fromFile(file).toString())
            val originalName = existing?.displayName ?: file.name.removeSuffix(".aethervault")
            collected += IndexedFileEntity(
                uriString = Uri.fromFile(file).toString(),
                displayName = originalName,
                parentPath = "Encrypted Vault",
                sourceType = "VAULT",
                sourceId = "vault",
                mimeType = existing?.mimeType ?: "application/x-aether-vault",
                category = FileCategory.VAULT.name,
                sizeBytes = file.length(),
                lastModified = file.lastModified(),
                lastAccessedAt = existing?.lastAccessedAt ?: file.lastModified(),
                sha256Hash = existing?.sha256Hash ?: "",
                isEncrypted = true,
                isStarred = existing?.isStarred ?: false,
                isHiddenOrTemp = false
            )
        }

        // 3. Scan mounted SAF external roots
        // Note: We keep existing SAF permissions valid and scan top 2 levels to stay fast & low memory
        val existingVisible = dao.getAllVisibleFilesSnapshot().associateBy { it.uriString }
        val updated = collected.map { item ->
            val prev = existingVisible[item.uriString]
            if (prev != null) {
                item.copy(
                    isStarred = prev.isStarred,
                    lastAccessedAt = maxOf(item.lastAccessedAt, prev.lastAccessedAt)
                )
            } else item
        }
        dao.deleteFilesForSource("LOCAL_WORKSPACE", "internal")
        dao.deleteFilesForSource("VAULT", "vault")
        if (updated.isNotEmpty()) {
            dao.upsertFiles(updated)
        }
    }

    private fun scanDirectory(
        root: File,
        sourceType: String,
        sourceId: String,
        out: MutableList<IndexedFileEntity>
    ) {
        root.walkTopDown()
            .maxDepth(5)
            .filter { it.isFile }
            .forEach { file ->
                val mime = MimeDetector.detectMime(file)
                val hidden = MimeDetector.isHiddenOrTemp(file.name) ||
                    (file.relativeTo(root).path.split(File.separatorChar).any { it.startsWith(".") })
                val category = MimeDetector.categorize(mime, file.name, isEncrypted = false)
                val hash = if (!hidden && file.length() in 1L..(32L * 1024L * 1024L)) {
                    runCatching { file.inputStream().use { CryptoManager.sha256Hex(it) } }.getOrDefault("")
                } else ""
                val relParent = file.parentFile?.relativeToOrSelf(workspaceDir)?.path
                    ?.takeIf { it.isNotEmpty() && it != "." } ?: "Workspace"

                out += IndexedFileEntity(
                    uriString = Uri.fromFile(file).toString(),
                    displayName = file.name,
                    parentPath = relParent,
                    sourceType = sourceType,
                    sourceId = sourceId,
                    mimeType = mime,
                    category = category.name,
                    sizeBytes = file.length(),
                    lastModified = file.lastModified(),
                    lastAccessedAt = file.lastModified(),
                    sha256Hash = hash,
                    isEncrypted = false,
                    isStarred = false,
                    isHiddenOrTemp = hidden
                )
            }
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
        scanSafRoot(docTree, uriStr, label)
    }

    suspend fun rescanSafRoot(treeUriString: String): Int = withContext(Dispatchers.IO) {
        val uri = Uri.parse(treeUriString)
        val docTree = DocumentFile.fromTreeUri(context, uri) ?: return@withContext 0
        scanSafRoot(docTree, treeUriString, docTree.name ?: "External")
    }

    private suspend fun scanSafRoot(root: DocumentFile, rootId: String, rootLabel: String): Int {
        val items = mutableListOf<IndexedFileEntity>()
        fun walk(dir: DocumentFile, path: String, depth: Int) {
            if (depth > 3 || items.size >= 400) return
            dir.listFiles().forEach { child ->
                val name = child.name ?: return@forEach
                if (child.isDirectory) {
                    walk(child, "$path/$name", depth + 1)
                } else if (child.isFile) {
                    val mime = MimeDetector.detectMime(context, child.uri, name)
                    val hidden = MimeDetector.isHiddenOrTemp(name)
                    val size = child.length()
                    val hash = if (!hidden && size in 1L..(16L * 1024L * 1024L)) {
                        runCatching {
                            context.contentResolver.openInputStream(child.uri)?.use {
                                CryptoManager.sha256Hex(it)
                            }
                        }.getOrNull().orEmpty()
                    } else ""
                    items += IndexedFileEntity(
                        uriString = child.uri.toString(),
                        displayName = name,
                        parentPath = path,
                        sourceType = "SAF_EXTERNAL",
                        sourceId = rootId,
                        mimeType = mime,
                        category = MimeDetector.categorize(mime, name, false).name,
                        sizeBytes = size,
                        lastModified = child.lastModified(),
                        lastAccessedAt = child.lastModified(),
                        sha256Hash = hash,
                        isEncrypted = false,
                        isStarred = false,
                        isHiddenOrTemp = hidden
                    )
                }
            }
        }
        walk(root, rootLabel, 0)
        dao.deleteFilesForSource("SAF_EXTERNAL", rootId)
        if (items.isNotEmpty()) {
            dao.upsertFiles(items)
        }
        return items.size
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
                val item = dao.getFileByUri(uriStr) ?: return@forEach
                if (item.isEncrypted) return@forEach
                val uri = Uri.parse(uriStr)
                val destFile = File(vaultDir, "${UUID.randomUUID()}.aethervault")
                val plainSize = openInputStreamForUri(uri)?.use { input ->
                    CryptoManager.encryptStreamToFile(input, destFile)
                }
                if (plainSize != null) {
                    val vaultEntity = item.copy(
                        uriString = Uri.fromFile(destFile).toString(),
                        parentPath = "Encrypted Vault",
                        sourceType = "VAULT",
                        sourceId = "vault",
                        category = FileCategory.VAULT.name,
                        sizeBytes = plainSize,
                        isEncrypted = true,
                        lastModified = System.currentTimeMillis()
                    )
                    dao.upsertFile(vaultEntity)
                    if (deleteOriginal) {
                        deletePhysicalUri(uri)
                        dao.deleteFileByUri(uriStr)
                    }
                    count++
                }
            }
            count
        }

    suspend fun decryptVaultFileToWorkspace(uriString: String, removeVaultCopy: Boolean = false): File? =
        withContext(Dispatchers.IO) {
            val item = dao.getFileByUri(uriString) ?: return@withContext null
            val vaultFile = Uri.parse(uriString).path?.let { File(it) } ?: return@withContext null
            if (!vaultFile.exists()) return@withContext null

            val outDir = File(workspaceDir, "Documents").apply { mkdirs() }
            val outFile = resolveUniqueFile(outDir, item.displayName)
            outFile.outputStream().use { out ->
                CryptoManager.decryptFileToStream(vaultFile, out)
            }
            if (removeVaultCopy) {
                vaultFile.delete()
                dao.deleteFileByUri(uriString)
            }
            rescanAllSources()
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

    suspend fun createZipArchive(uris: List<String>, archiveName: String): File? =
        withContext(Dispatchers.IO) {
            if (uris.isEmpty()) return@withContext null
            val archivesDir = File(workspaceDir, "Archives").apply { mkdirs() }
            val safeName = (if (archiveName.endsWith(".zip", true)) archiveName else "$archiveName.zip")
                .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            val destZip = resolveUniqueFile(archivesDir, safeName)
            ZipOutputStream(FileOutputStream(destZip).buffered()).use { zos ->
                val usedNames = mutableSetOf<String>()
                uris.forEach { uriStr ->
                    val item = dao.getFileByUri(uriStr) ?: return@forEach
                    if (item.isEncrypted) return@forEach
                    var entryName = item.displayName
                    while (!usedNames.add(entryName)) {
                        entryName = "copy_$entryName"
                    }
                    openInputStreamForUri(Uri.parse(uriStr))?.use { input ->
                        zos.putNextEntry(ZipEntry(entryName))
                        input.copyTo(zos)
                        zos.closeEntry()
                    }
                }
            }
            rescanAllSources()
            destZip
        }

    suspend fun deleteFiles(uris: List<String>): Int = withContext(Dispatchers.IO) {
        var deleted = 0
        uris.forEach { uriStr ->
            if (deletePhysicalUri(Uri.parse(uriStr))) {
                deleted++
            }
        }
        dao.deleteFilesByUris(uris)
        deleted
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

    suspend fun createCustomFolder(name: String, iconKey: String, colorHex: Long): Long {
        return dao.insertCustomFolder(
            CustomFolderEntity(name = name.trim(), iconKey = iconKey, colorHex = colorHex)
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

        if (sm != null) {
            sm.storageVolumes.forEachIndexed { index, vol ->
                val desc = vol.getDescription(context) ?: if (vol.isPrimary) "Internal Storage" else "External Drive"
                val uuid = vol.uuid ?: if (vol.isPrimary) "primary" else "ext_$index"
                val mounted = mountedRoots.firstOrNull {
                    it.volumeUuid.contains(uuid, ignoreCase = true) ||
                        (vol.isPrimary && it.treeUri.contains("primary", ignoreCase = true))
                }
                val dirPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) vol.directory else null
                val (total, avail) = if (dirPath != null && dirPath.exists()) {
                    val s = StatFs(dirPath.path)
                    s.totalBytes to s.availableBytes
                } else if (vol.isPrimary) {
                    dataStat.totalBytes to dataStat.availableBytes
                } else {
                    0L to 0L
                }
                result += StorageVolumeInfo(
                    id = uuid,
                    label = desc,
                    isRemovable = vol.isRemovable,
                    totalBytes = total,
                    availableBytes = avail,
                    isMountedInApp = mounted != null,
                    treeUri = mounted?.treeUri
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
                    treeUri = root.treeUri
                )
            }
        }
        return result
    }

    fun getShareableUri(uriString: String, tempDecryptedFile: File? = null): Uri? {
        val targetFile = tempDecryptedFile ?: run {
            val parsed = Uri.parse(uriString)
            if (parsed.scheme == "file") parsed.path?.let { File(it) } else return parsed
        }
        return targetFile?.let {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it)
        }
    }

    fun openInputStreamForUri(uri: Uri) = runCatching {
        if (uri.scheme == "file") {
            uri.path?.let { File(it).inputStream() }
        } else {
            context.contentResolver.openInputStream(uri)
        }
    }.getOrNull()

    private fun deletePhysicalUri(uri: Uri): Boolean {
        return runCatching {
            if (uri.scheme == "file") {
                uri.path?.let { File(it).delete() } ?: false
            } else {
                DocumentFile.fromSingleUri(context, uri)?.delete() ?: false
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
