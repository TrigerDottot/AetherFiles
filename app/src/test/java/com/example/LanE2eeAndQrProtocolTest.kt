package com.example

import android.net.Uri
import com.example.data.prefs.CURRENT_LEGAL_VERSION
import com.example.data.prefs.TrustedLanPeer
import com.example.data.prefs.WorkspacePreferences
import com.example.network.LanTransferManager
import com.example.security.CryptoManager
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class LanE2eeAndQrProtocolTest {

    @Test
    fun ecdhSessionKeyAndSasCodeMatchAcrossBothPeers() {
        val alice = CryptoManager.generateEphemeralEcKeyPair()
        val bob = CryptoManager.generateEphemeralEcKeyPair()

        val alicePubB64 = CryptoManager.encodePublicKeyBase64(alice.public)
        val bobPubB64 = CryptoManager.encodePublicKeyBase64(bob.public)

        val decodedBobPub = CryptoManager.decodeEcPublicKeyBase64(bobPubB64)
        val decodedAlicePub = CryptoManager.decodeEcPublicKeyBase64(alicePubB64)

        val secretAlice = CryptoManager.deriveEcdhSharedSecret(alice.private, decodedBobPub)
        val secretBob = CryptoManager.deriveEcdhSharedSecret(bob.private, decodedAlicePub)
        assertArrayEquals(secretAlice, secretBob)

        val transcript = "v2|mode=1|count=2|total=4096".toByteArray(Charsets.UTF_8)
        val sasAlice = CryptoManager.computeSasMatchCode4(secretAlice, transcript)
        val sasBob = CryptoManager.computeSasMatchCode4(secretBob, transcript)
        assertEquals(4, sasAlice.length)
        assertTrue(sasAlice.all { it.isDigit() })
        assertEquals(sasAlice, sasBob)

        val sessionKeyAlice = CryptoManager.deriveLanSessionKey(secretAlice, transcript)
        val sessionKeyBob = CryptoManager.deriveLanSessionKey(secretBob, transcript)
        assertArrayEquals(sessionKeyAlice.encoded, sessionKeyBob.encoded)

        val sampleChunk = "Plug-n-play ECDH encrypted chunk payload".toByteArray(Charsets.UTF_8)
        val ciphertext = CryptoManager.encryptBytes(sampleChunk, sessionKeyAlice)
        val decrypted = CryptoManager.decryptBytes(ciphertext, sessionKeyBob)
        assertArrayEquals(sampleChunk, decrypted)
    }

    @Test
    fun qrPairingUriRoundTripAndMalformedRejection() {
        val receiverKeyPair = CryptoManager.generateEphemeralEcKeyPair()
        val pubB64 = CryptoManager.encodePublicKeyBase64(receiverKeyPair.public)
        val fp = CryptoManager.computePublicKeyFingerprint(receiverKeyPair.public.encoded)
        val token = "tok_9f3a81c2"

        val validUri = Uri.Builder()
            .scheme("aetherlan")
            .authority("v2")
            .appendQueryParameter("host", "192.168.1.42")
            .appendQueryParameter("port", "49210")
            .appendQueryParameter("pub", pubB64)
            .appendQueryParameter("tok", token)
            .appendQueryParameter("name", "Pixel-9-Pro")
            .appendQueryParameter("fp", fp)
            .build()
            .toString()

        val parsed = LanTransferManager.parseQrPairingUri(validUri)
        assertNotNull(parsed)
        assertEquals("192.168.1.42", parsed!!.host)
        assertEquals(49210, parsed.port)
        assertEquals(pubB64, parsed.pubKeyB64)
        assertEquals(token, parsed.qrToken)
        assertEquals("Pixel-9-Pro", parsed.deviceName)
        assertEquals(fp, parsed.fingerprint)

        // Malformed URIs must safely return null
        assertNull(LanTransferManager.parseQrPairingUri("https://example.com/?host=1.2.3.4"))
        assertNull(LanTransferManager.parseQrPairingUri("aetherlan://v2?host=192.168.1.42&port=99999&pub=$pubB64&tok=$token"))
        assertNull(LanTransferManager.parseQrPairingUri("aetherlan://v2?host=192.168.1.42&port=49210&pub=not_a_valid_key&tok=$token"))
        assertNull(LanTransferManager.parseQrPairingUri("aetherlan://v2?host=192.168.1.42&port=49210&pub=$pubB64"))
    }

    @Test
    fun legalGateVersionAndTrustedLanPeerSerializationWork() {
        val freshPrefs = WorkspacePreferences()
        assertTrue(freshPrefs.requiresInitialSetupGate)

        val partialPrefs = WorkspacePreferences(
            onboardingCompleted = true,
            acceptedLegalVersion = CURRENT_LEGAL_VERSION - 1,
            adAgreementAcknowledged = true
        )
        assertTrue("Outdated legal version must re-trigger gate", partialPrefs.requiresInitialSetupGate)

        val acceptedPrefs = WorkspacePreferences(
            onboardingCompleted = true,
            acceptedLegalVersion = CURRENT_LEGAL_VERSION,
            legalAcceptedAtEpochMs = 1_760_000_000_000L,
            adAgreementAcknowledged = true
        )
        assertFalse(acceptedPrefs.requiresInitialSetupGate)

        val peer = TrustedLanPeer(
            peerId = "AB12:CD34:EF56",
            deviceName = "Tablet-Home",
            publicKeyFingerprint = "AB12:CD34:EF56",
            lastPairedAtMs = 1_760_000_123_000L
        )
        val encoded = Json.encodeToString(listOf(peer))
        val decoded = Json.decodeFromString<List<TrustedLanPeer>>(encoded)
        assertEquals(listOf(peer), decoded)
    }
}
