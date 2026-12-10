package com.example.data.prefs

import android.content.Context
import com.example.data.db.CustomFolderEntity
import com.example.data.db.CustomFolderWithCount
import com.example.data.db.FileWithTags
import com.example.data.db.IndexedFileEntity
import com.example.data.db.TagEntity
import com.example.data.repo.StorageHealthSummary
import com.example.data.repo.StorageVolumeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Lightweight serializable snapshot of the initial homescreen state (recent items, pinned tags,
 * custom folders, storage summary, and first page of files) persisted to internal cache so
 * cold launches render immediately while Room and two-phase storage indexing warm up.
 */
@Serializable
data class SnapshotTagEntity(
    val id: Long,
    val name: String,
    val colorHex: Long
)

@Serializable
data class SnapshotFileEntry(
    val uriString: String,
    val displayName: String,
    val parentPath: String,
    val sourceType: String,
    val sourceId: String,
    val mimeType: String,
    val category: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val lastAccessedAt: Long,
    val sha256Hash: String = "",
    val isEncrypted: Boolean = false,
    val isStarred: Boolean = false,
    val isHiddenOrTemp: Boolean = false,
    val tagIds: List<Long> = emptyList()
)

@Serializable
data class SnapshotCustomFolder(
    val id: Long,
    val name: String,
    val iconKey: String,
    val colorHex: Long,
    val linkedPathOrUri: String? = null,
    val itemCount: Int
)

@Serializable
data class SnapshotStorageSummary(
    val totalDeviceBytes: Long,
    val availableDeviceBytes: Long,
    val usedDeviceBytes: Long,
    val usedPercent: Int,
    val workspaceBytes: Long,
    val vaultBytes: Long,
    val healthStatus: String,
    val volumeCount: Int
)

