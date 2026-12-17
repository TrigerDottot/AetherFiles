package com.example

import com.example.data.db.IndexedFileEntity
import com.example.data.prefs.FolderScopeResolver
import com.example.data.prefs.FolderTargetKind
import com.example.data.prefs.ProtocolFolderTarget
import com.example.data.prefs.ProtocolScopeMode
import com.example.data.prefs.WorkspacePreferences
import com.example.network.DlnaContentBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class FolderScopeResolverAndDlnaTest {

    private fun entity(
        path: String,
        name: String,
        mime: String,
        encrypted: Boolean = false
    ): IndexedFileEntity = IndexedFileEntity(
        uriString = "file://$path",
        displayName = name,
        parentPath = path.substringBeforeLast('/'),
        sourceType = "LOCAL_WORKSPACE",
        sourceId = "workspace",
        mimeType = mime,
        category = "MEDIA",
        sizeBytes = 2048L,
        lastModified = 1_700_000_000_000L,
        lastAccessedAt = 1_700_000_000_000L,
        sha256Hash = "hash_$name",
        isEncrypted = encrypted,
        isStarred = false,
        isHiddenOrTemp = false
    )

    @Test
    fun folderScopeModesFilterCorrectlyAndExcludeEncrypted() {
        val movies = ProtocolFolderTarget("ws:Movies", FolderTargetKind.WORKSPACE_DIR, "/ws/Movies", "Workspace / Movies")
        val music = ProtocolFolderTarget("ws:Music", FolderTargetKind.WORKSPACE_DIR, "/ws/Music", "Workspace / Music")
        val albumCustom = ProtocolFolderTarget("custom:7", FolderTargetKind.CUSTOM_FOLDER, "", "Favorites", customFolderId = 7L)

        val files = listOf(
            entity("/ws/Movies/clip.mp4", "clip.mp4", "video/mp4"),
            entity("/ws/Music/song.mp3", "song.mp3", "audio/mpeg"),
            entity("/ws/Photos/pic.jpg", "pic.jpg", "image/jpeg"),
            entity("/ws/Movies/sealed.aethervault", "sealed.aethervault", "application/octet-stream", encrypted = true)
        )
        val customRefs = mapOf(7L to setOf("file:///ws/Photos/pic.jpg"))

        val all = FolderScopeResolver.filterByScope(files, ProtocolScopeMode.ALL, emptyList(), customRefs)
        assertEquals(3, all.size)

        val single = FolderScopeResolver.filterByScope(files, ProtocolScopeMode.SINGLE_FOLDER, listOf(movies, music), customRefs)
        assertEquals(listOf("clip.mp4"), single.map { it.displayName })

        val selected = FolderScopeResolver.filterByScope(files, ProtocolScopeMode.SELECTED_FOLDERS, listOf(music, albumCustom), customRefs)
        assertEquals(setOf("song.mp3", "pic.jpg"), selected.map { it.displayName }.toSet())
    }

    @Test
    fun dlnaContainerIdsAreDeterministicAndDidlHierarchyAppliesMediaFilters() {
        val movies = ProtocolFolderTarget("ws:Movies", FolderTargetKind.WORKSPACE_DIR, "/ws/Movies", "Movies")
        val music = ProtocolFolderTarget("ws:Music", FolderTargetKind.WORKSPACE_DIR, "/ws/Music", "Music")

        val cidMoviesA = FolderScopeResolver.deterministicDlnaContainerId(movies)
        val cidMoviesB = FolderScopeResolver.deterministicDlnaContainerId(movies.copy(label = "Renamed Movies"))
        val cidMusic = FolderScopeResolver.deterministicDlnaContainerId(music)
        assertTrue(cidMoviesA.startsWith("container:"))
        assertEquals("Container ID must remain deterministic across label edits", cidMoviesA, cidMoviesB)
        assertNotEquals(cidMoviesA, cidMusic)

        val files = listOf(
            entity("/ws/Movies/trailer.mp4", "trailer.mp4", "video/mp4"),
            entity("/ws/Movies/poster.jpg", "poster.jpg", "image/jpeg"),
            entity("/ws/Music/track.mp3", "track.mp3", "audio/mpeg")
        )

        val prefs = WorkspacePreferences(
            dlnaScopeMode = ProtocolScopeMode.SELECTED_FOLDERS,
            dlnaSelectedFolders = listOf(movies, music),
            dlnaAllowVideo = true,
            dlnaAllowAudio = false,
            dlnaAllowImages = false,
            dlnaServerName = "Living Room Aether"
        )

        val snapshot = DlnaContentBuilder.buildCatalogSnapshot(
            allVisibleFiles = files,
            prefs = prefs,
            customFolderMembers = emptyMap(),
            fileExistsCheck = { true }
        )

        assertEquals(listOf("trailer.mp4"), snapshot.allItems.map { it.displayName })
        assertEquals(2, snapshot.rootContainers.size)

        val rootBrowseSoap = DlnaContentBuilder.buildContentDirectorySoapResponse(
            soapAction = "Browse",
            bodyText = "<ObjectID>0</ObjectID><BrowseFlag>BrowseDirectChildren</BrowseFlag>",
            snapshot = snapshot,
            baseUrl = "http://192.168.1.50:8192"
        )
        assertTrue(rootBrowseSoap.contains(cidMoviesA))
        assertTrue(rootBrowseSoap.contains(cidMusic))

        val folderBrowseSoap = DlnaContentBuilder.buildContentDirectorySoapResponse(
            soapAction = "Browse",
            bodyText = "<ObjectID>$cidMoviesA</ObjectID><BrowseFlag>BrowseDirectChildren</BrowseFlag>",
            snapshot = snapshot,
            baseUrl = "http://192.168.1.50:8192"
        )
        assertTrue(folderBrowseSoap.contains("trailer.mp4"))
        assertFalse(folderBrowseSoap.contains("poster.jpg"))
        assertFalse(folderBrowseSoap.contains("track.mp3"))
    }
}
