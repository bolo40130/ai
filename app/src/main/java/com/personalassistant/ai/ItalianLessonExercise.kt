package com.personalassistant.ai

/**
 * Exercise kinds supported by the generic local practice model.
 *
 * [FILL_BLANK] is the primary, stable kind: a sentence with one blank and a
 * free-form written answer. The remaining kinds are additive and optional;
 * stored or legacy data that omits a kind still behaves as before.
 */
enum class ExerciseKind {
    FILL_BLANK,
    TRANSFORM,
    READING,
    DIALOGUE_GAP,
    ORDER_SENTENCE
}

/**
 * A single local practice item attached to a curriculum lesson.
 *
 * The model intentionally mirrors the existing multiple-choice contract:
 * [prompt], [explanation] and a non-empty answer set. [acceptedAnswers]
 * holds one or more equivalent accepted spellings/forms; the first entry is
 * the canonical answer. [options] is optional and only populated for kinds
 * that render selectable choices. Legacy lessons keep using
 * [ItalianCurriculumQuestion] unchanged; exercises are a parallel, additive
 * structure and do not alter persisted lesson or card records.
 */
data class ItalianLessonExercise(
    val id: String,
    val lessonId: String,
    val kind: ExerciseKind,
    val prompt: String,
    /** Canonical answer, equal to the first accepted answer. */
    val answer: String,
    /** Accepted answer variants after normalization; never empty. */
    val acceptedAnswers: List<String>,
    val explanation: String,
    /** Selectable choices for choice-backed kinds; empty for free-form writing. */
    val options: List<String> = emptyList(),
    /** Ordered target segments for [ExerciseKind.ORDER_SENTENCE]. */
    val segments: List<String> = emptyList(),
    val hint: String = ""
)

/**
 * Persisted local record of one exercise attempt. Additive to the existing
 * course progress and vocabulary review records; it stores only the exercise
 * id, lesson id, correctness and a timestamp. It never rewrites lesson,
 * card, schedule or mastery fields.
 */
data class ItalianExerciseAttempt(
    val exerciseId: String,
    val lessonId: String,
    val correct: Boolean,
    val answeredAt: Long
)

/**
 * Pure, storage-agnostic grading and answer-variant validation.
 *
 * Matching reuses [VocabularyAnswer] normalization so accents, punctuation
 * and harmless spacing/casing differences do not split an accepted answer.
 * No persistence, scheduling or model runtime is touched here.
 */
object ItalianLessonExercisePolicy {

    /** A non-blank id, lesson id, prompt, explanation and at least one accepted answer. */
    fun isValid(exercise: ItalianLessonExercise): Boolean {
        if (exercise.id.isBlank() || exercise.lessonId.isBlank()) return false
        if (exercise.prompt.isBlank() || exercise.explanation.isBlank()) return false
        if (exercise.acceptedAnswers.isEmpty()) return false
        if (exercise.acceptedAnswers.any { it.isBlank() }) return false
        if (exercise.answer.isBlank()) return false
        val normalizedAccepted = exercise.acceptedAnswers.map { normalize(it) }.toSet()
        if (normalize(exercise.answer) !in normalizedAccepted) return false
        return when (exercise.kind) {
            ExerciseKind.FILL_BLANK, ExerciseKind.TRANSFORM, ExerciseKind.READING,
            ExerciseKind.DIALOGUE_GAP -> exercise.segments.isEmpty()
            ExerciseKind.ORDER_SENTENCE -> exercise.segments.size >= 2 && exercise.acceptedAnswers.size == 1
        }
    }

    /** True when the learner answer matches any accepted variant after normalization. */
    fun isCorrect(exercise: ItalianLessonExercise, learnerAnswer: String): Boolean =
        looseNormalize(learnerAnswer) in exercise.acceptedAnswers.map { looseNormalize(it) }.toSet()

    /** Distinct accepted variants; punctuation/casing/spacing are normalized away for comparison. */
    fun distinctAcceptedAnswers(exercise: ItalianLessonExercise): List<String> =
        exercise.acceptedAnswers.map { looseNormalize(it) }.distinct()

    /** Shared lesson order; exercises keep the same lesson sequence as the curriculum. */
    fun lessonOrder(lessons: List<ItalianCurriculumLesson>): Map<String, Int> =
        lessons.withIndex().associate { (index, lesson) -> lesson.id to index }

    private fun normalize(value: String): String = VocabularyAnswer.normalize(value)

    /** Lowercase, strip punctuation and collapse spacing while keeping accents. */
    private fun looseNormalize(value: String): String =
        normalize(value)
            .replace(Regex("[^a-zàèéìòùù'\\s]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
