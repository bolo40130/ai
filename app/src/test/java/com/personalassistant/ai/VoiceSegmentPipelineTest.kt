package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceSegmentPipelineTest {
    private fun segments(vararg pairs: Pair<String, String>) =
        pairs.map { VoiceTextSegment(it.first, it.second) }

    @Test
    fun planPreservesChineseItalianFragmentOrderAndNumbers() {
        val segments = segments("zh" to "你好，", "it" to "Ciao come stai?")
        val plan = VoiceSegmentOrder.plan(segments, epoch = 7L, boundaryReadyAtNanos = 1_000L)

        assertEquals(listOf("zh", "it"), plan.map { it.language })
        assertEquals(listOf(0, 1), plan.map { it.segmentNo })
        assertEquals(7L, plan.first().epoch)
        assertEquals("你好，", plan.first().text)
        assertEquals("Ciao come stai?", plan.last().text)
    }

    @Test
    fun blankFragmentsAreDroppedBeforeNumbering() {
        val segments = segments("zh" to "   ", "it" to "Grazie", "zh" to "　")
        val plan = VoiceSegmentOrder.plan(segments, epoch = 3L, boundaryReadyAtNanos = 0L)
        assertEquals(1, plan.size)
        assertEquals(0, plan.first().segmentNo)
        assertEquals("it", plan.first().language)
    }

    @Test
    fun timingAnchorsReportZeroUntilBothEndpointsAreRecorded() {
        val segment = VoiceSegmentOrder.plan(
            segments("it" to "Pronto"), epoch = 1L, boundaryReadyAtNanos = 0L
        ).first()

        assertEquals(0L, segment.synthDurationMs)
        assertEquals(0L, segment.playbackDurationMs)

        segment.synthStartAtNanos = 1_000_000L
        segment.synthEndAtNanos = 3_000_000L
        segment.playbackStartAtNanos = 3_500_000L
        segment.playbackEndAtNanos = 6_000_000L

        assertEquals(2L, segment.synthDurationMs)
        assertEquals(2L, segment.playbackDurationMs)
        assertTrue(segment.boundaryReadyAtNanos >= 0L)
    }

    @Test
    fun segmentsFlowThroughBoundedQueueWithoutReordering() {
        val queue = OrderedBoundedQueue<TtsSegment>(2)
        val plan = VoiceSegmentOrder.plan(
            segments("zh" to "你好", "it" to "Ciao"), epoch = 5L, boundaryReadyAtNanos = 0L
        )
        plan.forEach { assertTrue(queue.offer(it, epoch = 5L)) }

        assertEquals(0, queue.poll(epoch = 5L)!!.segmentNo)
        assertEquals(1, queue.poll(epoch = 5L)!!.segmentNo)
    }
}
