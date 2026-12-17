package com.personalassistant.ai

import kotlin.math.roundToInt

enum class VocabularyLevel(val label: String) {
    A1("A1 入门"), A2("A2 初级"), B1("B1 中级"), B2("B2 中高级")
}

enum class VocabularyCategory(val label: String) {
    DAILY("日常高频"), VERBS("常用动词"), NOUNS("常用名词"),
    ADJECTIVES("形容词"), ADVERBS("副词"), CONNECTORS("连接词"),
    PREPOSITIONS("介词"), EXPRESSIONS("固定表达")
}

/** A locally stored Italian vocabulary card with a simple SM-2-inspired schedule. */
data class VocabularyCard(
    val id: String,
    val italian: String,
    val chinese: String,
    val example: String,
    val createdAt: Long,
    val dueAt: Long,
    val intervalDays: Int,
    val repetitions: Int,
    val lapses: Int,
    val easeFactor: Double,
    val level: String = VocabularyLevel.A1.name,
    val category: String = VocabularyCategory.DAILY.name,
    val partOfSpeech: String = "",
    val frequencyRank: Int = 0,
    val isCatalogEntry: Boolean = false,
    val mistakeActive: Boolean = false,
    val correctStreak: Int = 0
)

enum class VocabularyGrade { AGAIN, HARD, GOOD, EASY }

/** Normalize harmless casing/spacing differences without erasing meaningful Italian accents. */
object VocabularyAnswer {
    fun normalize(value: String): String =
        java.text.Normalizer.normalize(value.trim().lowercase(java.util.Locale.ITALIAN), java.text.Normalizer.Form.NFC)
            .replace(Regex("\\s+"), " ")

    /** Revealing the answer means the word was not recalled and must be reviewed again. */
    fun grade(answer: String, expected: String, revealed: Boolean = false): VocabularyGrade? {
        if (revealed) return VocabularyGrade.AGAIN
        if (answer.isBlank()) return null
        return if (normalize(answer) == normalize(expected)) VocabularyGrade.GOOD else VocabularyGrade.AGAIN
    }
}

object VocabularyReview {
    const val AGAIN_DELAY_MS = 10 * 60 * 1000L
    const val CORRECT_STREAK_TO_CLEAR_MISTAKE = 3

    /**
     * Fresh built-in catalog entries belong to level learning, not the due-review
     * queue. Personal cards and previously attempted catalog cards enter spaced
     * repetition as soon as they have a review history or an active mistake.
     */
    /** Keep queue display order and the card selected by a visible row identical. */
    fun orderQueue(cards: List<VocabularyCard>, now: Long): List<VocabularyCard> =
        cards.sortedWith(
            compareBy<VocabularyCard> { if (isDueForReview(it, now)) 0 else 1 }
                .thenBy { it.dueAt }
                .thenByDescending { it.lapses }
        )

    /** Italian example context must not appear until the learner submits or reveals an answer. */
    fun shouldShowItalianContext(answerSubmittedOrRevealed: Boolean): Boolean =
        answerSubmittedOrRevealed

    /** A word is mastered after three reviews only when it is no longer an active mistake. */
    fun isMastered(card: VocabularyCard): Boolean =
        card.repetitions >= 3 && !card.mistakeActive

    fun isDueForReview(card: VocabularyCard, now: Long): Boolean =
        card.dueAt <= now &&
            (!card.isCatalogEntry || card.repetitions > 0 || card.mistakeActive || card.lapses > 0)

    fun schedule(card: VocabularyCard, grade: VocabularyGrade, now: Long): VocabularyCard {
        var ease = card.easeFactor.coerceIn(1.3, 3.0)
        var repetitions = card.repetitions
        var lapses = card.lapses
        var correctStreak = card.correctStreak
        var mistakeActive = card.mistakeActive
        val interval: Int
        val due: Long

        when (grade) {
            VocabularyGrade.AGAIN -> {
                repetitions = 0
                lapses++
                correctStreak = 0
                mistakeActive = true
                ease = (ease - 0.20).coerceAtLeast(1.3)
                due = now + AGAIN_DELAY_MS
                interval = 0
            }
            VocabularyGrade.HARD -> {
                correctStreak = (correctStreak + 1).coerceAtMost(CORRECT_STREAK_TO_CLEAR_MISTAKE)
                if (correctStreak >= CORRECT_STREAK_TO_CLEAR_MISTAKE) mistakeActive = false
                ease = (ease - 0.15).coerceAtLeast(1.3)
                interval = when {
                    card.intervalDays <= 0 -> 1
                    else -> (card.intervalDays * 1.2).roundToInt().coerceAtLeast(card.intervalDays + 1)
                }
                repetitions++
                due = now + interval * DAY_MS
            }
            VocabularyGrade.GOOD -> {
                correctStreak = (correctStreak + 1).coerceAtMost(CORRECT_STREAK_TO_CLEAR_MISTAKE)
                if (correctStreak >= CORRECT_STREAK_TO_CLEAR_MISTAKE) mistakeActive = false
                interval = when (card.repetitions) {
                    0 -> 1
                    1 -> 3
                    else -> (card.intervalDays * ease).roundToInt().coerceAtLeast(card.intervalDays + 1)
                }
                repetitions++
                due = now + interval * DAY_MS
            }
            VocabularyGrade.EASY -> {
                correctStreak = (correctStreak + 1).coerceAtMost(CORRECT_STREAK_TO_CLEAR_MISTAKE)
                if (correctStreak >= CORRECT_STREAK_TO_CLEAR_MISTAKE) mistakeActive = false
                ease = (ease + 0.15).coerceAtMost(3.0)
                interval = when (card.repetitions) {
                    0 -> 4
                    1 -> 6
                    else -> (card.intervalDays * (ease + 0.3)).roundToInt().coerceAtLeast(card.intervalDays + 1)
                }
                repetitions++
                due = now + interval * DAY_MS
            }
        }
        return card.copy(
            dueAt = due,
            intervalDays = interval,
            repetitions = repetitions,
            lapses = lapses,
            easeFactor = ease,
            mistakeActive = mistakeActive,
            correctStreak = correctStreak
        )
    }

    const val DAY_MS = 24 * 60 * 60 * 1000L
}
