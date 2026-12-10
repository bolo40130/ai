package com.personalassistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteFallbackPolicyTest {
    private fun canFallback(
        remote: Boolean = true,
        image: Boolean = false,
        partial: Boolean = false,
        enabled: Boolean = true,
        ready: Boolean = true,
        attempted: Boolean = false
    ) = RemoteFallbackPolicy.shouldFallback(remote, image, partial, enabled, ready, attempted)

    @Test fun fallsBackForRemoteTextFailureWhenLocalModelIsReady() {
        assertTrue(canFallback())
    }

    @Test fun doesNotFallbackWhenImageWouldBeLost() {
        assertFalse(canFallback(image = true))
    }

    @Test fun doesNotReplayAfterPartialRemoteAnswer() {
        assertFalse(canFallback(partial = true))
    }

    @Test fun respectsUserSettingAndLocalModelReadiness() {
        assertFalse(canFallback(enabled = false))
        assertFalse(canFallback(ready = false))
    }

    @Test fun doesNotFallbackForLocalRequestsOrRetryAnAlreadyAttemptedFallback() {
        assertFalse(canFallback(remote = false))
        assertFalse(canFallback(attempted = true))
    }
}
