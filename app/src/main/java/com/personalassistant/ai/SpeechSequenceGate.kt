package com.personalassistant.ai

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Per-response fail-closed gate for queued speech segments.
 * A synthesis or playback failure aborts only speech, not the text response.
 */
internal class SpeechSequenceGate {
    private val aborted = AtomicBoolean(false)

    fun canContinue(): Boolean = !aborted.get()

    fun abort() {
        aborted.set(true)
    }
}
