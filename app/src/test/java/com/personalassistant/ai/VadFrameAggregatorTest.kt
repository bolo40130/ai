package com.personalassistant.ai

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VadFrameAggregatorTest {
    @Test
    fun mapsSixteenKhzHopsToTwentyMsFrames() {
        val mapper = VadFrameAggregator(
            frameCount = 5,
            sourceSampleRate = 16_000,
            sourceFrameSamples = 320
        )
        listOf(0, 256, 512, 768, 1024).forEach {
            mapper.addHop(it, 256, voiced = true)
        }

        assertArrayEquals(intArrayOf(1, 1, 2, 1, 0), mapper.hopCounts())
        assertArrayEquals(
            booleanArrayOf(true, true, true, true, false),
            mapper.toBooleanArray()
        )
    }

    @Test
    fun mapsResampledHopsBackTo44100HzSourceFrames() {
        val mapper = VadFrameAggregator(
            frameCount = 5,
            sourceSampleRate = 44_100,
            sourceFrameSamples = 882
        )
        listOf(0, 256, 512, 768, 1024).forEach {
            mapper.addHop(it, 256, voiced = true)
        }

        assertArrayEquals(intArrayOf(1, 1, 2, 1, 0), mapper.hopCounts())
        assertArrayEquals(
            booleanArrayOf(true, true, true, true, false),
            mapper.toBooleanArray()
        )
    }

    @Test
    fun emptyFramesAreNeverClassifiedAsSpeech() {
        val mapper = VadFrameAggregator(4, 48_000, 960)
        assertArrayEquals(booleanArrayOf(false, false, false, false), mapper.toBooleanArray())
    }

    @Test
    fun usesAtLeastHalfOfFrameHopsAsSpeech() {
        val mapper = VadFrameAggregator(1, 16_000, 320)
        mapper.addHop(0, 256, voiced = true)
        mapper.addHop(0, 256, voiced = false)
        assertTrue(mapper.toBooleanArray()[0])

        val stricter = VadFrameAggregator(1, 16_000, 320)
        stricter.addHop(0, 256, voiced = false)
        stricter.addHop(0, 256, voiced = true)
        stricter.addHop(0, 256, voiced = false)
        assertFalse(stricter.toBooleanArray()[0])
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidFrameCount() {
        VadFrameAggregator(0, 16_000, 320)
    }
}
