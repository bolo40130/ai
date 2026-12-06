package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelPerformanceProbeAudioTest {
    @Test fun syntheticProbeIsBoundedAndDetectedAsAudio() {
        val samples = ModelPerformanceProbeAudio.syntheticAsrProbeSamples()
        try {
            assertEquals(
                ModelPerformanceProbeAudio.SAMPLE_RATE * ModelPerformanceProbeAudio.DURATION_SECONDS,
                samples.size
            )
            assertTrue(samples.all { it.isFinite() && it in -1.0f..1.0f })
            assertTrue(samples.any { it > 0.01f })
            assertTrue(samples.any { it < -0.01f })
            assertFalse(OfflineSpeechChunker.splitRanges(samples).isEmpty())
        } finally {
            samples.fill(0.0f)
        }
    }
}
