package com.personalassistant.ai

/**
 * Stage 3 ordered ASR segment record, plan builder and cancel-between-segments
 * policy.
 *
 * The Whisper recognizer remains `@Synchronized` and serial; this queue only
 * sequences the already-produced VAD segments. It does not parallelize native
 * decode, does not change `OfflineSpeechChunker` ranges or `stitch()` wording,
 * and never exposes a partial transcript to model generation.
 *
 * Each segment keeps its source sample range into the recorder PCM buffer so
 * the existing per-segment stream create/accept/decode/release and buffer-zero
 * cleanup path can be reused unchanged.
 */
internal data class AsrSegment(
    val segmentNo: Int,
    val range: IntRange,
    val epoch: Long,
    val enqueuedAtMs: Long,
    @Volatile var decodeStartAtMs: Long = 0L,
    @Volatile var decodeEndAtMs: Long = 0L,
    @Volatile var transcript: String = ""
) {
    /** Native decode duration in ms; 0 when the anchor pair is not both recorded. */
    val decodeDurationMs: Long
        get() = if (decodeStartAtMs > 0L && decodeEndAtMs > 0L)
            (decodeEndAtMs - decodeStartAtMs).coerceAtLeast(0L) else 0L

    /** True once a non-blank transcript was produced for this segment. */
    fun hasTranscript(): Boolean = transcript.isNotBlank()
}

internal object AsrSegmentOrder {
    /** Assign sequential segment numbers to VAD ranges, preserving range order. */
    fun plan(ranges: List<IntRange>, epoch: Long, enqueuedAtMs: Long): List<AsrSegment> =
        ranges.mapIndexed { index, range ->
            AsrSegment(
                segmentNo = index,
                range = range,
                epoch = epoch,
                enqueuedAtMs = enqueuedAtMs
            )
        }

    /**
     * Decoder loop guard: continue only while not cancelled. The recognizer
     * still checks the flag between segments and before/after each decode, as
     * the existing engine does; this helper keeps that decision in a testable
     * policy rather than inside native code.
     */
    fun proceed(cancelled: () -> Boolean): Boolean = !cancelled()

    /** Reused unchanged: stitch per-segment transcripts without altering spacing rules. */
    fun stitch(transcripts: List<String>): String = OfflineSpeechChunker.stitch(transcripts)
}
