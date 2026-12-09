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
    fun allTeachingStagesHaveDistinctPracticalInstructions() {
        val instructions = ItalianLessonStage.values().map { it.instruction }
        assertTrue(instructions.size >= 6)
        assertEquals(instructions.size, instructions.toSet().size)
        instructions.forEach { assertTrue(it.length >= 40) }
    }
}