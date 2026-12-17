package com.example

import com.example.data.db.RemoteSyncLedgerEntity
import com.example.data.prefs.SyncConflictPolicy
import com.example.data.prefs.SyncDirection
import com.example.sync.SyncAction
import com.example.sync.TwoWaySyncEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class TwoWaySyncEngineTest {

    private fun ledger(
        localMs: Long = 10_000L,
        remoteMs: Long = 10_000L,
        hash: String = "hash_v1"
    ) = RemoteSyncLedgerEntity(
        connectionId = 1L,
        relativePath = "Docs/notes.txt",
        remoteAliasName = "Docs/notes.txt",
        localModifiedAt = localMs,
        remoteModifiedAt = remoteMs,
        lastSyncedHash = hash,
        lastSyncDirection = "UPLOAD"
    )

    @Test
    fun keepsNoOpWhenUnchangedWithinClockSkewWindow() {
        val action = TwoWaySyncEngine.decideSyncAction(
            direction = SyncDirection.TWO_WAY,
            policy = SyncConflictPolicy.KEEP_NEWER,
            localExists = true,
            localHash = "hash_v1",
            localMtimeMs = 11_500L,
            remoteExists = true,
            remoteSize = 100L,
            remoteMtimeMs = 10_000L,
            ledger = ledger(localMs = 10_000L, remoteMs = 10_000L, hash = "hash_v1")
        )
        assertEquals(SyncAction.NO_OP, action)
    }

    @Test
    fun detectsOneSidedLocalOrRemoteUpdate() {
        val localUpdated = TwoWaySyncEngine.decideSyncAction(
            direction = SyncDirection.TWO_WAY,
            policy = SyncConflictPolicy.KEEP_NEWER,
            localExists = true,
            localHash = "hash_v2",
            localMtimeMs = 20_000L,
            remoteExists = true,
            remoteSize = 100L,
            remoteMtimeMs = 10_000L,
            ledger = ledger()
        )
        assertEquals(SyncAction.UPLOAD_LOCAL, localUpdated)

        val remoteUpdated = TwoWaySyncEngine.decideSyncAction(
            direction = SyncDirection.TWO_WAY,
            policy = SyncConflictPolicy.KEEP_NEWER,
            localExists = true,
            localHash = "hash_v1",
            localMtimeMs = 10_000L,
            remoteExists = true,
            remoteSize = 120L,
            remoteMtimeMs = 25_000L,
            ledger = ledger()
        )
        assertEquals(SyncAction.DOWNLOAD_REMOTE, remoteUpdated)
    }

    @Test
    fun resolvesConflictsAccordingToConfiguredPolicies() {
        // Both modified within ±2s tolerance -> KEEP_NEWER treats as tie -> SKIP_CONFLICT
        val tieSkip = TwoWaySyncEngine.decideSyncAction(
            direction = SyncDirection.TWO_WAY,
            policy = SyncConflictPolicy.KEEP_NEWER,
            localExists = true,
            localHash = "hash_v2_local",
            localMtimeMs = 31_000L,
            remoteExists = true,
            remoteSize = 150L,
            remoteMtimeMs = 30_000L,
            ledger = ledger()
        )
        assertEquals(SyncAction.SKIP_CONFLICT, tieSkip)

        // Remote clearly newer (>2s) -> DOWNLOAD_REMOTE
        val remoteWins = TwoWaySyncEngine.decideSyncAction(
            direction = SyncDirection.TWO_WAY,
            policy = SyncConflictPolicy.KEEP_NEWER,
            localExists = true,
            localHash = "hash_v2_local",
            localMtimeMs = 30_000L,
            remoteExists = true,
            remoteSize = 150L,
            remoteMtimeMs = 40_000L,
            ledger = ledger()
        )
        assertEquals(SyncAction.DOWNLOAD_REMOTE, remoteWins)

        val preferLocal = TwoWaySyncEngine.decideSyncAction(
            direction = SyncDirection.TWO_WAY,
            policy = SyncConflictPolicy.PREFER_LOCAL,
            localExists = true,
            localHash = "hash_v2_local",
            localMtimeMs = 30_000L,
            remoteExists = true,
            remoteSize = 150L,
            remoteMtimeMs = 40_000L,
            ledger = ledger()
        )
        assertEquals(SyncAction.UPLOAD_LOCAL, preferLocal)

        val preferRemote = TwoWaySyncEngine.decideSyncAction(
            direction = SyncDirection.TWO_WAY,
            policy = SyncConflictPolicy.PREFER_REMOTE,
            localExists = true,
            localHash = "hash_v2_local",
            localMtimeMs = 50_000L,
            remoteExists = true,
            remoteSize = 150L,
            remoteMtimeMs = 40_000L,
            ledger = ledger()
        )
        assertEquals(SyncAction.DOWNLOAD_REMOTE, preferRemote)

        val skipPolicy = TwoWaySyncEngine.decideSyncAction(
            direction = SyncDirection.TWO_WAY,
            policy = SyncConflictPolicy.SKIP,
            localExists = true,
            localHash = "hash_v2_local",
            localMtimeMs = 50_000L,
            remoteExists = true,
            remoteSize = 150L,
            remoteMtimeMs = 40_000L,
            ledger = ledger()
        )
        assertEquals(SyncAction.SKIP_CONFLICT, skipPolicy)
    }

    @Test
    fun respectsUploadOnlyAndDownloadOnlyDirections() {
        val uploadOnlyIgnoresRemoteNew = TwoWaySyncEngine.decideSyncAction(
            direction = SyncDirection.UPLOAD_ONLY,
            policy = SyncConflictPolicy.PREFER_REMOTE,
            localExists = false,
            localHash = null,
            localMtimeMs = 0L,
            remoteExists = true,
            remoteSize = 512L,
            remoteMtimeMs = 20_000L,
            ledger = null
        )
        assertEquals(SyncAction.NO_OP, uploadOnlyIgnoresRemoteNew)

        val downloadOnlyIgnoresLocalNew = TwoWaySyncEngine.decideSyncAction(
            direction = SyncDirection.DOWNLOAD_ONLY,
            policy = SyncConflictPolicy.PREFER_LOCAL,
            localExists = true,
            localHash = "abc",
            localMtimeMs = 20_000L,
            remoteExists = false,
            remoteSize = null,
            remoteMtimeMs = 0L,
            ledger = null
        )
        assertEquals(SyncAction.NO_OP, downloadOnlyIgnoresLocalNew)
    }
}
