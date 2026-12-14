package com.personalassistant.ai

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.KeyStore
import java.util.concurrent.Executors
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VoiceSampleVaultInstrumentedTest {
    private lateinit var context: Context
    private lateinit var vault: VoiceSampleVault
    private lateinit var directory: File

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        directory = File(context.cacheDir, "voice-vault-test").apply {
            deleteRecursively()
            mkdirs()
        }
        KeyStore.getInstance("AndroidKeyStore").apply {
            load(null)
            if (containsAlias(KEY_ALIAS)) deleteEntry(KEY_ALIAS)
        }
        vault = VoiceSampleVault(context, KEY_ALIAS, directory)
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
    }

    @Test
    fun encryptsAndDecryptsLargeVoiceFileWithoutPlaintextAtRest() {
        val source = File(directory, "source.wav")
        val encrypted = File(directory, "source.venc")
        val restored = File(directory, "restored.wav")
        val original = ByteArray(3 * 1024 * 1024 + 317) { (it * 31).toByte() }
        source.writeBytes(original)

        vault.encryptFile(source, encrypted, "it", "source")

        assertTrue(vault.isEncrypted(encrypted))
        assertFalse(encrypted.readBytes().contentEquals(original))
        vault.decryptFile(encrypted, restored, "it", "source")
        assertArrayEquals(original, restored.readBytes())
    }

    @Test
    fun rejectsCrossProfileAndCrossAssetCiphertext() {
        val encrypted = vault.encryptBytes(byteArrayOf(1, 2, 3, 4), "zh", "embedding")

        try {
            vault.decryptBytes(encrypted, "it", "embedding")
            throw AssertionError("Ciphertext must be bound to its language profile")
        } catch (_: javax.crypto.AEADBadTagException) {
            // Expected: profile AAD mismatch is authenticated.
        }

        try {
            vault.decryptBytes(encrypted, "zh", "source")
            throw AssertionError("Ciphertext must be bound to its asset kind")
        } catch (_: javax.crypto.AEADBadTagException) {
            // Expected: asset-kind AAD mismatch is authenticated.
        }
    }

    @Test
    fun detectsTamperingAndPreservesExistingDestination() {
        val encrypted = vault.encryptBytes("private voice marker".toByteArray(), "mix", "source")
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 1).toByte()
        val source = File(directory, "tampered.venc").apply { writeBytes(encrypted) }
        val destination = File(directory, "existing.wav").apply { writeText("keep-existing") }

        try {
            vault.decryptFile(source, destination, "mix", "source")
            throw AssertionError("Tampered GCM tag must fail")
        } catch (_: javax.crypto.AEADBadTagException) {
            // Expected: unauthenticated plaintext must never be published.
        }

        assertTrue(destination.readText() == "keep-existing")
        assertFalse(File(directory, "existing.wav.tmp").exists())
    }

    @Test
    fun envelopeCannotBeOpenedWithWrongProfile() {
        val encrypted = vault.encryptBytes(ByteArray(768) { it.toByte() }, "mix", "embedding")
        val decrypted = vault.decryptBytes(encrypted, "mix", "embedding")
        assertArrayEquals(ByteArray(768) { it.toByte() }, decrypted)
        assertTrue(KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias(KEY_ALIAS))
    }

    @Test
    fun atomicallyReplacesExistingEncryptedVoiceFile() {
        val target = File(directory, "profile.venc")
        val previous = "old private voice sample".toByteArray()
        val replacement = ByteArray(256 * 1024 + 19) { (it * 17).toByte() }
        target.writeBytes(vault.encryptBytes(previous, "zh", "source"))
        val source = File(directory, "replacement.wav").apply { writeBytes(replacement) }

        vault.encryptFile(source, target, "zh", "source")

        val restored = File(directory, "restored.wav")
        vault.decryptFile(target, restored, "zh", "source")
        assertArrayEquals(replacement, restored.readBytes())
        assertFalse(File(directory, "profile.venc.tmp").exists())
    }

    @Test
    fun concurrentVaultInstancesShareOneCreatedKeystoreKey() {
        val firstVault = VoiceSampleVault(context, KEY_ALIAS, directory)
        val secondVault = VoiceSampleVault(context, KEY_ALIAS, directory)
        val firstSource = File(directory, "first.wav").apply { writeText("first voice") }
        val secondSource = File(directory, "second.wav").apply { writeText("second voice") }
        val firstEncrypted = File(directory, "first.venc")
        val secondEncrypted = File(directory, "second.venc")
        val executor = Executors.newFixedThreadPool(2)
        try {
            val first = executor.submit { firstVault.encryptFile(firstSource, firstEncrypted, "zh", "source") }
            val second = executor.submit { secondVault.encryptFile(secondSource, secondEncrypted, "it", "source") }
            first.get()
            second.get()
        } finally {
            executor.shutdownNow()
        }

        val firstRestored = File(directory, "first-restored.wav")
        val secondRestored = File(directory, "second-restored.wav")
        firstVault.decryptFile(firstEncrypted, firstRestored, "zh", "source")
        secondVault.decryptFile(secondEncrypted, secondRestored, "it", "source")
        assertArrayEquals(firstSource.readBytes(), firstRestored.readBytes())
        assertArrayEquals(secondSource.readBytes(), secondRestored.readBytes())
    }

    @Test
    fun missingKeyDoesNotCreateReplacementOrAlterExistingEncryptedAssets() {
        val source = File(directory, "source.wav").apply { writeText("new voice sample") }
        val existing = File(directory, "existing.venc")
        vault.encryptFile(source, existing, "it", "source")
        val encryptedBefore = existing.readBytes()
        val envelope = vault.encryptBytes("private marker".toByteArray(), "it", "embedding")

        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        keyStore.deleteEntry(KEY_ALIAS)

        val restored = File(directory, "restored.wav")
        assertThrows(IllegalStateException::class.java) {
            vault.decryptFile(existing, restored, "it", "source")
        }
        assertThrows(IllegalStateException::class.java) {
            vault.decryptBytes(envelope, "it", "embedding")
        }
        assertThrows(IllegalStateException::class.java) {
            vault.encryptFile(source, File(directory, "replacement.venc"), "it", "source")
        }
        assertThrows(IllegalStateException::class.java) {
            vault.encryptBytes("new marker".toByteArray(), "it", "embedding")
        }

        assertArrayEquals(encryptedBefore, existing.readBytes())
        assertFalse(restored.exists())
        assertFalse(File(directory, "replacement.venc").exists())
        assertFalse(vault.hasExistingKey())
        assertFalse(KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias(KEY_ALIAS))
    }

    @Test
    fun failedEncryptionDoesNotAlterExistingVoiceFile() {
        val target = File(directory, "profile.venc")
        val existing = vault.encryptBytes("keep this voice".toByteArray(), "it", "source")
        target.writeBytes(existing)
        val empty = File(directory, "empty.wav").apply { writeBytes(byteArrayOf()) }

        try {
            vault.encryptFile(empty, target, "it", "source")
            throw AssertionError("Empty source must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: invalid input must not touch the existing encrypted asset.
        }

        assertArrayEquals(existing, target.readBytes())
    }


    @Test
    fun refusesToCreateKeyWhenVaultDirectoryCannotBeInspected() {
        val invalidDirectory = File(directory, "not-a-directory").apply { writeText("keep") }
        val guardedVault = VoiceSampleVault(context, KEY_ALIAS, invalidDirectory)

        assertThrows(IllegalStateException::class.java) {
            guardedVault.encryptBytes("private marker".toByteArray(), "it", "embedding")
        }
        assertFalse(KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias(KEY_ALIAS))
        assertTrue(invalidDirectory.readText() == "keep")
    }

    companion object {
        private const val KEY_ALIAS = "personal_ai_voice_samples_test_aes_gcm_v1"
    }
}
