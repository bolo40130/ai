package com.personalassistant.ai

/**
 * Runtime Gemini-to-Groq failover is permitted only for an explicit quota response
 * or a transient HTTP service failure. Configuration/authentication/client errors
 * must remain visible and must not trigger a second cloud recipient.
 */
internal object CloudProviderFailoverPolicy {
    fun mayFailoverToGroq(
        failure: CloudProviderFailure,
        hasPartialResponse: Boolean,
        imageAttached: Boolean
    ): Boolean =
        failure.provider == CloudTutorProvider.GEMINI &&
            !hasPartialResponse &&
            !imageAttached &&
            failure.fallbackEligible
}
