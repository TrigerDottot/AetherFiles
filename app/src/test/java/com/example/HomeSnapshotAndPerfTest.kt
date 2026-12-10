package com.example

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AetherDatabase
import com.example.data.db.CustomFolderEntity
import com.example.data.db.FileWithTags
import com.example.data.db.IndexedFileEntity
import com.example.data.db.TagEntity
import com.example.data.mime.ApkMetadataHelper
import com.example.data.mime.FileCategory
import com.example.data.mime.MimeDetector
import com.example.data.prefs.HomeScreenSnapshot
import com.example.data.prefs.HomeScreenSnapshotCache
import com.example.data.prefs.WorkspacePreferences
import com.example.data.prefs.WorkspacePreferencesRepository
import com.example.data.repo.FileRepository
import com.example.data.repo.StorageHealthSummary
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.GlassIntensity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test
    fun homescreenDiffRescansDisplayedOnlyThenPassiveScanIndexesDeepFiles() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AetherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.aetherDao()
            val repo = FileRepository(context, dao)

            val extDir = File(context.cacheDir, "homescreen_diff_ext").apply {
                deleteRecursively()
                mkdirs()
            }
            val displayedExtFile = File(extDir, "shown_on_home.txt").apply {
                writeText("v2_updated_content")
            }
            val deepDir = File(repo.workspaceDir, "l1/l2/l3").apply { mkdirs() }
            val deepFile = File(deepDir, "passive_only.txt").apply {
                writeText("deep content")
            }
            val shallowWsFile = File(repo.workspaceDir, "shallow_home.txt").apply {
                writeText("shallow content")
            }

            val extUri = android.net.Uri.fromFile(displayedExtFile).toString()
            val missingUri = android.net.Uri.fromFile(File(extDir, "deleted_from_disk.txt")).toString()
            val shallowUri = android.net.Uri.fromFile(shallowWsFile).toString()
            val deepUri = android.net.Uri.fromFile(deepFile).toString()

            // Seed outdated metadata for displayedExtFile and a stale deleted file
            dao.upsertFiles(
                listOf(
                    IndexedFileEntity(
                        uriString = extUri,
                        displayName = "shown_on_home.txt",
                        parentPath = "Ext",
                        sourceType = "DEVICE_STORAGE",
                        sourceId = "internal",
                        mimeType = "application/octet-stream",
                        category = "OTHER",
                        sizeBytes = 1L,
                        lastModified = 1L,
                        lastAccessedAt = 1L,
                        sha256Hash = "",
                        isEncrypted = false,
                        isStarred = false,
                        isHiddenOrTemp = false
                    ),
                    IndexedFileEntity(
                        uriString = missingUri,
                        displayName = "deleted_from_disk.txt",
                        parentPath = "Ext",
                        sourceType = "DEVICE_STORAGE",
                        sourceId = "internal",
                        mimeType = "text/plain",
                        category = "DOCUMENTS",
                        sizeBytes = 10L,
                        lastModified = 10L,
                        lastAccessedAt = 10L,
                        sha256Hash = "",
                        isEncrypted = false,
                        isStarred = false,
                        isHiddenOrTemp = false
                    )
                )
            )

            // Phase 1: homescreen diff checks displayed items + shallow workspace only
            val diffStats = repo.rescanHomescreenDiff(listOf(extUri, missingUri))
            assertTrue(diffStats.removed >= 1)
            assertNull(dao.getFileByUri(missingUri))

            val updatedExt = dao.getFileByUri(extUri)
            assertNotNull(updatedExt)
            assertEquals(displayedExtFile.length(), updatedExt!!.sizeBytes)
            assertEquals("text/plain", updatedExt.mimeType)
            assertNotNull(dao.getFileByUri(shallowUri))
            // Deep file (depth 3) is NOT scanned during homescreen-first phase
            assertNull(dao.getFileByUri(deepUri))

            // Phase 2: passive background scan indexes deeper files cleanly
            repo.passiveScanRemainingStorage(
                alreadyFreshUris = setOf(extUri, shallowUri),
                throttleDelayMs = 0L
            )
            assertNotNull(dao.getFileByUri(deepUri))
        } finally {
            db.close()
        }
    }

    @Test
    fun apkMimeDetectionAndHelperIdentifyPackagesCorrectly() {
        val apkFile = File("/tmp/AetherSample_v2.apk")
        val mime = MimeDetector.detectMime(apkFile)
        assertEquals("application/vnd.android.package-archive", mime)
        assertEquals(FileCategory.ARCHIVES, MimeDetector.categorize(mime, apkFile.name, false))
        assertTrue(ApkMetadataHelper.isApkFile(mime, apkFile.name))
        assertTrue(ApkMetadataHelper.isApkFile("application/octet-stream", "app-release.APK"))
        assertFalse(ApkMetadataHelper.isApkFile("application/zip", "archive.zip"))
    }

    @Test
    fun expressiveCrystalThemeAndGlassAreDefaultPreferences() {
        val defaults = WorkspacePreferences()
        assertEquals(AccentPreset.EXPRESSIVE_CRYSTAL, defaults.accentPreset)
        assertEquals(GlassIntensity.CRYSTAL, defaults.glassIntensity)
    }

    @Test
    fun pinnedFolderOrderPersistsAcrossPreferencesRepository() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsRepo = WorkspacePreferencesRepository(context)
        prefsRepo.setPinnedFolderOrder(listOf(3L, 1L, 2L))
        val updated = prefsRepo.preferences.first()
        assertEquals(listOf(3L, 1L, 2L), updated.pinnedFolderOrder)
    }

    @Test
    fun mediaPickerRemovedFromManifestAndShareableFileResolutionWorks() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AetherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = FileRepository(context, db.aetherDao())

            // Verify AetherDocumentsProvider is no longer registered in the manifest
            val pkgInfo = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_PROVIDERS
            )
            val providerNames = pkgInfo.providers?.map { it.name }.orEmpty()
            assertFalse(providerNames.any { it.contains("AetherDocumentsProvider") })

            // Verify this app no longer advertises itself as a system media picker
            val pickResolve = context.packageManager.queryIntentActivities(
                Intent(Intent.ACTION_PICK).setType("image/*").setPackage(context.packageName),
                0
            )
            assertTrue(pickResolve.isEmpty())

            // Verify FileRepository still resolves workspace files to shareable content:// URIs
            val shareDoc = File(repo.workspaceDir, "crystal_share_test.txt").apply {
                writeText("expressive crystal batch share verification")
            }
            val fileEntity = IndexedFileEntity(
                uriString = android.net.Uri.fromFile(shareDoc).toString(),
                displayName = shareDoc.name,
                parentPath = repo.workspaceDir.absolutePath,
                sourceType = "LOCAL_WORKSPACE",
                sourceId = "internal",
                mimeType = "text/plain",
                category = "DOCUMENTS",
                sizeBytes = shareDoc.length(),
                lastModified = shareDoc.lastModified(),
                lastAccessedAt = shareDoc.lastModified(),
                sha256Hash = "",
                isEncrypted = false,
                isStarred = false,
                isHiddenOrTemp = false
            )
            val shareUri = repo.resolveShareableFileUri(fileEntity)
            assertNotNull(shareUri)
            assertEquals("content", shareUri?.scheme)
        } finally {
            db.close()
        }
    }
}
