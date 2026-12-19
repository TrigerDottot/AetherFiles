package com.example.sync

import android.content.Context
import android.net.Uri
import com.example.data.db.AetherDatabase
import com.example.data.db.CloudConnectionEntity
import com.example.data.db.IndexedFileEntity
import com.example.data.db.RemoteSyncLedgerEntity
import com.example.data.db.TransferRecordEntity
import com.example.data.prefs.FolderScopeResolver
import com.example.data.prefs.ProtocolScopeMode
import com.example.data.prefs.SyncConflictPolicy
import com.example.data.prefs.SyncDirection
import com.example.data.prefs.WorkspacePreferences
import com.example.data.prefs.WorkspacePreferencesRepository
import com.example.data.repo.FileRepository
import com.example.network.RemoteEntry
import com.example.network.RemoteStorageService
import com.example.security.AetherFileFormat
import com.example.security.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.crypto.SecretKey
import kotlin.math.abs

enum class SyncAction {
    NO_OP,
    UPLOAD_NEW,
    DOWNLOAD_NEW,
    UPLOAD_LOCAL,
    DOWNLOAD_REMOTE,
    SKIP_CONFLICT
}

data class SyncSummary(
    val uploaded: Int = 0,
    val downloaded: Int = 0,
    val conflictsSkipped: Int = 0,
    val vaultBackedUp: Int = 0,
    val vaultLockedSkipped: Int = 0
) {
    val totalTransferred: Int get() = uploaded + downloaded + vaultBackedUp

    fun formatStatus(): String {
        val parts = mutableListOf<String>()
        if (uploaded > 0) parts += "$uploaded up"
        if (downloaded > 0) parts += "$downloaded down"
        if (vaultBackedUp > 0) parts += "$vaultBackedUp vault"
        if (conflictsSkipped > 0) parts += "$conflictsSkipped conflict(s)"
        if (vaultLockedSkipped > 0) parts += "$vaultLockedSkipped vault locked"
        return if (parts.isEmpty()) "Synced (up to date)" else "Synced (${parts.joinToString(", ")})"
    }
}

/**
 * Hash-first two-way sync and zero-knowledge UUID Vault backup engine for SFTP and WebDAV mounts.
 */
