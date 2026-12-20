package com.personalassistant.ai

/**
 * Stage 2 ordered TTS segment record and order-preserving plan builder.
 *
 * The native synthesis and playback engines stay untouched: this pipeline only
 * sequences the segments and records per-segment timing anchors so a synthesis
 * worker and a playback worker can run over the bounded [OrderedBoundedQueue]
 * without reordering Chinese/Italian fragments or mixing speaker embeddings.
 *
 * Segment order follows the [VoiceLanguageSegmenter] output: each language
 * run keeps its own language tag, and the corresponding embedding is selected
 * by the existing voice-profile path. A segment that belongs to an older
 * [epoch] is discarded by the queue rather than played.
 */
internal data class TtsSegment(
    val segmentNo: Int,
    val language: String,
    val text: String,
    val epoch: Long,
    val boundaryReadyAtNanos: Long,
    @Volatile var synthStartAtNanos: Long = 0L,
    @Volatile var synthEndAtNanos: Long = 0L,
    @Volatile var playbackStartAtNanos: Long = 0L,
    @Volatile var playbackEndAtNanos: Long = 0L
) {
    /** Synthesis duration in ms; 0 when the anchor pair is not both recorded. */
    val synthDurationMs: Long
        get() = if (synthStartAtNanos > 0L && synthEndAtNanos > 0L)
            (synthEndAtNanos - synthStartAtNanos).coerceAtLeast(0L) / 1_000_000L else 0L

    /** Playback duration in ms; 0 when the anchor pair is not both recorded. */
    val playbackDurationMs: Long
        get() = if (playbackStartAtNanos > 0L && playbackEndAtNanos > 0L)
            (playbackEndAtNanos - playbackStartAtNanos).coerceAtLeast(0L) / 1_000_000L else 0L
}

internal object VoiceSegmentOrder {
    /**
     * Assign sequential segment numbers while preserving language-run order.
     * Empty/blank fragments are dropped, matching the existing segmenter tests.
     */
    fun plan(
        languageSegments: List<VoiceTextSegment>,
        epoch: Long,
        boundaryReadyAtNanos: Long
    ): List<TtsSegment> {
        var number = 0
        return languageSegments
            .filter { it.text.isNotBlank() }
            .map { segment ->
                TtsSegment(
                    segmentNo = number++,
                    language = segment.language,
                    text = segment.text,
                    epoch = epoch,
                    boundaryReadyAtNanos = boundaryReadyAtNanos
                )
            }
    }
}
