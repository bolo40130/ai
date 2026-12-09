package com.personalassistant.ai

import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineSpeechChunkerBoundaryTest {
    @Test
    fun lowEnergyFrameAfterEightSecondBoundaryCannotExtendChunkPastLimit() {
        val sampleRate = 16_000
        val samples = FloatArray(sampleRate * 18) { index ->
            val frame = index / (sampleRate / 50) // 20 ms frames
            val amplitude = if (frame == 430) 0.02f else 0.20f
            if (index % 2 == 0) amplitude else -amplitude
        }

        val ranges = OfflineSpeechChunker.splitRanges(samples)

        assertTrue("Long speech should be split into multiple chunks", ranges.size > 1)
        assertTrue(
            "Every Whisper chunk must stay within the configured eight-second limit",
            ranges.all { range -> range.last - range.first + 1 <= sampleRate * 8 }
        )
    }
}
