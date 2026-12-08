package com.personalassistant.ai

/**
 * Serializes the final AudioRecord start operation with asynchronous focus-loss
 * cancellation. Either cancellation wins before start, or it stops an already
 * started recorder; the microphone cannot start after a completed cancellation.
 */
internal class AudioCaptureStartGate {
    private val lock = Any()

    fun startIfActive(isActive: () -> Boolean, startCapture: () -> Unit): Boolean =
        synchronized(lock) {
            if (!isActive()) {
                false
            } else {
                startCapture()
                true
            }
        }

    fun cancel(stopCapture: () -> Unit) {
        synchronized(lock) {
            stopCapture()
        }
    }
}
