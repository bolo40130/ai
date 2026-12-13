package com.personalassistant.ai

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CloudAiRouterInstrumentedTest {
    private lateinit var context: Context
    private lateinit var store: CloudProviderSettingsStore
    private lateinit var router: CloudAiRouter

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        store = CloudProviderSettingsStore(context)
        store.clearAll()
        router = CloudAiRouter(context, store)
    }

    @After
    fun tearDown() {
        store.clearAll()
    }

    @Test
    fun providerKeysAreEncryptedAndSavingDoesNotEnableCloudUse() {
        val secret = "private-gemini-api-key-test-marker"
        store.save(CloudProviderCredential(CloudModelProvider.GEMINI, secret))
        val encryptedFile = File(context.filesDir, "cloud_provider_credentials.enc")
        assertTrue(encryptedFile.isFile)
        assertFalse(String(encryptedFile.readBytes(), Charsets.ISO_8859_1).contains(secret))
        assertEquals(secret, store.load(CloudModelProvider.GEMINI)?.apiKey)
        assertFalse(store.isEnabled(CloudModelProvider.GEMINI))
    }

    @Test
    fun geminiIsPrimaryAndGroqRequiresSeparateConsent() {
        store.save(CloudProviderCredential(CloudModelProvider.GEMINI, "gemini-test-key"))
        store.save(CloudProviderCredential(CloudModelProvider.GROQ, "groq-test-key"))
        store.setEnabled(CloudModelProvider.GEMINI, true)
        store.setEnabled(CloudModelProvider.GROQ, true)

        val withoutConsent = requireNotNull(router.resolve(imageAttached = false))
        assertEquals(CloudModelProvider.GEMINI, withoutConsent.primary.provider)
        assertNull(withoutConsent.groqFallback)

        store.setPreferredProvider(CloudModelProvider.GROQ)
        store.setGroqFallbackEnabled(true)
        val withConsent = requireNotNull(router.resolve(imageAttached = false))
        assertEquals("Gemini must remain the primary provider", CloudModelProvider.GEMINI, withConsent.primary.provider)
        assertEquals(CloudModelProvider.GROQ, withConsent.groqFallback?.provider)
    }

    @Test
    fun imageRequestsNeverResolveGroqAsPrimaryOrFallback() {
        store.save(CloudProviderCredential(CloudModelProvider.GROQ, "groq-test-key"))
        store.setEnabled(CloudModelProvider.GROQ, true)
        store.setGroqFallbackEnabled(true)
        assertNull(router.resolve(imageAttached = true))

        store.save(CloudProviderCredential(CloudModelProvider.GEMINI, "gemini-test-key"))
        store.setEnabled(CloudModelProvider.GEMINI, true)
        val route = requireNotNull(router.resolve(imageAttached = true))
        assertEquals(CloudModelProvider.GEMINI, route.primary.provider)
        assertNull(route.groqFallback)
    }

    @Test
    fun groqCanServeAloneWhenGeminiIsNotEnabled() {
        store.save(CloudProviderCredential(CloudModelProvider.GROQ, "groq-test-key"))
        store.setEnabled(CloudModelProvider.GROQ, true)
        val route = requireNotNull(router.resolve(imageAttached = false))
        assertEquals(CloudModelProvider.GROQ, route.primary.provider)
        assertNull(route.groqFallback)
    }

    @Test
    fun retryPolicyExcludesQuotaAndUsesBoundedBackoff() {
        assertTrue(CloudAiRouter.isRetryableHttpStatus(408))
        assertTrue(CloudAiRouter.isRetryableHttpStatus(503))
        assertFalse(CloudAiRouter.isRetryableHttpStatus(429))
        assertFalse(CloudAiRouter.isRetryableHttpStatus(404))
        assertEquals(750L, CloudAiRouter.retryDelayMillis(0))
        assertEquals(1_500L, CloudAiRouter.retryDelayMillis(1))
        assertEquals(3_000L, CloudAiRouter.retryDelayMillis(2))
        assertEquals(3_000L, CloudAiRouter.retryDelayMillis(8))
    }
}
