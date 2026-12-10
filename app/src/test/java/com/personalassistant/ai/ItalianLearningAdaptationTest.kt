package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianLearningAdaptationTest {
    private fun card(lapses: Int) = VocabularyCard(
        id = "tempo_time",
        italian = "tempo",
        chinese = "时间",
        example = "Non ho molto tempo.",
        createdAt = 1L,
        dueAt = 2L,
        intervalDays = 0,
        repetitions = 0,
        lapses = lapses,
        easeFactor = 2.5,
        mistakeActive = lapses >= 2
    )

    @Test
    fun oneMistakeDoesNotLabelVocabularyAsAWeakness() {
        val context = ItalianLearningAdaptation.buildContext(listOf(card(1)), emptyList())
        assertEquals("", context)
    }

    @Test
    fun repeatedLapsesBecomeAContextualTeachingHint() {
        val context = ItalianLearningAdaptation.buildContext(listOf(card(2)), emptyList())
        assertTrue(context.contains("tempo — 时间"))
        assertTrue(context.contains("Non ho molto tempo."))
        assertTrue(context.contains("至少出现过两次"))
    }

    @Test
    fun clearedHistoricalLapsesDoNotRemainAnActiveWeakness() {
        val mastered = card(4).copy(mistakeActive = false, correctStreak = VocabularyReview.CORRECT_STREAK_TO_CLEAR_MISTAKE)
        val context = ItalianLearningAdaptation.buildContext(listOf(mastered), emptyList())
        assertEquals("", context)
    }

    @Test
    fun unresolvedCourseMistakeIsOnlyARecheckHint() {
        val mistake = ItalianCourseQuizMistake(
            id = "m1",
            lessonId = "a1_u1",
            questionIndex = 0,
            prompt = "选择正确问候语",
            selectedAnswer = "Buonanotte",
            correctAnswer = "Buongiorno",
            explanation = "白天使用",
            timestamp = 10L
        )
        val context = ItalianLearningAdaptation.buildContext(emptyList(), listOf(mistake))
        assertTrue(context.contains("只作为短暂回顾线索"))
        assertTrue(context.contains("Buongiorno"))
        assertTrue(context.contains("不要据此认定我长期薄弱"))
    }

    @Test
    fun adaptationContextIsAppendedWithoutChangingBasePrompt() {
        assertEquals(
            "基础教学\n\n个性化提示",
            ItalianLearningAdaptation.appendContext("基础教学", "个性化提示")
        )
        assertEquals("基础教学", ItalianLearningAdaptation.appendContext("基础教学", ""))
    }
}
