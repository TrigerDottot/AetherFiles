package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AetherDatabase
import com.example.data.prefs.WorkspacePreferencesRepository
import com.example.data.repo.FileRepository
import com.example.security.AetherFileFormat
import com.example.security.CryptoManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class VaultLifecycleAndPromotionTest {

    @Test
    fun stagedAutoSealAndPromotionAreHiddenFromDecoyVault() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AetherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = FileRepository(context, db.aetherDao())
        val tmpPlain = File(context.cacheDir, "lan_incoming_secret_${System.nanoTime()}.txt")
        val payload = "Private LAN document sealed while Vault is locked".toByteArray(Charsets.UTF_8)
        tmpPlain.writeBytes(payload)

        try {
            val rawDek = CryptoManager.generateRandomDekBytes()
            val realDek = CryptoManager.dekToSecretKey(rawDek)

            // Seal directly into real Vault using explicit activeRealDek (or PIN-protected promotion path if Keystore available)
            val keystoreAvailable = runCatching {
                CryptoManager.wrapDekWithMasterKey(rawDek)
                true
            }.getOrDefault(false)

            val sealed = repo.sealIncomingLanFileToVault(
                plainFile = tmpPlain,
                displayName = "incoming_secret.txt",
                activeRealDek = if (keystoreAvailable) null else realDek,
                isPinProtected = true
            )
            assertNotNull(sealed)
            assertFalse("Plaintext staging file should be removed after sealing", tmpPlain.exists())

            val decoyItems = repo.observeVaultFiles("vault_decoy").first()
            assertTrue("Real/staged Vault entries must never appear in Decoy Vault", decoyItems.none { it.file.uriString == sealed!!.uriString })

            val realItems = repo.observeVaultFiles("vault").first()
            assertTrue(realItems.any { it.file.uriString == sealed!!.uriString })

            if (keystoreAvailable) {
                assertTrue(sealed!!.pendingVaultPromotion)
                val promotedCount = repo.promotePendingVaultEntries(realDek)
                assertEquals(1, promotedCount)

                val promotedEntity = db.aetherDao().getFileByUri(sealed.uriString)!!
                assertFalse(promotedEntity.pendingVaultPromotion)
            }

            val vaultFile = File(android.net.Uri.parse(sealed!!.uriString).path!!)
            val format = vaultFile.inputStream().use { CryptoManager.inspectFormat(it) }
            assertEquals(AetherFileFormat.AEF3_VAULT_DEK, format)

            val out = ByteArrayOutputStream()
            CryptoManager.decryptFileToStream(vaultFile, out, vaultDek = realDek)
            assertArrayEquals(payload, out.toByteArray())
        } finally {
            tmpPlain.delete()
            db.close()
        }
    }

    @Test
    fun immediateAutoLockAndDecoyIsolationPrefsRoundTrip() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsRepo = WorkspacePreferencesRepository(context)
        prefsRepo.setVaultAutoLockSeconds(0)
        prefsRepo.setVaultFlagSecureEnabled(true)

        val keystoreAvailable = runCatching {
            CryptoManager.wrapDekWithMasterKey(CryptoManager.generateRandomDekBytes())
            true
        }.getOrDefault(false)

        if (keystoreAvailable) {
            prefsRepo.setVaultPinAndWrapDek("1234", existingRawDek = null)
            prefsRepo.setDecoyPinAndWrapDek("9999")
            val prefs = prefsRepo.preferences.first()
            assertEquals(0, prefs.vaultAutoLockSeconds)
            assertTrue(prefs.hasVaultPin)
            assertTrue(prefs.hasDecoyPin)
            assertTrue(prefs.isVaultAuthRequired)
        } else {
            val prefs = prefsRepo.preferences.first()
            assertEquals(0, prefs.vaultAutoLockSeconds)
            assertTrue(prefs.vaultFlagSecureEnabled)
            val realDek = CryptoManager.generateRandomDekBytes()
            val decoyDek = CryptoManager.generateRandomDekBytes()
            val realSalt = CryptoManager.generateSaltHex()
            val decoySalt = CryptoManager.generateSaltHex()
            val wrappedReal = CryptoManager.wrapDekWithPassphrase(realDek, "1234", realSalt)
            val wrappedDecoy = CryptoManager.wrapDekWithPassphrase(decoyDek, "9999", decoySalt)
            assertArrayEquals(realDek, CryptoManager.unwrapDekWithPassphrase(wrappedReal, "1234", realSalt))
            assertArrayEquals(decoyDek, CryptoManager.unwrapDekWithPassphrase(wrappedDecoy, "9999", decoySalt))
        }
    }
}
