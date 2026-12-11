package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class VocabularyAnswerTest {
    @Test
    fun ignoresCaseAndExtraWhitespace() {
        assertEquals("vorrei prenotare", VocabularyAnswer.normalize("  VORREI   prenotare "))
    }

    @Test
    fun preservesItalianAccentDifferences() {
        assertEquals("perché", VocabularyAnswer.normalize("PERCHÉ"))
        assertNotEquals(
            VocabularyAnswer.normalize("perche"),
            VocabularyAnswer.normalize("perché")
        )
    }


    @Test
    fun searchIgnoresOptionalItalianDiacriticsButKeepsChineseSearch() {
        assertEquals(
            VocabularyAnswer.normalizeForSearch("perché"),
            VocabularyAnswer.normalizeForSearch("PERCHE")
        )
        assertEquals(
            VocabularyAnswer.normalizeForSearch("città"),
            VocabularyAnswer.normalizeForSearch("citta")
        )
        assertEquals("餐厅 点餐", VocabularyAnswer.normalizeForSearch(" 餐厅   点餐 "))
    }

    @Test
    fun revealingAnswerCountsAsAgainEvenWhenDisplayedAnswerIsCorrect() {
        assertEquals(VocabularyGrade.AGAIN, VocabularyAnswer.grade("scuola", "scuola", revealed = true))
    }

    @Test
    fun revealingAnswerCountsAsAgainEvenWhenInputIsBlank() {
        assertEquals(VocabularyGrade.AGAIN, VocabularyAnswer.grade("", "scuola", revealed = true))
    }

    @Test
    fun typedAnswersMapToGoodOrAgain() {
        assertEquals(VocabularyGrade.GOOD, VocabularyAnswer.grade(" SCUOLA ", "scuola"))
        assertEquals(VocabularyGrade.AGAIN, VocabularyAnswer.grade("scuol", "scuola"))
        assertEquals(null, VocabularyAnswer.grade("", "scuola"))
    }

    @Test
    fun treatsCanonicallyEquivalentUnicodeAsTheSameAnswer() {
        assertEquals(
            VocabularyAnswer.normalize("perché"),
            VocabularyAnswer.normalize("perche\u0301")
        )
    }
}
