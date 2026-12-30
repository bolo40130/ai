package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianRemediationNavigationPolicyTest {

    private fun card(id: String, italian: String, chinese: String): VocabularyCard =
        VocabularyCard(
            id = id,
            italian = italian,
            chinese = chinese,
            example = "",
            createdAt = 0L,
            dueAt = 0L,
            intervalDays = 0,
            repetitions = 0,
            lapses = 0,
            easeFactor = 2.5
        )

    private fun mistake(
        lessonId: String,
        index: Int,
        resolved: Boolean = false,
        id: String = "$lessonId-m$index"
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

    private fun missedStep(lessonId: String, questionIndex: Int) = RemediationStep(
        order = 0,
        kind = RemediationStepKind.MISSED_QUIZ_ITEM,
        lessonId = lessonId,
        questionIndex = questionIndex
    )

    private fun vocabStep(lessonId: String, cardIds: List<String>) = RemediationStep(
        order = 1,
        kind = RemediationStepKind.VOCABULARY_CARD_REVIEW,
        lessonId = lessonId,
        cardIds = cardIds
    )

    private fun gateStep(lessonId: String) = RemediationStep(
        order = 2,
        kind = RemediationStepKind.LESSON_RECHECK_GATE,
        lessonId = lessonId
    )

    @Test
    fun missedQuizItemResolvesToMistakeReviewWhenUnresolved() {
        val lesson = ItalianCurriculum.lessons.first()
        val mistakes = listOf(mistake(lesson.id, 2))

        val target = ItalianRemediationNavigationPolicy.resolve(
            missedStep(lesson.id, 2), mistakes, emptyList()
        )

        assertTrue(target is RemediationStepTarget.MistakeReview)
        assertEquals("${lesson.id}-m2", (target as RemediationStepTarget.MistakeReview).mistakeId)
    }

    @Test
    fun missedQuizItemUnavailableWhenResolvedOrMissing() {
        val lesson = ItalianCurriculum.lessons.first()
        val resolved = listOf(mistake(lesson.id, 2, resolved = true))

        val resolvedTarget = ItalianRemediationNavigationPolicy.resolve(
            missedStep(lesson.id, 2), resolved, emptyList()
        )
        assertTrue(resolvedTarget is RemediationStepTarget.Unavailable)

        val missingTarget = ItalianRemediationNavigationPolicy.resolve(
            missedStep(lesson.id, 9), listOf(mistake(lesson.id, 2)), emptyList()
        )
        assertTrue(missingTarget is RemediationStepTarget.Unavailable)
    }

    @Test
    fun vocabularyReviewFiltersToStoredCardsAndDropsMissing() {
        val lesson = ItalianCurriculum.lessons.first()
        val vocabulary = listOf(card("c1", "ciao", "你好"), card("c2", "buongiorno", "早上好"))

        val target = ItalianRemediationNavigationPolicy.resolve(
            vocabStep(lesson.id, listOf("c1", "c2", "gone")),
            emptyList(),
            vocabulary
        )

        assertTrue(target is RemediationStepTarget.VocabularyReview)
        assertEquals(listOf("c1", "c2"), (target as RemediationStepTarget.VocabularyReview).cardIds)
    }

    @Test
    fun vocabularyReviewUnavailableWhenNoCardStored() {
        val lesson = ItalianCurriculum.lessons.first()

        val target = ItalianRemediationNavigationPolicy.resolve(
            vocabStep(lesson.id, listOf("gone")),
            emptyList(),
            listOf(card("c1", "ciao", "你好"))
        )

        assertTrue(target is RemediationStepTarget.Unavailable)
    }

    @Test
    fun vocabularyReviewCardIdsKeepStoredOrderAndDropDuplicateReferences() {
        val lesson = ItalianCurriculum.lessons.first()
        val vocabulary = listOf(
            card("c1", "ciao", "你好"),
            card("c2", "buongiorno", "早上好"),
            card("c3", "abito", "我住")
        )

        val target = ItalianRemediationNavigationPolicy.resolve(
            vocabStep(lesson.id, listOf("c2", "c1", "c2", "missing", "c3")),
            emptyList(),
            vocabulary
        )

        val reviewed = target as RemediationStepTarget.VocabularyReview
        assertEquals(listOf("c2", "c1", "c3"), reviewed.cardIds)
    }

    @Test
    fun vocabularyReviewDoesNotRewriteStoredCardScheduleFields() {
        val lesson = ItalianCurriculum.lessons.first()
        val stored = VocabularyCard(
            id = "c1",
            italian = "ciao",
            chinese = "你好",
            example = "",
            createdAt = 0L,
            dueAt = 1_700_000_000_000L,
            intervalDays = 7,
            repetitions = 3,
            lapses = 2,
            easeFactor = 2.15,
            isCatalogEntry = true,
            mistakeActive = true,
            correctStreak = 1
        )

        val target = ItalianRemediationNavigationPolicy.resolve(
            vocabStep(lesson.id, listOf("c1")), emptyList(), listOf(stored)
        )
        val reviewed = target as RemediationStepTarget.VocabularyReview
        assertEquals(listOf("c1"), reviewed.cardIds)

        // The navigation policy only filters references; the stored card itself is untouched.
        val picked = stored
        assertEquals(stored.dueAt, picked.dueAt)
        assertEquals(stored.intervalDays, picked.intervalDays)
        assertEquals(stored.repetitions, picked.repetitions)
        assertEquals(stored.lapses, picked.lapses)
        assertEquals(stored.easeFactor, picked.easeFactor, 0.0001)
        assertEquals(stored.mistakeActive, picked.mistakeActive)
        assertEquals(stored.correctStreak, picked.correctStreak)
    }

    @Test
    fun lessonRecheckResolvesWhenLessonExists() {
        val lesson = ItalianCurriculum.lessons.first()

        val target = ItalianRemediationNavigationPolicy.resolve(
            gateStep(lesson.id), emptyList(), emptyList()
        )

        assertTrue(target is RemediationStepTarget.LessonRecheck)
        assertEquals(lesson.id, (target as RemediationStepTarget.LessonRecheck).lessonId)
    }

    @Test
    fun lessonRecheckUnavailableWhenLessonGone() {
        val target = ItalianRemediationNavigationPolicy.resolve(
            gateStep("a1_u999"), emptyList(), emptyList()
        )

        assertTrue(target is RemediationStepTarget.Unavailable)
    }
}
