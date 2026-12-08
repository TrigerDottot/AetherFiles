package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AetherDatabase
import com.example.data.db.CustomFolderEntity
import com.example.data.db.FileTagCrossRef
import com.example.data.db.FileWithTags
import com.example.data.db.IndexedFileEntity
import com.example.data.db.TagEntity
import com.example.data.prefs.HomeScreenSnapshot
import com.example.data.prefs.HomeScreenSnapshotCache
import com.example.data.repo.FileRepository
import com.example.data.repo.StorageHealthSummary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class HomeSnapshotAndPerfTest {

    @Test
    fun homeSnapshotRoundTripPreservesFilesFoldersTagsAndHealth() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cache = HomeScreenSnapshotCache(context)

        val tags = listOf(
            TagEntity(id = 1L, name = "Work", colorHex = 0xFF38BDF8),
            TagEntity(id = 2L, name = "Finance", colorHex = 0xFF34D399)
        )
        val files = (1..25).map { idx ->
            FileWithTags(
                file = IndexedFileEntity(
                    uriString = "file:///tmp/doc_$idx.pdf",
                    displayName = "doc_$idx.pdf",
                    parentPath = "Documents",
                    sourceType = "LOCAL_WORKSPACE",
                    sourceId = "internal",
                    mimeType = "application/pdf",
                    category = "DOCUMENTS",
                    sizeBytes = idx * 1024L,
                    lastModified = 10_000L + idx,
                    lastAccessedAt = 20_000L + idx,
                    sha256Hash = "hash_$idx",
                    isEncrypted = false,
                    isStarred = idx % 2 == 0,
                    isHiddenOrTemp = false
                ),
                tags = if (idx % 2 == 0) listOf(tags.first()) else tags
            )
        }

        val health = StorageHealthSummary(
            totalDeviceBytes = 100_000L,
            availableDeviceBytes = 40_000L,
            usedDeviceBytes = 60_000L,
            usedPercent = 60,
            workspaceBytes = 12_000L,
            vaultBytes = 4_000L,
            duplicateReclaimableBytes = 0L,
            duplicateGroupCount = 0,
            healthStatus = "Balanced",
            categoryStats = emptyList(),
            volumes = emptyList()
        )

        val snap = HomeScreenSnapshot.fromLive(
            totalIndexedCount = 25,
            files = files,
            recentFiles = files.take(5),
            customFolders = emptyList(),
            tags = tags,
            storageHealth = health
        )

        // Caps files cleanly to keep cold-start snapshot tiny
        assertEquals(HomeScreenSnapshot.MAX_SNAPSHOT_FILES, snap.files.size)
        assertEquals(25, snap.totalIndexedCount)

        cache.save(snap)
        val restored = cache.load()
        assertNotNull(restored)
        restored!!

        val restoredTagMap = restored.toTags().associateBy { it.id }
        val restoredFiles = restored.toFilesWithTags(restoredTagMap)
        assertEquals(HomeScreenSnapshot.MAX_SNAPSHOT_FILES, restoredFiles.size)
        assertEquals("doc_1.pdf", restoredFiles.first().file.displayName)
        assertEquals(2, restoredFiles.first().tags.size)
        assertEquals(60, restored.toStorageHealthSummary()?.usedPercent)
    }

    @Test
    fun batchDaoOperationsAndRepositoryParallelRescanWorkCleanly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AetherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.aetherDao()
            val repo = FileRepository(context, dao)

            dao.insertTag(TagEntity(id = 7L, name = "BatchTag", colorHex = 0xFFA78BFA))
            val folderId = dao.insertCustomFolder(
                CustomFolderEntity(name = "BatchFolder", iconKey = "folder", colorHex = 0xFF38BDF8)
            )

            val entities = (1..10).map { idx ->
                IndexedFileEntity(
                    uriString = "file:///tmp/batch_$idx.txt",
                    displayName = "batch_$idx.txt",
                    parentPath = "Workspace",
                    sourceType = "LOCAL_WORKSPACE",
                    sourceId = "internal",
                    mimeType = "text/plain",
                    category = "DOCUMENTS",
                    sizeBytes = 512L,
                    lastModified = 1000L + idx,
                    lastAccessedAt = 1000L + idx,
                    sha256Hash = "",
                    isEncrypted = false,
                    isStarred = false,
                    isHiddenOrTemp = false
                )
            }
            dao.upsertFiles(entities)
            val uris = entities.map { it.uriString }

            // Batch fetch + batch tag attach/detach
            assertEquals(10, dao.getFilesByUris(uris).size)
            repo.toggleTagOnFiles(uris, tagId = 7L, attach = true)
            assertEquals(10, dao.getTagRefsForFiles(uris).size)

            repo.toggleTagOnFiles(uris.take(4), tagId = 7L, attach = false)
            assertEquals(6, dao.getTagRefsForFiles(uris).size)

            // Batch custom folder attach
            repo.addFilesToCustomFolder(folderId, uris)
            assertEquals(10, dao.observeFilesInCustomFolder(folderId).first().size)

            // Ensure parallel rescan indexes workspace files cleanly
            val wsFile = File(repo.workspaceDir, "parallel_check.txt")
            wsFile.writeText("parallel scan verification")
            val stats = repo.rescanAllSources()
            assertTrue(stats.total >= 1)
            val dbRow = dao.getFileByUri(android.net.Uri.fromFile(wsFile).toString())
            assertNotNull(dbRow)
        } finally {
            db.close()
        }
    }
}
