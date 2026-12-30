package com.personalassistant.ai

/**
 * Decision after a vocabulary review session launched from a lesson remediation
 * plan. Pure-JVM: no Android view, no persistence. The UI calls this with fresh
 * store data when the vocabulary quiz result dialog is shown.
 *
 * The remediation loop is: missed quiz item(s) -> vocabulary card review ->
 * lesson recheck gate. After the vocabulary session finishes, this policy decides
 * whether the learner should continue to the final gate, whether the plan is
 * already closed (mistakes resolved elsewhere), or whether the gate cannot open.
 */
sealed class RemediationAdvance {
    /** Unresolved mistakes remain and the lesson exists; offer the recheck gate. */
    data class ContinueToGate(val lessonId: String) : RemediationAdvance()

    /** No unresolved mistakes remain for this lesson; the remediation loop is closed. */
    data class PlanComplete(val lessonId: String) : RemediationAdvance()

    /** The gate cannot be opened (lesson gone); surface the reason. */
    data class Unavailable(val reason: String) : RemediationAdvance()
}

internal object ItalianRemediationAdvancePolicy {

    fun afterVocabularyReview(
        lessonId: String,
        mistakes: List<ItalianCourseQuizMistake>,
        vocabulary: List<VocabularyCard>,
        lessons: List<ItalianCurriculumLesson> = ItalianCurriculum.lessons
    ): RemediationAdvance {
        val unresolved = mistakes.any { !it.resolved && it.lessonId == lessonId }
        if (!unresolved) return RemediationAdvance.PlanComplete(lessonId)

        val gate = RemediationStep(
            order = Int.MAX_VALUE,
            kind = RemediationStepKind.LESSON_RECHECK_GATE,
            lessonId = lessonId
        )
        return when (val target = ItalianRemediationNavigationPolicy.resolve(gate, mistakes, vocabulary, lessons)) {
            is RemediationStepTarget.LessonRecheck -> RemediationAdvance.ContinueToGate(target.lessonId)
            is RemediationStepTarget.Unavailable -> RemediationAdvance.Unavailable(target.reason)
            else -> RemediationAdvance.Unavailable("课程复查暂不可用")
        }
    }
}
