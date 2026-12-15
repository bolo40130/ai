package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudAiRouterPolicyTest {
    private fun ready() = RemoteProviderState(
        enabled = true,
        consentGranted = true,
        configured = true,
        freeTierOnlyConfirmed = true,
        imageCapable = true
    )

    @Test
    fun geminiIsSelectedBeforeGroq() {
        val route = CloudAiRouterPolicy.select(ready(), ready(), localQwenReady = true)
        assertEquals(CloudTutorProvider.GEMINI, route.provider)
    }

    @Test
    fun groqIsUsedOnlyWhenIndependentlyEnabledAndConsented() {
        val disabledGroq = ready().copy(enabled = false)
        val route = CloudAiRouterPolicy.select(
            gemini = ready().copy(quotaExhausted = true),
            groq = disabledGroq,
            localQwenReady = true
        )
        assertEquals(CloudTutorProvider.LOCAL_QWEN, route.provider)

        val noConsent = ready().copy(consentGranted = false)
        val blockedRoute = CloudAiRouterPolicy.select(
            gemini = ready().copy(quotaExhausted = true),
            groq = noConsent,
            localQwenReady = true
        )
        assertEquals(CloudTutorProvider.LOCAL_QWEN, blockedRoute.provider)

        // Groq must not become the primary recipient just because Gemini was never configured.
        val noGeminiConfigured = CloudAiRouterPolicy.select(
            gemini = ready().copy(configured = false),
            groq = ready(),
            localQwenReady = true
        )
        assertEquals(CloudTutorProvider.LOCAL_QWEN, noGeminiConfigured.provider)
    }

    @Test
    fun imageRequestsNeverRouteToGroq() {
        val route = CloudAiRouterPolicy.select(
            gemini = ready().copy(enabled = false),
            groq = ready().copy(imageCapable = false),
            localQwenReady = true,
            imageAttached = true
        )
        assertNull(route.provider)
        assertTrue(route.reason.contains("图片不会发送给 Groq"))
    }

    @Test
    fun providerWithoutFreeTierConfirmationIsNeverSelected() {
        val route = CloudAiRouterPolicy.select(
            gemini = ready().copy(freeTierOnlyConfirmed = false),
            groq = ready().copy(freeTierOnlyConfirmed = false),
            localQwenReady = true
        )
        assertEquals(CloudTutorProvider.LOCAL_QWEN, route.provider)
    }

    @Test
    fun quotaExhaustedProviderIsNotSelectedAgain() {
        val route = CloudAiRouterPolicy.select(
            gemini = ready().copy(quotaExhausted = true),
            groq = ready(),
            localQwenReady = true
        )
        assertEquals(CloudTutorProvider.GROQ, route.provider)
        assertTrue(route.reason.contains("Gemini 已达到限额"))
    }

    @Test
    fun bothCloudProvidersBlockedFallsBackToLocalWithoutCloudRetry() {
        val route = CloudAiRouterPolicy.select(
            gemini = ready().copy(quotaExhausted = true),
            groq = ready().copy(quotaExhausted = true),
            localQwenReady = true
        )
        assertEquals(CloudTutorProvider.LOCAL_QWEN, route.provider)
        assertTrue(route.reason.contains("不会继续请求"))
    }

    @Test
    fun noAvailableProviderReturnsExplicitUnavailableRoute() {
        val route = CloudAiRouterPolicy.select(
            gemini = ready().copy(configured = false),
            groq = ready().copy(enabled = false),
            localQwenReady = false
        )
        assertNull(route.provider)
        assertTrue(route.reason.contains("没有已授权且可用"))
    }

    @Test
    fun imageRequestNeverFailsOverToGroqEvenWhenGeminiIsQuotaBlocked() {
        val route = CloudAiRouterPolicy.select(
            gemini = ready().copy(quotaExhausted = true),
            groq = ready(),
            localQwenReady = true,
            imageAttached = true
        )
        assertNull(route.provider)
        assertTrue(route.reason.contains("图片不会发送给 Groq"))
    }

    @Test
    fun unavailableGroqFallsBackLocallyInsteadOfBeingSelectedAgain() {
        val route = CloudAiRouterPolicy.select(
            gemini = ready().copy(temporarilyUnavailable = true),
            groq = ready().copy(temporarilyUnavailable = true),
            localQwenReady = true
        )
        assertEquals(CloudTutorProvider.LOCAL_QWEN, route.provider)
    }


    @Test
    fun temporaryGeminiOutageUsesGroqOnlyWhenGroqIsEligible() {
        val route = CloudAiRouterPolicy.select(
            gemini = ready().copy(temporarilyUnavailable = true),
            groq = ready(),
            localQwenReady = true
        )
        assertEquals(CloudTutorProvider.GROQ, route.provider)
        assertTrue(route.reason.contains("Gemini 暂时不可用"))
    }

}
