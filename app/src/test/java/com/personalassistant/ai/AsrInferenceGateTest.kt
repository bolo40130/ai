package com.personalassistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrInferenceGateTest {
    @Test
    fun foregroundActiveCaptureCanBeQueuedForInference() {
        assertTrue(
            AsrInferenceGate.shouldEnqueue(
                activityDestroyed = false,
                activityForeground = true,
                cancelled = false
            )
        )
    }

    @Test
    fun backgroundCaptureCannotBeQueuedForInference() {
        assertFalse(
            AsrInferenceGate.shouldEnqueue(
                activityDestroyed = false,
                activityForeground = false,
                cancelled = false
            )
        )
    }

    @Test
    fun cancelledCaptureCannotBeQueuedForInference() {
        assertFalse(
            AsrInferenceGate.shouldEnqueue(
                activityDestroyed = false,
                activityForeground = true,
                cancelled = true
            )
        )
    }

    @Test
    fun destroyedActivityCannotQueueInference() {
        assertFalse(
            AsrInferenceGate.shouldEnqueue(
                activityDestroyed = true,
                activityForeground = true,
                cancelled = false
            )
        )
    }
}
