package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianLessonTeachingPlanTest {
    @Test
    fun savedLessonPromptMatchesTrimmedComposerMessage() {
        val prompt = ItalianLessonTeachingPlan.prompt(
            ItalianCurriculum.lessons.first(),
            ItalianLessonStage.ORIENTATION
        )
        assertTrue(ItalianLessonTeachingPlan.matchesPrompt(prompt, prompt.trim()))
        assertTrue(ItalianLessonTeachingPlan.matchesPrompt("  lesson prompt\n", "lesson prompt"))
        assertFalse(ItalianLessonTeachingPlan.matchesPrompt(null, "lesson prompt"))
        assertFalse(ItalianLessonTeachingPlan.matchesPrompt(" ", "lesson prompt"))
        assertFalse(ItalianLessonTeachingPlan.matchesPrompt("different prompt", "lesson prompt"))
    }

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
        assertEquals(empty, ItalianLessonStageProgress.complete(empty, empty, ItalianLessonStage.GRAMMAR))
        assertEquals(empty, ItalianLessonStageProgress.complete(empty, empty, ItalianLessonStage.ORIENTATION))
        val afterOrientation = ItalianLessonStageProgress.complete(
            empty, setOf(ItalianLessonStage.ORIENTATION), ItalianLessonStage.ORIENTATION
        )
        assertEquals(setOf(ItalianLessonStage.ORIENTATION), afterOrientation)
        val afterDialogue = ItalianLessonStageProgress.complete(
            afterOrientation,
            setOf(ItalianLessonStage.ORIENTATION, ItalianLessonStage.DIALOGUE),
            ItalianLessonStage.DIALOGUE
        )
        assertEquals(
            setOf(ItalianLessonStage.ORIENTATION, ItalianLessonStage.DIALOGUE),
            afterDialogue
        )
        assertEquals(
            afterDialogue,
            ItalianLessonStageProgress.complete(
                afterDialogue,
                setOf(ItalianLessonStage.ORIENTATION, ItalianLessonStage.DIALOGUE),
                ItalianLessonStage.DIALOGUE
            )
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
            completed = ItalianLessonStageProgress.complete(completed, completed + stage, stage)
        }
        assertEquals(ItalianLessonStage.values().toSet(), completed)
        assertEquals(null, ItalianLessonStageProgress.next(completed))
    }

    @Test
    fun stageBackupMustKeepStartedAndCompletedRecordsConsistent() {
        assertTrue(
            ItalianLessonStageProgress.isConsistent(
                setOf(ItalianLessonStage.ORIENTATION),
                setOf(ItalianLessonStage.ORIENTATION, ItalianLessonStage.DIALOGUE)
            )
        )
        assertFalse(
            ItalianLessonStageProgress.isConsistent(
                setOf(ItalianLessonStage.ORIENTATION),
                emptySet()
            )
        )
        assertFalse(
            ItalianLessonStageProgress.isConsistent(
                emptySet(),
                setOf(ItalianLessonStage.GRAMMAR)
            )
        )
        assertFalse(
            ItalianLessonStageProgress.isConsistent(
                setOf(ItalianLessonStage.ORIENTATION),
                setOf(ItalianLessonStage.ORIENTATION, ItalianLessonStage.GRAMMAR)
            )
        )
    }

    @Test
    fun allTeachingStagesHaveDistinctPracticalInstructions() {
        val instructions = ItalianLessonStage.values().map { it.instruction }
        assertTrue(instructions.size >= 6)
        assertEquals(instructions.size, instructions.toSet().size)
        instructions.forEach { assertTrue(it.length >= 40) }
    }
}