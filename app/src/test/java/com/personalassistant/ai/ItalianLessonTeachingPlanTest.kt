package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianLessonTeachingPlanTest {
    @Test
    fun everyStageProducesLevelBoundedBilingualInteractivePrompt() {
        ItalianCurriculum.lessons.forEach { lesson ->
            ItalianLessonStage.values().forEach { stage ->
                val prompt = ItalianLessonTeachingPlan.prompt(lesson, stage)
                assertTrue(prompt.contains(lesson.level))
                assertTrue(prompt.contains(lesson.title))
                assertTrue(prompt.contains(lesson.grammarFocus))
                assertTrue(prompt.contains(stage.title))
                assertTrue(prompt.contains("等待我回答"))
                assertFalse(prompt.isBlank())
            }
        }
    }

    @Test
    fun lessonStagesMustBeCompletedInOrder() {
        val empty = emptySet<ItalianLessonStage>()
        assertEquals(empty, ItalianLessonStageProgress.complete(empty, ItalianLessonStage.GRAMMAR))
        val afterOrientation = ItalianLessonStageProgress.complete(empty, ItalianLessonStage.ORIENTATION)
        assertEquals(setOf(ItalianLessonStage.ORIENTATION), afterOrientation)
        val afterDialogue = ItalianLessonStageProgress.complete(afterOrientation, ItalianLessonStage.DIALOGUE)
        assertEquals(
            setOf(ItalianLessonStage.ORIENTATION, ItalianLessonStage.DIALOGUE),
            afterDialogue
        )
        assertEquals(
            afterDialogue,
            ItalianLessonStageProgress.complete(afterDialogue, ItalianLessonStage.DIALOGUE)
        )
        assertEquals(
            ItalianLessonStage.GRAMMAR,
            ItalianLessonStageProgress.next(afterDialogue)
        )
    }

    @Test
    fun completedStagesCanBeResumedAndAllSixStagesReachCompletion() {
        var completed = emptySet<ItalianLessonStage>()
        ItalianLessonStage.values().forEach { stage ->
            assertEquals(stage, ItalianLessonStageProgress.next(completed))
            completed = ItalianLessonStageProgress.complete(completed, stage)
        }
        assertEquals(ItalianLessonStage.values().toSet(), completed)
        assertEquals(null, ItalianLessonStageProgress.next(completed))
    }

    @Test
    fun allTeachingStagesHaveDistinctPracticalInstructions() {
        val instructions = ItalianLessonStage.values().map { it.instruction }
        assertTrue(instructions.size >= 6)
        assertEquals(instructions.size, instructions.toSet().size)
        instructions.forEach { assertTrue(it.length >= 40) }
    }
}