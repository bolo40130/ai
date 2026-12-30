package com.personalassistant.ai

/**
 * Pure-JVM data-layer bridge between stored course state (progress, unresolved quiz
 * mistakes, learner vocabulary) and the 1.1.3 remediation / dashboard policies.
 *
 * It performs no Android View rendering, no persistence and no network access; the
 * future course screen feeds it the same plain data it reads from LocalMemoryStore.
 * The coordinator never changes review intervals, repetition or mistake resolution
 * state — it only derives plans and layout decisions.
 */
internal object ItalianLessonRemediationCoordinator {

    /** Same bilingual separator split used by LocalMemoryStore.ensureLessonVocabulary. */
    private val VOCAB_SPLIT = Regex("\\s*[—–→|：:]\\s*")

    /**
     * Resolve the learner's vocabulary card ids for one lesson. Each lesson vocabulary
     * line ("italiano — 中文") is matched against stored cards with the bilingual
     * identity; unmatched words are skipped because they are not yet in the review
     * queue. Returned ids keep lesson order and are de-duplicated.
     */
    fun lessonCardIds(lesson: ItalianCurriculumLesson, vocabulary: List<VocabularyCard>): List<String> {
        val matched = LinkedHashSet<String>()
        lesson.vocabulary.forEach { raw ->
            val parts = raw.split(VOCAB_SPLIT, limit = 2)
            if (parts.size != 2) return@forEach
            val italian = parts[0].trim()
            val chinese = parts[1].trim()
            if (italian.length < 2 || chinese.isBlank()) return@forEach
            val card = vocabulary.firstOrNull {
                ItalianLessonVocabularyIdentity.matches(it.italian, it.chinese, italian, chinese)
            } ?: return@forEach
            matched.add(card.id)
        }
        return matched.toList()
    }

    /** Build the remediation plan for one lesson from unresolved mistakes and stored cards. */
    fun planForLesson(
        lesson: ItalianCurriculumLesson,
        mistakes: List<ItalianCourseQuizMistake>,
        vocabulary: List<VocabularyCard>,
        attempts: List<ItalianExerciseAttempt> = emptyList()
    ): LessonRemediationPlan =
        LessonRemediationPlanPolicy.build(
            lesson, mistakes, lessonCardIds(lesson, vocabulary), attempts
        )

    /**
     * Stored vocabulary cards linked to one lesson, in lesson order and de-duplicated by
     * card id. Only cards matched through the lesson's own vocabulary lines are returned;
     * unrelated stored cards are excluded. The coordinator never rewrites id, schedule,
     * repetition, lapse or ease-factor fields — it only selects the card references.
     */
    fun lessonVocabularyCards(
        lesson: ItalianCurriculumLesson,
        vocabulary: List<VocabularyCard>
    ): List<VocabularyCard> {
        val byId = vocabulary.associateBy { it.id }
        return lessonCardIds(lesson, vocabulary).mapNotNull { byId[it] }
    }

    /**
     * Plans for every curriculum lesson that still has unresolved quiz mistakes
     * or missed practice exercises, in curriculum order. Lessons with neither
     * produce no plan.
     */
    fun remediationPlans(
        mistakes: List<ItalianCourseQuizMistake>,
        vocabulary: List<VocabularyCard>,
        attempts: List<ItalianExerciseAttempt> = emptyList()
    ): List<LessonRemediationPlan> =
        ItalianCurriculum.lessons.mapNotNull { lesson ->
            val lessonMistakes = mistakes.filter { it.lessonId == lesson.id && !it.resolved }
            val plan = planForLesson(lesson, lessonMistakes, vocabulary, attempts)
            if (plan.steps.isEmpty()) null else plan
        }

    /** Dashboard layout derived from stored progress and unresolved mistake count. */
    fun dashboardLayout(
        progress: Map<String, ItalianCourseProgress>,
        mistakes: List<ItalianCourseQuizMistake>
    ): DashboardLayout =
        LessonDashboardLayoutPolicy.layout(
            ItalianCurriculum.lessons,
            progress,
            mistakes.count { !it.resolved }
        )

    /** Combined snapshot for the future course screen: layout plus per-lesson remediation plans. */
    data class CourseRemediationOverview(
        val layout: DashboardLayout,
        val plans: List<LessonRemediationPlan>
    )

    fun overview(
        progress: Map<String, ItalianCourseProgress>,
        mistakes: List<ItalianCourseQuizMistake>,
        vocabulary: List<VocabularyCard>,
        attempts: List<ItalianExerciseAttempt> = emptyList()
    ): CourseRemediationOverview = CourseRemediationOverview(
        layout = dashboardLayout(progress, mistakes),
        plans = remediationPlans(mistakes, vocabulary, attempts)
    )
}
