package com.personalassistant.ai

/** Stages of the deterministic remediation plan for a lesson with unresolved quiz mistakes. */
enum class RemediationStepKind {
    /** Recheck the missed quiz question itself before any vocabulary review. */
    MISSED_QUIZ_ITEM,

    /** Review the vocabulary cards linked to the lesson after the missed items. */
    VOCABULARY_CARD_REVIEW,

    /** Final lesson recheck gate that closes the remediation loop. */
    LESSON_RECHECK_GATE
}

/** One immutable, ordered step in a lesson remediation plan. */
data class RemediationStep(
    val order: Int,
    val kind: RemediationStepKind,
    val lessonId: String,
    val questionIndex: Int = -1,
    val cardIds: List<String> = emptyList()
)

/**
 * Pure-JVM remediation plan derived from unresolved quiz mistakes. The plan contains no
 * persistence state and changes no review interval, repetition or lapse fields.
 */
data class LessonRemediationPlan(
    val lessonId: String,
    val steps: List<RemediationStep>,
    val hasUnresolvedMistakes: Boolean
) {
    /** The final gate step, or null when the lesson has no unresolved mistakes. */
    val gateStep: RemediationStep?
        get() = steps.lastOrNull { it.kind == RemediationStepKind.LESSON_RECHECK_GATE }
}

/**
 * Derives an ordered recheck plan: missed quiz item(s) → lesson vocabulary card review →
 * lesson recheck gate. Ordering is deterministic: mistakes sort by question index then
 * timestamp, card ids are de-duplicated while preserving input order, and the gate stays last.
 */
internal object LessonRemediationPlanPolicy {
    /** Safety bound mirroring the mistake retention bound in [ItalianCourseQuizMistakePolicy]. */
    private const val MAX_MISTAKE_STEPS = 20

    fun build(
        lesson: ItalianCurriculumLesson,
        unresolvedMistakes: List<ItalianCourseQuizMistake>,
        lessonCardIds: List<String>
    ): LessonRemediationPlan {
        val mistakes = unresolvedMistakes
            .filter { !it.resolved && it.lessonId == lesson.id }
            .distinctBy { it.questionIndex }
            .sortedWith(compareBy({ it.questionIndex }, { it.timestamp }))
            .take(MAX_MISTAKE_STEPS)

        if (mistakes.isEmpty()) {
            return LessonRemediationPlan(
                lessonId = lesson.id,
                steps = emptyList(),
                hasUnresolvedMistakes = false
            )
        }

        val steps = mutableListOf<RemediationStep>()
        var order = 0

        mistakes.forEach { mistake ->
            steps += RemediationStep(
                order = order++,
                kind = RemediationStepKind.MISSED_QUIZ_ITEM,
                lessonId = lesson.id,
                questionIndex = mistake.questionIndex
            )
        }

        lessonCardIds.distinct().forEach { cardId ->
            steps += RemediationStep(
                order = order++,
                kind = RemediationStepKind.VOCABULARY_CARD_REVIEW,
                lessonId = lesson.id,
                cardIds = listOf(cardId)
            )
        }

        steps += RemediationStep(
            order = order,
            kind = RemediationStepKind.LESSON_RECHECK_GATE,
            lessonId = lesson.id
        )

        return LessonRemediationPlan(
            lessonId = lesson.id,
            steps = steps,
            hasUnresolvedMistakes = true
        )
    }
}
