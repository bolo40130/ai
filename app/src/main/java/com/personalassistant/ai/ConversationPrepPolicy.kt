package com.personalassistant.ai

/**
 * Stage 3 dependency rule for the voice turn: which preparation may overlap the
 * remaining ASR processing, and which work must wait for the final transcript.
 *
 * No speculative model generation may run on a partial transcript. Prompt
 * assembly, the streaming model call and vocabulary capture are transcript-
 * dependent and stay serialized after ASR completes. All heavyweight acquisition
 * still goes through the existing [AppWorkGate] lease; this policy only decides
 * ordering, it never bypasses the gate.
 */
internal object ConversationPrepPolicy {
    enum class PrepStep {
        /** Non-blocking memory context read and reorganization. */
        MEMORY_CONTEXT_READ,

        /** Learning level, topic and system-instruction policy preparation. */
        LEVEL_TOPIC_POLICY,

        /** UI status, cancel flags and ready-data snapshots. */
        UI_STATE_FLAGS,

        /** Existing lease bookkeeping and cancellation handles. */
        LEASE_AND_CANCEL_FLAGS,

        /** Snapshots taken from already-ready data only. */
        READY_DATA_SNAPSHOT,

        /** Assembling the user prompt from the final transcript. */
        PROMPT_ASSEMBLY,

        /** Starting the local model streaming turn. */
        MODEL_STREAM_SEND,

        /** Vocabulary capture and course state advancement. */
        VOCABULARY_CAPTURE
    }

    /** True when the step depends only on ready data and may overlap ASR. */
    fun mayParallelizeWithAsr(step: PrepStep): Boolean = when (step) {
        PrepStep.MEMORY_CONTEXT_READ,
        PrepStep.LEVEL_TOPIC_POLICY,
        PrepStep.UI_STATE_FLAGS,
        PrepStep.LEASE_AND_CANCEL_FLAGS,
        PrepStep.READY_DATA_SNAPSHOT -> true
        PrepStep.PROMPT_ASSEMBLY,
        PrepStep.MODEL_STREAM_SEND,
        PrepStep.VOCABULARY_CAPTURE -> false
    }

    /** Steps that must remain blocked until the complete transcript is available. */
    fun transcriptDependentSteps(): List<PrepStep> =
        PrepStep.entries.filterNot { mayParallelizeWithAsr(it) }
}
