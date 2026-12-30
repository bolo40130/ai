package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonRemediationPlanPolicyTest {

    private fun mistake(lessonId: String, index: Int, timestamp: Long, resolved: Boolean = false) =
        ItalianCourseQuizMistake(
            id = "$lessonId-m$index",
            lessonId = lessonId,
            questionIndex = index,
            prompt = "Domanda $index",
            selectedAnswer = "risposta sbagliata",
            correctAnswer = "risposta corretta",
            explanation = "spiegazione",
            timestamp = timestamp,
            resolved = resolved
        )

    @Test
    fun emptyMistakeListProducesNoPlanAndNoGate() {
        val lesson = ItalianCurriculum.lessons.first()
        val plan = LessonRemediationPlanPolicy.build(lesson, emptyList(), listOf("c1"))

        assertFalse(plan.hasUnresolvedMistakes)
        assertTrue(plan.steps.isEmpty())
        assertNull(plan.gateStep)
    }

    @Test
    fun resolvedMistakesAreExcludedFromThePlan() {
        val lesson = ItalianCurriculum.lessons.first()
        val plan = LessonRemediationPlanPolicy.build(
            lesson,
            listOf(mistake(lesson.id, 0, 1L, resolved = true)),
            listOf("c1")
        )

        assertFalse(plan.hasUnresolvedMistakes)
        assertTrue(plan.steps.isEmpty())
    }

    @Test
    fun planOrdersMissedItemsThenCardsThenGateAndDeduplicatesCards() {
        val lesson = ItalianCurriculum.lessons.first()
        val mistakes = listOf(
            mistake(lesson.id, 1, 10L),
            mistake(lesson.id, 0, 20L),
            mistake(lesson.id, 1, 30L)
        )

        val plan = LessonRemediationPlanPolicy.build(lesson, mistakes, listOf("c1", "c2", "c1"))

        val kinds = plan.steps.map { it.kind }
        assertEquals(
            listOf(
                RemediationStepKind.MISSED_QUIZ_ITEM,
                RemediationStepKind.MISSED_QUIZ_ITEM,
                RemediationStepKind.VOCABULARY_CARD_REVIEW,
                RemediationStepKind.VOCABULARY_CARD_REVIEW,
                RemediationStepKind.LESSON_RECHECK_GATE
            ),
            kinds
        )

        val missedIndices = plan.steps
            .filter { it.kind == RemediationStepKind.MISSED_QUIZ_ITEM }
            .map { it.questionIndex }
        assertEquals(listOf(0, 1), missedIndices)

        val cardIds = plan.steps
            .filter { it.kind == RemediationStepKind.VOCABULARY_CARD_REVIEW }
            .map { it.cardIds.single() }
        assertEquals(listOf("c1", "c2"), cardIds)

        assertTrue(plan.hasUnresolvedMistakes)
        assertEquals(lesson.id, plan.gateStep!!.lessonId)
        assertEquals(RemediationStepKind.LESSON_RECHECK_GATE, plan.gateStep!!.kind)
        assertEquals(plan.steps.indices.toList(), plan.steps.map { it.order })
    }

    @Test
    fun mistakesForOtherLessonsAreIgnored() {
        val lesson = ItalianCurriculum.lessons.first()
        val other = ItalianCurriculum.lessons.last()

        val plan = LessonRemediationPlanPolicy.build(
            lesson,
            listOf(mistake(other.id, 0, 1L)),
            emptyList()
        )

        assertTrue(plan.steps.isEmpty())
        assertFalse(plan.hasUnresolvedMistakes)
    }

    @Test
    fun planStepsStayBoundToTheLessonAndKeepDeterministicOrder() {
        val lesson = ItalianCurriculum.lessons.first()
        val mistakes = listOf(
            mistake(lesson.id, 2, 30L),
            mistake(lesson.id, 0, 10L),
            mistake(lesson.id, 2, 20L)
        )

        val plan = LessonRemediationPlanPolicy.build(lesson, mistakes, listOf("c3", "c1", "c3"))

        assertEquals(lesson.id, plan.lessonId)
        assertTrue(plan.hasUnresolvedMistakes)
        plan.steps.forEach { step ->
            assertEquals(lesson.id, step.lessonId)
        }
        assertEquals(plan.steps.indices.toList(), plan.steps.map { it.order })

        val missed = plan.steps.filter { it.kind == RemediationStepKind.MISSED_QUIZ_ITEM }
        assertEquals(listOf(0, 2), missed.map { it.questionIndex })
        assertEquals(RemediationStepKind.LESSON_RECHECK_GATE, plan.steps.last().kind)
    }

    @Test
    fun duplicateCardIdsAreDeduplicatedWhileInputOrderIsPreserved() {
        val lesson = ItalianCurriculum.lessons.first()
        val plan = LessonRemediationPlanPolicy.build(
            lesson,
            listOf(mistake(lesson.id, 0, 1L)),
            listOf("c9", "c1", "c9", "c1", "c2")
        )

        val cardIds = plan.steps
            .filter { it.kind == RemediationStepKind.VOCABULARY_CARD_REVIEW }
            .map { it.cardIds.single() }
        assertEquals(listOf("c9", "c1", "c2"), cardIds)
    }
}
