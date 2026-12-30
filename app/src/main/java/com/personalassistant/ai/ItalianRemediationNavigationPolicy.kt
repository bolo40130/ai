package com.personalassistant.ai

/**
 * A validated navigation target for one remediation step. The UI feeds fresh
 * store data (unresolved mistakes, stored vocabulary, curriculum) and the
 * policy decides whether the step can still be acted on. It performs no
 * Android view work and no persistence.
 */
sealed class RemediationStepTarget {
    /** Open the existing mistake review detail for this unresolved mistake. */
    data class MistakeReview(val mistakeId: String) : RemediationStepTarget()

    /** Open the vocabulary review queue for the validated stored cards. */
    data class VocabularyReview(val cardIds: List<String>) : RemediationStepTarget()

    /** Reopen a missed local practice exercise for its lesson. */
    data class ExerciseReview(val lessonId: String, val exerciseId: String) : RemediationStepTarget()

    /** Start the lesson recheck quiz from question 0. */
    data class LessonRecheck(val lessonId: String) : RemediationStepTarget()

    /** The step can no longer be acted on (mistake resolved, cards missing, lesson gone). */
    data class Unavailable(val reason: String) : RemediationStepTarget()
}

/**
 * Resolves a [RemediationStep] to a concrete [RemediationStepTarget] using the
 * current store snapshot. Stale steps (already resolved mistakes, deleted
 * cards, missing lessons) degrade to [RemediationStepTarget.Unavailable]
 * instead of opening a dead screen.
 */
internal object ItalianRemediationNavigationPolicy {

    fun resolve(
        step: RemediationStep,
        mistakes: List<ItalianCourseQuizMistake>,
        vocabulary: List<VocabularyCard>,
        lessons: List<ItalianCurriculumLesson> = ItalianCurriculum.lessons
    ): RemediationStepTarget = when (step.kind) {
        RemediationStepKind.MISSED_QUIZ_ITEM -> {
            val match = mistakes.firstOrNull {
                !it.resolved && it.lessonId == step.lessonId && it.questionIndex == step.questionIndex
            }
            if (match != null) {
                RemediationStepTarget.MistakeReview(match.id)
            } else {
                RemediationStepTarget.Unavailable("这道错题已掌握或已不存在")
            }
        }

        RemediationStepKind.EXERCISE_ITEM -> {
            val lessonExists = lessons.any { it.id == step.lessonId }
            val exerciseExists = ItalianLessonExerciseCatalog.forLesson(step.lessonId)
                .any { it.id == step.exerciseId }
            if (lessonExists && exerciseExists) {
                RemediationStepTarget.ExerciseReview(step.lessonId, step.exerciseId)
            } else {
                RemediationStepTarget.Unavailable("这道随堂练习已不存在")
            }
        }

        RemediationStepKind.VOCABULARY_CARD_REVIEW -> {
            val validIds = step.cardIds.filter { id -> vocabulary.any { it.id == id } }.distinct()
            if (validIds.isEmpty()) {
                RemediationStepTarget.Unavailable("本课词汇卡片尚未入库")
            } else {
                RemediationStepTarget.VocabularyReview(validIds)
            }
        }

        RemediationStepKind.LESSON_RECHECK_GATE -> {
            if (lessons.any { it.id == step.lessonId }) {
                RemediationStepTarget.LessonRecheck(step.lessonId)
            } else {
                RemediationStepTarget.Unavailable("课程已不存在")
            }
        }
    }
}
