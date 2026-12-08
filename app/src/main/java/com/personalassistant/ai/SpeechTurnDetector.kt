package com.personalassistant.ai

/**
 * Endpoint detector for half-duplex voice turns. A turn ends only after speech
 * has been observed and then remained quiet for the configured hangover.
 */
internal class SpeechTurnDetector(
    sampleRate: Int = 16_000,
    silenceDurationMs: Int = 900,
    minimumSpeechDurationMs: Int = 240
) {
    private val silenceLimit = sampleRate.toLong() * silenceDurationMs / 1000L
    private val speechMinimum = sampleRate.toLong() * minimumSpeechDurationMs / 1000L
    private var voicedSamples = 0L
    private var silentSamples = 0L
    var speechStarted: Boolean = false
        private set

    init {
        require(sampleRate > 0)
        require(silenceDurationMs in 200..5_000)
        require(minimumSpeechDurationMs in 80..2_000)
    }

    /** Returns true exactly when a previously-started speech turn reaches its silence endpoint. */
    fun accept(voiced: Boolean, sampleCount: Int): Boolean {
        require(sampleCount > 0)
        if (voiced) {
            voicedSamples += sampleCount
            silentSamples = 0L
            if (voicedSamples >= speechMinimum) speechStarted = true
        } else if (speechStarted) {
            silentSamples += sampleCount
        }
        return speechStarted && silentSamples >= silenceLimit
    }
}

/** Lightweight fallback used only when the optional neural TEN VAD library is unavailable. */
internal object VoiceEnergyGate {
    fun isVoiced(frame: ShortArray, minimumRms: Double = 0.012): Boolean {
        require(frame.isNotEmpty())
        require(minimumRms.isFinite() && minimumRms in 0.0..1.0)
        var sumSquares = 0.0
        frame.forEach { sample ->
            val normalized = sample / 32768.0
            sumSquares += normalized * normalized
        }
        return kotlin.math.sqrt(sumSquares / frame.size) >= minimumRms
    }
}
