package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Answer-key correctness and completeness for the 1.1.3 added lessons (u9/u10).
 *
 * The grammar regression below locks the corrected passato prossimo form:
 * `prenotare` uses `avere`, so the participle is invariable (`ho prenotato`);
 * `ho prenotata` is not an accepted answer.
 */
class ItalianLessonAnswerCorrectnessTest {

    @Test
    fun prenotarePastProssimoDoesNotAcceptIncorrectAgreement() {
        val exercise = ItalianLessonExerciseCatalog.exercises
            .first { it.id == "a2_u10_ex3" }

        assertTrue(ItalianLessonExercisePolicy.isCorrect(exercise, "ho prenotato"))
        assertFalse(ItalianLessonExercisePolicy.isCorrect(exercise, "ho prenotata"))
        assertEquals("ho prenotato", exercise.answer)
        assertTrue(exercise.acceptedAnswers.none { it.equals("ho prenotata", ignoreCase = true) })
    }

    @Test
    fun everyCatalogAnswerIsCanonicalAndExplained() {
        ItalianLessonExerciseCatalog.exercises.forEach { exercise ->
            assertTrue("Invalid exercise ${exercise.id}", ItalianLessonExercisePolicy.isValid(exercise))
            assertTrue(
                "Canonical answer must grade correct for ${exercise.id}",
                ItalianLessonExercisePolicy.isCorrect(exercise, exercise.answer)
            )
            assertTrue("Missing Chinese explanation for ${exercise.id}", exercise.explanation.isNotBlank())
        }
    }

    @Test
    fun newlyAddedLessonsHaveCompleteUnambiguousQuizzes() {
        listOf("A1", "A2", "B1", "B2").forEach { level ->
            listOf(9, 10).forEach { unit ->
                val lesson = ItalianCurriculum.lessons.first {
                    it.level == level && it.unit == unit
                }
                assertEquals(
                    "Lesson ${lesson.id} should ship three quiz questions",
                    3,
                    lesson.questions.size
                )
                lesson.questions.forEachIndexed { index, question ->
                    assertTrue(
                        "Correct index out of range in ${lesson.id}#$index",
                        question.correctIndex in question.options.indices
                    )
                    val correctOption = question.options[question.correctIndex]
                    assertTrue(
                        "Blank correct option in ${lesson.id}#$index",
                        correctOption.isNotBlank()
                    )
                    // The correct answer must be uniquely identifiable: no two options equal.
                    assertEquals(
                        "Duplicate options in ${lesson.id}#$index",
                        question.options.size,
                        question.options.toSet().size
                    )
                    assertTrue(
                        "Missing Chinese explanation in ${lesson.id}#$index",
                        question.explanation.isNotBlank()
                    )
                }
            }
        }
    }

    @Test
    fun catalogExercisesOnlyReferenceExistingCurriculumLessons() {
        val lessonIds = ItalianCurriculum.lessons.map { it.id }.toSet()
        ItalianLessonExerciseCatalog.exercises.forEach { exercise ->
            assertTrue("Unknown lesson ${exercise.lessonId}", exercise.lessonId in lessonIds)
        }
    }

    @Test
    fun averePastParticipleExplanationCoversPrecedingDirectObjectPronoun() {
        val exercise = ItalianLessonExerciseCatalog.exercises.first { it.id == "a2_u10_ex3" }
        // The bare ho prenotata remains wrong, but the explanation must state the
        // real exception: agreement with a preceding direct-object pronoun.
        assertTrue(exercise.explanation.contains("前置直接宾语代词"))
        assertTrue(exercise.explanation.contains("L'ho prenotata"))
        assertTrue(exercise.explanation.contains("essere"))
        // The essere agreement example must use a verb that actually takes essere
        // (arrivare/partire), not the avere verb prenotare.
        assertTrue(exercise.explanation.contains("Sono arrivata"))
        assertTrue(exercise.explanation.contains("Sono partita"))
        assertFalse(exercise.explanation.contains("sono prenotata"))
    }

    @Test
    fun centroExplanationDistinguishesInCentroFromAlCentro() {
        val exercise = ItalianLessonExerciseCatalog.exercises.first { it.id == "a1_u10_ex2" }
        assertTrue(exercise.explanation.contains("andare in centro"))
        assertTrue(exercise.explanation.contains("al centro"))
        assertTrue(exercise.explanation.contains("per il centro"))
        // al centro is not restricted to a concrete facility; it also covers the
        // city-center area, while andare in centro is the common "go downtown".
        assertTrue(exercise.explanation.contains("市中心"))
        assertFalse(exercise.explanation.contains("只能指具体设施"))
    }

    @Test
    fun servizioExplanationIdentifiesGenitiveComplement() {
        val exercise = ItalianLessonExerciseCatalog.exercises.first { it.id == "b2_u10_ex3" }
        assertTrue(exercise.explanation.contains("di + il servizio"))
        assertTrue(exercise.explanation.contains("所属"))
        assertTrue(exercise.explanation.contains("fattibilità"))
    }
}
