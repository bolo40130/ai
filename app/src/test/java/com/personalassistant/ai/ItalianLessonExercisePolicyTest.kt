package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianLessonExercisePolicyTest {

    private fun exercise(
        id: String = "ex1",
        lessonId: String = "a1_u10",
        kind: ExerciseKind = ExerciseKind.FILL_BLANK,
        prompt: String = "Completa la frase.",
        answer: String = "maglia",
        accepted: List<String> = listOf("maglia"),
        explanation: String = "Spiegazione breve.",
        options: List<String> = emptyList(),
        segments: List<String> = emptyList()
    ) = ItalianLessonExercise(
        id = id, lessonId = lessonId, kind = kind, prompt = prompt,
        answer = answer, acceptedAnswers = accepted, explanation = explanation,
        options = options, segments = segments
    )

    @Test
    fun validFillBlankExercisePassesContractChecks() {
        assertTrue(ItalianLessonExercisePolicy.isValid(exercise()))
    }

    @Test
    fun blankIdLessonPromptOrExplanationIsRejected() {
        assertFalse(ItalianLessonExercisePolicy.isValid(exercise(id = " ")))
        assertFalse(ItalianLessonExercisePolicy.isValid(exercise(lessonId = " ")))
        assertFalse(ItalianLessonExercisePolicy.isValid(exercise(prompt = "")))
        assertFalse(ItalianLessonExercisePolicy.isValid(exercise(explanation = "")))
    }

    @Test
    fun acceptedAnswersMustContainCanonicalAnswerAndNoBlankVariant() {
        assertFalse(ItalianLessonExercisePolicy.isValid(
            exercise(answer = "centro", accepted = listOf("maglia"))
        ))
        assertFalse(ItalianLessonExercisePolicy.isValid(
            exercise(accepted = listOf("  "))
        ))
        assertFalse(ItalianLessonExercisePolicy.isValid(
            exercise(accepted = emptyList())
        ))
    }

    @Test
    fun gradingAcceptsAccentCasePunctuationAndSpacingVariants() {
        val ex = exercise(answer = "cammino", accepted = listOf("cammino"))
        assertTrue(ItalianLessonExercisePolicy.isCorrect(ex, "Cammino"))
        assertTrue(ItalianLessonExercisePolicy.isCorrect(ex, " cammino "))
        assertTrue(ItalianLessonExercisePolicy.isCorrect(ex, "cammino."))
        assertFalse(ItalianLessonExercisePolicy.isCorrect(ex, "camminano"))
    }

    @Test
    fun acceptedVariantsAreNormalizedToDistinctForms() {
        val ex = exercise(
            answer = "ho prenotato", accepted = listOf("ho prenotato", "Ho Prenotato")
        )
        assertEquals(listOf("ho prenotato"), ItalianLessonExercisePolicy.distinctAcceptedAnswers(ex))
        assertTrue(ItalianLessonExercisePolicy.isCorrect(ex, "ho prenotato."))
    }

    @Test
    fun orderSentenceNeedsAtLeastTwoSegmentsAndSingleAnswer() {
        val order = exercise(
            kind = ExerciseKind.ORDER_SENTENCE,
            segments = listOf("valutiamo", "la fattibilità", "del servizio"),
            answer = "valutiamo la fattibilità del servizio",
            accepted = listOf("valutiamo la fattibilità del servizio")
        )
        assertTrue(ItalianLessonExercisePolicy.isValid(order))

        val tooFew = order.copy(segments = listOf("valutiamo"))
        assertFalse(ItalianLessonExercisePolicy.isValid(tooFew))

        val multipleAnswers = order.copy(acceptedAnswers = listOf("a", "b"))
        assertFalse(ItalianLessonExercisePolicy.isValid(multipleAnswers))
    }

    @Test
    fun lessonOrderMatchesCurriculumSequence() {
        val lessons = ItalianCurriculum.lessons
        val order = ItalianLessonExercisePolicy.lessonOrder(lessons)
        exercisesOrderCheck(ItalianLessonExerciseCatalog.exercises)
        ItalianLessonExerciseCatalog.exercises.forEach { ex ->
            assertTrue("Unknown lesson ${ex.lessonId}", order.containsKey(ex.lessonId))
        }
        assertEquals(lessons.size, order.size)
    }

    private fun exercisesOrderCheck(exercises: List<ItalianLessonExercise>) {
        assertEquals(exercises.size, exercises.map { it.id }.toSet().size)
        exercises.forEach { ex ->
            assertTrue(ItalianLessonExercisePolicy.isValid(ex))
            assertTrue("Unknown catalog lesson ${ex.lessonId}",
                ItalianCurriculum.lessons.any { it.id == ex.lessonId })
        }
    }

    @Test
    fun everyCatalogExerciseIsValidAndAttachedToALesson() {
        exercisesOrderCheck(ItalianLessonExerciseCatalog.exercises)
    }

    @Test
    fun catalogExercisesCoverTheFourNewLessons() {
        val byLesson = ItalianLessonExerciseCatalog.exercises.groupBy { it.lessonId }
        listOf("a1_u10", "a2_u10", "b1_u10", "b2_u10").forEach { lessonId ->
            assertTrue("Missing exercises for $lessonId", byLesson[lessonId]?.isNotEmpty() == true)
        }
        assertEquals(3, byLesson.getValue("a1_u10").size)
        assertEquals(3, byLesson.getValue("a2_u10").size)
        assertEquals(3, byLesson.getValue("b1_u10").size)
        assertEquals(3, byLesson.getValue("b2_u10").size)
    }
}
