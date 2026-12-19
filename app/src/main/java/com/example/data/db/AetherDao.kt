package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object providing paginated reactive queries, batch URI lookups, tag/folder
 * cross-reference mutations, and atomic directory sync transactions without N+1 overhead.
 */
@Dao
interface AetherDao {

    @Transaction
    @Query("SELECT * FROM indexed_files WHERE (:includeHidden = 1 OR isHiddenOrTemp = 0) ORDER BY lastModified DESC")
    fun observeAllFilesWithTags(includeHidden: Boolean): Flow<List<FileWithTags>>

    @Transaction
    @Query(
        """
        SELECT * FROM indexed_files
        WHERE (:includeHidden = 1 OR isHiddenOrTemp = 0)
          AND isEncrypted = 0
          AND (:category IS NULL OR category = :category)
          AND (:query = '' OR displayName LIKE '%' || :query || '%' OR mimeType LIKE '%' || :query || '%')
        ORDER BY lastModified DESC
        LIMIT :limit
        """
    )
    fun observeFilteredPagedFilesWithTags(
        includeHidden: Boolean,
        category: String?,
        query: String,
        limit: Int
    ): Flow<List<FileWithTags>>

    @Transaction
    @Query(
        """
        SELECT f.* FROM indexed_files f
        INNER JOIN file_tag_cross_ref ft ON f.uriString = ft.uriString
        WHERE ft.tagId = :tagId
          AND (:includeHidden = 1 OR f.isHiddenOrTemp = 0)
          AND f.isEncrypted = 0
          AND (:category IS NULL OR f.category = :category)
          AND (:query = '' OR f.displayName LIKE '%' || :query || '%' OR f.mimeType LIKE '%' || :query || '%')
        ORDER BY f.lastModified DESC
        LIMIT :limit
        """
    )
    fun observeTagFilteredPagedFiles(
        includeHidden: Boolean,
        tagId: Long,
        category: String?,
        query: String,
        limit: Int
    ): Flow<List<FileWithTags>>

