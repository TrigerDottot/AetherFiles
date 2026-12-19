package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AetherDatabase
import com.example.data.db.IndexedFileEntity
import com.example.data.prefs.FolderScopeResolver
import com.example.data.prefs.FolderTargetKind
import com.example.data.prefs.ProtocolFolderTarget
import com.example.data.prefs.ProtocolScopeMode
import com.example.data.prefs.WorkspacePreferences
import com.example.data.repo.FileRepository
import com.example.network.DlnaContentBuilder
import com.example.network.LanQrPayload
import com.example.network.LanSendItem
import com.example.network.LanTransferManager
import com.example.network.RemoteStorageService
import com.example.security.CryptoManager
import com.example.ui.components.formatBytes
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.system.measureNanoTime

/**
 * Repeatable performance benchmark and regression/debug suite covering the hottest paths in
 * AetherFiles: per-protocol folder scoping, DLNA SOAP/XML parsing & escaping, SHA-256 & hex
 * formatting, AEF2 chunked streaming cipher reuse, scroll-time byte formatting, WebDAV HTTP
 * date parsing, Room SQL duplicate/fragmentation queries, and loopback E2EE V3 LAN throughput.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class PerformanceBenchmarkAndDebugTest {

    private fun buildBenchmarkFiles(rootDir: File, count: Int, dirCount: Int = 8): List<IndexedFileEntity> {
        val dirs = (0 until dirCount).map { idx -> File(rootDir, "folder_$idx").apply { mkdirs() } }
        return (0 until count).map { idx ->
            val dir = dirs[idx % dirCount]
            val f = File(dir, "media_item_$idx.mp4")
            IndexedFileEntity(
                uriString = Uri.fromFile(f).toString(),
                displayName = f.name,
                parentPath = "folder_${idx % dirCount}",
                sourceType = "LOCAL_WORKSPACE",
                sourceId = "internal",
                mimeType = when (idx % 3) {
                    0 -> "video/mp4"
                    1 -> "audio/mpeg"
                    else -> "image/jpeg"
                },
                category = when (idx % 3) {
                    0 -> "VIDEO"
                    1 -> "AUDIO"
                    else -> "IMAGES"
                },
                sizeBytes = (idx % 40 + 1) * 4096L,
                lastModified = 1_700_000_000_000L + idx * 1000L,
                lastAccessedAt = 1_700_000_000_000L + idx * 1000L,
                sha256Hash = "",
                isEncrypted = false,
                isStarred = idx % 5 == 0,
                isHiddenOrTemp = false
            )
        }
    }

    @Test
    fun benchmarkAndVerifyFolderScopeResolver() {
        val tempRoot = File(System.getProperty("java.io.tmpdir"), "aether_scope_bench_${System.nanoTime()}").apply { mkdirs() }
        try {
            val files = buildBenchmarkFiles(tempRoot, count = 1_200, dirCount = 10)
            val targets = (0 until 8).map { idx ->
                val dir = File(tempRoot, "folder_$idx")
                ProtocolFolderTarget(
                    id = "t_$idx",
                    kind = FolderTargetKind.WORKSPACE_DIR,
                    pathOrUri = dir.absolutePath,
                    label = "Folder $idx"
                )
            }

            // Correctness / prefix boundary debug check: /folder_1 MUST NOT match /folder_10
            val dir1 = File(tempRoot, "folder_1").apply { mkdirs() }
            val dir10 = File(tempRoot, "folder_10").apply { mkdirs() }
            val f1 = IndexedFileEntity(
                uriString = Uri.fromFile(File(dir1, "ok.txt")).toString(),
                displayName = "ok.txt", parentPath = "folder_1", sourceType = "LOCAL_WORKSPACE",
                sourceId = "internal", mimeType = "text/plain", category = "DOCUMENTS",
                sizeBytes = 10, lastModified = 1, lastAccessedAt = 1, sha256Hash = "",
                isEncrypted = false, isStarred = false, isHiddenOrTemp = false
            )
            val f10 = f1.copy(uriString = Uri.fromFile(File(dir10, "wrong.txt")).toString(), displayName = "wrong.txt", parentPath = "folder_10")
            val boundary = FolderScopeResolver.filterByScope(
                candidates = listOf(f1, f10),
                mode = ProtocolScopeMode.SINGLE_FOLDER,
                targets = listOf(ProtocolFolderTarget("b1", FolderTargetKind.WORKSPACE_DIR, dir1.absolutePath, "F1"))
            )
            assertEquals(1, boundary.size)
            assertEquals("ok.txt", boundary.single().displayName)

            // Warmup
            repeat(2) {
                FolderScopeResolver.filterByScope(files, ProtocolScopeMode.SELECTED_FOLDERS, targets)
            }
            val elapsedNs = measureNanoTime {
                repeat(10) {
                    val out = FolderScopeResolver.filterByScope(files, ProtocolScopeMode.SELECTED_FOLDERS, targets)
                    assertEquals(960, out.size)
                }
            }
            println("[PERF] FolderScopeResolver 10x(1200 files x 8 targets): ${elapsedNs / 1_000_000.0} ms")
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun benchmarkAndVerifyDlnaSoapAndEscaping() {
        val tempRoot = File(System.getProperty("java.io.tmpdir"), "aether_dlna_bench_${System.nanoTime()}").apply { mkdirs() }
        try {
            val files = buildBenchmarkFiles(tempRoot, count = 300, dirCount = 6)
            val targets = (0 until 6).map { idx ->
                ProtocolFolderTarget(
                    id = "d_$idx",
                    kind = FolderTargetKind.WORKSPACE_DIR,
                    pathOrUri = File(tempRoot, "folder_$idx").absolutePath,
                    label = "Media $idx"
                )
            }
            val prefs = WorkspacePreferences(
                dlnaScopeMode = ProtocolScopeMode.SELECTED_FOLDERS,
                dlnaSelectedFolders = targets,
                dlnaAllowVideo = true,
                dlnaAllowAudio = true,
                dlnaAllowImages = true
            )

            // Verify escaping accuracy
            assertEquals("plain_title.mp4", DlnaContentBuilder.escapeXml("plain_title.mp4"))
            assertEquals("&lt;a &amp; &quot;b&quot; &apos;c&apos;&gt;", DlnaContentBuilder.escapeXml("<a & \"b\" 'c'>"))

            // Verify XML tag extraction across namespaced, attributed, and mixed-case tags
            val soapBody = """
                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">
                  <s:Body>
                    <u:Browse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1">
                      <ObjectID type="xsd:string">0</ObjectID>
                      <browseflag>BrowseDirectChildren</browseflag>
                      <StartingIndex>0</StartingIndex>
                      <RequestedCount>50</RequestedCount>
                    </u:Browse>
                  </s:Body>
                </s:Envelope>
            """.trimIndent()
            assertEquals("0", DlnaContentBuilder.extractXmlTagValue(soapBody, "ObjectID"))
            assertEquals("BrowseDirectChildren", DlnaContentBuilder.extractXmlTagValue(soapBody, "BrowseFlag"))
            assertEquals("50", DlnaContentBuilder.extractXmlTagValue(soapBody, "RequestedCount"))

            val snapshot = DlnaContentBuilder.buildCatalogSnapshot(
                allVisibleFiles = files,
                prefs = prefs,
                customFolderMembers = emptyMap(),
                fileExistsCheck = { true }
            )
            assertEquals(6, snapshot.rootContainers.size)
            val firstCid = snapshot.rootContainers.first().id
            assertEquals(firstCid, FolderScopeResolver.deterministicDlnaContainerId(targets.first()))

            // Warmup
            repeat(50) {
                DlnaContentBuilder.buildContentDirectorySoapResponse("Browse", soapBody, snapshot, "http://127.0.0.1:8200")
            }
            val soapNs = measureNanoTime {
                repeat(1_000) {
                    val xml = DlnaContentBuilder.buildContentDirectorySoapResponse("Browse", soapBody, snapshot, "http://127.0.0.1:8200")
                    assertTrue(xml.contains("<NumberReturned>6</NumberReturned>"))
                }
            }
            val catalogNs = measureNanoTime {
                repeat(50) {
                    val s = DlnaContentBuilder.buildCatalogSnapshot(files, prefs, emptyMap()) { true }
                    assertEquals(300, s.allItems.size)
                }
            }
            val escapeNs = measureNanoTime {
                repeat(20_000) {
                    DlnaContentBuilder.escapeXml("Vacation_2026_Clip_001.mp4")
                }
            }
            println("[PERF] DLNA SOAP 1000x Browse: ${soapNs / 1_000_000.0} ms")
            println("[PERF] DLNA Catalog 50x(300 files x 6 folders): ${catalogNs / 1_000_000.0} ms")
            println("[PERF] DLNA escapeXml 20000x plain: ${escapeNs / 1_000_000.0} ms")
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun benchmarkAndVerifyFormatBytes() {
        assertEquals("0 B", formatBytes(0L))
        assertEquals("1 B", formatBytes(1L))
        assertEquals("999 B", formatBytes(999L))
        assertEquals("1.0 KB", formatBytes(1_000L))
        assertEquals("1.5 KB", formatBytes(1_500L))
        assertEquals("1.0 MB", formatBytes(1_000_000L))
        assertEquals("2.5 GB", formatBytes(2_500_000_000L))
        assertEquals("3.2 TB", formatBytes(3_200_000_000_000L))
        assertEquals("999.9 KB", formatBytes(999_940L))

        val samples = longArrayOf(0L, 512L, 1_024L, 15_432L, 2_450_111L, 845_000_000L, 4_200_000_000L, 1_800_000_000_000L)
        repeat(1_000) { i -> formatBytes(samples[i and 7]) }
        val elapsedNs = measureNanoTime {
            var totalLen = 0
            repeat(50_000) { i ->
                totalLen += formatBytes(samples[i and 7]).length
            }
            assertTrue(totalLen > 0)
        }
        println("[PERF] formatBytes 50000x: ${elapsedNs / 1_000_000.0} ms")
    }

    @Test
    fun benchmarkAndVerifyCryptoHashingAndAef2Streaming() {
        val payload = ByteArray(16 * 1024 * 1024) { idx -> (idx * 31 + 7).toByte() }
        // Warmup
        CryptoManager.sha256Hex(ByteArrayInputStream(ByteArray(1024)))
        val hashNs = measureNanoTime {
            val hex = CryptoManager.sha256Hex(ByteArrayInputStream(payload))
            assertEquals(64, hex.length)
            assertTrue(hex.all { it in '0'..'9' || it in 'a'..'f' })
        }
        println("[PERF] CryptoManager.sha256Hex 16MB: ${hashNs / 1_000_000.0} ms")

        val saltHex = CryptoManager.generateSaltHex()
        assertEquals(32, saltHex.length)
        val fp = CryptoManager.computePublicKeyFingerprint(byteArrayOf(1, 2, 3, 4, 5, 6))
        assertEquals(17, fp.length) // XX:XX:XX:XX:XX:XX

        // Portable AEF2 encrypt/decrypt round-trip (verifies Cipher reuse safety & integrity)
        val streamPlain = ByteArray(512 * 1024) { idx -> (idx % 251).toByte() }
        val tmpEncFile = File(System.getProperty("java.io.tmpdir"), "aether_aef2_${System.nanoTime()}.aethervault")
        CryptoManager.encryptPortableToFile(
            input = ByteArrayInputStream(streamPlain),
            destFile = tmpEncFile,
            passphrase = "perf-test-password".toCharArray(),
            originalName = "bench.bin",
            mimeType = "application/octet-stream",
            originalSizeBytes = streamPlain.size.toLong()
        )
        val encBytes = tmpEncFile.readBytes()
        tmpEncFile.delete()
        val decOut = ByteArrayOutputStream()
        val decNs = measureNanoTime {
            val meta = CryptoManager.decryptPortableStream(
                input = ByteArrayInputStream(encBytes),
                passphrase = "perf-test-password".toCharArray(),
                outputProvider = { decOut }
            )
            assertEquals("bench.bin", meta.displayName)
        }
        assertArrayEquals(streamPlain, decOut.toByteArray())
        println("[PERF] CryptoManager AEF2 decrypt 512KB: ${decNs / 1_000_000.0} ms")

        // Verify SAS 4-digit zero-padding & deterministic output
        val secret = ByteArray(32) { it.toByte() }
        val transcript = "transcript_v3".toByteArray()
        val sas = CryptoManager.computeSasMatchCode4(secret, transcript)
        assertEquals(4, sas.length)
        assertTrue(sas.all { it.isDigit() })
        assertEquals(sas, CryptoManager.computeSasMatchCode4(secret, transcript))
    }

    @Test
    fun benchmarkAndVerifyHttpDateParsing() {
        val method = RemoteStorageService::class.java.getDeclaredMethod("parseHttpDate", String::class.java)
        method.isAccessible = true
        val service = RemoteStorageService()
        val dates = arrayOf(
            "Wed, 21 Oct 2015 07:28:00 GMT",
            "Thu, 01 Dec 2026 12:30:45 +0000",
            "2026-12-19T02:20:51Z"
        )
        // Debug accuracy checks
        dates.forEach { raw ->
            val parsed = method.invoke(service, raw) as Long
            assertTrue("Expected positive epoch for $raw", parsed > 1_000_000_000_000L)
        }
        assertEquals(0L, method.invoke(service, ""))
        assertEquals(0L, method.invoke(service, "not-a-date"))

        val elapsedNs = measureNanoTime {
            repeat(2_000) { i ->
                val ts = method.invoke(service, dates[i % dates.size]) as Long
                assertTrue(ts > 0L)
            }
        }
        println("[PERF] RemoteStorageService.parseHttpDate 2000x: ${elapsedNs / 1_000_000.0} ms")
    }

    @Test
    fun benchmarkAndVerifyRoomFragmentationAndDuplicates() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AetherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.aetherDao()
            val repo = FileRepository(context, dao)

            // Seed 500 visible files with 20 intentional same-size duplicates
            val dupDir = File(repo.workspaceDir, "dups").apply { mkdirs() }
            val duplicatePayload = "identical_duplicate_content_block_0123456789".repeat(20)
            val rows = (0 until 500).map { idx ->
                val isDup = idx < 20
                val file = if (isDup) {
                    File(dupDir, "dup_$idx.txt").apply { writeText(duplicatePayload) }
                } else {
                    File(repo.workspaceDir, "unique_$idx.bin")
                }
                IndexedFileEntity(
                    uriString = Uri.fromFile(file).toString(),
                    displayName = file.name,
                    parentPath = if (isDup) "dups" else "a/b/c/folder_${idx % 5}",
                    sourceType = "LOCAL_WORKSPACE",
                    sourceId = "internal",
                    mimeType = if (isDup) "text/plain" else "application/octet-stream",
                    category = if (isDup) "DOCUMENTS" else "OTHER",
                    sizeBytes = if (isDup) duplicatePayload.length.toLong() else (idx + 1000L) * 100L,
                    lastModified = 10_000L + idx,
                    lastAccessedAt = 10_000L + idx,
                    sha256Hash = "",
                    isEncrypted = false,
                    isStarred = false,
                    isHiddenOrTemp = false
                )
            }
            dao.upsertFiles(rows)

            // Verify fragmentation accuracy (including maxDirectoryDepth = 4 from "a/b/c/folder_X")
            val fragNs = measureNanoTime {
                repeat(10) {
                    val m = repo.computeFragmentationMetrics()
                    assertEquals(500, m.totalIndexedCount)
                    assertEquals(4, m.maxDirectoryDepth)
                }
            }
            println("[PERF] computeFragmentationMetrics 10x(500 rows): ${fragNs / 1_000_000.0} ms")

            // Optimized SQL duplicate candidate lookup (filters duplicate sizes in SQLite)
            val dupNs = measureNanoTime {
                repeat(10) {
                    val dupCandidates = dao.getPendingDuplicateCandidates(
                        maxBytes = 32L * 1024L * 1024L,
                        limit = 250
                    )
                    assertEquals(20, dupCandidates.size)
                    assertTrue(dupCandidates.all { it.sizeBytes == duplicatePayload.length.toLong() })
                }
            }
            println("[PERF] duplicateCandidateLookup 10x(500 rows): ${dupNs / 1_000_000.0} ms")
        } finally {
            db.close()
        }
    }

    @Test
    fun benchmarkLoopbackEncryptedLanV3Transfer() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AetherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val tempRoot = File(context.cacheDir, "lan_perf_${System.nanoTime()}").apply { mkdirs() }
        val senderDir = File(tempRoot, "sender").apply { mkdirs() }
        val receiverInbox = File(tempRoot, "receiver_inbox").apply { mkdirs() }
        val sender = LanTransferManager(context, db.aetherDao(), senderDir)
        val receiver = LanTransferManager(context, db.aetherDao(), receiverInbox)

        try {
            val payload = ByteArray(2 * 1024 * 1024) { idx -> ((idx * 17) xor 0x5A).toByte() }
            val sourceFile = File(senderDir, "perf_payload_2mb.bin").apply { writeBytes(payload) }

            receiver.startLanNode()
            var waitCount = 0
            while (receiver.state.value.listenPort <= 0 && waitCount < 40) {
                delay(25)
                waitCount++
            }
            val parsedQr: LanQrPayload = LanTransferManager.parseQrPairingUri(receiver.state.value.qrPairingUri)!!
            val connectQr = parsedQr.copy(host = "127.0.0.1")

            var transferOk = false
            val elapsedNs = measureNanoTime {
                val res = sender.sendEncryptedBatchViaQr(
                    qrPayload = connectQr,
                    items = listOf(LanSendItem(sourceFile, sourceFile.name))
                )
                assertTrue("LAN V3 transfer failed: ${res.exceptionOrNull()?.message}", res.isSuccess)
                transferOk = res.isSuccess
            }
            assertTrue(transferOk)
            val ms = elapsedNs / 1_000_000.0
            val mbPs = (payload.size / (1024.0 * 1024.0)) / (ms / 1000.0)
            println("[PERF] LAN E2EE V3 loopback 2MB: ${"%.2f".format(ms)} ms (${"%.2f".format(mbPs)} MB/s)")

            var receivedFile: File? = null
            repeat(30) {
                receivedFile = receiverInbox.listFiles()?.firstOrNull { it.isFile && it.name.contains("perf_payload_2mb.bin") }
                if (receivedFile != null) return@repeat
                delay(40)
            }
            assertNotNull("Received file must exist", receivedFile)
            assertArrayEquals(payload, receivedFile!!.readBytes())
        } finally {
            sender.stopLanNode()
            receiver.stopLanNode()
            db.close()
            tempRoot.deleteRecursively()
        }
    }
}
