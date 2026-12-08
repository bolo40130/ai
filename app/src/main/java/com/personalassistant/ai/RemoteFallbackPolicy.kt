package com.personalassistant.ai

/**
 * Guardrails for switching a failed remote text-tutor request to the on-device model.
 * Image requests and partially streamed answers must never be replayed as plain text.
 */
internal object RemoteFallbackPolicy {
    fun shouldFallback(
        remoteProvider: Boolean,
        imageAttached: Boolean,
        hasPartialResponse: Boolean,
        fallbackEnabled: Boolean,
        localModelReady: Boolean,
        alreadyAttempted: Boolean
    ): Boolean =
        remoteProvider &&
            !imageAttached &&
            !hasPartialResponse &&
            fallbackEnabled &&
            localModelReady &&
            !alreadyAttempted
}
