package com.personalassistant.ai

/**
 * Outcome of the remediation recheck gate quiz. Pure-JVM: the UI feeds the fresh
 * recheck result and the current unresolved mistakes; the policy decides which
 * mistakes can be marked resolved and whether the remediation plan closes.
 *
 * Resolution rule: a previously unresolved mistake is resolved only when its
 * question was answered correctly in this recheck attempt. Mistakes answered
 * wrong again, or whose question no longer exists in the lesson, stay open.
 * The plan closes only when no unresolved mistake remains for the lesson.
 * This policy never writes persistence; the UI applies the returned ids.
 */
data class RecheckResolution(
    /** Mistake ids that were answered correctly this attempt and may be resolved. */
    val resolvedMistakeIds: List<String>,
    /** Unresolved mistakes still open after this attempt. */
    val remainingMistakes: List<ItalianCourseQuizMistake>,
    /** True when no unresolved mistake remains for the lesson. */
    val planClosed: Boolean,
    /** Whether this recheck reached the lesson mastery threshold. */
    val passed: Boolean,
    /** User-facing summary for the recheck result dialog. */
    val message: String
)

internal object ItalianRemediationRecheckPolicy {

    fun afterRecheck(
        lessonId: String,
        passed: Boolean,
        correctAnswers: Int,
        totalQuestions: Int,
        wrongAnswers: List<Pair<Int, Int>>,
        mistakes: List<ItalianCourseQuizMistake>,
        lessons: List<ItalianCurriculumLesson> = ItalianCurriculum.lessons
    ): RecheckResolution {
        val lesson = lessons.firstOrNull { it.id == lessonId }
        val unresolved = mistakes.filter { !it.resolved && it.lessonId == lessonId }

        if (lesson == null) {
            return RecheckResolution(
                resolvedMistakeIds = emptyList(),
                remainingMistakes = unresolved,
                planClosed = false,
                passed = passed,
                message = "课程已不存在，无法更新补救计划。"
            )
        }

        val wrongIndexes = wrongAnswers.map { it.first }.toSet()
        val resolvedIds = unresolved
            .filter { it.questionIndex in lesson.questions.indices && it.questionIndex !in wrongIndexes }
            .map { it.id }
            .distinct()
        val resolvedSet = resolvedIds.toSet()
        val remaining = unresolved.filter { it.id !in resolvedSet }
        val planClosed = remaining.isEmpty()

        val message = when {
            planClosed && passed -> "复测通过，本课错题已全部解决，补救计划完成。"
            planClosed -> "本课错题已全部解决，补救计划完成。"
            passed -> "复测通过，还有 ${remaining.size} 道错题需要继续巩固。"
            else -> "本次复测还没通过，已答对的错题已标记掌握，剩余 ${remaining.size} 道继续复习。"
        }

        return RecheckResolution(
            resolvedMistakeIds = resolvedIds,
            remainingMistakes = remaining,
            planClosed = planClosed,
            passed = passed,
            message = message
        )
    }
}
