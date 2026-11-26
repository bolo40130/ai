package com.personalassistant.ai

/**
 * Maps TEN VAD's 16 kHz hop decisions onto the preprocessor's source-rate
 * 20 ms analysis frames. Kept Android-free so time alignment is regression-tested
 * on the JVM without loading the native VAD library.
 */
internal class VadFrameAggregator(
    private val frameCount: Int,
    private val sourceSampleRate: Int,
    private val sourceFrameSamples: Int,
    private val targetSampleRate: Int = 16_000
) {
    private val voicedHops = IntArray(frameCount)
    private val totalHops = IntArray(frameCount)

    init {
        require(frameCount > 0)
        require(sourceSampleRate > 0)
        require(sourceFrameSamples > 0)
        require(targetSampleRate > 0)
    }

    fun addHop(targetStartSample: Int, hopSize: Int, voiced: Boolean) {
        require(targetStartSample >= 0)
        require(hopSize > 0)
        val targetCenter = targetStartSample.toLong() + hopSize / 2L
        val sourceCenter = targetCenter * sourceSampleRate / targetSampleRate
        val frameIndex = (sourceCenter / sourceFrameSamples)
            .toInt()
            .coerceIn(0, frameCount - 1)
        totalHops[frameIndex]++
        if (voiced) voicedHops[frameIndex]++
    }

    fun toBooleanArray(minimumVoicedRatio: Double = 0.5): BooleanArray {
        require(minimumVoicedRatio in 0.0..1.0)
        return BooleanArray(frameCount) { index ->
            totalHops[index] > 0 &&
                voicedHops[index].toDouble() / totalHops[index] >= minimumVoicedRatio
        }
    }

    fun hopCounts(): IntArray = totalHops.copyOf()
    fun voicedHopCounts(): IntArray = voicedHops.copyOf()
}
