package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianLessonStageProgressTest {
    private val stages = ItalianLessonStage.values()

    @Test
    fun onlyOrientationCanStartWithNoCompletedStages() {
        assertTrue(ItalianLessonStageProgress.canStart(emptySet(), stages.first()))
        stages.drop(1).forEach { stage ->
            assertFalse(ItalianLessonStageProgress.canStart(emptySet(), stage))
        }
        assertEquals(stages.first(), ItalianLessonStageProgress.next(emptySet()))
    }

    @Test
    fun aStageCannotBeCompletedBeforeItWasStarted() {
        val completed = ItalianLessonStageProgress.complete(
            completed = emptySet(),
            started = emptySet(),
            stage = stages.first()
        )
        assertTrue(completed.isEmpty())
    }

    @Test
    fun openingAnEligibleStageDoesNotCountAsStartedOrCompletable() {
        val first = stages.first()
        assertTrue(ItalianLessonStageProgress.canStart(emptySet(), first))
        val completedBeforeTutorReply = ItalianLessonStageProgress.complete(
            completed = emptySet(),
            started = emptySet(),
            stage = first
        )
        assertTrue(completedBeforeTutorReply.isEmpty())
    }

    @Test
    fun completingStartedStageUnlocksExactlyTheNextStage() {
        val first = stages.first()
        val completed = ItalianLessonStageProgress.complete(
            completed = emptySet(),
            started = setOf(first),
            stage = first
        )
        assertEquals(setOf(first), completed)
        assertEquals(stages.getOrNull(1), ItalianLessonStageProgress.next(completed))
        stages.drop(2).forEach { stage ->
            assertFalse(ItalianLessonStageProgress.canStart(completed, stage))
        }
    }

    @Test
    fun repeatedCompletionIsIdempotent() {
        val first = stages.first()
        val once = ItalianLessonStageProgress.complete(emptySet(), setOf(first), first)
        val twice = ItalianLessonStageProgress.complete(once, setOf(first), first)
        assertEquals(once, twice)
    }

    @Test
    fun inconsistentImportedStageHistoryIsRejected() {
        val first = stages.first()
        val second = stages[1]
        assertFalse(ItalianLessonStageProgress.isConsistent(
            completed = setOf(second),
            started = setOf(second)
        ))
        assertFalse(ItalianLessonStageProgress.isConsistent(
            completed = setOf(first),
            started = emptySet()
        ))
        assertTrue(ItalianLessonStageProgress.isConsistent(
            completed = setOf(first),
            started = setOf(first, second)
        ))
    }

    @Test
    fun allCompletedStagesLeaveNoNextStage() {
        val completed = stages.toSet()
        assertNull(ItalianLessonStageProgress.next(completed))
        assertTrue(ItalianLessonStageProgress.isConsistent(completed, completed))
    }
}
