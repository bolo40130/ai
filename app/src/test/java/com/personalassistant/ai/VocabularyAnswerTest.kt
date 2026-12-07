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
    fun sentencePatternAnswersDoNotRequireFinalPunctuation() {
        assertEquals(
            VocabularyGrade.GOOD,
            VocabularyAnswer.grade(
                "Posso prendere l'ordine",
                "Posso prendere l'ordine?"
            )
        )
        assertEquals(
            VocabularyGrade.GOOD,
            VocabularyAnswer.grade(
                "Arrivo subito!",
                "Arrivo subito."
            )
        )
    }

    @Test
    fun revealedAnswerIsRecordedAsFailedRecall() {
        assertEquals(VocabularyGrade.AGAIN, VocabularyAnswer.grade("scuola", "scuola", revealed = true))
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
