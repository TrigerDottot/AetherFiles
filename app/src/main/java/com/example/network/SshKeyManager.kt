package com.example.network

import android.util.Base64
import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

enum class SshKeyType(val label: String) {
    ECDSA_P256("ECDSA P-256 (Modern)"),
    RSA_2048("RSA 2048"),
    RSA_4096("RSA 4096")
}

data class GeneratedSshKey(
    val privateKeyPem: String,
    val publicKeyAuthorizedLine: String,
    val sha256Fingerprint: String
)

/**
 * Generates and validates ECDSA P-256 and RSA SSH key pairs using mwiede JSch so key generation
 * and PEM/OpenSSH parsing work reliably across Android API 24–36.
 */
object SshKeyManager {

    fun generateSshKeyPair(
        type: SshKeyType,
        comment: String = "aetherfiles@android"
    ): GeneratedSshKey {
        val jsch = JSch()
        val (alg, keySize) = when (type) {
            SshKeyType.ECDSA_P256 -> KeyPair.ECDSA to 256
            SshKeyType.RSA_2048 -> KeyPair.RSA to 2048
            SshKeyType.RSA_4096 -> KeyPair.RSA to 4096
        }
        val kpair = KeyPair.genKeyPair(jsch, alg, keySize)
        val privOut = ByteArrayOutputStream()
        val pubOut = ByteArrayOutputStream()
        try {
            kpair.writePrivateKey(privOut)
            kpair.writePublicKey(pubOut, comment.ifBlank { "aetherfiles@android" })
            val privateKeyPem = String(privOut.toByteArray(), Charsets.UTF_8)
            val publicKeyLine = String(pubOut.toByteArray(), Charsets.UTF_8).trim()
            val fingerprint = computeAuthorizedKeySha256Fingerprint(publicKeyLine)
                ?: "MD5:${kpair.fingerPrint}"
            return GeneratedSshKey(
                privateKeyPem = privateKeyPem,
                publicKeyAuthorizedLine = publicKeyLine,
                sha256Fingerprint = fingerprint
            )
        } finally {
            kpair.dispose()
        }
    }

    fun validateAndInspectPrivateKey(
        privateKeyPem: String,
        passphrase: String? = null
    ): Result<String> = runCatching {
        val normalized = privateKeyPem.trim()
        require(normalized.isNotEmpty()) { "Private key cannot be empty" }
        val jsch = JSch()
        val privBytes = normalized.toByteArray(Charsets.UTF_8)
        val passBytes = passphrase?.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
        val kpair = KeyPair.load(jsch, privBytes, null)
        try {
            if (kpair.isEncrypted) {
                require(passBytes != null) {
                    "This SSH key is encrypted. Enter its passphrase first."
                }
                require(kpair.decrypt(passBytes)) {
                    "Incorrect passphrase for encrypted SSH key."
                }
            }
            jsch.addIdentity("aether-validate", privBytes, null, passBytes)
            val pubOut = ByteArrayOutputStream()
            kpair.writePublicKey(pubOut, "aetherfiles")
            val pubLine = String(pubOut.toByteArray(), Charsets.UTF_8).trim()
            computeAuthorizedKeySha256Fingerprint(pubLine) ?: "MD5:${kpair.fingerPrint}"
        } finally {
            kpair.dispose()
            privBytes.fill(0)
            passBytes?.fill(0)
        }
    }

    private val WHITESPACE_REGEX = Regex("\\s+")

    fun computeAuthorizedKeySha256Fingerprint(authorizedKeyLine: String): String? {
        val parts = authorizedKeyLine.trim().split(WHITESPACE_REGEX)
        val b64 = parts.getOrNull(1) ?: return null
        return runCatching {
            val raw = Base64.decode(b64, Base64.DEFAULT)
            val digest = MessageDigest.getInstance("SHA-256").digest(raw)
            val encoded = Base64.encodeToString(digest, Base64.NO_WRAP or Base64.NO_PADDING)
            "SHA256:$encoded"
        }.getOrNull()
    }
}
