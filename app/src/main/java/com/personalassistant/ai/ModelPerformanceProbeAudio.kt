package com.personalassistant.ai

/**
 * Deterministic, non-speech PCM used only to exercise the local Whisper runtime.
 * It is never played, persisted, or sent to a network service.
 */
internal object ModelPerformanceProbeAudio {
    const val SAMPLE_RATE = 16_000
    const val DURATION_SECONDS = 2

    fun syntheticAsrProbeSamples(): FloatArray {
        val sampleCount = SAMPLE_RATE * DURATION_SECONDS
        return FloatArray(sampleCount) { index ->
            val time = index.toDouble() / SAMPLE_RATE
            val frequency = 150.0 + 40.0 * kotlin.math.sin(2.0 * Math.PI * 2.0 * time)
            val phase = 2.0 * Math.PI * frequency * time
            (0.08 * (
                kotlin.math.sin(phase) +
                    0.4 * kotlin.math.sin(phase * 2.0) +
                    0.2 * kotlin.math.sin(phase * 3.0)
                )).toFloat().coerceIn(-1.0f, 1.0f)
        }
    }
}
