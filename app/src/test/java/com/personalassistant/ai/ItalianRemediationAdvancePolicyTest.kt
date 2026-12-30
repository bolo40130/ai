package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianRemediationAdvancePolicyTest {

    private fun mistake(
        lessonId: String,
        index: Int,
        resolved: Boolean = false,
        id: String = "$lessonId-m$index"
    ) = ItalianCourseQuizMistake(
        id = id,
        lessonId = lessonId,
        questionIndex = index,
        prompt = "Domanda $index",
        selectedAnswer = "risposta sbagliata",
        correctAnswer = "risposta corretta",
        explanation = "spiegazione",
        timestamp = 10L,
        resolved = resolved
    )

    @Test
    fun unresolvedMistakesContinueToGate() {
        val lesson = ItalianCurriculum.lessons.first()
        val mistakes = listOf(mistake(lesson.id, 2))

        val advance = ItalianRemediationAdvancePolicy.afterVocabularyReview(
            lesson.id, mistakes, emptyList()
        )

        assertTrue(advance is RemediationAdvance.ContinueToGate)
        assertEquals(lesson.id, (advance as RemediationAdvance.ContinueToGate).lessonId)
    }

    @Test
    fun resolvedMistakesClosePlan() {
        val lesson = ItalianCurriculum.lessons.first()
        val mistakes = listOf(mistake(lesson.id, 2, resolved = true))

        val advance = ItalianRemediationAdvancePolicy.afterVocabularyReview(
            lesson.id, mistakes, emptyList()
        )

        assertTrue(advance is RemediationAdvance.PlanComplete)
        assertEquals(lesson.id, (advance as RemediationAdvance.PlanComplete).lessonId)
    }

    @Test
    fun noMistakesAtAllClosesPlan() {
        val lesson = ItalianCurriculum.lessons.first()

        val advance = ItalianRemediationAdvancePolicy.afterVocabularyReview(
            lesson.id, emptyList(), emptyList()
        )

        assertTrue(advance is RemediationAdvance.PlanComplete)
    }

    @Test
    fun missingLessonIsUnavailable() {
        val mistakes = listOf(mistake("a1_u999", 0))

        val advance = ItalianRemediationAdvancePolicy.afterVocabularyReview(
            "a1_u999", mistakes, emptyList()
        )

        assertTrue(advance is RemediationAdvance.Unavailable)
    }

    @Test
    fun vocabularyCardsDoNotBlockGate() {
        val lesson = ItalianCurriculum.lessons.first()
        val mistakes = listOf(mistake(lesson.id, 1))
        val vocabulary = listOf(
            VocabularyCard(
                id = "c1",
                italian = "ciao",
                chinese = "你好",
                example = "",
                createdAt = 0L,
                dueAt = 0L,
                intervalDays = 0,
                repetitions = 0,
                lapses = 0,
                easeFactor = 2.5
            )
        )

        val advance = ItalianRemediationAdvancePolicy.afterVocabularyReview(
            lesson.id, mistakes, vocabulary
        )

        assertTrue(advance is RemediationAdvance.ContinueToGate)
    }
}
