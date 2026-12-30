package com.personalassistant.ai

/**
 * Pure JVM planning budget for the offline voice conversation link.
 *
 * This policy separates first-sentence latency from steady-state completion.
 * All numbers produced here are planning estimates or arithmetic over supplied
 * measured milestones; they are not ROG Phone 7 measurements. Missing native
 * timing must remain null at the device layer rather than being filled from a
 * paper assumption.
 */
internal object VoiceLatencyBudgetPolicy {
    data class PhaseEstimate(val lowMs: Long, val highMs: Long) {
        init {
            require(lowMs >= 0L && highMs >= lowMs) { "invalid_phase_estimate" }
        }
    }

    data class PhaseWallTime(val phase: String, val wallMs: Long)

    data class TurnInput(
        val asrPreprocessMs: Long,
        val asrRecognizeMs: Long,
        val preparationMs: Long,
        val preparationOverlapsAsr: Boolean,
        val llmFirstChunkMs: Long,
        val ttsFirstSegmentReadyMs: Long,
        val ttsPlaybackStartMs: Long,
        val llmRemainingMs: Long = 0L,
        val ttsRemainingMs: Long = 0L,
        val audioSeconds: Double = 0.0
    ) {
        init {
            require(
                asrPreprocessMs >= 0 && asrRecognizeMs >= 0 && preparationMs >= 0 &&
                    llmFirstChunkMs >= 0 && ttsFirstSegmentReadyMs >= 0 &&
                    ttsPlaybackStartMs >= 0 && llmRemainingMs >= 0 && ttsRemainingMs >= 0 &&
                    audioSeconds >= 0.0
            ) { "negative_latency_input" }
        }
    }

    data class FirstSentenceResult(
        val wallMs: Long,
        val phases: List<PhaseWallTime>,
        val preparationWallMs: Long,
        val overlapApplied: Boolean
    )

    private fun preparationWallMs(input: TurnInput): Long {
        if (!input.preparationOverlapsAsr) return input.preparationMs
        return (input.preparationMs - input.asrRecognizeMs).coerceAtLeast(0L)
    }

    fun firstSentence(input: TurnInput): FirstSentenceResult {
        val prepWall = preparationWallMs(input)
        val phases = listOf(
            PhaseWallTime("asr_preprocess", input.asrPreprocessMs),
            PhaseWallTime("asr_recognize", input.asrRecognizeMs),
            PhaseWallTime("preparation", prepWall),
            PhaseWallTime("llm_first_chunk", input.llmFirstChunkMs),
            PhaseWallTime("tts_first_segment_ready", input.ttsFirstSegmentReadyMs),
            PhaseWallTime("tts_playback_start", input.ttsPlaybackStartMs)
        )
        val wallMs = phases.sumOf { it.wallMs }
        return FirstSentenceResult(
            wallMs = wallMs,
            phases = phases,
            preparationWallMs = prepWall,
            overlapApplied = input.preparationOverlapsAsr
        )
    }

    /**
     * After the first sentence starts, remaining LLM generation and remaining
     * TTS work overlap. The later of the two determines steady-state completion.
     */
    fun steadyStateCompletionMs(firstSentenceMs: Long, input: TurnInput): Long =
        firstSentenceMs + maxOf(input.llmRemainingMs, input.ttsRemainingMs)

    /**
     * Real-time factor for TTS: synthesis seconds divided by generated audio
     * seconds. RTF below 1.0 means synthesis keeps up with playback. Returns
     * null when no audio duration is available, so a missing measurement is
     * never reported as a speed result.
     */
    fun ttsRtf(synthesisMs: Long, audioSeconds: Double): Double? {
        if (synthesisMs < 0L || audioSeconds <= 0.0) return null
        return (synthesisMs / 1_000.0) / audioSeconds
    }

    fun classifyFirstSentence(wallMs: Long): String = when {
        wallMs <= 1_500L -> "快速"
        wallMs <= 3_000L -> "目标区间"
        else -> "需要优化"
    }

    /**
     * Conservative planning ranges for a short Italian restaurant or everyday
     * phrase on an unspecified Snapdragon 8 Gen2 baseline. These are scenario
     * budgets for harness design, not measured ZONOS3/Qwen3/Whisper results.
     */
    object PlanningAssumptions {
        val asrPreprocess = PhaseEstimate(50L, 150L)
        val asrRecognize = PhaseEstimate(300L, 900L)
        val preparation = PhaseEstimate(0L, 120L)
        val llmFirstChunk = PhaseEstimate(200L, 700L)
        val ttsFirstSegmentReady = PhaseEstimate(300L, 900L)
        val ttsPlaybackStart = PhaseEstimate(50L, 150L)

        fun firstSentenceRange(): Pair<Long, Long> {
            val low = asrPreprocess.lowMs + asrRecognize.lowMs + preparation.lowMs +
                llmFirstChunk.lowMs + ttsFirstSegmentReady.lowMs + ttsPlaybackStart.lowMs
            val high = asrPreprocess.highMs + asrRecognize.highMs + preparation.highMs +
                llmFirstChunk.highMs + ttsFirstSegmentReady.highMs + ttsPlaybackStart.highMs
            return low to high
        }
    }
}
