package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianRemediationRecheckPolicyTest {

    private fun mistake(
        lessonId: String,
        index: Int,
        id: String = "$lessonId-m$index",
        resolved: Boolean = false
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
    fun allMissedQuestionsCorrectResolveAndClosePlan() {
        val lesson = ItalianCurriculum.lessons.first()
        val q0 = lesson.questions.indices.first()
        val q1 = lesson.questions.indices.drop(1).first()
        val mistakes = listOf(mistake(lesson.id, q0), mistake(lesson.id, q1))

        // Both questions answered correctly this attempt -> no wrongAnswers.
        val result = ItalianRemediationRecheckPolicy.afterRecheck(
            lessonId = lesson.id,
            passed = true,
            correctAnswers = lesson.questions.size,
            totalQuestions = lesson.questions.size,
            wrongAnswers = emptyList(),
            mistakes = mistakes
        )

        assertEquals(setOf("${lesson.id}-m$q0", "${lesson.id}-m$q1"), result.resolvedMistakeIds.toSet())
        assertTrue(result.planClosed)
        assertTrue(result.remainingMistakes.isEmpty())
        assertTrue(result.passed)
    }

    @Test
    fun stillWrongQuestionStaysOpen() {
        val lesson = ItalianCurriculum.lessons.first()
        val q0 = lesson.questions.indices.first()
        val q1 = lesson.questions.indices.drop(1).first()
        val mistakes = listOf(mistake(lesson.id, q0), mistake(lesson.id, q1))

        // q1 answered wrong again; q0 correct.
        val result = ItalianRemediationRecheckPolicy.afterRecheck(
            lessonId = lesson.id,
            passed = false,
            correctAnswers = lesson.questions.size - 1,
            totalQuestions = lesson.questions.size,
            wrongAnswers = listOf(q1 to 0),
            mistakes = mistakes
        )

        assertEquals(listOf("${lesson.id}-m$q0"), result.resolvedMistakeIds)
        assertEquals(listOf("${lesson.id}-m$q1"), result.remainingMistakes.map { it.id })
        assertFalse(result.planClosed)
        assertFalse(result.passed)
    }

    @Test
    fun failedRecheckResolvesCorrectOnesButKeepsPlanOpen() {
        val lesson = ItalianCurriculum.lessons.first()
        val q0 = lesson.questions.indices.first()
        val q1 = lesson.questions.indices.drop(1).first()
        val mistakes = listOf(mistake(lesson.id, q0), mistake(lesson.id, q1))

        val result = ItalianRemediationRecheckPolicy.afterRecheck(
            lessonId = lesson.id,
            passed = false,
            correctAnswers = 1,
            totalQuestions = lesson.questions.size,
            wrongAnswers = listOf(q1 to 0),
            mistakes = mistakes
        )

        assertEquals(listOf("${lesson.id}-m$q0"), result.resolvedMistakeIds)
        assertFalse(result.planClosed)
        assertEquals(1, result.remainingMistakes.size)
    }

    @Test
    fun missingLessonDoesNotResolve() {
        val mistakes = listOf(mistake("a1_u999", 0))

        val result = ItalianRemediationRecheckPolicy.afterRecheck(
            lessonId = "a1_u999",
            passed = true,
            correctAnswers = 3,
            totalQuestions = 3,
            wrongAnswers = emptyList(),
            mistakes = mistakes
        )

        assertTrue(result.resolvedMistakeIds.isEmpty())
        assertFalse(result.planClosed)
        assertTrue(result.message.contains("课程已不存在"))
    }

    @Test
    fun staleQuestionIndexIsNotResolved() {
        val lesson = ItalianCurriculum.lessons.first()
        // questionIndex beyond the lesson's questions cannot be re-answered.
        val staleIndex = lesson.questions.size + 5
        val mistakes = listOf(mistake(lesson.id, staleIndex))

        val result = ItalianRemediationRecheckPolicy.afterRecheck(
            lessonId = lesson.id,
            passed = true,
            correctAnswers = lesson.questions.size,
            totalQuestions = lesson.questions.size,
            wrongAnswers = emptyList(),
            mistakes = mistakes
        )

        assertTrue(result.resolvedMistakeIds.isEmpty())
        assertFalse(result.planClosed)
        assertEquals(1, result.remainingMistakes.size)
    }

    @Test
    fun noUnresolvedMistakesClosesPlan() {
        val lesson = ItalianCurriculum.lessons.first()

        val result = ItalianRemediationRecheckPolicy.afterRecheck(
            lessonId = lesson.id,
            passed = true,
            correctAnswers = lesson.questions.size,
            totalQuestions = lesson.questions.size,
            wrongAnswers = emptyList(),
            mistakes = emptyList()
        )

        assertTrue(result.resolvedMistakeIds.isEmpty())
        assertTrue(result.planClosed)
        assertTrue(result.remainingMistakes.isEmpty())
    }

    @Test
    fun alreadyResolvedMistakesAreIgnored() {
        val lesson = ItalianCurriculum.lessons.first()
        val q0 = lesson.questions.indices.first()
        val mistakes = listOf(mistake(lesson.id, q0, resolved = true))

        val result = ItalianRemediationRecheckPolicy.afterRecheck(
            lessonId = lesson.id,
            passed = true,
            correctAnswers = lesson.questions.size,
            totalQuestions = lesson.questions.size,
            wrongAnswers = emptyList(),
            mistakes = mistakes
        )

        assertTrue(result.resolvedMistakeIds.isEmpty())
        assertTrue(result.planClosed)
    }
}
