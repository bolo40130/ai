package com.personalassistant.ai

import kotlin.math.sqrt

/**
 * Energy-based VAD segmentation for offline Whisper. It trims long silences,
 * keeps short pauses inside phrases, and splits long continuous speech near a
 * low-energy frame to bound decoder latency and memory.
 */
object OfflineSpeechChunker {
    private const val FRAME_MS = 20
    private const val MIN_SILENCE_MS = 520
    private const val EDGE_PADDING_MS = 160
    private const val MIN_CHUNK_MS = 420
    private const val MIN_SPEECH_MS = 120
    private const val MAX_CHUNK_MS = 8_000

    /**
     * Compatibility helper for callers/tests that need materialized audio chunks.
     * The inference path uses splitRanges() to avoid retaining every copied chunk.
     */
    fun split(samples: FloatArray, sampleRate: Int = 16_000): List<FloatArray> =
        splitRanges(samples, sampleRate).map { range ->
            samples.copyOfRange(range.first, range.last + 1)
        }

    /**
     * Returns inclusive sample ranges into the original PCM buffer. Only the small
     * range list is retained; Whisper copies and releases one chunk at a time.
     */
    fun splitRanges(samples: FloatArray, sampleRate: Int = 16_000): List<IntRange> {
        require(sampleRate == 16_000)
        if (samples.isEmpty()) return emptyList()
        val frameSize = sampleRate * FRAME_MS / 1000
        val frameCount = (samples.size + frameSize - 1) / frameSize
        val energy = FloatArray(frameCount)
        var peak = 0f
        for (frame in 0 until frameCount) {
            val start = frame * frameSize
            val end = minOf(samples.size, start + frameSize)
            var sum = 0.0
            for (i in start until end) {
                val sample = samples[i]
                require(sample.isFinite() && sample >= -1.0f && sample <= 1.0f) {
                    "Audio contains invalid PCM samples"
                }
                sum += sample * sample
            }
            val rms = sqrt(sum / (end - start)).toFloat()
            energy[frame] = rms
            if (rms > peak) peak = rms
        }
        if (peak < 0.004f) return emptyList()

        val threshold = maxOf(0.006f, peak * 0.035f)
        val silenceFrames = MIN_SILENCE_MS / FRAME_MS
        val padFrames = EDGE_PADDING_MS / FRAME_MS
        val minFrames = MIN_CHUNK_MS / FRAME_MS
        val minSpeechFrames = MIN_SPEECH_MS / FRAME_MS
        val maxFrames = MAX_CHUNK_MS / FRAME_MS

        val spans = mutableListOf<IntRange>()
        var speechStart = -1
        var quietFrames = 0
        for (frame in 0 until frameCount) {
            if (energy[frame] >= threshold) {
                if (speechStart < 0) speechStart = frame
                quietFrames = 0
            } else if (speechStart >= 0) {
                quietFrames++
                if (quietFrames >= silenceFrames) {
                    val end = frame - quietFrames + 1
                    if (end - speechStart >= minSpeechFrames) spans += speechStart..end
                    speechStart = -1
                    quietFrames = 0
                }
            }
        }
        if (speechStart >= 0) {
            val end = frameCount - quietFrames
            if (end - speechStart >= minSpeechFrames) spans += speechStart..end
        }
        if (spans.isEmpty()) return emptyList()

        val ranges = ArrayList<IntRange>(spans.size)
        for (span in spans) {
            var startFrame = maxOf(0, span.first - padFrames)
            val spanEnd = minOf(frameCount, span.last + 1 + padFrames)
            while (startFrame < spanEnd) {
                val proposedEnd = minOf(spanEnd, startFrame + maxFrames)
                var endFrame = proposedEnd
                if (proposedEnd < spanEnd) {
                    // Search only inside the current maximum-length window.
                    // Looking beyond proposedEnd could select a later quiet frame
                    // and silently create a chunk longer than MAX_CHUNK_MS.
                    val searchStart = maxOf(proposedEnd - 50, startFrame + minFrames)
                    val searchEnd = proposedEnd - 1
                    var lowest = Float.MAX_VALUE
                    for (candidate in searchStart..searchEnd) {
                        if (energy[candidate] < lowest) {
                            lowest = energy[candidate]
                            endFrame = candidate
                        }
                    }
                }
                if (endFrame - startFrame >= minSpeechFrames) {
                    val from = startFrame * frameSize
                    val to = minOf(samples.size, endFrame * frameSize)
                    if (to > from) ranges += from..(to - 1)
                }
                if (endFrame <= startFrame) break
                startFrame = endFrame
            }
        }
        return ranges
    }

    fun stitch(transcripts: List<String>): String {
        val output = StringBuilder()
        for (raw in transcripts) {
            val next = raw.trim()
            if (next.isEmpty()) continue
            if (output.isNotEmpty()) {
                val last = output.last()
                val first = next.first()
                val lastIsHan = Character.UnicodeScript.of(last.code) == Character.UnicodeScript.HAN
                val firstIsHan = Character.UnicodeScript.of(first.code) == Character.UnicodeScript.HAN
                val needsSpace = last.isLetterOrDigit() && first.isLetterOrDigit() &&
                    (!lastIsHan || !firstIsHan)
                if (needsSpace) output.append(' ')
            }
            output.append(next)
        }
        return output.toString().trim()
    }
}
