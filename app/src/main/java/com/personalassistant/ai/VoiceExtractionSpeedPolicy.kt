package com.personalassistant.ai

/**
 * Pure JVM policy for speaker feature (embedding) extraction speed.
 *
 * Scope (see `docs/PERF_SCOPE_FREEZE_V1.md`, target F2): keep the existing
 * clone-only model unchanged; this policy fixes the preprocessing/extraction
 * stage order, reuse/cache-skip rules, per-stage and overall time budgets, and
 * scratch-buffer reuse hints. It does not select a model, change a delegate,
 * or decode audio itself. Budgets are planning thresholds, not measured
 * device numbers; every budget conclusion must be backed by same-device timing
 * before any speed claim is made.
 *
 * No Android framework import and no native/JNI call; rules are unit-tested on
 * the plain JVM.
 */
internal object VoiceExtractionSpeedPolicy {

    const val STAGE_RESAMPLE = "resample"
    const val STAGE_NORMALIZE = "normalize"
    const val STAGE_ANALYZE = "analyze"
    const val STAGE_PREPARE_REFERENCE = "prepare_reference"
    const val STAGE_EXTRACT_EMBEDDING = "extract_embedding"

    /** Fixed preprocessing/extraction order, from raw PCM to speaker embedding. */
    fun stageOrder(): List<String> = listOf(
        STAGE_RESAMPLE,
        STAGE_NORMALIZE,
        STAGE_ANALYZE,
        STAGE_PREPARE_REFERENCE,
        STAGE_EXTRACT_EMBEDDING
    )

    /** Per-stage planning budget in ms; an unknown stage reports no stage budget. */
    private val stageBudgetsMs: Map<String, Long> = mapOf(
        STAGE_RESAMPLE to 80L,
        STAGE_NORMALIZE to 60L,
        STAGE_ANALYZE to 120L,
        STAGE_PREPARE_REFERENCE to 150L,
        STAGE_EXTRACT_EMBEDDING to 250L
    )

    /** Overall extraction planning budget in ms (raw PCM through embedding). */
    const val OVERALL_EXTRACTION_BUDGET_MS = 700L

    fun stageBudgetMs(stage: String): Long? = stageBudgetsMs[stage]

    /**
     * Skip re-preparing the reference only when the stored prepared reference
     * and embedding are both valid and their generation markers match. A
     * generation mismatch forces re-preparation even if both artifacts exist.
     */
    fun maySkipPreparedReference(
        preparedReferenceValid: Boolean,
        embeddingValid: Boolean,
        generationMatch: Boolean
    ): Boolean = preparedReferenceValid && embeddingValid && generationMatch

    /**
     * Budget check for one stage. Known stages are checked against their
     * per-stage budget; an unknown stage falls back to the overall extraction
     * budget. Negative elapsed time is coerced to zero before comparison.
     */
    fun withinBudget(elapsedMs: Long, stage: String): Boolean {
        val elapsed = elapsedMs.coerceAtLeast(0L)
        val budget = stageBudgetsMs[stage] ?: OVERALL_EXTRACTION_BUDGET_MS
        return elapsed <= budget
    }

    /** Overall extraction budget check across the whole pipeline. */
    fun withinOverallBudget(elapsedMs: Long): Boolean =
        elapsedMs.coerceAtLeast(0L) <= OVERALL_EXTRACTION_BUDGET_MS

    /**
     * Reuse hint for a mutable scratch PCM buffer. Early waveform stages may
     * reuse one scratch buffer; analysis reads the waveform without owning a
     * mutable buffer, and reference/embedding outputs must keep their own
     * storage. The hint only guides the device orchestration layer; it does
     * not allocate or release any buffer here.
     */
    fun shouldReuseBuffer(stage: String): Boolean = when (stage) {
        STAGE_RESAMPLE,
        STAGE_NORMALIZE -> true
        STAGE_ANALYZE,
        STAGE_PREPARE_REFERENCE,
        STAGE_EXTRACT_EMBEDDING -> false
        else -> false
    }
}
