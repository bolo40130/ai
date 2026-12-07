package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class VocabularyReviewTest {
    private val now = 1_800_000_000_000L
    private val fresh = VocabularyCard(
        id = "one",
        italian = "prenotazione",
        chinese = "预订",
        example = "Vorrei fare una prenotazione.",
        createdAt = now,
        dueAt = now,
        intervalDays = 0,
        repetitions = 0,
        lapses = 0,
        easeFactor = 2.5
    )

    @Test
    fun sentencePatternsUseTheSamePersistentSpacedRepetitionScheduleAsWords() {
        val phrase = VocabularyCatalog.entries.single {
            it.partOfSpeech == "高频句型" && it.italian == "Posso prendere l'ordine?"
        }
        val wrong = VocabularyReview.schedule(phrase, VocabularyGrade.AGAIN, now)
        assertEquals(true, wrong.isCatalogEntry)
        assertEquals(true, wrong.mistakeActive)
        assertEquals(now + VocabularyReview.AGAIN_DELAY_MS, wrong.dueAt)
        val correct = VocabularyReview.schedule(wrong, VocabularyGrade.GOOD, now + 1)
        assertEquals(1, correct.repetitions)
        assertEquals(true, correct.mistakeActive)
    }

    @Test
    fun freshCatalogWordsAreNotMisreportedAsDueReviews() {
        assertEquals(false, VocabularyReview.isDueForReview(fresh.copy(isCatalogEntry = true), now))
        assertEquals(true, VocabularyReview.isDueForReview(fresh.copy(isCatalogEntry = false), now))
    }

    @Test
    fun learnedCatalogWordsEnterDueQueueOnlyWhenTheirScheduleExpires() {
        val learned = fresh.copy(isCatalogEntry = true, repetitions = 1, dueAt = now + 1_000L)
        assertEquals(false, VocabularyReview.isDueForReview(learned, now))
        assertEquals(true, VocabularyReview.isDueForReview(learned, now + 1_000L))
    }

    @Test
    fun newlyMistakenCatalogWordReturnsToQueueAfterShortRetry() {
        val mistaken = VocabularyReview.schedule(
            fresh.copy(isCatalogEntry = true), VocabularyGrade.AGAIN, now
        )
        assertEquals(false, VocabularyReview.isDueForReview(mistaken, now))
        assertEquals(true, VocabularyReview.isDueForReview(
            mistaken, now + VocabularyReview.AGAIN_DELAY_MS
        ))
    }

    @Test
    fun revealingAnAnswerIsGradedAsAgainAndSchedulesMistakeReview() {
        val grade = VocabularyAnswer.grade(fresh.italian, fresh.italian, revealed = true)
        assertEquals(VocabularyGrade.AGAIN, grade)
        val reviewed = VocabularyReview.schedule(fresh, grade!!, now)
        assertEquals(true, reviewed.mistakeActive)
        assertEquals(1, reviewed.lapses)
        assertEquals(now + VocabularyReview.AGAIN_DELAY_MS, reviewed.dueAt)
    }

    @Test
    fun againSchedulesShortRetryAndRecordsLapse() {
        val result = VocabularyReview.schedule(fresh, VocabularyGrade.AGAIN, now)
        assertEquals(now + VocabularyReview.AGAIN_DELAY_MS, result.dueAt)
        assertEquals(0, result.intervalDays)
        assertEquals(0, result.repetitions)
        assertEquals(1, result.lapses)
        assertEquals(2.3, result.easeFactor, 0.0001)
    }

    @Test
    fun goodUsesOneThenThreeDaysBeforeEaseBasedGrowth() {
        val first = VocabularyReview.schedule(fresh, VocabularyGrade.GOOD, now)
        val second = VocabularyReview.schedule(first, VocabularyGrade.GOOD, now)
        val third = VocabularyReview.schedule(second, VocabularyGrade.GOOD, now)

        assertEquals(1, first.intervalDays)
        assertEquals(3, second.intervalDays)
        assertEquals(8, third.intervalDays)
    }

    @Test
    fun easyIncreasesEaseAndSchedulesLongerInterval() {
        val result = VocabularyReview.schedule(fresh, VocabularyGrade.EASY, now)
        assertEquals(4, result.intervalDays)
        assertEquals(2.65, result.easeFactor, 0.0001)
    }


    @Test
    fun wrongAnswerAddsWordToMistakeBookUntilThreeConsecutiveCorrectReviews() {
        val wrong = VocabularyReview.schedule(fresh, VocabularyGrade.AGAIN, now)
        assertEquals(true, wrong.mistakeActive)
        assertEquals(1, wrong.lapses)
        val first = VocabularyReview.schedule(wrong, VocabularyGrade.GOOD, now + 1)
        val second = VocabularyReview.schedule(first, VocabularyGrade.GOOD, now + 2)
        assertEquals(true, second.mistakeActive)
        val third = VocabularyReview.schedule(second, VocabularyGrade.GOOD, now + 3)
        assertEquals(false, third.mistakeActive)
        assertEquals(3, third.correctStreak)
        assertEquals(1, third.lapses)
    }

    @Test
    fun aNewWrongAnswerResetsMistakeRecoveryStreak() {
        val wrong = VocabularyReview.schedule(fresh, VocabularyGrade.AGAIN, now)
        val firstCorrect = VocabularyReview.schedule(wrong, VocabularyGrade.GOOD, now + 1)
        val wrongAgain = VocabularyReview.schedule(firstCorrect, VocabularyGrade.AGAIN, now + 2)
        assertEquals(true, wrongAgain.mistakeActive)
        assertEquals(0, wrongAgain.correctStreak)
        assertEquals(2, wrongAgain.lapses)
    }

    @Test
    fun hardNeverSchedulesEarlierThanThePreviousInterval() {
        val mature = fresh.copy(intervalDays = 5, repetitions = 4)
        val result = VocabularyReview.schedule(mature, VocabularyGrade.HARD, now)
        assertEquals(6, result.intervalDays)
        assertEquals(now + 6 * VocabularyReview.DAY_MS, result.dueAt)
        assertEquals(1, result.repetitions - mature.repetitions)
    }
}
