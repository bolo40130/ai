package com.personalassistant.ai

/** Converts only the captured PCM16 samples, avoiding oversized float audio buffers. */
internal object Pcm16Normalizer {
    fun toFloatArray(samples: ShortArray, length: Int): FloatArray {
        require(length in 0..samples.size) { "PCM sample length is out of bounds" }
        return FloatArray(length) { index -> samples[index] / 32768.0f }
    }
}
