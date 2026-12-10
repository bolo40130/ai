package com.personalassistant.ai

/**
 * Validates the actual float32 PCM returned by the native ZONOS3 TTS bridge.
 * Kept independent of Android/JNI so the acceptance conditions are unit-testable.
 */
internal object NativeTtsPcmDiagnostics {
    data class Metrics(val sampleCount: Int, val durationMs: Long)

    fun validate(samples: FloatArray, sampleRateHz: Int = 44_100): Metrics {
        require(sampleRateHz > 0) { "PCM sample rate must be positive." }
        require(samples.isNotEmpty()) { "ZONOS3 returned empty PCM." }
        require(samples.all { it.isFinite() }) { "Generated PCM contains non-finite values." }
        require(samples.all { it in -1.0f..1.0f }) { "Generated PCM contains samples outside the normalized range [-1, 1]." }
        require(samples.any { it != 0f }) { "Generated PCM is silent." }
        val durationMs = samples.size.toLong() * 1_000L / sampleRateHz
        require(durationMs > 0L) { "Generated PCM duration is invalid." }
        return Metrics(samples.size, durationMs)
    }
}
