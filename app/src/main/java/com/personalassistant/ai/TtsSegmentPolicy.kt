package com.personalassistant.ai

/**
 * Stage 3 TTS segment lifecycle rules.
 *
 * The first sentence boundary may start synthesis before the rest of the text
 * arrives; synthesis and playback run on separate workers and playback keeps
 * epoch plus sequence order. The queue stays bounded, and entries from an old
 * epoch (cancel, new utterance, Activity recreation) are discarded rather than
 * played. Actual queue storage remains [OrderedBoundedQueue]; this policy owns
 * the ordering and lifecycle decisions only.
 */
internal object TtsSegmentPolicy {

    /** Maximum retained pending segments; a full queue rejects new offers. */
    const val MAX_QUEUED_SEGMENTS = 4

    const val SYNTH_WORKER = "tts-synth"
    const val PLAYBACK_WORKER = "tts-playback"

    data class Segment(
        val epoch: Long,
        val sequence: Long,
        val text: String
    )

    /** Start the first segment synthesis once a sentence boundary is available. */
    fun mayStartSynthesis(boundaryReached: Boolean, firstSegmentPending: Boolean): Boolean =
        boundaryReached && firstSegmentPending

    /** Playback must stay in the same epoch and strictly increasing sequence order. */
    fun playbackOrderValid(previous: Segment?, next: Segment): Boolean {
        if (previous == null) return next.sequence >= 0L
        return previous.epoch == next.epoch && next.sequence == previous.sequence + 1L
    }

    /** True when the segment belongs to the current stream epoch. */
    fun belongsToEpoch(segment: Segment, currentEpoch: Long): Boolean =
        segment.epoch == currentEpoch

    fun queueCapacity(): Int = MAX_QUEUED_SEGMENTS
}
