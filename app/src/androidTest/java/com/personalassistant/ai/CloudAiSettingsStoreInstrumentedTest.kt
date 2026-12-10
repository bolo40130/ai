package com.personalassistant.ai

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CloudAiSettingsStoreInstrumentedTest {
    private lateinit var context: Context
    private lateinit var store: CloudAiSettingsStore

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        store = CloudAiSettingsStore(context)
        store.clear()
    }

    @After
    fun tearDown() {
        store.clear()
    }

    @Test
    fun encryptsCloudCredentialsAndPersistsExplicitSharingPreferences() {
        val token = "cloud-token-private-test-marker"
        val credentials = CloudAiCredentials(
            accountId = "0123456789abcdef0123456789abcdef",
            apiToken = token
        )

        store.save(credentials)

        val encryptedFile = File(context.filesDir, "cloud_ai_credentials.enc")
        assertTrue(encryptedFile.isFile)
        assertFalse(String(encryptedFile.readBytes(), Charsets.ISO_8859_1).contains(token))
        assertEquals(credentials, store.load())

        assertFalse(store.isCloudPreferred())
        assertFalse(store.shouldShareMemory())
        store.setCloudPreferred(true)
        store.setShareMemory(true)
        assertTrue(store.isCloudPreferred())
        assertTrue(store.shouldShareMemory())
    }

    @Test
    fun tracksLocalDailyUsageWithoutPretendingToKnowProviderBalanceAndDefaultsToLocalFallback() {
        assertTrue(store.shouldFallbackToLocal())
        store.setFallbackToLocal(false)
        assertFalse(store.shouldFallbackToLocal())
        store.setFallbackToLocal(true)

        store.recordCloudRequestStarted(120)
        store.recordCloudRequestFinished(outputCharacters = 40, succeeded = true, quotaLimited = false)
        store.recordCloudRequestStarted(10)
        store.recordCloudRequestFinished(outputCharacters = 0, succeeded = false, quotaLimited = true)

        val usage = store.usageSnapshot()
        assertEquals(2, usage.requests)
        assertEquals(1, usage.successful)
        assertEquals(1, usage.failed)
        assertEquals(130L, usage.inputCharacters)
        assertEquals(40L, usage.outputCharacters)
        assertEquals(1, usage.quotaErrors)
        assertTrue(usage.displayText().contains("不是 Cloudflare 余额"))
    }

    @Test
    fun cloudModeSharingAndFallbackPreferencesPersistAcrossStoreInstances() {
        store.setCloudPreferred(true)
        store.setShareMemory(true)
        store.setFallbackToLocal(false)

        val recreated = CloudAiSettingsStore(context)
        assertTrue(recreated.isCloudPreferred())
        assertTrue(recreated.shouldShareMemory())
        assertFalse(recreated.shouldFallbackToLocal())
    }

    @Test
    fun rejectsMalformedAccountIdsAndEmptyTokens() {
        try {
            store.save(CloudAiCredentials("not-an-account-id", "token"))
            throw AssertionError("Malformed account IDs must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
        try {
            store.save(CloudAiCredentials("0123456789abcdef0123456789abcdef", " "))
            throw AssertionError("Empty API tokens must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }

        try {
            store.save(
                CloudAiCredentials(
                    "0123456789abcdef0123456789abcdef",
                    "token",
                    "@cf/zai-org/glm-5.3"
                )
            )
            throw AssertionError("Unvetted paid-tier models must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected: v1.0 accepts only the vetted free-tier model.
        }
    }
}
