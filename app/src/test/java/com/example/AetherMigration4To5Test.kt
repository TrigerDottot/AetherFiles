package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AetherDatabase
import com.example.data.db.LanResumeCheckpointEntity
import com.example.data.db.RemoteSyncLedgerEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class AetherMigration4To5Test {

    @Test
    fun migration4To5PreservesExistingRowsAndInitializesNewTables() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_aether_mig_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        // Seed exact v4 schema
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS indexed_files (
                            uriString TEXT NOT NULL PRIMARY KEY,
                            displayName TEXT NOT NULL,
                            parentPath TEXT NOT NULL,
                            sourceType TEXT NOT NULL,
                            sourceId TEXT NOT NULL,
                            mimeType TEXT NOT NULL,
                            category TEXT NOT NULL,
                            sizeBytes INTEGER NOT NULL,
                            lastModified INTEGER NOT NULL,
                            lastAccessedAt INTEGER NOT NULL,
                            sha256Hash TEXT NOT NULL,
                            isEncrypted INTEGER NOT NULL,
                            isStarred INTEGER NOT NULL,
                            isHiddenOrTemp INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_indexed_files_sha256Hash ON indexed_files(sha256Hash)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_indexed_files_category ON indexed_files(category)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_indexed_files_lastAccessedAt ON indexed_files(lastAccessedAt)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_indexed_files_isEncrypted_isHiddenOrTemp_lastModified ON indexed_files(isEncrypted, isHiddenOrTemp, lastModified)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_indexed_files_sourceType_sourceId ON indexed_files(sourceType, sourceId)")

                    db.execSQL("CREATE TABLE IF NOT EXISTS tags (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, colorHex INTEGER NOT NULL)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS file_tag_cross_ref (
                            uriString TEXT NOT NULL,
                            tagId INTEGER NOT NULL,
                            PRIMARY KEY(uriString, tagId),
                            FOREIGN KEY(uriString) REFERENCES indexed_files(uriString) ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(tagId) REFERENCES tags(id) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_file_tag_cross_ref_tagId ON file_tag_cross_ref(tagId)")

                    db.execSQL("CREATE TABLE IF NOT EXISTS custom_folders (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, iconKey TEXT NOT NULL, colorHex INTEGER NOT NULL, linkedPathOrUri TEXT, createdAt INTEGER NOT NULL)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS custom_folder_items (
                            folderId INTEGER NOT NULL,
                            uriString TEXT NOT NULL,
                            addedAt INTEGER NOT NULL,
                            PRIMARY KEY(folderId, uriString),
                            FOREIGN KEY(folderId) REFERENCES custom_folders(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(uriString) REFERENCES indexed_files(uriString) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_custom_folder_items_uriString ON custom_folder_items(uriString)")

                    db.execSQL("CREATE TABLE IF NOT EXISTS mounted_roots (treeUri TEXT NOT NULL PRIMARY KEY, label TEXT NOT NULL, volumeUuid TEXT NOT NULL, isRemovable INTEGER NOT NULL, addedAt INTEGER NOT NULL)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS cloud_connections (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            provider TEXT NOT NULL,
                            displayName TEXT NOT NULL,
                            hostOrEndpoint TEXT NOT NULL,
                            port INTEGER NOT NULL,
                            username TEXT NOT NULL,
                            encryptedSecret TEXT NOT NULL,
                            remoteRootPath TEXT NOT NULL,
                            autoSyncEnabled INTEGER NOT NULL,
                            syncIntervalMinutes INTEGER NOT NULL,
                            lastSyncedAt INTEGER NOT NULL,
                            statusMessage TEXT NOT NULL,
                            encryptBeforeUpload INTEGER NOT NULL,
                            encryptedCloudPassphrase TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS transfer_records (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            direction TEXT NOT NULL,
                            fileName TEXT NOT NULL,
                            sizeBytes INTEGER NOT NULL,
                            peerOrProvider TEXT NOT NULL,
                            isEncrypted INTEGER NOT NULL,
                            status TEXT NOT NULL,
                            timestamp INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )

                    db.execSQL(
                        """
                        INSERT INTO indexed_files VALUES (
                            'file:///tmp/report.pdf', 'report.pdf', 'Documents', 'LOCAL_WORKSPACE', 'workspace',
                            'application/pdf', 'DOCUMENTS', 4096, 1700000000000, 1700000000000, 'abc123', 0, 1, 0
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO cloud_connections VALUES (
                            1, 'SFTP', 'Home NAS', '192.168.1.10', 22, 'alice', 'enc_secret',
                            '/srv/files', 1, 15, 0, 'Configured', 0, ''
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            helper.writableDatabase
        }

        val roomDb = Room.databaseBuilder(context, AetherDatabase::class.java, dbName)
            .addMigrations(AetherDatabase.MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = roomDb.aetherDao()
            val file = dao.getFileByUri("file:///tmp/report.pdf")
            assertNotNull(file)
            assertEquals("report.pdf", file!!.displayName)
            assertFalse(file.pendingVaultPromotion)

            val conns = dao.getAutoSyncConnections()
            assertEquals(1, conns.size)
            val conn = conns.first()
            assertEquals("PASSWORD", conn.authMode)
            assertEquals("TWO_WAY", conn.syncDirection)
            assertEquals("KEEP_NEWER", conn.conflictPolicy)
            assertEquals("ALL", conn.scopeMode)
            assertEquals("[]", conn.scopedFoldersJson)
            assertFalse(conn.backupVaultEnabled)

            dao.upsertSyncLedger(
                RemoteSyncLedgerEntity(
                    connectionId = conn.id,
                    relativePath = "Docs/report.pdf",
                    remoteAliasName = "Docs/report.pdf",
                    localModifiedAt = 1000L,
                    remoteModifiedAt = 1000L,
                    lastSyncedHash = "deadbeef",
                    lastSyncDirection = "UPLOAD"
                )
            )
            assertEquals(1, dao.getSyncLedgerForConnection(conn.id).size)

            dao.upsertLanCheckpoint(
                LanResumeCheckpointEntity(
                    transferId = "tx_01",
                    peerFingerprint = "AB12:CD34",
                    fileName = "backup.tar",
                    expectedTotalBytes = 1_000_000L,
                    verifiedOffsetBytes = 262_144L,
                    partialFilePath = "/tmp/partial.tmp",
                    updatedAt = 2000L
                )
            )
            val cp = dao.getLanCheckpoint("tx_01")
            assertNotNull(cp)
            assertEquals(262_144L, cp!!.verifiedOffsetBytes)
            assertTrue(dao.getPendingVaultPromotionFiles().isEmpty())
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