class TwoWaySyncEngine(
    private val context: Context,
    private val database: AetherDatabase,
    private val prefsRepo: WorkspacePreferencesRepository,
    private val remoteService: RemoteStorageService,
    private val fileRepo: FileRepository,
    private val activeVaultDekProvider: (() -> SecretKey?)? = null
) {

    suspend fun syncConnection(conn: CloudConnectionEntity): Result<SyncSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val dao = database.aetherDao()
            val prefs = runCatching { prefsRepo.preferences.first() }.getOrDefault(WorkspacePreferences())
            val direction = runCatching { SyncDirection.valueOf(conn.syncDirection) }.getOrDefault(SyncDirection.TWO_WAY)
            val policy = runCatching { SyncConflictPolicy.valueOf(conn.conflictPolicy) }.getOrDefault(SyncConflictPolicy.KEEP_NEWER)
            val scopeMode = runCatching { ProtocolScopeMode.valueOf(conn.scopeMode) }.getOrDefault(ProtocolScopeMode.ALL)
            val scopeTargets = FolderScopeResolver.decodeTargets(conn.scopedFoldersJson)

            val allVisible = dao.getAllVisibleFilesSnapshot()
            val folderMembers = dao.getAllCustomFolderItemRefsSnapshot()
                .groupBy({ it.folderId }, { it.uriString })
                .mapValues { it.value.toSet() }

            val scopedLocals = FolderScopeResolver.filterByScope(
                candidates = allVisible,
                mode = scopeMode,
                targets = scopeTargets,
                customFolderMemberUris = folderMembers,
                excludeEncrypted = true
            )

            val localByRelPath = LinkedHashMap<String, IndexedFileEntity>()
            scopedLocals.forEach { entity ->
                val rel = deriveRelativePath(entity)
                if (rel.isNotBlank() && !rel.startsWith("VaultBackup/", ignoreCase = true)) {
                    localByRelPath[rel] = entity
                }
            }

            val remoteMap = collectRemoteFilesRecursive(conn, maxDepth = 3)
            val ledgerMap = dao.getSyncLedgerForConnection(conn.id).associateBy { it.relativePath }
            val e2eePass = if (conn.encryptBeforeUpload || conn.backupVaultEnabled) {
                CryptoManager.decryptString(conn.encryptedCloudPassphrase)
            } else {
                ""
            }

            var uploaded = 0
            var downloaded = 0
            var conflictsSkipped = 0
            val allRelPaths = (localByRelPath.keys + remoteMap.keys).toSet()

            for (relPath in allRelPaths) {
                val localEntity = localByRelPath[relPath]
                val remoteEntry = remoteMap[relPath]
                val ledger = ledgerMap[relPath]
                val needsHashForDecision = localEntity != null &&
                    ledger != null &&
                    direction != SyncDirection.DOWNLOAD_ONLY &&
                    (remoteEntry != null || direction == SyncDirection.TWO_WAY)
                val localHash = if (needsHashForDecision) computeEntityHash(localEntity!!) else null

                val action = decideSyncAction(
                    direction = direction,
                    policy = policy,
                    localExists = localEntity != null,
                    localHash = localHash,
                    localMtimeMs = localEntity?.lastModified ?: 0L,
                    remoteExists = remoteEntry != null,
                    remoteSize = remoteEntry?.sizeBytes,
                    remoteMtimeMs = remoteEntry?.lastModifiedMs ?: 0L,
                    ledger = ledger
                )

                when (action) {
                    SyncAction.NO_OP -> Unit
                    SyncAction.SKIP_CONFLICT -> {
                        conflictsSkipped++
                    }

                    SyncAction.UPLOAD_NEW, SyncAction.UPLOAD_LOCAL -> {
                        if (localEntity != null && uploadScopedLocal(conn, localEntity, relPath, e2eePass)) {
                            uploaded++
                            val now = System.currentTimeMillis()
                            val recordedHash = localHash ?: computeEntityHash(localEntity).orEmpty()
                            dao.upsertSyncLedger(
                                RemoteSyncLedgerEntity(
                                    connectionId = conn.id,
                                    relativePath = relPath,
                                    remoteAliasName = relPath,
                                    localModifiedAt = localEntity.lastModified,
                                    remoteModifiedAt = now,
                                    lastSyncedHash = recordedHash,
                                    lastSyncDirection = "UPLOAD",
                                    lastSyncedAt = now
                                )
                            )
                            dao.insertTransferRecord(
                                TransferRecordEntity(
                                    direction = "UPLOAD",
                                    fileName = localEntity.displayName,
                                    sizeBytes = localEntity.sizeBytes,
                                    peerOrProvider = conn.displayName,
                                    isEncrypted = conn.encryptBeforeUpload || conn.provider == "SFTP" || conn.hostOrEndpoint.startsWith("https"),
                                    status = if (conn.encryptBeforeUpload) "Two-Way Up (E2EE)" else "Two-Way Up"
                                )
                            )
                        }
                    }

                    SyncAction.DOWNLOAD_NEW, SyncAction.DOWNLOAD_REMOTE -> {
                        if (remoteEntry != null) {
                            val saved = downloadToLocal(conn, remoteEntry, relPath, e2eePass)
                            if (saved != null) {
                                downloaded++
                                val dlHash = runCatching { saved.inputStream().use { CryptoManager.sha256Hex(it) } }.getOrDefault("")
                                dao.upsertSyncLedger(
                                    RemoteSyncLedgerEntity(
                                        connectionId = conn.id,
                                        relativePath = relPath,
                                        remoteAliasName = remoteEntry.name,
                                        localModifiedAt = saved.lastModified(),
                                        remoteModifiedAt = remoteEntry.lastModifiedMs,
                                        lastSyncedHash = dlHash,
                                        lastSyncDirection = "DOWNLOAD",
                                        lastSyncedAt = System.currentTimeMillis()
                                    )
                                )
                                dao.insertTransferRecord(
                                    TransferRecordEntity(
                                        direction = "DOWNLOAD",
                                        fileName = saved.name,
                                        sizeBytes = saved.length(),
                                        peerOrProvider = conn.displayName,
                                        isEncrypted = conn.provider == "SFTP" || conn.hostOrEndpoint.startsWith("https"),
                                        status = "Two-Way Down"
                                    )
                                )
                            }
                        }
                    }
                }
            }

            var vaultBackedUp = 0
            var vaultLockedSkipped = 0
            if (conn.backupVaultEnabled && e2eePass.isNotBlank()) {
                val backupStats = syncZeroKnowledgeVaultBackup(
                    conn = conn,
                    prefs = prefs,
                    ledgerMap = ledgerMap,
                    passphrase = e2eePass
                )
                vaultBackedUp = backupStats.first
                vaultLockedSkipped = backupStats.second
            }

            if (downloaded > 0) {
                runCatching { fileRepo.rescanAllSources() }
            }

            SyncSummary(
                uploaded = uploaded,
                downloaded = downloaded,
                conflictsSkipped = conflictsSkipped,
                vaultBackedUp = vaultBackedUp,
                vaultLockedSkipped = vaultLockedSkipped
            )
        }
    }

    private suspend fun collectRemoteFilesRecursive(
        conn: CloudConnectionEntity,
        maxDepth: Int
    ): Map<String, RemoteEntry> {
        val result = LinkedHashMap<String, RemoteEntry>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.addLast("" to 0)
        while (queue.isNotEmpty()) {
            val (subPath, depth) = queue.removeFirst()
            val entries = remoteService.testAndList(conn, subPath).getOrThrow()
            for (entry in entries) {
                val rel = if (subPath.isBlank()) entry.name else "$subPath/${entry.name}"
                if (entry.isDirectory) {
                    if (entry.name.equals("VaultBackup", ignoreCase = true)) continue
                    if (depth < maxDepth && !entry.name.startsWith(".")) {
                        queue.addLast(rel to (depth + 1))
                    }
                } else {
                    val normalizedKey = if (conn.encryptBeforeUpload && rel.endsWith(".aethervault")) {
                        rel.removeSuffix(".aethervault")
                    } else {
                        rel
                    }
                    result[normalizedKey] = entry
                }
            }
        }
        return result
    }

    private suspend fun uploadScopedLocal(
        conn: CloudConnectionEntity,
        entity: IndexedFileEntity,
        relPath: String,
        e2eePass: String
    ): Boolean {
        val parsed = Uri.parse(entity.uriString)
        val tmpLocal = if (parsed.scheme == "file" || parsed.scheme == null) {
            parsed.path?.let { File(it) }
        } else {
            val tmp = File(context.cacheDir, "sync_up_${UUID.randomUUID()}_${entity.displayName}")
            val copied = runCatching {
                fileRepo.openInputStreamForUri(parsed)?.use { input ->
                    tmp.outputStream().use { out -> input.copyTo(out) }
                    true
                } ?: false
            }.getOrDefault(false)
            if (copied) tmp else {
                tmp.delete()
                null
            }
        } ?: return false

        val createdTempCopy = parsed.scheme == "content"
        return try {
            if (conn.encryptBeforeUpload && e2eePass.isNotBlank()) {
                val staged = fileRepo.stageEncryptedForCloudUpload(
                    localFile = tmpLocal,
                    displayName = entity.displayName,
                    mimeType = entity.mimeType,
                    passphrase = e2eePass
                )
                try {
                    val remotePath = if (relPath.endsWith(".aethervault")) relPath else "$relPath.aethervault"
                    remoteService.uploadFile(conn, staged, "application/octet-stream", remotePath).isSuccess
                } finally {
                    staged.delete()
                }
            } else {
                remoteService.uploadFile(conn, tmpLocal, entity.mimeType, relPath).isSuccess
            }
        } finally {
            if (createdTempCopy) tmpLocal.delete()
        }
    }

    private suspend fun downloadToLocal(
        conn: CloudConnectionEntity,
        entry: RemoteEntry,
        relPath: String,
        e2eePass: String
    ): File? {
        val cleanRel = relPath.trim('/').replace("..", "")
        val targetFile = if (cleanRel.contains('/')) {
            File(fileRepo.workspaceDir, cleanRel)
        } else {
            File(File(fileRepo.workspaceDir, "CloudDownloads"), entry.name)
        }
        targetFile.parentFile?.mkdirs()

        val tempDownload = File(context.cacheDir, "sync_dl_${UUID.randomUUID()}_${entry.name}")
        return try {
            val dl = remoteService.downloadEntry(conn, entry, tempDownload)
            if (dl.isFailure || !tempDownload.exists()) return null
            val isAef2 = tempDownload.inputStream().use { CryptoManager.inspectFormat(it) } == AetherFileFormat.AEF2_PORTABLE_PASSPHRASE
            if (isAef2 && e2eePass.isNotBlank()) {
                val decrypted = fileRepo.tryDecryptDownloadedCloudFile(tempDownload, e2eePass)
                decrypted.getOrNull()?.let { plain ->
                    if (plain.absolutePath != targetFile.absolutePath) {
                        targetFile.parentFile?.mkdirs()
                        plain.copyTo(targetFile, overwrite = true)
                        plain.delete()
                    }
                    targetFile
                }
            } else {
                tempDownload.copyTo(targetFile, overwrite = true)
                targetFile
            }
        } finally {
            tempDownload.delete()
        }
    }

    private suspend fun syncZeroKnowledgeVaultBackup(
        conn: CloudConnectionEntity,
        prefs: WorkspacePreferences,
        ledgerMap: Map<String, RemoteSyncLedgerEntity>,
        passphrase: String
    ): Pair<Int, Int> {
        val dao = database.aetherDao()
        val realVaultItems = dao.getFilesForSourceSnapshot("VAULT", "vault")
        if (realVaultItems.isEmpty()) return 0 to 0

        remoteService.ensureRemoteDirectory(conn, "VaultBackup").getOrThrow()
        val remoteBackupNames = remoteService.testAndList(conn, "VaultBackup")
            .getOrDefault(emptyList())
            .map { it.name }
            .toSet()

        val resolvedDek: SecretKey? = activeVaultDekProvider?.invoke() ?: run {
            if (!prefs.hasVaultPin && prefs.realDekKeystoreWrapped.isNotBlank()) {
                CryptoManager.unwrapDekWithMasterKey(prefs.realDekKeystoreWrapped)
                    ?.let { CryptoManager.dekToSecretKey(it) }
            } else {
                null
            }
        }

        var backedUp = 0
        var lockedSkipped = 0

        for (vaultItem in realVaultItems) {
            val ledgerKey = "VAULT:${vaultItem.uriString}"
            val existingLedger = ledgerMap[ledgerKey]
            val alias = existingLedger?.remoteAliasName?.takeIf { it.isNotBlank() }
                ?: "${UUID.randomUUID()}.aethervault"

            val needsUpload = existingLedger == null ||
                existingLedger.localModifiedAt != vaultItem.lastModified ||
                alias !in remoteBackupNames
            if (!needsUpload) continue

            val needsPinDek = !vaultItem.pendingVaultPromotion &&
                prefs.hasVaultPin &&
                resolvedDek == null
            if (needsPinDek) {
                val format = Uri.parse(vaultItem.uriString).path?.let { File(it) }
                    ?.takeIf { it.exists() }
                    ?.inputStream()
                    ?.use { CryptoManager.inspectFormat(it) }
                if (format == AetherFileFormat.AEF3_VAULT_DEK) {
                    lockedSkipped++
                    continue
                }
            }

            val tmpAef2 = File(context.cacheDir, "vbackup_up_${UUID.randomUUID()}.aethervault")
            try {
                val stagedOk = fileRepo.stageVaultEntryForPortableBackup(
                    entity = vaultItem,
                    vaultDek = resolvedDek,
                    passphrase = passphrase,
                    destFile = tmpAef2
                )
                if (!stagedOk) {
                    lockedSkipped++
                    continue
                }
                val upRes = remoteService.uploadFile(
                    connection = conn,
                    localFile = tmpAef2,
                    mimeType = "application/octet-stream",
                    targetRelativePath = "VaultBackup/$alias"
                )
                if (upRes.isSuccess) {
                    backedUp++
                    val now = System.currentTimeMillis()
                    dao.upsertSyncLedger(
                        RemoteSyncLedgerEntity(
                            connectionId = conn.id,
                            relativePath = ledgerKey,
                            remoteAliasName = alias,
                            localModifiedAt = vaultItem.lastModified,
                            remoteModifiedAt = now,
                            lastSyncedHash = vaultItem.sha256Hash,
                            lastSyncDirection = "VAULT_BACKUP",
                            lastSyncedAt = now
                        )
                    )
                    dao.insertTransferRecord(
                        TransferRecordEntity(
                            direction = "SYNC",
                            fileName = "Vault Backup ($alias)",
                            sizeBytes = tmpAef2.length(),
                            peerOrProvider = conn.displayName,
                            isEncrypted = true,
                            status = "Zero-Knowledge Vault"
                        )
                    )
                }
            } finally {
                tmpAef2.delete()
            }
        }
        return backedUp to lockedSkipped
    }

    private fun deriveRelativePath(entity: IndexedFileEntity): String {
        val parsed = Uri.parse(entity.uriString)
        if (parsed.scheme == "file" || parsed.scheme == null) {
            val f = parsed.path?.let { File(it) }
            if (f != null) {
                val wsPath = runCatching { fileRepo.workspaceDir.canonicalPath }.getOrDefault(fileRepo.workspaceDir.absolutePath)
                val fPath = runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
                if (fPath.startsWith("$wsPath/")) {
                    return fPath.removePrefix("$wsPath/").replace('\\', '/')
                }
            }
        }
        return entity.displayName
    }

    private fun computeEntityHash(entity: IndexedFileEntity): String {
        if (entity.sha256Hash.isNotBlank()) return entity.sha256Hash
        return runCatching {
            fileRepo.openInputStreamForUri(Uri.parse(entity.uriString))?.use {
                CryptoManager.sha256Hex(it)
            }.orEmpty()
        }.getOrDefault("")
    }

    companion object {
        /**
         * Pure decision engine implementing hash-first comparison and second-normalized `±2,000 ms`
         * clock-skew tolerance so SFTP/WebDAV truncation to whole seconds never triggers false conflicts.
         */
        fun decideSyncAction(
            direction: SyncDirection,
            policy: SyncConflictPolicy,
            localExists: Boolean,
            localHash: String?,
            localMtimeMs: Long,
            remoteExists: Boolean,
            remoteSize: Long?,
            remoteMtimeMs: Long,
            ledger: RemoteSyncLedgerEntity?,
            clockToleranceMs: Long = 2_000L
        ): SyncAction {
            if (!localExists && !remoteExists) return SyncAction.NO_OP

            if (localExists && !remoteExists) {
                if (direction == SyncDirection.DOWNLOAD_ONLY) return SyncAction.NO_OP
                if (ledger != null && direction == SyncDirection.TWO_WAY) {
                    val localUnchanged = !localHash.isNullOrBlank() && localHash == ledger.lastSyncedHash
                    if (localUnchanged) return SyncAction.NO_OP
                    return SyncAction.UPLOAD_LOCAL
                }
                return SyncAction.UPLOAD_NEW
            }

            if (!localExists && remoteExists) {
                if (direction == SyncDirection.UPLOAD_ONLY) return SyncAction.NO_OP
                if (ledger != null && direction == SyncDirection.TWO_WAY) {
                    val tolSec = (clockToleranceMs / 1000L).coerceAtLeast(0L)
                    val remoteSec = remoteMtimeMs / 1000L
                    val ledgerRemoteSec = ledger.remoteModifiedAt / 1000L
                    val remoteChanged = abs(remoteSec - ledgerRemoteSec) > tolSec
                    return if (remoteChanged) SyncAction.DOWNLOAD_REMOTE else SyncAction.NO_OP
                }
                return SyncAction.DOWNLOAD_NEW
            }

            // Both local and remote exist
            val tolSec = (clockToleranceMs / 1000L).coerceAtLeast(0L)
            val localSec = localMtimeMs / 1000L
            val remoteSec = remoteMtimeMs / 1000L

            if (direction == SyncDirection.UPLOAD_ONLY) {
                val localChanged = ledger == null ||
                    (!localHash.isNullOrBlank() && localHash != ledger.lastSyncedHash) ||
                    abs(localSec - (ledger.localModifiedAt / 1000L)) > tolSec
                return if (localChanged) SyncAction.UPLOAD_LOCAL else SyncAction.NO_OP
            }

            if (direction == SyncDirection.DOWNLOAD_ONLY) {
                val remoteChanged = ledger == null ||
                    abs(remoteSec - (ledger.remoteModifiedAt / 1000L)) > tolSec
                return if (remoteChanged) SyncAction.DOWNLOAD_REMOTE else SyncAction.NO_OP
            }

            // TWO_WAY
            if (ledger != null) {
                val localChanged = if (!localHash.isNullOrBlank() && ledger.lastSyncedHash.isNotBlank()) {
                    localHash != ledger.lastSyncedHash
                } else {
                    abs(localSec - (ledger.localModifiedAt / 1000L)) > tolSec
                }
                val remoteChanged = abs(remoteSec - (ledger.remoteModifiedAt / 1000L)) > tolSec

                if (!localChanged && !remoteChanged) return SyncAction.NO_OP
                if (localChanged && !remoteChanged) return SyncAction.UPLOAD_LOCAL
                if (!localChanged && remoteChanged) return SyncAction.DOWNLOAD_REMOTE
            }

            // Both changed or no baseline ledger -> apply conflict policy
            return when (policy) {
                SyncConflictPolicy.PREFER_LOCAL -> SyncAction.UPLOAD_LOCAL
                SyncConflictPolicy.PREFER_REMOTE -> SyncAction.DOWNLOAD_REMOTE
                SyncConflictPolicy.SKIP -> SyncAction.SKIP_CONFLICT
                SyncConflictPolicy.KEEP_NEWER -> {
                    val diffSec = localSec - remoteSec
                    when {
                        diffSec > tolSec -> SyncAction.UPLOAD_LOCAL
                        -diffSec > tolSec -> SyncAction.DOWNLOAD_REMOTE
                        else -> SyncAction.SKIP_CONFLICT
                    }
                }
            }
        }
    }
}
