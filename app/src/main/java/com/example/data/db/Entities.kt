package com.example.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * Room entity indexing a file across Workspace, SAF External Drives, encrypted Vault scopes, or Remote downloads.
 */
@Entity(
    tableName = "indexed_files",
    indices = [
        Index(value = ["sha256Hash"]),
        Index(value = ["category"]),
        Index(value = ["lastAccessedAt"]),
        Index(value = ["isEncrypted", "isHiddenOrTemp", "lastModified"]),
        Index(value = ["sourceType", "sourceId"])
    ]
)
data class IndexedFileEntity(
    @PrimaryKey val uriString: String,
    val displayName: String,
    val parentPath: String,
    val sourceType: String, // LOCAL_WORKSPACE, SAF_EXTERNAL, VAULT, CLOUD_CACHE
    val sourceId: String,
    val mimeType: String,
    val category: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val lastAccessedAt: Long,
    val sha256Hash: String,
    val isEncrypted: Boolean,
    val isStarred: Boolean,
    val isHiddenOrTemp: Boolean,
    /** True when LAN auto-seal encrypted this entry with Keystore `AEF1` while `AEF3` PIN Vault was locked. */
    val pendingVaultPromotion: Boolean = false
)

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorHex: Long
)

@Entity(
    tableName = "file_tag_cross_ref",
    primaryKeys = ["uriString", "tagId"],
    foreignKeys = [
        ForeignKey(
            entity = IndexedFileEntity::class,
            parentColumns = ["uriString"],
            childColumns = ["uriString"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tagId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tagId")]
)
data class FileTagCrossRef(
    val uriString: String,
    val tagId: Long
)

data class FileWithTags(
    @Embedded val file: IndexedFileEntity,
    @Relation(
        parentColumn = "uriString",
        entityColumn = "id",
        associateBy = Junction(
            value = FileTagCrossRef::class,
            parentColumn = "uriString",
            entityColumn = "tagId"
        )
    )
    val tags: List<TagEntity>
)

@Entity(tableName = "custom_folders")
data class CustomFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val iconKey: String,
    val colorHex: Long,
    val linkedPathOrUri: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "custom_folder_items",
    primaryKeys = ["folderId", "uriString"],
    foreignKeys = [
        ForeignKey(
            entity = CustomFolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = IndexedFileEntity::class,
            parentColumns = ["uriString"],
            childColumns = ["uriString"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("uriString")]
)
data class CustomFolderItemCrossRef(
    val folderId: Long,
    val uriString: String,
    val addedAt: Long = System.currentTimeMillis()
)

data class CustomFolderWithCount(
    @Embedded val folder: CustomFolderEntity,
    val itemCount: Int
)

@Entity(tableName = "mounted_roots")
data class MountedRootEntity(
    @PrimaryKey val treeUri: String,
    val label: String,
    val volumeUuid: String,
    val isRemovable: Boolean,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cloud_connections")
data class CloudConnectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val provider: String, // SFTP, WEBDAV
    val displayName: String,
    val hostOrEndpoint: String,
    val port: Int,
    val username: String,
    val encryptedSecret: String, // AES-256-GCM encrypted password, token, or SSH key passphrase
    val remoteRootPath: String,
    val autoSyncEnabled: Boolean,
    val syncIntervalMinutes: Int,
    val lastSyncedAt: Long,
    val statusMessage: String,
    val encryptBeforeUpload: Boolean = false,
    val encryptedCloudPassphrase: String = "",
    val authMode: String = "PASSWORD", // PASSWORD, SSH_KEY
    val encryptedSshPrivateKey: String = "",
    val sshPublicKeyFingerprint: String = "",
    val syncDirection: String = "TWO_WAY", // TWO_WAY, UPLOAD_ONLY, DOWNLOAD_ONLY
    val conflictPolicy: String = "KEEP_NEWER", // KEEP_NEWER, PREFER_LOCAL, PREFER_REMOTE, SKIP
    val scopeMode: String = "ALL", // ALL, SELECTED_FOLDERS, SINGLE_FOLDER
    val scopedFoldersJson: String = "[]",
    val backupVaultEnabled: Boolean = false
)

/**
 * Per-file synchronization ledger enabling hash-first two-way conflict detection (`±2,000 ms` clock
 * tolerance) and zero-knowledge UUID filename mapping (`remoteAliasName`) for Vault backups.
 */
@Entity(
    tableName = "remote_sync_ledger",
    primaryKeys = ["connectionId", "relativePath"],
    foreignKeys = [
        ForeignKey(
            entity = CloudConnectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["connectionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("connectionId")]
)
data class RemoteSyncLedgerEntity(
    val connectionId: Long,
    val relativePath: String,
    val remoteAliasName: String,
    val localModifiedAt: Long,
    val remoteModifiedAt: Long,
    val lastSyncedHash: String,
    val lastSyncDirection: String,
    val lastSyncedAt: Long = System.currentTimeMillis()
)

/**
 * Persistent checkpoint for resumable `AETHER_E2EE_V3` LAN transfers without storing
 * non-serializable `MessageDigest` internal state.
 */
@Entity(tableName = "lan_resume_checkpoints")
data class LanResumeCheckpointEntity(
    @PrimaryKey val transferId: String,
    val peerFingerprint: String,
    val fileName: String,
    val expectedTotalBytes: Long,
    val verifiedOffsetBytes: Long,
    val partialFilePath: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "transfer_records")
data class TransferRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val direction: String, // UPLOAD, DOWNLOAD, LAN_SEND, LAN_RECEIVE, SYNC
    val fileName: String,
    val sizeBytes: Long,
    val peerOrProvider: String,
    val isEncrypted: Boolean,
    val status: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class CategoryStorageStat(
    val category: String,
    val totalBytes: Long,
    val fileCount: Int
)

data class FragmentationAggregate(
    val fileCount: Int,
    val totalBytes: Long,
    val smallFileCount: Int
)
