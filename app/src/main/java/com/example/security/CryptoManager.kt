package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class Aef2Metadata(
    val displayName: String,
    val mimeType: String,
    val originalSizeBytes: Long
)

enum class AetherFileFormat {
    AEF1_KEYSTORE,
    AEF2_PORTABLE_PASSPHRASE,
    AEF3_VAULT_DEK,
    UNKNOWN
}

/**
 * Hardware-backed Android Keystore AES-256-GCM cryptography manager + portable PBKDF2-HMAC-SHA256
 * passphrase containers (AEF2), PIN-wrapped Data Encryption Keys (DEKs), E2EE LAN payloads,
 * and encrypted database credential fields.
 */
object CryptoManager {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "aether_files_vault_master_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_LENGTH_BYTES = 12
    private const val CHUNK_SIZE_BYTES = 64 * 1024
    private const val STREAM_MAGIC = 0x41454631 // "AEF1" (Hardware Keystore)
    private const val STREAM_MAGIC_PORTABLE = 0x41454632 // "AEF2" (Portable PBKDF2 + AES-GCM)
    private const val STREAM_MAGIC_DEK = 0x41454633 // "AEF3" (PIN-wrapped DEK)
    private const val DEFAULT_PBKDF2_ITERATIONS = 120_000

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

    fun generateRandomDekBytes(): ByteArray =
        ByteArray(32).also { secureRandom.nextBytes(it) }

    fun dekToSecretKey(rawDek: ByteArray): SecretKeySpec {
        require(rawDek.size == 32) { "AES-256 DEK must be 32 bytes" }
        return SecretKeySpec(rawDek, "AES")
    }

    fun wrapDekWithMasterKey(rawDek: ByteArray): String {
        val wrapped = encryptBytes(rawDek, getOrCreateMasterKey())
        return Base64.encodeToString(wrapped, Base64.NO_WRAP)
    }

    fun unwrapDekWithMasterKey(encodedWrappedDek: String): ByteArray? {
        if (encodedWrappedDek.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(encodedWrappedDek, Base64.NO_WRAP)
            decryptBytes(bytes, getOrCreateMasterKey())
        }.getOrNull()
    }

    fun wrapDekWithPassphrase(rawDek: ByteArray, passphrase: String, saltHex: String): String {
        val chars = passphrase.toCharArray()
        return try {
            val kek = deriveKeyFromPassphrase(chars, hexToBytes(saltHex), DEFAULT_PBKDF2_ITERATIONS)
            val wrapped = encryptBytes(rawDek, kek)
            Base64.encodeToString(wrapped, Base64.NO_WRAP)
        } finally {
            chars.fill('\u0000')
        }
    }

    fun unwrapDekWithPassphrase(
        encodedWrappedDek: String,
        passphrase: String,
        saltHex: String
    ): ByteArray? {
        if (encodedWrappedDek.isBlank() || saltHex.isBlank()) return null
        val chars = passphrase.toCharArray()
        return try {
            runCatching {
                val kek = deriveKeyFromPassphrase(chars, hexToBytes(saltHex), DEFAULT_PBKDF2_ITERATIONS)
                val bytes = Base64.decode(encodedWrappedDek, Base64.NO_WRAP)
                decryptBytes(bytes, kek)
            }.getOrNull()
        } finally {
            chars.fill('\u0000')
        }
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
        val out = ByteArray(IV_LENGTH_BYTES + cipherBytes.size)
        System.arraycopy(iv, 0, out, 0, IV_LENGTH_BYTES)
        System.arraycopy(cipherBytes, 0, out, IV_LENGTH_BYTES, cipherBytes.size)
        return out
    }

