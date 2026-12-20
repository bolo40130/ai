package com.personalassistant.ai

/**
 * Stage 0 residency classification and phase grouping for one local-model turn.
 *
 * A cold-start turn includes file validation, engine initialization and
 * conversation creation; a resident turn skips those phases and measures
 * prefill, TTFT, decode and the text total. The two must stay separated so a
 * cold-load duration is never reported to the user as an everyday resident
 * reply latency. All phase durations are nullable: a missing milestone yields
 * `null`, never a fabricated zero.
 */
internal enum class TurnResidency {
    /** Process/model not resident; load phases run before the first answer. */
    COLD_START,

    /** Engine and conversation already resident; only inference phases run. */
    WARM_RESIDENT
}

internal data class TurnMemorySummary(
    val processPssMb: Int,
    val availableMemoryMb: Int,
    val lowMemory: Boolean,
    val thermalLabel: String
)

internal data class TurnProfile(
    val residency: TurnResidency,
    val backend: String,
    val fallbackReason: String?,
    val phases: Map<String, Long?>,
    val memory: TurnMemorySummary?,
    val includesModelLoad: Boolean
)

internal object TurnProfilePolicy {
    const val PHASE_VALIDATION = "fileValidation"
    const val PHASE_ENGINE_INIT = "engineInit"
    const val PHASE_CONVERSATION = "conversationCreation"
    const val PHASE_PREFILL = "prefill"
    const val PHASE_TTFT = "ttft"
    const val PHASE_DECODE = "decode"
    const val PHASE_TEXT_TOTAL = "textTotal"
    const val PHASE_TTS_READY = "ttsSegmentReady"
    const val PHASE_TTS_PLAYBACK = "ttsSegmentPlayback"

    /** Cold-load phases that do not belong to everyday resident inference. */
    fun coldStartPhases(): List<String> = listOf(
        PHASE_VALIDATION, PHASE_ENGINE_INIT, PHASE_CONVERSATION
    )

    /** Resident-inference phases measured when the engine is already loaded. */
    fun residentPhases(): List<String> = listOf(
        PHASE_PREFILL, PHASE_TTFT, PHASE_DECODE, PHASE_TEXT_TOTAL,
        PHASE_TTS_READY, PHASE_TTS_PLAYBACK
    )

    fun classify(engineResident: Boolean, conversationReused: Boolean): TurnResidency =
        if (engineResident) TurnResidency.WARM_RESIDENT else TurnResidency.COLD_START

    /** True when the recorded total includes model loading, not only reply inference. */
    fun includesModelLoad(residency: TurnResidency): Boolean =
        residency == TurnResidency.COLD_START

    fun summarizeMemory(snapshot: ModelDeviceSnapshot): TurnMemorySummary = TurnMemorySummary(
        processPssMb = snapshot.processPssMb,
        availableMemoryMb = snapshot.availableMemoryMb,
        lowMemory = snapshot.lowMemory,
        thermalLabel = ModelPerformanceAdvisor.thermalLabel(snapshot.thermalStatus)
    )

    fun build(
        residency: TurnResidency,
        backend: String,
        fallbackReason: String?,
        phases: Map<String, Long?>,
        memory: TurnMemorySummary?
    ): TurnProfile = TurnProfile(
        residency = residency,
        backend = backend,
        fallbackReason = fallbackReason,
        phases = phases,
        memory = memory,
        includesModelLoad = includesModelLoad(residency)
    )
}