@Serializable
data class HomeScreenSnapshot(
    val savedAtMs: Long,
    val totalIndexedCount: Int,
    val files: List<SnapshotFileEntry>,
    val recentFiles: List<SnapshotFileEntry>,
    val customFolders: List<SnapshotCustomFolder>,
    val tags: List<SnapshotTagEntity>,
    val storageSummary: SnapshotStorageSummary? = null
) {
    fun toTags(): List<TagEntity> = tags.map { TagEntity(id = it.id, name = it.name, colorHex = it.colorHex) }

    fun toFilesWithTags(tagMap: Map<Long, TagEntity>): List<FileWithTags> =
        files.map { it.toFileWithTags(tagMap) }

    fun toRecentFilesWithTags(tagMap: Map<Long, TagEntity>): List<FileWithTags> =
        recentFiles.map { it.toFileWithTags(tagMap) }

    fun toCustomFoldersWithCount(): List<CustomFolderWithCount> = customFolders.map { cf ->
        CustomFolderWithCount(
            folder = CustomFolderEntity(
                id = cf.id,
                name = cf.name,
                iconKey = cf.iconKey,
                colorHex = cf.colorHex,
                linkedPathOrUri = cf.linkedPathOrUri
            ),
            itemCount = cf.itemCount
        )
    }

    fun toStorageHealthSummary(): StorageHealthSummary? {
        val s = storageSummary ?: return null
        val placeholderVolumes = List(s.volumeCount.coerceAtLeast(1)) { idx ->
            StorageVolumeInfo(
                id = "snap_vol_$idx",
                label = if (idx == 0) "Internal Storage" else "External Volume $idx",
                isRemovable = idx > 0,
                totalBytes = if (idx == 0) s.totalDeviceBytes else 0L,
                availableBytes = if (idx == 0) s.availableDeviceBytes else 0L,
                isMountedInApp = true,
                treeUri = null,
                rootPath = null
            )
        }
        return StorageHealthSummary(
            totalDeviceBytes = s.totalDeviceBytes,
            availableDeviceBytes = s.availableDeviceBytes,
            usedDeviceBytes = s.usedDeviceBytes,
            usedPercent = s.usedPercent,
            workspaceBytes = s.workspaceBytes,
            vaultBytes = s.vaultBytes,
            duplicateReclaimableBytes = 0L,
            duplicateGroupCount = 0,
            healthStatus = s.healthStatus,
            categoryStats = emptyList(),
            volumes = placeholderVolumes
        )
    }

    private fun SnapshotFileEntry.toFileWithTags(tagMap: Map<Long, TagEntity>): FileWithTags {
        return FileWithTags(
            file = IndexedFileEntity(
                uriString = uriString,
                displayName = displayName,
                parentPath = parentPath,
                sourceType = sourceType,
                sourceId = sourceId,
                mimeType = mimeType,
                category = category,
                sizeBytes = sizeBytes,
                lastModified = lastModified,
                lastAccessedAt = lastAccessedAt,
                sha256Hash = sha256Hash,
                isEncrypted = isEncrypted,
                isStarred = isStarred,
                isHiddenOrTemp = isHiddenOrTemp
            ),
            tags = tagIds.mapNotNull { tagMap[it] }
        )
    }

    companion object {
        fun fromLive(
            totalIndexedCount: Int,
            files: List<FileWithTags>,
            recentFiles: List<FileWithTags>,
            customFolders: List<CustomFolderWithCount>,
            tags: List<TagEntity>,
            storageHealth: StorageHealthSummary?
        ): HomeScreenSnapshot {
            return HomeScreenSnapshot(
                savedAtMs = System.currentTimeMillis(),
                totalIndexedCount = totalIndexedCount.coerceAtLeast(files.size),
                files = files.take(MAX_SNAPSHOT_FILES).map { it.toSnapshotEntry() },
                recentFiles = recentFiles.take(MAX_SNAPSHOT_RECENT).map { it.toSnapshotEntry() },
                customFolders = customFolders.take(MAX_SNAPSHOT_FOLDERS).map { cf ->
                    SnapshotCustomFolder(
                        id = cf.folder.id,
                        name = cf.folder.name,
                        iconKey = cf.folder.iconKey,
                        colorHex = cf.folder.colorHex,
                        linkedPathOrUri = cf.folder.linkedPathOrUri,
                        itemCount = cf.itemCount
                    )
                },
                tags = tags.map { SnapshotTagEntity(id = it.id, name = it.name, colorHex = it.colorHex) },
                storageSummary = storageHealth?.let { h ->
                    SnapshotStorageSummary(
                        totalDeviceBytes = h.totalDeviceBytes,
                        availableDeviceBytes = h.availableDeviceBytes,
                        usedDeviceBytes = h.usedDeviceBytes,
                        usedPercent = h.usedPercent,
                        workspaceBytes = h.workspaceBytes,
                        vaultBytes = h.vaultBytes,
                        healthStatus = h.healthStatus,
                        volumeCount = h.volumes.size
                    )
                }
            )
        }

        private fun FileWithTags.toSnapshotEntry(): SnapshotFileEntry {
            return SnapshotFileEntry(
                uriString = file.uriString,
                displayName = file.displayName,
                parentPath = file.parentPath,
                sourceType = file.sourceType,
                sourceId = file.sourceId,
                mimeType = file.mimeType,
                category = file.category,
                sizeBytes = file.sizeBytes,
                lastModified = file.lastModified,
                lastAccessedAt = file.lastAccessedAt,
                sha256Hash = file.sha256Hash,
                isEncrypted = file.isEncrypted,
                isStarred = file.isStarred,
                isHiddenOrTemp = file.isHiddenOrTemp,
                tagIds = tags.map { it.id }
            )
        }

        const val MAX_SNAPSHOT_FILES = 16
        const val MAX_SNAPSHOT_RECENT = 8
        const val MAX_SNAPSHOT_FOLDERS = 12
    }
}

class HomeScreenSnapshotCache(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    private val snapshotFile: File
        get() = File(context.filesDir, "aether_home_snapshot.json")

    suspend fun load(): HomeScreenSnapshot? = withContext(Dispatchers.IO) {
        val file = snapshotFile
        if (!file.exists() || !file.isFile) return@withContext null
        runCatching {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) null else json.decodeFromString<HomeScreenSnapshot>(raw)
        }.getOrNull()
    }

    suspend fun save(snapshot: HomeScreenSnapshot) = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = json.encodeToString(snapshot)
            val tmp = File(context.filesDir, "aether_home_snapshot.json.tmp")
            tmp.writeText(encoded, Charsets.UTF_8)
            if (!tmp.renameTo(snapshotFile)) {
                snapshotFile.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