    fun decryptBytes(payload: ByteArray, key: SecretKey = getOrCreateMasterKey()): ByteArray {
        require(payload.size > IV_LENGTH_BYTES + 16) { "Invalid encrypted payload" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, payload, 0, IV_LENGTH_BYTES))
        return cipher.doFinal(payload, IV_LENGTH_BYTES, payload.size - IV_LENGTH_BYTES)
    }

    /**
     * Streams arbitrarily large files in constant 64 KB memory using authenticated AES-256-GCM chunks.
     * Uses AEF3 when sealed with a PIN-wrapped DEK, or AEF1 when using the hardware Keystore master key.
     */
    fun encryptStreamToFile(
        input: InputStream,
        destFile: File,
        vaultDek: SecretKey? = null
    ): Long {
        val key = vaultDek ?: getOrCreateMasterKey()
        val magic = if (vaultDek != null) STREAM_MAGIC_DEK else STREAM_MAGIC
        val baseNonce = ByteArray(8).also { secureRandom.nextBytes(it) }
        val buffer = ByteArray(CHUNK_SIZE_BYTES)
        var chunkIndex = 0
        var totalPlainBytes = 0L

        val cipher = Cipher.getInstance(TRANSFORMATION)
        val ivBuf = ByteArray(IV_LENGTH_BYTES).also { System.arraycopy(baseNonce, 0, it, 0, 8) }
        destFile.parentFile?.mkdirs()
        DataOutputStream(destFile.outputStream().buffered(CHUNK_SIZE_BYTES)).use { out ->
            out.writeInt(magic)
            out.write(baseNonce)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                totalPlainBytes += read
                writeChunkIndex(ivBuf, chunkIndex++)
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, ivBuf))
                val encryptedChunk = cipher.doFinal(buffer, 0, read)
                out.writeInt(encryptedChunk.size)
                out.write(encryptedChunk)
            }
            out.writeInt(0) // End-of-stream marker
        }
        return totalPlainBytes
    }

    fun decryptFileToStream(
        sourceFile: File,
        output: OutputStream,
        vaultDek: SecretKey? = null
    ): Long {
        var totalDecrypted = 0L
        val cipher = Cipher.getInstance(TRANSFORMATION)
        DataInputStream(sourceFile.inputStream().buffered(CHUNK_SIZE_BYTES)).use { input ->
            val magic = input.readInt()
            val key = when (magic) {
                STREAM_MAGIC -> getOrCreateMasterKey()
                STREAM_MAGIC_DEK -> vaultDek
                    ?: throw GeneralSecurityException("Vault must be unlocked with its PIN before decrypting this file")
                else -> throw IllegalArgumentException("Unsupported vault container format")
            }
            val baseNonce = ByteArray(8)
            input.readFully(baseNonce)
            val ivBuf = ByteArray(IV_LENGTH_BYTES).also { System.arraycopy(baseNonce, 0, it, 0, 8) }
            val readBuf = ByteArray(CHUNK_SIZE_BYTES + 64)
            var chunkIndex = 0
            while (true) {
                val chunkLen = input.readInt()
                if (chunkLen <= 0) break
                require(chunkLen <= readBuf.size) { "Corrupted vault chunk length" }
                input.readFully(readBuf, 0, chunkLen)
                writeChunkIndex(ivBuf, chunkIndex++)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, ivBuf))
                val plain = cipher.doFinal(readBuf, 0, chunkLen)
                output.write(plain)
                totalDecrypted += plain.size
            }
        }
        output.flush()
        return totalDecrypted
    }

    fun inspectFormat(input: InputStream): AetherFileFormat {
        return runCatching {
            DataInputStream(input).use { dis ->
                when (dis.readInt()) {
                    STREAM_MAGIC -> AetherFileFormat.AEF1_KEYSTORE
                    STREAM_MAGIC_PORTABLE -> AetherFileFormat.AEF2_PORTABLE_PASSPHRASE
                    STREAM_MAGIC_DEK -> AetherFileFormat.AEF3_VAULT_DEK
                    else -> AetherFileFormat.UNKNOWN
                }
            }
        }.getOrDefault(AetherFileFormat.UNKNOWN)
    }

    /**
     * Seals an input stream into a portable passphrase-encrypted `.aethervault` (`AEF2`) container
     * using PBKDF2-HMAC-SHA256 (120,000 iterations) and authenticated AES-256-GCM chunks.
     */
    fun encryptPortableToFile(
        input: InputStream,
        destFile: File,
        passphrase: CharArray,
        originalName: String,
        mimeType: String,
        originalSizeBytes: Long
    ): Long {
        require(passphrase.isNotEmpty()) { "Passphrase cannot be empty" }
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val baseNonce = ByteArray(8).also { secureRandom.nextBytes(it) }
        val key = deriveKeyFromPassphrase(passphrase, salt, DEFAULT_PBKDF2_ITERATIONS)
        val buffer = ByteArray(CHUNK_SIZE_BYTES)
        var chunkIndex = 0
        var totalPlainBytes = 0L

        val safeMeta = JSONObject().apply {
            put("displayName", originalName.substringAfterLast('/').substringAfterLast('\\'))
            put("mimeType", mimeType)
            put("sizeBytes", originalSizeBytes)
        }.toString().toByteArray(Charsets.UTF_8)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        val ivBuf = ByteArray(IV_LENGTH_BYTES).also { System.arraycopy(baseNonce, 0, it, 0, 8) }
        destFile.parentFile?.mkdirs()
        DataOutputStream(destFile.outputStream().buffered(CHUNK_SIZE_BYTES)).use { out ->
            out.writeInt(STREAM_MAGIC_PORTABLE)
            out.writeByte(1) // KDF algorithm v1 = PBKDF2-HMAC-SHA256
            out.writeInt(DEFAULT_PBKDF2_ITERATIONS)
            out.write(salt)
            out.write(baseNonce)

            // Chunk 0 = authenticated encrypted metadata header
            writeChunkIndex(ivBuf, chunkIndex++)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, ivBuf))
            val encryptedMeta = cipher.doFinal(safeMeta)
            out.writeInt(encryptedMeta.size)
            out.write(encryptedMeta)

            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                totalPlainBytes += read
                writeChunkIndex(ivBuf, chunkIndex++)
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, ivBuf))
                val encryptedChunk = cipher.doFinal(buffer, 0, read)
                out.writeInt(encryptedChunk.size)
                out.write(encryptedChunk)
            }
            out.writeInt(0) // End-of-stream marker
        }
        return totalPlainBytes
    }

    /**
     * Verifies and decrypts an `AEF2` portable passphrase-sealed `.aethervault` stream.
     * Validates the passphrase against the authenticated metadata block BEFORE opening [outputProvider],
     * preventing half-written plaintext files on wrong passwords.
     */
    fun decryptPortableStream(
        input: InputStream,
        passphrase: CharArray,
        outputProvider: (Aef2Metadata) -> OutputStream
    ): Aef2Metadata {
        DataInputStream(input.buffered()).use { dis ->
            val magic = dis.readInt()
            require(magic == STREAM_MAGIC_PORTABLE) { "Not a portable password-protected AetherVault file" }
            val kdfAlg = dis.readByte().toInt()
            require(kdfAlg == 1) { "Unsupported encryption profile ($kdfAlg)" }
            val iterations = dis.readInt().coerceIn(10_000, 1_000_000)
            val salt = ByteArray(16)
            dis.readFully(salt)
            val baseNonce = ByteArray(8)
            dis.readFully(baseNonce)

            val key = deriveKeyFromPassphrase(passphrase, salt, iterations)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val ivBuf = ByteArray(IV_LENGTH_BYTES).also { System.arraycopy(baseNonce, 0, it, 0, 8) }
            var chunkIndex = 0

            val metaLen = dis.readInt()
            require(metaLen in 17..65_536) { "Corrupted encrypted metadata header" }
            val encryptedMeta = ByteArray(metaLen)
            dis.readFully(encryptedMeta)
            writeChunkIndex(ivBuf, chunkIndex++)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, ivBuf))
            val metaJsonBytes = cipher.doFinal(encryptedMeta)
            val obj = JSONObject(String(metaJsonBytes, Charsets.UTF_8))
            val sanitizedName = obj.optString("displayName", "decrypted_file")
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .ifBlank { "decrypted_file" }
            val meta = Aef2Metadata(
                displayName = sanitizedName,
                mimeType = obj.optString("mimeType", "application/octet-stream"),
                originalSizeBytes = obj.optLong("sizeBytes", 0L)
            )

            val readBuf = ByteArray(CHUNK_SIZE_BYTES + 64)
            outputProvider(meta).use { out ->
                while (true) {
                    val chunkLen = dis.readInt()
                    if (chunkLen <= 0) break
                    require(chunkLen <= readBuf.size) { "Corrupted encrypted chunk length" }
                    dis.readFully(readBuf, 0, chunkLen)
                    writeChunkIndex(ivBuf, chunkIndex++)
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, ivBuf))
                    val plain = cipher.doFinal(readBuf, 0, chunkLen)
                    out.write(plain)
                }
                out.flush()
            }
            return meta
        }
    }

    fun deriveKeyFromPassphrase(
        passphrase: CharArray,
        salt: ByteArray,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS
    ): SecretKeySpec {
        val raw = try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val spec = PBEKeySpec(passphrase, salt, iterations, 256)
            factory.generateSecret(spec).encoded
        } catch (_: NoSuchAlgorithmException) {
            pbkdf2HmacSha256Fallback(
                passwordBytes = String(passphrase).toByteArray(Charsets.UTF_8),
                salt = salt,
                iterations = iterations,
                dkLen = 32
            )
        }
        return SecretKeySpec(raw, "AES")
    }

    private fun pbkdf2HmacSha256Fallback(
        passwordBytes: ByteArray,
        salt: ByteArray,
        iterations: Int,
        dkLen: Int
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(passwordBytes, "HmacSHA256"))
        val result = ByteArray(dkLen)
        val u = ByteArray(32)
        val t = ByteArray(32)
        val blockCount = (dkLen + 31) / 32
        var offset = 0
        for (block in 1..blockCount) {
            mac.reset()
            mac.update(salt)
            mac.update(
                byteArrayOf(
                    ((block ushr 24) and 0xFF).toByte(),
                    ((block ushr 16) and 0xFF).toByte(),
                    ((block ushr 8) and 0xFF).toByte(),
                    (block and 0xFF).toByte()
                )
            )
            val first = mac.doFinal()
            System.arraycopy(first, 0, u, 0, 32)
            System.arraycopy(first, 0, t, 0, 32)
            for (iter in 2..iterations) {
                mac.reset()
                val next = mac.doFinal(u)
                System.arraycopy(next, 0, u, 0, 32)
                for (i in 0 until 32) {
                    t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
                }
            }
            val copyLen = minOf(32, dkLen - offset)
            System.arraycopy(t, 0, result, offset, copyLen)
            offset += copyLen
        }
        return result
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

    private val HEX_LOWER = charArrayOf(
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'a', 'b', 'c', 'd', 'e', 'f'
    )
    private val HEX_UPPER = charArrayOf(
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'A', 'B', 'C', 'D', 'E', 'F'
    )

    private fun writeChunkIndex(iv: ByteArray, index: Int) {
        iv[8] = ((index ushr 24) and 0xFF).toByte()
        iv[9] = ((index ushr 16) and 0xFF).toByte()
        iv[10] = ((index ushr 8) and 0xFF).toByte()
        iv[11] = (index and 0xFF).toByte()
    }

    private fun bytesToHexLower(bytes: ByteArray, length: Int = bytes.size): String {
        val chars = CharArray(length * 2)
        for (i in 0 until length) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = HEX_LOWER[v ushr 4]
            chars[i * 2 + 1] = HEX_LOWER[v and 0x0F]
        }
        return String(chars)
    }

    fun deriveSessionKeyFromPin(pin: String, salt: ByteArray): SecretKey {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        md.update(pin.toByteArray(Charsets.UTF_8))
        return SecretKeySpec(md.digest(), "AES")
    }

    fun generateSaltHex(): String {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        return bytesToHexLower(salt)
    }

    fun hashPasscode(passcode: String, saltHex: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(saltHex.toByteArray(Charsets.UTF_8))
        md.update(passcode.toByteArray(Charsets.UTF_8))
        return bytesToHexLower(md.digest())
    }

    fun sha256Hex(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(128 * 1024)
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            md.update(buf, 0, read)
        }
        return bytesToHexLower(md.digest())
    }

    fun generateEphemeralEcKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        return kpg.generateKeyPair()
    }

    fun encodePublicKeyBase64(publicKey: PublicKey): String =
        Base64.encodeToString(publicKey.encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    fun decodeEcPublicKeyBase64(encoded: String): PublicKey {
        val raw = Base64.decode(encoded.trim(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return decodeEcPublicKeyBytes(raw)
    }

    fun decodeEcPublicKeyBytes(encoded: ByteArray): PublicKey {
        val kf = KeyFactory.getInstance("EC")
        return kf.generatePublic(X509EncodedKeySpec(encoded))
    }

    fun deriveEcdhSharedSecret(privateKey: PrivateKey, peerPublicKey: PublicKey): ByteArray {
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(privateKey)
        ka.doPhase(peerPublicKey, true)
        return ka.generateSecret()
    }

    /**
     * RFC 5869 HKDF-SHA256 key derivation for LAN E2EE session keys with Forward Secrecy.
     */
    fun hkdfSha256(
        ikm: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        length: Int = 32
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val actualSalt = if (salt.isEmpty()) ByteArray(32) else salt
        mac.init(SecretKeySpec(actualSalt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)

        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val okm = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            mac.reset()
            mac.update(t)
            mac.update(info)
            mac.update(counter.toByte())
            t = mac.doFinal()
            val copyLen = minOf(t.size, length - offset)
            System.arraycopy(t, 0, okm, offset, copyLen)
            offset += copyLen
            counter++
        }
        return okm
    }

    fun deriveLanSessionKey(
        sharedSecret: ByteArray,
        transcriptBytes: ByteArray,
        contextTag: String = "AETHER_LAN_E2EE_V2"
    ): SecretKeySpec {
        val salt = MessageDigest.getInstance("SHA-256").digest(transcriptBytes)
        val keyBytes = hkdfSha256(
            ikm = sharedSecret,
            salt = salt,
            info = contextTag.toByteArray(Charsets.UTF_8),
            length = 32
        )
        return SecretKeySpec(keyBytes, "AES")
    }

    /**
     * Derives a 4-digit Short Authentication String (SAS) match code from the shared ECDH secret
     * and session transcript so both devices can confirm there is no MitM without typing a PIN.
     */
    fun computeSasMatchCode4(sharedSecret: ByteArray, transcriptBytes: ByteArray): String {
        val derived = hkdfSha256(
            ikm = sharedSecret,
            salt = MessageDigest.getInstance("SHA-256").digest(transcriptBytes),
            info = "AETHER_SAS_4DIGIT_V2".toByteArray(Charsets.UTF_8),
            length = 4
        )
        val unsigned = ((derived[0].toInt() and 0x7F) shl 24) or
            ((derived[1].toInt() and 0xFF) shl 16) or
            ((derived[2].toInt() and 0xFF) shl 8) or
            (derived[3].toInt() and 0xFF)
        val code = unsigned % 10_000
        val chars = CharArray(4)
        chars[0] = ('0' + (code / 1000))
        chars[1] = ('0' + ((code / 100) % 10))
        chars[2] = ('0' + ((code / 10) % 10))
        chars[3] = ('0' + (code % 10))
        return String(chars)
    }

    fun computePublicKeyFingerprint(encodedPubKey: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(encodedPubKey)
        val count = minOf(6, digest.size)
        val chars = CharArray((count * 3 - 1).coerceAtLeast(0))
        for (i in 0 until count) {
            if (i > 0) chars[i * 3 - 1] = ':'
            val v = digest[i].toInt() and 0xFF
            chars[i * 3] = HEX_UPPER[v ushr 4]
            chars[i * 3 + 1] = HEX_UPPER[v and 0x0F]
        }
        return String(chars)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        if (clean.length % 2 != 0) return clean.toByteArray(Charsets.UTF_8)
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(clean[i * 2], 16)
            val lo = Character.digit(clean[i * 2 + 1], 16)
            if (hi < 0 || lo < 0) return clean.toByteArray(Charsets.UTF_8)
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }
}
