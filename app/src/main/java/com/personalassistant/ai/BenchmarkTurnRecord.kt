package com.personalassistant.ai

/**
 * One benchmark turn record. Field names follow the Stage 0 metric dictionary in
 * `docs/PERF_LOCAL_OFFLINE_V1.md`. Every sampled metric is nullable: a missing,
 * cancelled, errored or unavailable sample stays `null` and must never be filled
 * with zero or an estimate.
 */
internal data class BenchmarkTurnRecord(
    val sequence: Int,
    val residency: TurnResidency,
    val sampleId: String,
    val category: BenchmarkSampleCategory,
    val prompt: String,
    // --- Model load and context preparation (cold-start phases on the first turn)
    val fileValidationMs: Long? = null,
    val engineInitMs: Long? = null,
    val conversationCreationMs: Long? = null,
    val contextPrepMs: Long? = null,
    // --- Text reply timing and throughput
    val ttftMs: Long? = null,
    val totalResponseMs: Long? = null,
    val characterCount: Int? = null,
    val charsPerSecond: Double? = null,
    val throughputBasis: String = ThroughputPolicy.BASIS_CHARACTERS,
    val backend: String? = null,
    val fallbackReason: String? = null,
    val cancelled: Boolean = false,
    val error: String? = null,
    // --- Memory and thermal samples (null when the device API could not read them)
    val heapUsedKb: Long? = null,
    val heapPeakKb: Long? = null,
    val nativeHeapKb: Long? = null,
    val processPssKb: Long? = null,
    val availableMemoryMb: Int? = null,
    val lowMemory: Boolean? = null,
    val thermalStatus: Int? = null,
    // --- TTS segment timing
    val ttsFirstSegmentReadyMs: Long? = null,
    val ttsFirstSegmentPlaybackMs: Long? = null,
    val ttsTotalPlaybackMs: Long? = null,
    val ttsSegmentCount: Int? = null
) {
    val hasError: Boolean get() = !error.isNullOrBlank()

    companion object {
        /**
         * Characters-per-second proxy for the turn; `null` without a positive
         * character count or a positive response duration. This basis is never
         * relabeled as token/s.
         */
        fun proxyThroughput(characterCount: Int?, totalResponseMs: Long?): Double? {
            val count = characterCount ?: return null
            val total = totalResponseMs ?: return null
            if (count <= 0 || total <= 0L) return null
            return ThroughputPolicy.charactersPerSecond(count, total)
        }
    }
}
