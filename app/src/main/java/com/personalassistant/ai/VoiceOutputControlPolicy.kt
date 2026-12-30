package com.personalassistant.ai

/**
 * Pure JVM policy for cloned-voice output controls: speech rate and pitch/tone
 * adjustment.
 *
 * Scope (see `docs/PERF_SCOPE_FREEZE_V1.md`, target F4): the voice remains
 * clone-only; this policy only normalizes rate and pitch requests before the
 * native TTS layer receives them. It does not fine-tune the model, retrain a
 * speaker embedding, or introduce a new voice provider. Null or out-of-range
 * requests fall back to the neutral defaults so a malformed control never
 * reaches synthesis with an unvalidated value.
 *
 * No Android framework import and no native/JNI call; rules are unit-tested on
 * the plain JVM.
 */
internal object VoiceOutputControlPolicy {

    const val RATE_MIN = 0.80
    const val RATE_MAX = 1.20
    const val RATE_DEFAULT = 1.00

    const val PITCH_MIN = -4
    const val PITCH_MAX = 4
    const val PITCH_DEFAULT = 0

    data class VoiceControl(
        val rate: Double,
        val pitchSemitones: Int
    )

    private fun sanitizeRate(rate: Double?): Double =
        if (rate == null) RATE_DEFAULT
        else if (rate < RATE_MIN || rate > RATE_MAX) RATE_DEFAULT
        else rate

    private fun sanitizePitch(pitch: Int?): Int =
        if (pitch == null) PITCH_DEFAULT
        else if (pitch < PITCH_MIN || pitch > PITCH_MAX) PITCH_DEFAULT
        else pitch

    /**
     * Normalize a control request. Null values and values outside the supported
     * range resolve to the neutral defaults; in-range values pass through
     * unchanged.
     */
    fun sanitize(rate: Double?, pitch: Int?): VoiceControl =
        VoiceControl(rate = sanitizeRate(rate), pitchSemitones = sanitizePitch(pitch))

    /** True when the control request is the neutral, unmodified voice. */
    fun isNeutral(control: VoiceControl): Boolean =
        control.rate == RATE_DEFAULT && control.pitchSemitones == PITCH_DEFAULT
}
