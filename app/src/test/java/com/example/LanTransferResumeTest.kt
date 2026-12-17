package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AetherDatabase
import com.example.data.db.LanResumeCheckpointEntity
import com.example.network.LanQrPayload
import com.example.network.LanSendItem
import com.example.network.LanTransferManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.SecureRandom

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class LanTransferResumeTest {

    @Test
    fun resumesV3TransferFromVerifiedCheckpointAndClearsCheckpoint() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AetherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val tempRoot = File(context.cacheDir, "lan_resume_test_${System.nanoTime()}").apply { mkdirs() }
        val receiverInbox = File(tempRoot, "receiver_inbox").apply { mkdirs() }
        val senderDir = File(tempRoot, "sender").apply { mkdirs() }

        val receiver = LanTransferManager(context, db.aetherDao(), receiverInbox)
        val sender = LanTransferManager(context, db.aetherDao(), File(tempRoot, "sender_inbox"))

        try {
            receiver.startLanNode(preferredPort = 0)
            var port = 0
            repeat(40) {
                port = receiver.state.value.listenPort
                if (port > 0 && receiver.state.value.qrPairingUri.isNotBlank()) return@repeat
                delay(50)
            }
            assertTrue("Receiver should start listening on ephemeral port", port > 0)

            val payloadBytes = ByteArray(400 * 1024).also { SecureRandom().nextBytes(it) }
            val sourceFile = File(senderDir, "large_archive.bin").apply { writeBytes(payloadBytes) }

            // Seed partial temp file (first 160 KB) + checkpoint matching sender's stable fingerprint
            val transferId = LanTransferManager.computeTransferId(
                peerFingerprint = sender.stableDeviceFingerprint,
                safeName = sourceFile.name,
                expectedTotalBytes = payloadBytes.size.toLong()
            )
            val resumeOffset = 160 * 1024L
            val partialDir = File(receiverInbox, ".lan_partial").apply { mkdirs() }
            val partialFile = File(partialDir, ".lan_partial_${transferId}.tmp")
            partialFile.writeBytes(payloadBytes.copyOfRange(0, resumeOffset.toInt()))

            db.aetherDao().upsertLanCheckpoint(
                LanResumeCheckpointEntity(
                    transferId = transferId,
                    peerFingerprint = sender.stableDeviceFingerprint,
                    fileName = sourceFile.name,
                    expectedTotalBytes = payloadBytes.size.toLong(),
                    verifiedOffsetBytes = resumeOffset,
                    partialFilePath = partialFile.absolutePath,
                    updatedAt = System.currentTimeMillis()
                )
            )

            val parsedQr: LanQrPayload = LanTransferManager.parseQrPairingUri(receiver.state.value.qrPairingUri)!!
            val connectQr = parsedQr.copy(host = "127.0.0.1")

            val result = sender.sendEncryptedBatchViaQr(
                qrPayload = connectQr,
                items = listOf(LanSendItem(sourceFile, sourceFile.name))
            )
            assertTrue("V3 resumed transfer failed: ${result.exceptionOrNull()?.message}", result.isSuccess)

            // Wait briefly for receiver cleanup & DB commit
            var receivedFile: File? = null
            repeat(30) {
                receivedFile = receiverInbox.listFiles()?.firstOrNull { it.isFile && it.name.contains("large_archive.bin") }
                if (receivedFile != null && db.aetherDao().getLanCheckpoint(transferId) == null) return@repeat
                delay(50)
            }
            assertTrue("Received file must exist in inbox", receivedFile != null && receivedFile!!.exists())
            assertArrayEquals("Resumed file bytes must match source exactly", payloadBytes, receivedFile!!.readBytes())
            assertNull("Resume checkpoint must be deleted after SHA-256 verification", db.aetherDao().getLanCheckpoint(transferId))
        } finally {
            sender.stopLanNode()
            receiver.stopLanNode()
            db.close()
            tempRoot.deleteRecursively()
        }
    }
}
