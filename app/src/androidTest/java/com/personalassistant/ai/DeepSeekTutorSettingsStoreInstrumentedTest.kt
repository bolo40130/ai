package com.personalassistant.ai

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeepSeekTutorSettingsStoreInstrumentedTest {
    private lateinit var context: Context
    private lateinit var store: DeepSeekTutorSettingsStore
    private val file: File get() = context.getFileStreamPath(FILE_NAME)

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        store = DeepSeekTutorSettingsStore(context)
        store.clear()
    }

    @After
    fun tearDown() {
        store.clear()
        File(context.filesDir, "$FILE_NAME.bak").delete()
    }

    @Test
    fun credentialsAreEncryptedAtRestAndRoundTripAcrossStoreInstances() {
        val credentials = validCredentials()
        store.save(credentials)

        assertTrue(file.isFile)
        val ciphertext = file.readBytes()
        val text = ciphertext.toString(Charsets.ISO_8859_1)
        assertFalse(text.contains(credentials.proxyBaseUrl))
        assertEquals(credentials, DeepSeekTutorSettingsStore(context).load())
        assertTrue(keyStore().containsAlias(KEY_ALIAS))
    }


    @Test
    fun legacyOwnerTokenIsRemovedWhenOldSettingsAreLoaded() {
        store.save(validCredentials())
        val key = keyStore().getKey(KEY_ALIAS, null) as SecretKey
        val plain = "https://tutor-proxy.example\\nlegacy-owner-token-must-not-remain".toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(plain)
        val legacyFile = cipher.iv + encrypted
        file.writeBytes(legacyFile)

        val migrated = store.load()

        assertEquals(DeepSeekTutorCredentials("https://tutor-proxy.example"), migrated)
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains("legacy-owner-token"))
        assertEquals(migrated, store.load())
        plain.fill(0)
        encrypted.fill(0)
        legacyFile.fill(0)
    }

    @Test
    fun teacherPreferenceAndExplanationDepthPersistAcrossStoreInstances() {
        store.setPreferred(true)
        store.setDepth(TutorDepth.DEEP)

        val recreated = DeepSeekTutorSettingsStore(context)
        assertTrue(recreated.isPreferred())
        assertEquals(TutorDepth.DEEP, recreated.depth())
    }

    @Test
    fun invalidProxySchemesAndEmbeddedCredentialsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            store.save(DeepSeekTutorCredentials("http://proxy.example"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.save(DeepSeekTutorCredentials("https://user:pass@proxy.example"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.save(DeepSeekTutorCredentials("https://proxy.example/v1/tutor/chat/completions"))
        }
        assertFalse(file.exists())
    }


    @Test
    fun clearingLegacyProxyConfigurationKeepsLearningPreferences() {
        store.save(validCredentials())
        store.setPreferred(true)
        store.setDepth(TutorDepth.DEEP)

        store.clearProxyConfiguration()

        assertFalse(file.exists())
        assertFalse(keyStore().containsAlias(KEY_ALIAS))
        assertEquals(null, store.load())
        assertTrue(store.isPreferred())
        assertEquals(TutorDepth.DEEP, store.depth())
    }

    @Test
    fun corruptedCiphertextFailsClosedAndPreservesOriginalFile() {
        store.save(validCredentials())
        val original = file.readBytes()
        original[original.lastIndex] = (original.last().toInt() xor 1).toByte()
        file.writeBytes(original)
        val tampered = file.readBytes()

        assertThrows(IllegalStateException::class.java) { store.load() }
        assertArrayEquals(tampered, file.readBytes())
    }

    @Test
    fun missingKeystoreKeyDoesNotProvisionReplacementOrOverwriteCiphertext() {
        store.save(validCredentials())
        val original = file.readBytes()
        keyStore().deleteEntry(KEY_ALIAS)

        assertThrows(IllegalStateException::class.java) { store.load() }
        assertFalse(keyStore().containsAlias(KEY_ALIAS))
        assertArrayEquals(original, file.readBytes())
    }

    @Test
    fun clearRemovesCredentialsAndResetsNonSecretPreferences() {
        store.save(validCredentials())
        store.setPreferred(true)
        store.setDepth(TutorDepth.DEEP)
        assertNotNull(store.load())

        store.clear()

        assertFalse(file.exists())
        assertFalse(keyStore().containsAlias(KEY_ALIAS))
        assertFalse(store.isPreferred())
        assertEquals(TutorDepth.FAST, store.depth())
        assertEquals(null, store.load())
    }

    private fun validCredentials() = DeepSeekTutorCredentials(
        proxyBaseUrl = "https://tutor-proxy.example"
    )

    private fun keyStore(): KeyStore =
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    companion object {
        private const val FILE_NAME = "deepseek_tutor_credentials.enc"
        private const val KEY_ALIAS = "personal_ai_deepseek_tutor_v1"
    }
}
