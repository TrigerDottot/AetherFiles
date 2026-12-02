package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-backed Android Keystore AES-256-GCM cryptography manager.
 * Handles streaming chunked file encryption/decryption for the Vault,
 * E2EE LAN session payloads, and encrypted database credential fields.
 */
object CryptoManager {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "aether_files_vault_master_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_LENGTH_BYTES = 12
    private const val CHUNK_SIZE_BYTES = 64 * 1024
    private const val STREAM_MAGIC = 0x41454631 // "AEF1"

    private val secureRandom = SecureRandom()

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(false) // Needed only for explicit chunk IV derivation; base IV is random
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun encryptString(plainText: String): String {
        if (plainText.isEmpty()) return ""
        val encrypted = encryptBytes(plainText.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }

    fun decryptString(encodedCipherText: String): String {
        if (encodedCipherText.isEmpty()) return ""
        return runCatching {
            val bytes = Base64.decode(encodedCipherText, Base64.NO_WRAP)
            String(decryptBytes(bytes), Charsets.UTF_8)
        }.getOrDefault("")
    }

    fun encryptBytes(plain: ByteArray, key: SecretKey = getOrCreateMasterKey()): ByteArray {
        val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plain)
        return iv + cipherBytes
    }

    fun decryptBytes(payload: ByteArray, key: SecretKey = getOrCreateMasterKey()): ByteArray {
        require(payload.size > IV_LENGTH_BYTES + 16) { "Invalid encrypted payload" }
        val iv = payload.copyOfRange(0, IV_LENGTH_BYTES)
        val cipherBytes = payload.copyOfRange(IV_LENGTH_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherBytes)
    }

    /**
     * Streams arbitrarily large files in constant 64 KB memory using authenticated AES-256-GCM chunks.
     */
    fun encryptStreamToFile(input: InputStream, destFile: File): Long {
        val key = getOrCreateMasterKey()
        val baseNonce = ByteArray(8).also { secureRandom.nextBytes(it) }
        val buffer = ByteArray(CHUNK_SIZE_BYTES)
        var chunkIndex = 0
        var totalPlainBytes = 0L

        destFile.parentFile?.mkdirs()
        DataOutputStream(destFile.outputStream().buffered()).use { out ->
            out.writeInt(STREAM_MAGIC)
            out.write(baseNonce)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                totalPlainBytes += read
                val iv = deriveChunkIv(baseNonce, chunkIndex++)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                val encryptedChunk = cipher.doFinal(buffer, 0, read)
                out.writeInt(encryptedChunk.size)
                out.write(encryptedChunk)
            }
            out.writeInt(0) // End-of-stream marker
        }
        return totalPlainBytes
    }

    fun decryptFileToStream(sourceFile: File, output: OutputStream): Long {
        val key = getOrCreateMasterKey()
        var totalDecrypted = 0L
        DataInputStream(sourceFile.inputStream().buffered()).use { input ->
            val magic = input.readInt()
            require(magic == STREAM_MAGIC) { "Unsupported vault container format" }
            val baseNonce = ByteArray(8)
            input.readFully(baseNonce)
            var chunkIndex = 0
            while (true) {
                val chunkLen = input.readInt()
                if (chunkLen <= 0) break
                require(chunkLen <= CHUNK_SIZE_BYTES + 64) { "Corrupted vault chunk length" }
                val encryptedChunk = ByteArray(chunkLen)
                input.readFully(encryptedChunk)
                val iv = deriveChunkIv(baseNonce, chunkIndex++)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                val plain = cipher.doFinal(encryptedChunk)
                output.write(plain)
                totalDecrypted += plain.size
            }
        }
        output.flush()
        return totalDecrypted
    }

    private fun deriveChunkIv(baseNonce: ByteArray, index: Int): ByteArray {
        val iv = ByteArray(IV_LENGTH_BYTES)
        System.arraycopy(baseNonce, 0, iv, 0, 8)
        iv[8] = ((index ushr 24) and 0xFF).toByte()
        iv[9] = ((index ushr 16) and 0xFF).toByte()
        iv[10] = ((index ushr 8) and 0xFF).toByte()
        iv[11] = (index and 0xFF).toByte()
        return iv
    }

    fun deriveSessionKeyFromPin(pin: String, salt: ByteArray): SecretKey {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        md.update(pin.toByteArray(Charsets.UTF_8))
        val digest = md.digest()
        return SecretKeySpec(digest, "AES")
    }

    fun generateSaltHex(): String {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        return salt.joinToString("") { "%02x".format(it) }
    }

    fun hashPasscode(passcode: String, saltHex: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(saltHex.toByteArray(Charsets.UTF_8))
        md.update(passcode.toByteArray(Charsets.UTF_8))
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(32 * 1024)
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            md.update(buf, 0, read)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
