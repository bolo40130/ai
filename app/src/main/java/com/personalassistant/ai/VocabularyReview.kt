package com.personalassistant.ai

import kotlin.math.roundToInt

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
    val easeFactor: Double
)

enum class VocabularyGrade { AGAIN, HARD, GOOD, EASY }

object VocabularyReview {
    const val AGAIN_DELAY_MS = 10 * 60 * 1000L

    fun schedule(card: VocabularyCard, grade: VocabularyGrade, now: Long): VocabularyCard {
        var ease = card.easeFactor.coerceIn(1.3, 3.0)
        var repetitions = card.repetitions
        var lapses = card.lapses
        val interval: Int
        val due: Long

        when (grade) {
            VocabularyGrade.AGAIN -> {
                repetitions = 0
                lapses++
                ease = (ease - 0.20).coerceAtLeast(1.3)
                due = now + AGAIN_DELAY_MS
                interval = 0
            }
            VocabularyGrade.HARD -> {
                ease = (ease - 0.15).coerceAtLeast(1.3)
                interval = when {
                    card.intervalDays <= 0 -> 1
                    else -> (card.intervalDays * 1.2).roundToInt().coerceAtLeast(card.intervalDays + 1)
                }
                repetitions++
                due = now + interval * DAY_MS
            }
            VocabularyGrade.GOOD -> {
                interval = when (card.repetitions) {
                    0 -> 1
                    1 -> 3
                    else -> (card.intervalDays * ease).roundToInt().coerceAtLeast(card.intervalDays + 1)
                }
                repetitions++
                due = now + interval * DAY_MS
            }
            VocabularyGrade.EASY -> {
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
            easeFactor = ease
        )
    }

    const val DAY_MS = 24 * 60 * 60 * 1000L
}
