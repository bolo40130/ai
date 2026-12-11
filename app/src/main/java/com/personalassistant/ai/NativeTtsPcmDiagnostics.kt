package com.personalassistant.ai

import kotlin.math.abs

/**
 * Validates the actual float32 PCM returned by the native ZONOS3 TTS bridge.
 * Kept independent of Android/JNI so the acceptance conditions are unit-testable.
 */
internal object NativeTtsPcmDiagnostics {
    const val EXPECTED_SAMPLE_RATE_HZ = 44_100
    const val MAX_DURATION_MS = 15_000L
    private const val MIN_PEAK_AMPLITUDE = 0.0001f

    data class Metrics(val sampleCount: Int, val durationMs: Long)

    fun validate(samples: FloatArray, sampleRateHz: Int = EXPECTED_SAMPLE_RATE_HZ): Metrics {
        require(sampleRateHz == EXPECTED_SAMPLE_RATE_HZ) {
            "ZONOS3 PCM must use the expected 44.1 kHz sample rate."
        }
        require(samples.isNotEmpty()) { "ZONOS3 returned empty PCM." }
        require(samples.size.toLong() <= EXPECTED_SAMPLE_RATE_HZ * MAX_DURATION_MS / 1_000L) {
            "Generated PCM exceeds the 15-second utterance limit."
        }
        var peak = 0f
        for (sample in samples) {
            require(sample.isFinite()) { "Generated PCM contains non-finite values." }
            require(sample in -1.0f..1.0f) {
                "Generated PCM contains samples outside the normalized range [-1, 1]."
            }
            peak = maxOf(peak, abs(sample))
        }
        require(peak >= MIN_PEAK_AMPLITUDE) { "Generated PCM is silent or below the usable signal threshold." }
        val durationMs = samples.size.toLong() * 1_000L / sampleRateHz
        require(durationMs > 0L && durationMs <= MAX_DURATION_MS) {
            "Generated PCM duration is outside the supported 1..15000 ms range."
        }
        return Metrics(samples.size, durationMs)
    }
}
