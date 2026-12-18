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
}