    @Query(
        """
        SELECT COUNT(*) FROM indexed_files
        WHERE (:includeHidden = 1 OR isHiddenOrTemp = 0)
          AND isEncrypted = 0
          AND (:category IS NULL OR category = :category)
          AND (:query = '' OR displayName LIKE '%' || :query || '%' OR mimeType LIKE '%' || :query || '%')
        """
    )
    fun observeFilteredFileCount(
        includeHidden: Boolean,
        category: String?,
        query: String
    ): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM indexed_files f
        INNER JOIN file_tag_cross_ref ft ON f.uriString = ft.uriString
        WHERE ft.tagId = :tagId
          AND (:includeHidden = 1 OR f.isHiddenOrTemp = 0)
          AND f.isEncrypted = 0
          AND (:category IS NULL OR f.category = :category)
          AND (:query = '' OR f.displayName LIKE '%' || :query || '%' OR f.mimeType LIKE '%' || :query || '%')
        """
    )
    fun observeTagFilteredFileCount(
        includeHidden: Boolean,
        tagId: Long,
        category: String?,
        query: String
    ): Flow<Int>

    @Transaction
    @Query("SELECT * FROM indexed_files WHERE uriString IN (:uris)")
    suspend fun getFilesWithTagsByUris(uris: List<String>): List<FileWithTags>

    @Query(
        """
        SELECT * FROM indexed_files
        WHERE isEncrypted = 0
          AND (
            (
              (displayName LIKE '%.docx' OR displayName LIKE '%.xlsx' OR
               displayName LIKE '%.pptx' OR displayName LIKE '%.odt' OR
               displayName LIKE '%.ods' OR displayName LIKE '%.odp')
              AND (mimeType = 'application/zip' OR category = 'ARCHIVES')
            )
            OR (displayName LIKE '%.apk' AND mimeType != 'application/vnd.android.package-archive')
          )
        """
    )
    suspend fun getMisclassifiedZipOfficeFiles(): List<IndexedFileEntity>

    @Transaction
    @Query("SELECT * FROM indexed_files WHERE isHiddenOrTemp = 0 AND isEncrypted = 0 ORDER BY lastAccessedAt DESC LIMIT :limit")
    fun observeRecentFiles(limit: Int): Flow<List<FileWithTags>>

    @Transaction
    @Query("SELECT * FROM indexed_files WHERE isEncrypted = 1 AND sourceId = :sourceId AND (:sourceId != 'vault_decoy' OR pendingVaultPromotion = 0) ORDER BY lastModified DESC")
    fun observeVaultFiles(sourceId: String = "vault"): Flow<List<FileWithTags>>

    @Query("SELECT * FROM indexed_files WHERE isEncrypted = 1 AND sourceId = 'vault' AND pendingVaultPromotion = 1")
    suspend fun getPendingVaultPromotionFiles(): List<IndexedFileEntity>

    @Transaction
    @Query(
        """
        SELECT f.* FROM indexed_files f
        INNER JOIN custom_folder_items cfi ON f.uriString = cfi.uriString
        WHERE cfi.folderId = :folderId
        ORDER BY f.displayName ASC
        """
    )
    fun observeFilesInCustomFolder(folderId: Long): Flow<List<FileWithTags>>

    @Query("SELECT * FROM custom_folder_items")
    suspend fun getAllCustomFolderItemRefsSnapshot(): List<CustomFolderItemCrossRef>

    @Query("SELECT * FROM indexed_files WHERE uriString = :uriString LIMIT 1")
    suspend fun getFileByUri(uriString: String): IndexedFileEntity?

    @Query("SELECT * FROM indexed_files WHERE isHiddenOrTemp = 0")
    suspend fun getAllVisibleFilesSnapshot(): List<IndexedFileEntity>

    @Transaction
    @Query("SELECT * FROM indexed_files WHERE isHiddenOrTemp = 0")
    suspend fun getAllVisibleFilesWithTagsSnapshot(): List<FileWithTags>

    @Query("SELECT * FROM indexed_files")
    suspend fun getAllFilesSnapshot(): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE sourceType = :sourceType AND sourceId = :sourceId")
    suspend fun getFilesForSourceSnapshot(sourceType: String, sourceId: String): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE uriString IN (:uris)")
    suspend fun getFilesByUris(uris: List<String>): List<IndexedFileEntity>

    @Query("SELECT tagId FROM file_tag_cross_ref WHERE uriString = :uriString")
    suspend fun getTagIdsForFile(uriString: String): List<Long>

    @Query("SELECT * FROM file_tag_cross_ref WHERE uriString IN (:uris)")
    suspend fun getTagRefsForFiles(uris: List<String>): List<FileTagCrossRef>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFiles(files: List<IndexedFileEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFile(file: IndexedFileEntity)

    @Query("DELETE FROM indexed_files WHERE uriString = :uriString")
    suspend fun deleteFileByUri(uriString: String)

    @Query("DELETE FROM indexed_files WHERE uriString IN (:uris)")
    suspend fun deleteFilesByUris(uris: List<String>)

    @Query("DELETE FROM indexed_files WHERE sourceType = :sourceType AND sourceId = :sourceId")
    suspend fun deleteFilesForSource(sourceType: String, sourceId: String)

    @Transaction
    suspend fun syncSourceFiles(
        toUpsert: List<IndexedFileEntity>,
        urisToDelete: List<String>
    ) {
        if (urisToDelete.isNotEmpty()) {
            urisToDelete.chunked(450).forEach { batch ->
                deleteFilesByUris(batch)
            }
        }
        if (toUpsert.isNotEmpty()) {
            toUpsert.chunked(450).forEach { batch ->
                upsertFiles(batch)
            }
        }
    }

    @Query("UPDATE indexed_files SET isStarred = :starred WHERE uriString = :uriString")
    suspend fun setStarred(uriString: String, starred: Boolean)

    @Query("UPDATE indexed_files SET lastAccessedAt = :timestamp WHERE uriString = :uriString")
    suspend fun touchLastAccessed(uriString: String, timestamp: Long = System.currentTimeMillis())

    // Tags
    @Query("SELECT * FROM tags ORDER BY name ASC")
    fun observeTags(): Flow<List<TagEntity>>

    @Query("SELECT COUNT(*) FROM tags")
    suspend fun countTags(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTags(tags: List<TagEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun attachTag(crossRef: FileTagCrossRef)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun attachTags(crossRefs: List<FileTagCrossRef>)

    @Query("DELETE FROM file_tag_cross_ref WHERE uriString = :uriString AND tagId = :tagId")
    suspend fun detachTag(uriString: String, tagId: Long)

    @Query("DELETE FROM file_tag_cross_ref WHERE uriString IN (:uris) AND tagId = :tagId")
    suspend fun detachTagFromFiles(uris: List<String>, tagId: Long)

    @Query("DELETE FROM tags WHERE id = :tagId")
    suspend fun deleteTag(tagId: Long)

    // Custom Folders
    @Query(
        """
        SELECT cf.*, COUNT(cfi.uriString) AS itemCount
        FROM custom_folders cf
        LEFT JOIN custom_folder_items cfi ON cf.id = cfi.folderId
        GROUP BY cf.id
        ORDER BY cf.createdAt DESC
        """
    )
    fun observeCustomFolders(): Flow<List<CustomFolderWithCount>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomFolder(folder: CustomFolderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFileToCustomFolder(ref: CustomFolderItemCrossRef)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFilesToCustomFolderBatch(refs: List<CustomFolderItemCrossRef>)

    @Query("UPDATE custom_folder_items SET uriString = :newUri WHERE uriString = :oldUri")
    suspend fun updateCustomFolderItemUri(oldUri: String, newUri: String)

    @Query("DELETE FROM custom_folder_items WHERE folderId = :folderId AND uriString = :uriString")
    suspend fun removeFileFromCustomFolder(folderId: Long, uriString: String)

    @Query("DELETE FROM custom_folders WHERE id = :folderId")
    suspend fun deleteCustomFolder(folderId: Long)

    // External / SAF Mounted Roots
    @Query("SELECT * FROM mounted_roots ORDER BY addedAt DESC")
    fun observeMountedRoots(): Flow<List<MountedRootEntity>>

    @Query("SELECT * FROM mounted_roots ORDER BY addedAt DESC")
    suspend fun getMountedRootsSnapshot(): List<MountedRootEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMountedRoot(root: MountedRootEntity)

    @Query("DELETE FROM mounted_roots WHERE treeUri = :treeUri")
    suspend fun deleteMountedRoot(treeUri: String)

    // Cloud Connections
    @Query("SELECT * FROM cloud_connections ORDER BY id DESC")
    fun observeCloudConnections(): Flow<List<CloudConnectionEntity>>

    @Query("SELECT * FROM cloud_connections WHERE id = :id LIMIT 1")
    suspend fun getCloudConnectionById(id: Long): CloudConnectionEntity?

    @Query("SELECT * FROM cloud_connections WHERE autoSyncEnabled = 1")
    suspend fun getAutoSyncConnections(): List<CloudConnectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCloudConnection(conn: CloudConnectionEntity): Long

    @Update
    suspend fun updateCloudConnection(conn: CloudConnectionEntity)

    @Query("DELETE FROM cloud_connections WHERE id = :id")
    suspend fun deleteCloudConnection(id: Long)

    // Remote Sync Ledger (Two-Way Diffing + UUID Vault Backup Mapping)
    @Query("SELECT * FROM remote_sync_ledger WHERE connectionId = :connectionId")
    suspend fun getSyncLedgerForConnection(connectionId: Long): List<RemoteSyncLedgerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncLedger(entry: RemoteSyncLedgerEntity)

    @Query("DELETE FROM remote_sync_ledger WHERE connectionId = :connectionId AND relativePath = :relativePath")
    suspend fun deleteSyncLedgerEntry(connectionId: Long, relativePath: String)

    // LAN E2EE Resumable Checkpoints
    @Query("SELECT * FROM lan_resume_checkpoints WHERE transferId = :transferId LIMIT 1")
    suspend fun getLanCheckpoint(transferId: String): LanResumeCheckpointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLanCheckpoint(checkpoint: LanResumeCheckpointEntity)

    @Query("DELETE FROM lan_resume_checkpoints WHERE transferId = :transferId")
    suspend fun deleteLanCheckpoint(transferId: String)

    @Query("DELETE FROM lan_resume_checkpoints WHERE updatedAt < :olderThanMs")
    suspend fun pruneOldLanCheckpoints(olderThanMs: Long)

    // Transfer Records
    @Query("SELECT * FROM transfer_records ORDER BY timestamp DESC LIMIT 50")
    fun observeTransferRecords(): Flow<List<TransferRecordEntity>>

    @Insert
    suspend fun insertTransferRecord(record: TransferRecordEntity)

    // Analytics & Duplicates
    @Query(
        """
        SELECT category, SUM(sizeBytes) AS totalBytes, COUNT(*) AS fileCount
        FROM indexed_files
        WHERE isHiddenOrTemp = 0
        GROUP BY category
        ORDER BY totalBytes DESC
        """
    )
    fun observeCategoryStats(): Flow<List<CategoryStorageStat>>

    @Query(
        """
        SELECT * FROM indexed_files
        WHERE isHiddenOrTemp = 0 AND sha256Hash != '' AND sha256Hash IN (
            SELECT sha256Hash FROM indexed_files
            WHERE isHiddenOrTemp = 0 AND sha256Hash != ''
            GROUP BY sha256Hash
            HAVING COUNT(*) > 1
        )
        ORDER BY sha256Hash, lastModified ASC
        """
    )
    fun observeDuplicateFiles(): Flow<List<IndexedFileEntity>>

    @Query(
        """
        SELECT * FROM indexed_files
        WHERE isHiddenOrTemp = 0 AND isEncrypted = 0 AND sha256Hash = ''
          AND sizeBytes BETWEEN 1 AND :maxBytes
          AND sizeBytes IN (
              SELECT sizeBytes FROM indexed_files
              WHERE isHiddenOrTemp = 0 AND isEncrypted = 0
                AND sizeBytes BETWEEN 1 AND :maxBytes
              GROUP BY sizeBytes
              HAVING COUNT(*) > 1
          )
        ORDER BY sizeBytes ASC
        LIMIT :limit
        """
    )
    suspend fun getPendingDuplicateCandidates(maxBytes: Long, limit: Int): List<IndexedFileEntity>

    @Query(
        """
        SELECT COUNT(*) AS fileCount,
               COALESCE(SUM(sizeBytes), 0) AS totalBytes,
               COALESCE(SUM(CASE WHEN sizeBytes BETWEEN 1 AND 16384 THEN 1 ELSE 0 END), 0) AS smallFileCount
        FROM indexed_files
        WHERE isHiddenOrTemp = 0
        """
    )
    suspend fun getFragmentationAggregate(): FragmentationAggregate

    @Query("SELECT DISTINCT parentPath FROM indexed_files WHERE isHiddenOrTemp = 0")
    suspend fun getDistinctVisibleParentPaths(): List<String>
}
