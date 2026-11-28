package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class Pcm16NormalizerTest {
    @Test
    fun convertsPcm16ToNormalizedFloatSamples() {
        val result = Pcm16Normalizer.toFloatArray(shortArrayOf(Short.MIN_VALUE, 0, Short.MAX_VALUE), 3)
        assertEquals(-1.0f, result[0], 0.000001f)
        assertEquals(0.0f, result[1], 0.000001f)
        assertEquals(32767 / 32768.0f, result[2], 0.000001f)
    }

    @Test
    fun convertsOnlyTheCapturedPrefix() {
        val result = Pcm16Normalizer.toFloatArray(shortArrayOf(100, 200, 300, 400), 2)
        assertEquals(2, result.size)
        assertEquals(100 / 32768.0f, result[0], 0.000001f)
        assertEquals(200 / 32768.0f, result[1], 0.000001f)
    }

    @Test
    fun rejectsInvalidCapturedLength() {
        assertThrows(IllegalArgumentException::class.java) {
            Pcm16Normalizer.toFloatArray(shortArrayOf(1, 2), 3)
        }
    }
}
