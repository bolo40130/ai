package com.personalassistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianLessonVocabularyIdentityTest {
    @Test
    fun sameWordAndMeaningMatchDespiteCaseAndWhitespace() {
        assertTrue(ItalianLessonVocabularyIdentity.matches("Tempo", " tempo ;", "tempo", "tempo ;"))
    }

    @Test
    fun sameWordWithDifferentMeaningRemainsSeparateCard() {
        assertFalse(ItalianLessonVocabularyIdentity.matches("tempo", "时间", "tempo", "天气"))
    }

    @Test
    fun differentWordsWithSameMeaningRemainSeparateCards() {
        assertFalse(ItalianLessonVocabularyIdentity.matches("casa", "家", "abitazione", "家"))
    }
}
