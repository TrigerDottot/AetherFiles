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

    private val HEX_LOWER = charArrayOf(
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'a', 'b', 'c', 'd', 'e', 'f'
    )

    private const val FILE_URI_PREFIX = "file://"

    /**
     * Derives a deterministic UPnP `ContentDirectory:1` container ID from [target] so Smart TVs
     * retain valid folder bookmarks across scope edits.
     */
    fun deterministicDlnaContainerId(target: ProtocolFolderTarget): String {
        val seed = "${target.kind.name}|${target.pathOrUri}"
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        val chars = CharArray(16)
        for (i in 0 until 8) {
            val v = digest[i].toInt() and 0xFF
            chars[i * 2] = HEX_LOWER[v ushr 4]
            chars[i * 2 + 1] = HEX_LOWER[v and 0x0F]
        }
        return "container:${String(chars)}"
    }

    /**
     * Pre-compiled matcher that normalizes target paths once and caches directory canonicalization
     * so matching thousands of files against multiple folder targets executes only one syscall per
     * unique directory instead of one per `(file, target)` pair.
     */
    class CompiledTargetMatcher internal constructor(
        private val target: ProtocolFolderTarget,
        private val normalizedTargetPath: String?,
        private val isSafTarget: Boolean,
        private val safUriPrefix: String?,
        private val customMemberSet: Set<String>?,
        private val dirCanonicalCache: HashMap<String, String>
    ) {
        fun matches(item: IndexedFileEntity): Boolean {
            if (customMemberSet != null && item.uriString in customMemberSet) return true
            if (isSafTarget && safUriPrefix != null) {
                return (item.sourceType == "SAF_EXTERNAL" && item.sourceId == safUriPrefix) ||
                    item.uriString.startsWith(safUriPrefix)
            }
            val normTarget = normalizedTargetPath ?: return false
            val filePath = extractLocalFilePath(item.uriString) ?: return false
            val normFile = canonicalizeFilePathCached(filePath, dirCanonicalCache)
            return normFile == normTarget ||
                (normFile.length > normTarget.length &&
                    normFile.startsWith(normTarget) &&
                    normFile[normTarget.length] == '/')
        }
    }

    class CompiledScopeMatcher internal constructor(
        private val mode: ProtocolScopeMode,
        private val excludeEncrypted: Boolean,
        val targetMatchers: List<Pair<ProtocolFolderTarget, CompiledTargetMatcher>>
    ) {
        fun isEligible(item: IndexedFileEntity): Boolean {
            return !item.isHiddenOrTemp && (!excludeEncrypted || !item.isEncrypted)
        }

        fun matches(item: IndexedFileEntity): Boolean {
            if (!isEligible(item)) return false
            if (mode == ProtocolScopeMode.ALL) return true
            for (i in targetMatchers.indices) {
                if (targetMatchers[i].second.matches(item)) return true
            }
            return false
        }

        fun filter(candidates: List<IndexedFileEntity>): List<IndexedFileEntity> {
            if (mode == ProtocolScopeMode.ALL) {
                return candidates.filter { isEligible(it) }
            }
            if (targetMatchers.isEmpty()) return emptyList()
            val out = ArrayList<IndexedFileEntity>(candidates.size)
            for (i in candidates.indices) {
                val item = candidates[i]
                if (matches(item)) out.add(item)
            }
            return out
        }
    }

    fun compileMatcher(
        mode: ProtocolScopeMode,
        targets: List<ProtocolFolderTarget>,
        customFolderMemberUris: Map<Long, Set<String>> = emptyMap(),
        excludeEncrypted: Boolean = true
    ): CompiledScopeMatcher {
        val activeTargets = when (mode) {
            ProtocolScopeMode.ALL -> emptyList()
            ProtocolScopeMode.SINGLE_FOLDER -> targets.take(1)
            ProtocolScopeMode.SELECTED_FOLDERS -> targets
        }
        val dirCache = HashMap<String, String>(activeTargets.size.coerceAtLeast(8) * 2)
        val compiled = activeTargets.map { target ->
            target to compileTarget(target, customFolderMemberUris, dirCache)
        }
        return CompiledScopeMatcher(mode, excludeEncrypted, compiled)
    }

    private fun compileTarget(
        target: ProtocolFolderTarget,
        customFolderMemberUris: Map<Long, Set<String>>,
        dirCache: HashMap<String, String>
    ): CompiledTargetMatcher {
        val linked = target.pathOrUri.trim()
        return when (target.kind) {
            FolderTargetKind.CUSTOM_FOLDER -> {
                val members = target.customFolderId?.let { customFolderMemberUris[it] }
                if (linked.isEmpty()) {
                    CompiledTargetMatcher(target, null, false, null, members, dirCache)
                } else if (linked.startsWith("content://")) {
                    CompiledTargetMatcher(target, null, true, linked, members, dirCache)
                } else {
                    CompiledTargetMatcher(target, normalizeDirPathCached(linked, dirCache), false, null, members, dirCache)
                }
            }
            FolderTargetKind.WORKSPACE_DIR,
            FolderTargetKind.DEVICE_DIR -> {
                CompiledTargetMatcher(target, normalizeDirPathCached(linked, dirCache), false, null, null, dirCache)
            }
            FolderTargetKind.SAF_TREE -> {
                CompiledTargetMatcher(target, null, true, linked, null, dirCache)
            }
        }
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
        return compileMatcher(mode, targets, customFolderMemberUris, excludeEncrypted).filter(candidates)
    }

    fun matchesTarget(
        item: IndexedFileEntity,
        target: ProtocolFolderTarget,
        customFolderMemberUris: Map<Long, Set<String>> = emptyMap()
    ): Boolean {
        val dirCache = HashMap<String, String>(4)
        return compileTarget(target, customFolderMemberUris, dirCache).matches(item)
    }

    private fun extractLocalFilePath(uriString: String): String? {
        if (uriString.startsWith(FILE_URI_PREFIX)) {
            val rest = uriString.substring(FILE_URI_PREFIX.length)
            if (rest.isEmpty() || rest[0] != '/') {
                // Has authority component (unlikely for local files) -> fall back to Uri.parse
                val parsed = Uri.parse(uriString)
                return if (parsed.scheme == "file") parsed.path else null
            }
            val queryIdx = rest.indexOf('?')
            val fragIdx = rest.indexOf('#')
            val end = when {
                queryIdx >= 0 && fragIdx >= 0 -> minOf(queryIdx, fragIdx)
                queryIdx >= 0 -> queryIdx
                fragIdx >= 0 -> fragIdx
                else -> rest.length
            }
            val raw = rest.substring(0, end)
            return if (raw.indexOf('%') >= 0) Uri.decode(raw) else raw
        }
        val schemeSep = uriString.indexOf("://")
        if (schemeSep >= 0) return null
        val parsed = Uri.parse(uriString)
        return if (parsed.scheme == null || parsed.scheme == "file") parsed.path else null
    }

    private fun normalizeDirPathCached(path: String, dirCache: HashMap<String, String>): String {
        val existing = dirCache[path]
        if (existing != null) return existing
        val canonical = runCatching { File(path).canonicalPath }.getOrDefault(path).trimEnd('/')
        dirCache[path] = canonical
        return canonical
    }

    private fun canonicalizeFilePathCached(filePath: String, dirCache: HashMap<String, String>): String {
        val lastSlash = filePath.lastIndexOf('/')
        if (lastSlash <= 0) {
            return normalizeDirPathCached(filePath, dirCache)
        }
        val parent = filePath.substring(0, lastSlash)
        val name = filePath.substring(lastSlash + 1)
        if (name == "." || name == "..") {
            return normalizeDirPathCached(filePath, dirCache)
        }
        val canonicalParent = normalizeDirPathCached(parent, dirCache)
        return if (canonicalParent.isEmpty()) "/$name" else "$canonicalParent/$name"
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
