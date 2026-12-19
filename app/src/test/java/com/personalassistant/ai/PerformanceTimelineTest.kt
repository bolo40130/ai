package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceTimelineTest {
    private var clock = 0L
    private fun timeline() = PerformanceTimeline { clock }

    @Test
    fun queueWaitIsWorkerStartMinusRequestQueued() {
        val timeline = timeline()
        timeline.mark(PerformanceTimeline.Milestone.REQUEST_QUEUED)
        clock = 120L
        timeline.mark(PerformanceTimeline.Milestone.WORKER_START)
        assertEquals(120L, timeline.queueWaitMs())
    }

    @Test
    fun missingMilestoneProducesNullInsteadOfNegativeDuration() {
        val timeline = timeline()
        timeline.mark(PerformanceTimeline.Milestone.REQUEST_QUEUED)
        assertNull(timeline.inferenceToFirstChunkMs())
        assertNull(timeline.firstChunkToDoneMs())
        assertNull(timeline.totalFromQueuedMs())
    }

    @Test
    fun elapsedIsClampedToNonNegative() {
        val timeline = timeline()
        timeline.mark(PerformanceTimeline.Milestone.WORKER_START)
        clock = 10L
        timeline.mark(PerformanceTimeline.Milestone.FIRST_CHUNK)
        clock = 4L
        timeline.mark(PerformanceTimeline.Milestone.GENERATION_DONE)
        assertEquals(0L, timeline.firstChunkToDoneMs())
    }

    @Test
    fun repeatedMarkKeepsFirstTime() {
        val timeline = timeline()
        timeline.mark(PerformanceTimeline.Milestone.WORKER_START)
        clock = 500L
        timeline.mark(PerformanceTimeline.Milestone.WORKER_START)
        // A missing endpoint milestone stays null; the repeated mark keeps the first timestamp.
        assertNull(timeline.elapsed(
            PerformanceTimeline.Milestone.WORKER_START,
            PerformanceTimeline.Milestone.REQUEST_QUEUED
        ))
        assertEquals(0L, timeline.absolute(PerformanceTimeline.Milestone.WORKER_START))
        assertTrue(timeline.present(PerformanceTimeline.Milestone.WORKER_START))
    }

    @Test
    fun firstChunkToDoneRequiresBothChunkAndDoneMarks() {
        val timeline = timeline()
        timeline.mark(PerformanceTimeline.Milestone.REQUEST_QUEUED)
        clock = 30L
        timeline.mark(PerformanceTimeline.Milestone.FIRST_CHUNK)
        assertNull(timeline.firstChunkToDoneMs())
        clock = 90L
        timeline.mark(PerformanceTimeline.Milestone.GENERATION_DONE)
        assertEquals(60L, timeline.firstChunkToDoneMs())
    }

    @Test
    fun stage0ColdLoadPhasesMeasureBetweenMarkedMilestones() {
        val timeline = timeline()
        timeline.mark(PerformanceTimeline.Milestone.FILE_VALIDATION_START)
        clock = 30L
        timeline.mark(PerformanceTimeline.Milestone.FILE_VALIDATION_END)
        assertEquals(30L, timeline.fileValidationMs())

        timeline.mark(PerformanceTimeline.Milestone.ENGINE_INIT_START)
        clock = 120L
        timeline.mark(PerformanceTimeline.Milestone.ENGINE_INIT_END)
        assertEquals(90L, timeline.engineInitMs())

        timeline.mark(PerformanceTimeline.Milestone.CONVERSATION_START)
        clock = 150L
        timeline.mark(PerformanceTimeline.Milestone.CONVERSATION_END)
        assertEquals(30L, timeline.conversationCreationMs())
    }

    @Test
    fun stage0ResidentPhasesMeasurePrefillDecodeAndTtsMilestones() {
        val timeline = timeline()
        timeline.mark(PerformanceTimeline.Milestone.REQUEST_QUEUED)
        clock = 40L
        timeline.mark(PerformanceTimeline.Milestone.PREFILL_START)
        clock = 90L
        timeline.mark(PerformanceTimeline.Milestone.PREFILL_END)
        assertEquals(50L, timeline.prefillMs())

        clock = 130L
        timeline.mark(PerformanceTimeline.Milestone.FIRST_CHUNK)
        clock = 300L
        timeline.mark(PerformanceTimeline.Milestone.GENERATION_DONE)
        assertEquals(170L, timeline.decodeMs())

        clock = 220L
        timeline.mark(PerformanceTimeline.Milestone.TTS_SEGMENT_READY)
        clock = 260L
        timeline.mark(PerformanceTimeline.Milestone.TTS_SEGMENT_PLAYED)
        assertEquals(220L, timeline.ttsSegmentReadyMs())
        assertEquals(260L, timeline.ttsSegmentPlaybackMs())
    }

    @Test
    fun missingPhaseEndpointProducesNullWithoutNegativeOrFabricatedDuration() {
        val timeline = timeline()
        timeline.mark(PerformanceTimeline.Milestone.PREFILL_START)
        assertNull(timeline.prefillMs())
        assertNull(timeline.decodeMs())
        assertNull(timeline.ttsSegmentReadyMs())
        assertNull(timeline.ttsSegmentPlaybackMs())
    }
}
