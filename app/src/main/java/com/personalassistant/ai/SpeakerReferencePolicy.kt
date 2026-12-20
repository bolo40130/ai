package com.personalassistant.ai

/**
 * Pure JVM policy for multi-clip speaker reference selection and aggregation.
 *
 * Scope (see `docs/PERF_SCOPE_FREEZE_V1.md`, target F1): several short reference
 * clips per speaker may be averaged into a multi-clip reference; this policy
 * owns validation, deterministic ranking, de-duplication and the equal-weight
 * aggregation plan only. It performs no model training, no embedding update and
 * no audio decoding. Chinese (`zh`) and Italian (`it`) profiles stay isolated;
 * a mixed-language profile flag does not exist.
 *
 * The class keeps no Android framework import and no native/JNI call, so the
 * rules remain unit-testable on the plain JVM. Reference audio itself, vault
 * storage and native embedding extraction live in separate device-side layers.
 */
internal object SpeakerReferencePolicy {

    const val LANGUAGE_ZH = "zh"
    const val LANGUAGE_IT = "it"

    /** Languages accepted for a speaker reference profile. */
    val SUPPORTED_LANGUAGES: List<String> = listOf(LANGUAGE_ZH, LANGUAGE_IT)

    /** Valid reference clip duration, seconds. */
    const val MIN_CLIP_SECONDS = 2.0
    const val MAX_CLIP_SECONDS = 20.0

    /** Maximum clips retained and averaged per speaker profile. */
    const val MAX_RETAINED_CLIPS = 3

    /** Silence fraction above which a clip is rejected as too quiet / too broken-up. */
    const val MAX_SILENCE_RATIO = 0.35

    /** Clipping / distorted fraction above which a clip is rejected. */
    const val MAX_CLIPPING_RATIO = 0.05

    data class ReferenceClip(
        val clipId: String,
        val language: String,
        val durationSeconds: Double,
        val silenceRatio: Double,
        val clippingRatio: Double,
        val audioHash: String
    )

    data class ValidationResult(val valid: Boolean, val reason: String?)

    private fun unsupportedLanguage(language: String): Boolean =
        language != LANGUAGE_ZH && language != LANGUAGE_IT

    /**
     * Validate one clip against the per-clip rules. [seenHashes] carries the
     * audio hashes already accepted in the current candidate set so a repeated
     * recording (same hash) is rejected as a duplicate rather than counted
     * twice in the average.
     */
    fun validateClip(clip: ReferenceClip, seenHashes: Set<String> = emptySet()): ValidationResult {
        if (unsupportedLanguage(clip.language)) {
            return ValidationResult(false, "unsupported_language")
        }
        if (clip.durationSeconds < MIN_CLIP_SECONDS || clip.durationSeconds > MAX_CLIP_SECONDS) {
            return ValidationResult(false, "duration_out_of_range")
        }
        if (clip.silenceRatio < 0.0 || clip.silenceRatio > MAX_SILENCE_RATIO) {
            return ValidationResult(false, "excessive_silence")
        }
        if (clip.clippingRatio < 0.0 || clip.clippingRatio > MAX_CLIPPING_RATIO) {
            return ValidationResult(false, "excessive_clipping")
        }
        if (clip.audioHash in seenHashes) {
            return ValidationResult(false, "duplicate_audio_hash")
        }
        return ValidationResult(true, null)
    }

    /**
     * Deterministically rank and keep the best clips for [language].
     *
     * Wrong-language and invalid clips are excluded; repeated audio hashes are
     * excluded after the first occurrence. Only in-range duration enters
     * ranking; stable quality order is lower silence ratio, then lower clipping
     * ratio, then duration, then the clip id as the final tie-break. The
     * retained list is capped at [MAX_RETAINED_CLIPS].
     */
    fun selectClips(clips: List<ReferenceClip>, language: String): List<ReferenceClip> {
        if (unsupportedLanguage(language)) return emptyList()
        val seenHashes = mutableSetOf<String>()
        return clips
            .asSequence()
            .filter { it.language == language }
            .filter { validateClip(it, seenHashes).valid }
            .onEach { seenHashes.add(it.audioHash) }
            .sortedWith(
                compareBy(
                    { it.silenceRatio },
                    { it.clippingRatio },
                    { it.durationSeconds },
                    { it.clipId }
                )
            )
            .take(MAX_RETAINED_CLIPS)
            .toList()
    }

    data class AggregationPlan(
        val valid: Boolean,
        val language: String?,
        val clipIds: List<String>,
        val equalWeight: Boolean
    )

    /**
     * Equal-weight multi-clip average plan for [language]. A single valid clip
     * is allowed (degenerate one-clip average); an empty or all-invalid list is
     * invalid; clips belonging to another language are excluded before the plan
     * is built.
     */
    fun aggregationPlan(clips: List<ReferenceClip>, language: String): AggregationPlan {
        if (unsupportedLanguage(language)) {
            return AggregationPlan(valid = false, language = null, clipIds = emptyList(), equalWeight = false)
        }
        val selected = selectClips(clips, language)
        if (selected.isEmpty()) {
            return AggregationPlan(valid = false, language = null, clipIds = emptyList(), equalWeight = false)
        }
        return AggregationPlan(
            valid = true,
            language = language,
            clipIds = selected.map { it.clipId },
            equalWeight = true
        )
    }

    /**
     * True only when every listed language belongs to `{zh, it}`. An empty set
     * is consistent; no mixed-language profile flag exists and mixing languages
     * inside one profile is never approved here.
     */
    fun languageIsolationConsistent(languages: Set<String>): Boolean =
        languages.all { it == LANGUAGE_ZH || it == LANGUAGE_IT }
}
