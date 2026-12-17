package com.example.data.prefs

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.example.data.db.IndexedFileEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

private val scopeJson = Json { ignoreUnknownKeys = true }

/**
 * Folder-sharing granularity selectable independently for DLNA, each SFTP/WebDAV mount, and LAN E2EE.
 */
enum class ProtocolScopeMode(val label: String) {
    ALL("All Eligible"),
    SELECTED_FOLDERS("Selected Folders"),
    SINGLE_FOLDER("Single Folder")
}

/**
 * Backing storage type for a folder target attached to a protocol sharing rule.
 */
@Serializable
enum class FolderTargetKind {
    WORKSPACE_DIR,
    DEVICE_DIR,
    CUSTOM_FOLDER,
    SAF_TREE
}

/**
 * Canonical descriptor for a directory, virtual custom folder, or SAF tree shared via a protocol.
 */
@Serializable
data class ProtocolFolderTarget(
    val id: String,
    val kind: FolderTargetKind,
    val pathOrUri: String,
    val label: String,
    val customFolderId: Long? = null
)

/**
 * Synchronization direction for SFTP/WebDAV background and on-demand folder rules.
 */
enum class SyncDirection(val label: String) {
    TWO_WAY("Two-Way Sync"),
    UPLOAD_ONLY("Upload Only"),
    DOWNLOAD_ONLY("Download Only")
}

/**
 * Deterministic conflict resolution policy when both local and remote files changed since last sync.
 */
enum class SyncConflictPolicy(val label: String) {
    KEEP_NEWER("Keep Newer (±2s)"),
    PREFER_LOCAL("Prefer Local"),
    PREFER_REMOTE("Prefer Remote"),
    SKIP("Skip Conflicts")
}

/**
 * SFTP authentication method stored per remote connection.
 */
enum class SshAuthMode(val label: String) {
    PASSWORD("Password / Token"),
    SSH_KEY("SSH Key (Keystore)")
}

/**
 * Shared helper for resolving per-protocol folder scopes, deterministic DLNA UPnP container IDs,
 * and SAF URI permission health across DLNA, SFTP/WebDAV, and LAN E2EE.
 */
object FolderScopeResolver {

    fun decodeTargets(rawJson: String?): List<ProtocolFolderTarget> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching { scopeJson.decodeFromString<List<ProtocolFolderTarget>>(rawJson) }
            .getOrDefault(emptyList())
    }

    fun encodeTargets(targets: List<ProtocolFolderTarget>): String {
        return scopeJson.encodeToString(targets.distinctBy { it.id })
    }

    /**
     * Derives a deterministic UPnP `ContentDirectory:1` container ID from [target] so Smart TVs
     * retain valid folder bookmarks across scope edits.
     */
    fun deterministicDlnaContainerId(target: ProtocolFolderTarget): String {
        val seed = "${target.kind.name}|${target.pathOrUri}"
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        val hex = digest.take(8).joinToString("") { "%02x".format(it) }
        return "container:$hex"
    }

    /**
     * Filters [candidates] according to [mode], [targets], and optional virtual [customFolderMemberUris]
     * (map of `customFolderId -> Set<uriString>`).
     */
    fun filterByScope(
        candidates: List<IndexedFileEntity>,
        mode: ProtocolScopeMode,
        targets: List<ProtocolFolderTarget>,
        customFolderMemberUris: Map<Long, Set<String>> = emptyMap(),
        excludeEncrypted: Boolean = true
    ): List<IndexedFileEntity> {
        val eligible = candidates.filter { item ->
            !item.isHiddenOrTemp && (!excludeEncrypted || !item.isEncrypted)
        }
        if (mode == ProtocolScopeMode.ALL) return eligible

        val activeTargets = when (mode) {
            ProtocolScopeMode.SINGLE_FOLDER -> targets.take(1)
            ProtocolScopeMode.SELECTED_FOLDERS -> targets
            ProtocolScopeMode.ALL -> return eligible
        }
        if (activeTargets.isEmpty()) return emptyList()

        return eligible.filter { item ->
            activeTargets.any { target -> matchesTarget(item, target, customFolderMemberUris) }
        }
    }

    fun matchesTarget(
        item: IndexedFileEntity,
        target: ProtocolFolderTarget,
        customFolderMemberUris: Map<Long, Set<String>> = emptyMap()
    ): Boolean {
        return when (target.kind) {
            FolderTargetKind.CUSTOM_FOLDER -> {
                val linked = target.pathOrUri.trim()
                val byMember = target.customFolderId?.let { id ->
                    customFolderMemberUris[id]?.contains(item.uriString) == true
                } ?: false
                if (byMember) return true
                if (linked.isNotEmpty()) {
                    matchesPathOrSafUri(item, linked)
                } else {
                    false
                }
            }

            FolderTargetKind.WORKSPACE_DIR,
            FolderTargetKind.DEVICE_DIR -> matchesLocalDirectory(item, target.pathOrUri)

            FolderTargetKind.SAF_TREE -> matchesSafTree(item, target.pathOrUri)
        }
    }

    private fun matchesPathOrSafUri(item: IndexedFileEntity, pathOrUri: String): Boolean {
        return if (pathOrUri.startsWith("content://")) {
            matchesSafTree(item, pathOrUri)
        } else {
            matchesLocalDirectory(item, pathOrUri)
        }
    }

    private fun matchesLocalDirectory(item: IndexedFileEntity, dirPath: String): Boolean {
        val parsed = Uri.parse(item.uriString)
        if (parsed.scheme != "file" && parsed.scheme != null) return false
        val filePath = parsed.path ?: return false
        val normTarget = normalizePath(dirPath)
        val normFile = normalizePath(filePath)
        return normFile == normTarget || normFile.startsWith("$normTarget/")
    }

    private fun matchesSafTree(item: IndexedFileEntity, treeUriStr: String): Boolean {
        if (item.sourceType == "SAF_EXTERNAL" && item.sourceId == treeUriStr) return true
        return item.uriString.startsWith(treeUriStr)
    }

    private fun normalizePath(path: String): String {
        return runCatching { File(path).canonicalPath }.getOrDefault(path).trimEnd('/')
    }

    /**
     * Returns any [FolderTargetKind.SAF_TREE] (or SAF-linked custom folder) targets whose persisted
     * OS URI permission has been revoked or deleted, so the UI can display a `"Reconnect Folder"` CTA.
     */
    fun findBrokenSafTargets(
        context: Context,
        targets: List<ProtocolFolderTarget>
    ): List<ProtocolFolderTarget> {
        return targets.filter { target ->
            val isSaf = target.kind == FolderTargetKind.SAF_TREE ||
                (target.kind == FolderTargetKind.CUSTOM_FOLDER && target.pathOrUri.startsWith("content://"))
            if (!isSaf || target.pathOrUri.isBlank()) return@filter false
            val doc = runCatching {
                DocumentFile.fromTreeUri(context, Uri.parse(target.pathOrUri))
            }.getOrNull()
            doc == null || !doc.exists() || !doc.canRead()
        }
    }
}
