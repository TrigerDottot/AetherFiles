package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Primary Room database backing indexed workspace & storage files, Vault entries, tags,
 * custom virtual/linked folders, SAF mounted roots, SFTP/WebDAV mounts, two-way sync ledgers,
 * LAN E2EE resume checkpoints, and transfer audit logs.
 */
@Database(
    entities = [
        IndexedFileEntity::class,
        TagEntity::class,
        FileTagCrossRef::class,
        CustomFolderEntity::class,
        CustomFolderItemCrossRef::class,
        MountedRootEntity::class,
        CloudConnectionEntity::class,
        RemoteSyncLedgerEntity::class,
        LanResumeCheckpointEntity::class,
        TransferRecordEntity::class
    ],
    version = 5,
    exportSchema = true
)
abstract class AetherDatabase : RoomDatabase() {
    abstract fun aetherDao(): AetherDao

    companion object {
        @Volatile
        private var INSTANCE: AetherDatabase? = null

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE cloud_connections ADD COLUMN encryptBeforeUpload INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE cloud_connections ADD COLUMN encryptedCloudPassphrase TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_indexed_files_isEncrypted_isHiddenOrTemp_lastModified ON indexed_files(isEncrypted, isHiddenOrTemp, lastModified)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_indexed_files_sourceType_sourceId ON indexed_files(sourceType, sourceId)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE indexed_files ADD COLUMN pendingVaultPromotion INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE cloud_connections ADD COLUMN authMode TEXT NOT NULL DEFAULT 'PASSWORD'"
                )
                db.execSQL(
                    "ALTER TABLE cloud_connections ADD COLUMN encryptedSshPrivateKey TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE cloud_connections ADD COLUMN sshPublicKeyFingerprint TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE cloud_connections ADD COLUMN syncDirection TEXT NOT NULL DEFAULT 'TWO_WAY'"
                )
                db.execSQL(
                    "ALTER TABLE cloud_connections ADD COLUMN conflictPolicy TEXT NOT NULL DEFAULT 'KEEP_NEWER'"
                )
                db.execSQL(
                    "ALTER TABLE cloud_connections ADD COLUMN scopeMode TEXT NOT NULL DEFAULT 'ALL'"
                )
                db.execSQL(
                    "ALTER TABLE cloud_connections ADD COLUMN scopedFoldersJson TEXT NOT NULL DEFAULT '[]'"
                )
                db.execSQL(
                    "ALTER TABLE cloud_connections ADD COLUMN backupVaultEnabled INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS remote_sync_ledger (
                        connectionId INTEGER NOT NULL,
                        relativePath TEXT NOT NULL,
                        remoteAliasName TEXT NOT NULL,
                        localModifiedAt INTEGER NOT NULL,
                        remoteModifiedAt INTEGER NOT NULL,
                        lastSyncedHash TEXT NOT NULL,
                        lastSyncDirection TEXT NOT NULL,
                        lastSyncedAt INTEGER NOT NULL,
                        PRIMARY KEY(connectionId, relativePath),
                        FOREIGN KEY(connectionId) REFERENCES cloud_connections(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_remote_sync_ledger_connectionId ON remote_sync_ledger(connectionId)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS lan_resume_checkpoints (
                        transferId TEXT NOT NULL,
                        peerFingerprint TEXT NOT NULL,
                        fileName TEXT NOT NULL,
                        expectedTotalBytes INTEGER NOT NULL,
                        verifiedOffsetBytes INTEGER NOT NULL,
                        partialFilePath TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(transferId)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AetherDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AetherDatabase::class.java,
                    "aether_files_encrypted_meta.db"
                ).addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration(true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
