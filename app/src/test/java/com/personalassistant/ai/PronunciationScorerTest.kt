package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PronunciationScorerTest {
    @Test
    fun italianAccentAndPunctuationDoNotReduceTextMatch() {
        val result = PronunciationScorer.compare(
            "Perché vuoi un caffè?",
            "Perche vuoi un caffe"
        )
        assertEquals(100, result.accuracyPercent)
        assertEquals(0, result.substitutions + result.deletions + result.insertions)
    }

    @Test
    fun chineseShadowingUsesCharacterUnits() {
        val result = PronunciationScorer.compare("你好世界", "你好世")
        assertEquals(75, result.accuracyPercent)
        assertEquals(1, result.deletions)
    }

    @Test
    fun reportsSubstitutionInsertionAndDeletionCounts() {
        val result = PronunciationScorer.compare("buongiorno a tutti", "buonasera tutti oggi")
        assertTrue(result.substitutions + result.insertions + result.deletions > 0)
        assertTrue(result.accuracyPercent in 0..100)
    }

    @Test
    fun emptyRecognitionHasZeroMatch() {
        assertEquals(0, PronunciationScorer.compare("ciao", "").accuracyPercent)
    }
}
