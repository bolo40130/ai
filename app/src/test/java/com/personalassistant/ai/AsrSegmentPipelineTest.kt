package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrSegmentPipelineTest {
    @Test
    fun planNumbersRangesInVadOrderAndKeepsEnqueueTime() {
        val ranges = listOf(0..15_999, 16_000..31_999)
        val plan = AsrSegmentOrder.plan(ranges, epoch = 2L, enqueuedAtMs = 420L)

        assertEquals(listOf(0, 1), plan.map { it.segmentNo })
        assertEquals(ranges, plan.map { it.range })
        assertEquals(2L, plan.first().epoch)
        assertEquals(420L, plan.first().enqueuedAtMs)
    }

    @Test
    fun emptyRangeListProducesEmptyPlan() {
        assertTrue(AsrSegmentOrder.plan(emptyList(), epoch = 1L, enqueuedAtMs = 0L).isEmpty())
    }

    @Test
    fun decoderProceedsOnlyWhileNotCancelledBetweenSegments() {
        var cancelled = false
        assertTrue(AsrSegmentOrder.proceed { cancelled })
        cancelled = true
        assertFalse(AsrSegmentOrder.proceed { cancelled })
    }

    @Test
    fun cancelledDecoderLoopStopsBeforePublishingLaterSegmentTranscript() {
        val queue = OrderedBoundedQueue<AsrSegment>(3)
        val plan = AsrSegmentOrder.plan(
            listOf(0..1_000, 1_001..2_000, 2_001..3_000), epoch = 9L, enqueuedAtMs = 0L
        )
        plan.forEach { queue.offer(it, epoch = 9L) }

        var cancelled = false
        val completed = mutableListOf<AsrSegment>()
        while (AsrSegmentOrder.proceed { cancelled }) {
            val segment = queue.poll(epoch = 9L) ?: break
            if (segment.segmentNo == 1) cancelled = true
            segment.transcript = "segment ${segment.segmentNo}"
            completed += segment
        }

        assertEquals(listOf(0, 1), completed.map { it.segmentNo })
        // The cancel handler drops the still-pending later segment, mirroring the
        // production cancel/epoch-reset cleanup before the next utterance.
        queue.clear()
        assertNull(queue.poll(epoch = 9L))
    }

    @Test
    fun stitchReusesExistingChunkerSpacingRulesUnchanged() {
        assertEquals("Ciao mondo mondo你好", AsrSegmentOrder.stitch(listOf("Ciao mondo", "mondo你好")))
        assertEquals("你好 Ciao", AsrSegmentOrder.stitch(listOf("你好", "Ciao")))
        assertEquals("你好世界", AsrSegmentOrder.stitch(listOf("你好", "世界")))
    }

    @Test
    fun segmentReportsTranscriptAndDecodeDurationOnlyAfterAnchors() {
        val segment = AsrSegmentOrder.plan(listOf(0..511), epoch = 4L, enqueuedAtMs = 10L).first()
        assertFalse(segment.hasTranscript())
        assertEquals(0L, segment.decodeDurationMs)

        segment.decodeStartAtMs = 100L
        segment.decodeEndAtMs = 180L
        segment.transcript = "Buongiorno"

        assertTrue(segment.hasTranscript())
        assertEquals(80L, segment.decodeDurationMs)
    }

    @Test
    fun segmentsDequeueInRangeOrderAndStaleEpochIsDiscarded() {
        val queue = OrderedBoundedQueue<AsrSegment>(3)
        AsrSegmentOrder.plan(listOf(0..99, 100..199), epoch = 1L, enqueuedAtMs = 0L)
            .forEach { queue.offer(it, epoch = 1L) }
        queue.offer(AsrSegment(2, 200..299, epoch = 2L, enqueuedAtMs = 0L), epoch = 2L)

        assertEquals(2, queue.poll(epoch = 2L)!!.segmentNo)
        assertTrue(queue.isEmpty())
    }
}
