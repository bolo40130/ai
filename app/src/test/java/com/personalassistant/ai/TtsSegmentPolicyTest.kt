package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsSegmentPolicyTest {

    private fun segment(epoch: Long, sequence: Long) =
        TtsSegmentPolicy.Segment(epoch = epoch, sequence = sequence, text = "segment $sequence")

    @Test
    fun synthesisStartsOnlyAtSentenceBoundaryWithPendingFirstSegment() {
        assertTrue(TtsSegmentPolicy.mayStartSynthesis(boundaryReached = true, firstSegmentPending = true))
        assertFalse(TtsSegmentPolicy.mayStartSynthesis(boundaryReached = false, firstSegmentPending = true))
        assertFalse(TtsSegmentPolicy.mayStartSynthesis(boundaryReached = true, firstSegmentPending = false))
    }

    @Test
    fun playbackKeepsEpochAndSequenceOrder() {
        assertTrue(TtsSegmentPolicy.playbackOrderValid(null, segment(epoch = 1L, sequence = 0L)))
        assertTrue(TtsSegmentPolicy.playbackOrderValid(segment(1L, 0L), segment(1L, 1L)))
        assertTrue(TtsSegmentPolicy.playbackOrderValid(segment(1L, 1L), segment(1L, 2L)))
        assertFalse(TtsSegmentPolicy.playbackOrderValid(segment(1L, 0L), segment(2L, 1L)))
        assertFalse(TtsSegmentPolicy.playbackOrderValid(segment(1L, 0L), segment(1L, 2L)))
    }

    @Test
    fun staleEpochSegmentsAreDiscardedByPolicy() {
        assertTrue(TtsSegmentPolicy.belongsToEpoch(segment(9L, 0L), currentEpoch = 9L))
        assertFalse(TtsSegmentPolicy.belongsToEpoch(segment(9L, 0L), currentEpoch = 10L))
    }

    @Test
    fun queueCapacityIsBoundedAndWorkersAreSeparate() {
        assertEquals(TtsSegmentPolicy.MAX_QUEUED_SEGMENTS, TtsSegmentPolicy.queueCapacity())
        assertEquals("tts-synth", TtsSegmentPolicy.SYNTH_WORKER)
        assertEquals("tts-playback", TtsSegmentPolicy.PLAYBACK_WORKER)
    }
}
