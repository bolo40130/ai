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
    fun treatsCanonicallyEquivalentUnicodeAsTheSameAnswer() {
        assertEquals(
            VocabularyAnswer.normalize("perché"),
            VocabularyAnswer.normalize("perche\u0301")
        )
    }
}
