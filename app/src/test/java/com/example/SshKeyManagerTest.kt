package com.example

import com.example.network.SshKeyManager
import com.example.network.SshKeyType
import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class SshKeyManagerTest {

    @Test
    fun generatesAndValidatesEcdsaAndRsaKeys() {
        val ecKey = SshKeyManager.generateSshKeyPair(SshKeyType.ECDSA_P256, "pixel@aether")
        assertTrue(ecKey.publicKeyAuthorizedLine.startsWith("ecdsa-sha2-nistp256 "))
        assertTrue(ecKey.publicKeyAuthorizedLine.endsWith("pixel@aether"))
        assertTrue(ecKey.sha256Fingerprint.startsWith("SHA256:"))

        val ecValidated = SshKeyManager.validateAndInspectPrivateKey(ecKey.privateKeyPem)
        assertTrue(ecValidated.isSuccess)
        assertEquals(ecKey.sha256Fingerprint, ecValidated.getOrThrow())

        val rsaKey = SshKeyManager.generateSshKeyPair(SshKeyType.RSA_2048, "nas@aether")
        assertTrue(rsaKey.publicKeyAuthorizedLine.startsWith("ssh-rsa "))
        val rsaValidated = SshKeyManager.validateAndInspectPrivateKey(rsaKey.privateKeyPem)
        assertTrue(rsaValidated.isSuccess)
        assertEquals(rsaKey.sha256Fingerprint, rsaValidated.getOrThrow())
    }

    @Test
    fun rejectsWrongOrMissingPassphraseForEncryptedSshKey() {
        val jsch = JSch()
        val kpair = KeyPair.genKeyPair(jsch, KeyPair.RSA, 2048)
        val out = ByteArrayOutputStream()
        try {
            @Suppress("DEPRECATION")
            kpair.writePrivateKey(out, "s3cr3t-pass".toByteArray(Charsets.UTF_8))
        } finally {
            kpair.dispose()
        }
        val encryptedPem = String(out.toByteArray(), Charsets.UTF_8)

        assertTrue(SshKeyManager.validateAndInspectPrivateKey(encryptedPem, null).isFailure)
        assertTrue(SshKeyManager.validateAndInspectPrivateKey(encryptedPem, "wrong").isFailure)
        assertTrue(SshKeyManager.validateAndInspectPrivateKey(encryptedPem, "s3cr3t-pass").isSuccess)
    }
}
