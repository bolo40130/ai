package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianLessonRemediationCoordinatorTest {

    private fun card(
        id: String,
        italian: String,
        chinese: String,
        isCatalogEntry: Boolean = false,
        dueAt: Long = 0L,
        repetitions: Int = 0,
        lapses: Int = 0,
        easeFactor: Double = 2.5,
        intervalDays: Int = 0,
        mistakeActive: Boolean = false,
        correctStreak: Int = 0
    ): VocabularyCard =
        VocabularyCard(
            id = id,
            italian = italian,
            chinese = chinese,
            example = "",
            createdAt = 0L,
            dueAt = dueAt,
            intervalDays = intervalDays,
            repetitions = repetitions,
            lapses = lapses,
            easeFactor = easeFactor,
            isCatalogEntry = isCatalogEntry,
            mistakeActive = mistakeActive,
            correctStreak = correctStreak
        )

    private fun mistake(lessonId: String, index: Int, timestamp: Long, resolved: Boolean = false) =
        ItalianCourseQuizMistake(
            id = "$lessonId-m$index",
            lessonId = lessonId,
            questionIndex = index,
            prompt = "Domanda $index",
            selectedAnswer = "risposta sbagliata",
            correctAnswer = "risposta corretta",
            explanation = "spiegazione",
            timestamp = timestamp,
            resolved = resolved
        )

    @Test
    fun lessonCardIdsMatchStoredCardsInLessonOrderAndSkipUnmatched() {
        val lesson = ItalianCurriculum.lessons.first() // a1_u1: ciao / buongiorno / mi chiamo / sono / abito
        val vocabulary = listOf(
            card("c1", "ciao", "你好/再见"),
            card("c2", "buongiorno", "早上好"),
            card("c3", "abito", "我住"),
            card("c4", "parlare", "说话") // unrelated card must not be picked
        )

        val ids = ItalianLessonRemediationCoordinator.lessonCardIds(lesson, vocabulary)

        // Lesson order: ciao, buongiorno, (mi chiamo unmatched), (sono unmatched), abito
        assertEquals(listOf("c1", "c2", "c3"), ids)
    }

    @Test
    fun lessonCardIdsDeduplicateRepeatedMatches() {
        val lesson = ItalianCurriculum.lessons.first()
        val vocabulary = listOf(
            card("c1", "ciao", "你好/再见"),
            card("c1-dup", "ciao", "你好/再见")
        )

        val ids = ItalianLessonRemediationCoordinator.lessonCardIds(lesson, vocabulary)

        assertEquals(listOf("c1"), ids)
    }

    @Test
    fun planForLessonPutsMatchedCardsIntoReviewStepsAndGateLast() {
        val lesson = ItalianCurriculum.lessons.first()
        val vocabulary = listOf(
            card("c1", "ciao", "你好/再见"),
            card("c2", "buongiorno", "早上好")
        )
        val mistakes = listOf(mistake(lesson.id, 0, 10L))

        val plan = ItalianLessonRemediationCoordinator.planForLesson(lesson, mistakes, vocabulary)

        assertTrue(plan.hasUnresolvedMistakes)
        val cardSteps = plan.steps.filter { it.kind == RemediationStepKind.VOCABULARY_CARD_REVIEW }
        assertEquals(listOf("c1", "c2"), cardSteps.map { it.cardIds.single() })
        assertEquals(RemediationStepKind.LESSON_RECHECK_GATE, plan.steps.last().kind)
    }

    @Test
    fun remediationPlansOnlyIncludeLessonsWithUnresolvedMistakesInCurriculumOrder() {
        val first = ItalianCurriculum.lessons[0]
        val second = ItalianCurriculum.lessons[1]
        val third = ItalianCurriculum.lessons[2]
        val mistakes = listOf(
            mistake(third.id, 1, 30L),
            mistake(first.id, 0, 10L),
            mistake(second.id, 0, 20L, resolved = true)
        )

        val plans = ItalianLessonRemediationCoordinator.remediationPlans(mistakes, emptyList())

        assertEquals(listOf(first.id, third.id), plans.map { it.lessonId })
        assertTrue(plans.all { it.hasUnresolvedMistakes })
    }

    @Test
    fun dashboardLayoutReflectsUnresolvedMistakesAndProgress() {
        val lesson = ItalianCurriculum.lessons.first()
        val progress = mapOf(lesson.id to ItalianCourseProgress(lesson.id, mastered = true))

        val withMistakes = ItalianLessonRemediationCoordinator.dashboardLayout(
            progress, listOf(mistake(lesson.id, 0, 1L))
        )
        assertTrue(withMistakes.showMistakesSection)
        assertEquals(DashboardLessonBadge.MASTERED, withMistakes.rows.first().badge)

        val withoutMistakes = ItalianLessonRemediationCoordinator.dashboardLayout(progress, emptyList())
        assertFalse(withoutMistakes.showMistakesSection)
    }

    @Test
    fun lessonVocabularyCardsSelectOnlyLessonLinkedCardsAndDeduplicateById() {
        val lesson = ItalianCurriculum.lessons.first() // a1_u1: ciao / buongiorno / mi chiamo / sono / abito
        val linked = listOf(
            card("c1", "ciao", "你好/再见"),
            card("c2", "buongiorno", "早上好"),
            card("c3", "abito", "我住")
        )
        val unrelated = card("c9", "parlare", "说话")
        val duplicateIdentity = card("c1-dup", "ciao", "你好/再见")

        val cards = ItalianLessonRemediationCoordinator.lessonVocabularyCards(
            lesson, linked + unrelated + duplicateIdentity
        )

        assertEquals(listOf("c1", "c2", "c3"), cards.map { it.id })
    }

    @Test
    fun lessonVocabularyCardsKeepStoredScheduleAndReviewFieldsUnchanged() {
        val lesson = ItalianCurriculum.lessons.first()
        val stored = card(
            id = "c1",
            italian = "ciao",
            chinese = "你好/再见",
            isCatalogEntry = true,
            dueAt = 1_700_000_000_000L,
            repetitions = 3,
            lapses = 2,
            easeFactor = 2.15,
            intervalDays = 7,
            mistakeActive = true,
            correctStreak = 1
        )

        val selected = ItalianLessonRemediationCoordinator.lessonVocabularyCards(lesson, listOf(stored))
        assertEquals(1, selected.size)
        val picked = selected.single()

        // Selection only references the card; id and every persisted review field are untouched.
        assertEquals(stored.id, picked.id)
        assertEquals(stored.dueAt, picked.dueAt)
        assertEquals(stored.intervalDays, picked.intervalDays)
        assertEquals(stored.repetitions, picked.repetitions)
        assertEquals(stored.lapses, picked.lapses)
        assertEquals(stored.easeFactor, picked.easeFactor, 0.0001)
        assertEquals(stored.mistakeActive, picked.mistakeActive)
        assertEquals(stored.correctStreak, picked.correctStreak)
        assertEquals(stored.isCatalogEntry, picked.isCatalogEntry)
    }

    @Test
    fun lessonVocabularyCardsCatalogDueRuleMatchesExistingReviewQueuePolicy() {
        val lesson = ItalianCurriculum.lessons.first()
        val now = 1_800_000_000_000L
        // Fresh catalog entry: not due, exactly as VocabularyReview.isDueForReview treats it.
        val freshCatalog = card("fresh", "ciao", "你好/再见", isCatalogEntry = true, dueAt = now)
        // Previously attempted catalog entry past its due date: due under the existing rule.
        val learnedCatalog = card(
            "learned", "buongiorno", "早上好",
            isCatalogEntry = true, dueAt = now - 1_000L, repetitions = 1
        )
        // Personal card past due: due regardless of catalog flag.
        val personal = card("personal", "abito", "我住", dueAt = now - 1_000L)

        val cards = ItalianLessonRemediationCoordinator.lessonVocabularyCards(
            lesson, listOf(freshCatalog, learnedCatalog, personal)
        )
        val byId = cards.associateBy { it.id }

        assertEquals(false, VocabularyReview.isDueForReview(byId.getValue("fresh"), now))
        assertEquals(true, VocabularyReview.isDueForReview(byId.getValue("learned"), now))
        assertEquals(true, VocabularyReview.isDueForReview(byId.getValue("personal"), now))
    }

    @Test
    fun overviewCombinesLayoutAndPlans() {
        val lesson = ItalianCurriculum.lessons.first()
        val mistakes = listOf(mistake(lesson.id, 0, 1L))
        val vocabulary = listOf(card("c1", "ciao", "你好/再见"))

        val overview = ItalianLessonRemediationCoordinator.overview(emptyMap(), mistakes, vocabulary)

        assertTrue(overview.layout.showMistakesSection)
        assertEquals(listOf(lesson.id), overview.plans.map { it.lessonId })
        val cardSteps = overview.plans.single()
            .steps.filter { it.kind == RemediationStepKind.VOCABULARY_CARD_REVIEW }
        assertEquals(listOf("c1"), cardSteps.map { it.cardIds.single() })
    }
}
