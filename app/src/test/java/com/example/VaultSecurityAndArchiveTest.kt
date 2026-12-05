package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.archive.ArchiveManager
import com.example.security.AetherFileFormat
import com.example.security.CryptoManager
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class VaultSecurityAndArchiveTest {

    @Test
    fun aef2PortableRoundTripAndWrongPasswordRejectsBeforeOutput() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "aether_test_aef2_${System.nanoTime()}").apply { mkdirs() }
        try {
            val container = File(tempDir, "secret.pdf.aethervault")
            val payload = "Confidential contract bytes 0123456789".repeat(200).toByteArray()
            val correctPass = "aether-keyword-99".toCharArray()

            val plainWritten = ByteArrayInputStream(payload).use { input ->
                CryptoManager.encryptPortableToFile(
                    input = input,
                    destFile = container,
                    passphrase = correctPass.clone(),
                    originalName = "contract.pdf",
                    mimeType = "application/pdf",
                    originalSizeBytes = payload.size.toLong()
                )
            }
            assertEquals(payload.size.toLong(), plainWritten)

            val detected = container.inputStream().use { CryptoManager.inspectFormat(it) }
            assertEquals(AetherFileFormat.AEF2_PORTABLE_PASSPHRASE, detected)

            // Wrong password must fail before invoking outputProvider
            var outputInvokedOnWrongPass = false
            val wrongRes = runCatching {
                container.inputStream().use { input ->
                    CryptoManager.decryptPortableStream(input, "wrong-pass".toCharArray()) {
                        outputInvokedOnWrongPass = true
                        ByteArrayOutputStream()
                    }
                }
            }
            assertTrue(wrongRes.isFailure)
            assertFalse("Output stream must not open on wrong password", outputInvokedOnWrongPass)

            // Correct password succeeds and preserves metadata + bytes
            val decodedOut = ByteArrayOutputStream()
            val meta = container.inputStream().use { input ->
                CryptoManager.decryptPortableStream(input, correctPass.clone()) { m ->
                    assertEquals("contract.pdf", m.displayName)
                    assertEquals("application/pdf", m.mimeType)
                    decodedOut
                }
            }
            assertEquals(payload.size.toLong(), meta.originalSizeBytes)
            assertArrayEquals(payload, decodedOut.toByteArray())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun pinWrappedDekAndAef3ChunkRoundTrip() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "aether_test_aef3_${System.nanoTime()}").apply { mkdirs() }
        try {
            val rawDek = CryptoManager.generateRandomDekBytes()
            val salt = CryptoManager.generateSaltHex()
            val wrapped = CryptoManager.wrapDekWithPassphrase(rawDek, "4829", salt)

            assertNull(CryptoManager.unwrapDekWithPassphrase(wrapped, "0000", salt))
            val unwrapped = CryptoManager.unwrapDekWithPassphrase(wrapped, "4829", salt)
            assertNotNull(unwrapped)
            assertArrayEquals(rawDek, unwrapped)

            val key = CryptoManager.dekToSecretKey(unwrapped!!)
            val encFile = File(tempDir, "note.aethervault")
            val secretBytes = "Top secret vault payload".toByteArray()
            ByteArrayInputStream(secretBytes).use { input ->
                CryptoManager.encryptStreamToFile(input, encFile, vaultDek = key)
            }
            assertEquals(
                AetherFileFormat.AEF3_VAULT_DEK,
                encFile.inputStream().use { CryptoManager.inspectFormat(it) }
            )

            // Decrypt without DEK must fail
            val noKeyFail = runCatching {
                encFile.inputStream().use { _ ->
                    CryptoManager.decryptFileToStream(encFile, ByteArrayOutputStream(), vaultDek = null)
                }
            }
            assertTrue(noKeyFail.isFailure)

            // Decrypt with unwrapped DEK succeeds
            val out = ByteArrayOutputStream()
            CryptoManager.decryptFileToStream(encFile, out, vaultDek = key)
            assertArrayEquals(secretBytes, out.toByteArray())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun aesZipRoundTripAndZipSlipBlocked() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(System.getProperty("java.io.tmpdir"), "aether_test_zip_${System.nanoTime()}").apply { mkdirs() }
        try {
            val plainSrc = File(tempDir, "hello.txt").apply { writeText("Encrypted archive body!") }
            val lockedZip = File(tempDir, "bundle_locked.zip")

            val createRes = ArchiveManager.createEncryptedAesZip(
                sourceFiles = listOf(plainSrc to "hello.txt"),
                destZip = lockedZip,
                password = "zip-secret".toCharArray()
            )
            assertTrue(createRes.isSuccess)
            val lockedUri = Uri.fromFile(lockedZip)
            assertTrue(ArchiveManager.isZipEncrypted(context, lockedUri))

            val extractOkDir = File(tempDir, "out_ok")
            val badPassRes = ArchiveManager.decryptAesZipToDir(
                context = context,
                uri = lockedUri,
                password = "bad-password".toCharArray(),
                targetDir = extractOkDir
            )
            assertTrue(badPassRes.isFailure)

            val goodPassRes = ArchiveManager.decryptAesZipToDir(
                context = context,
                uri = lockedUri,
                password = "zip-secret".toCharArray(),
                targetDir = extractOkDir
            )
            assertTrue(goodPassRes.isSuccess)
            val extractedFiles = goodPassRes.getOrThrow()
            assertEquals(1, extractedFiles.size)
            assertEquals("Encrypted archive body!", extractedFiles.first().readText())

            // Verify Zip Slip path-traversal check rejects ../escape.txt inside encrypted zip
            val traversalZip = File(tempDir, "slip.zip")
            ZipOutputStream(traversalZip.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("../../evil.txt"))
                zos.write("malicious".toByteArray())
                zos.closeEntry()
            }
            val slipRes = ArchiveManager.extractArchive(
                context = context,
                uriString = Uri.fromFile(traversalZip).toString(),
                fileName = "slip.zip",
                targetDir = File(tempDir, "out_slip")
            )
            assertTrue(slipRes.isFailure)

            // Also verify encrypted Zip4j header path-traversal check
            val slipEncZip = File(tempDir, "slip_enc.zip")
            ZipFile(slipEncZip, "pw1234".toCharArray()).use { zf ->
                val params = ZipParameters().apply {
                    isEncryptFiles = true
                    encryptionMethod = net.lingala.zip4j.model.enums.EncryptionMethod.AES
                    aesKeyStrength = net.lingala.zip4j.model.enums.AesKeyStrength.KEY_STRENGTH_256
                    fileNameInZip = "../../escaped_secret.txt"
                }
                zf.addFile(plainSrc, params)
            }
            val encSlipRes = ArchiveManager.decryptAesZipToDir(
                context = context,
                uri = Uri.fromFile(slipEncZip),
                password = "pw1234".toCharArray(),
                targetDir = File(tempDir, "out_enc_slip")
            )
            assertTrue(encSlipRes.isFailure)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
