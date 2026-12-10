package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Validation branch snapshot; no runtime behavior change.
class ItalianLearningAdaptationTest {
    private val now = 1_800_000_000_000L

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

    private fun correction(original: String, corrected: String, timestamp: Long = now) =
        ItalianGrammarCorrection(original, corrected, "动词形式需要调整", timestamp)

    @Test
    fun oneMistakeDoesNotLabelVocabularyAsAWeakness() {
        val context = ItalianLearningAdaptation.buildContext(listOf(card(1)), emptyList(), nowMillis = now)
        assertEquals("", context)
    }

    @Test
    fun repeatedLapsesBecomeAContextualTeachingHint() {
        val context = ItalianLearningAdaptation.buildContext(listOf(card(2)), emptyList(), nowMillis = now)
        assertTrue(context.contains("tempo — 时间"))
        assertTrue(context.contains("Non ho molto tempo."))
        assertTrue(context.contains("至少出现过两次"))
    }

    @Test
    fun clearedHistoricalLapsesDoNotRemainAnActiveWeakness() {
        val mastered = card(4).copy(mistakeActive = false, correctStreak = VocabularyReview.CORRECT_STREAK_TO_CLEAR_MISTAKE)
        val context = ItalianLearningAdaptation.buildContext(listOf(mastered), emptyList(), nowMillis = now)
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
        val context = ItalianLearningAdaptation.buildContext(emptyList(), listOf(mistake), nowMillis = now)
        assertTrue(context.contains("只作为短暂回顾线索"))
        assertTrue(context.contains("Buongiorno"))
        assertTrue(context.contains("不要据此认定我长期薄弱"))
    }

    @Test
    fun oneGrammarCorrectionDoesNotCreateAWeaknessHint() {
        val context = ItalianLearningAdaptation.buildContext(
            emptyList(), emptyList(), listOf(correction("Io andare a casa", "Io vado a casa")), now
        )
        assertEquals("", context)
    }

    @Test
    fun repeatedIdenticalGrammarCorrectionBecomesAReviewHint() {
        val corrections = listOf(
            correction("  Io   andare a casa ", "Io vado a casa", now - 1000),
            correction("io andare a casa", "io vado a casa", now)
        )
        val context = ItalianLearningAdaptation.buildContext(emptyList(), emptyList(), corrections, now)
        assertTrue(context.contains("最近30天内重复出现过相同原句和修正表达"))
        assertTrue(context.contains("Io vado a casa", ignoreCase = true))
        assertTrue(context.contains("重复记录：2 次"))
        assertTrue(context.contains("不要推断为固定语法缺陷"))
    }

    @Test
    fun oldGrammarCorrectionsDoNotRemainInTheLearningProfile() {
        val old = correction("Io andare a casa", "Io vado a casa", now - 31L * 24L * 60L * 60L * 1000L)
        val context = ItalianLearningAdaptation.buildContext(emptyList(), emptyList(), listOf(old, old), now)
        assertEquals("", context)
    }

    @Test
    fun differentCorrectionPairsAreNotMergedIntoOneRepeatedError() {
        val corrections = listOf(
            correction("Io andare a casa", "Io vado a casa"),
            correction("Io andare a casa", "Vado a casa")
        )
        val context = ItalianLearningAdaptation.buildContext(emptyList(), emptyList(), corrections, now)
        assertEquals("", context)
    }

    @Test
    fun sharedTutorContextIncludesAdaptationWithoutDroppingMemory() {
        assertEquals(
            "长期记忆\n\n个性化提示",
            ItalianLearningAdaptation.mergeWithMemoryContext("长期记忆", "请教我意大利语", "个性化提示")
        )
        assertEquals(
            "个性化提示",
            ItalianLearningAdaptation.mergeWithMemoryContext("", "请教我意大利语", "个性化提示")
        )
    }

    @Test
    fun sharedTutorContextDoesNotDuplicateLessonAdaptation() {
        val message = "课程提示\\n\\n本机学习记忆（仅用于调整本次教学）：已有提示"
        assertEquals(
            "长期记忆",
            ItalianLearningAdaptation.mergeWithMemoryContext("长期记忆", message, "另一份提示")
        )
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
