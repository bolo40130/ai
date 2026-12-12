package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLanguageSegmenterTest {
    @Test
    fun mixedChineseAndItalianTextKeepsPunctuationWithItsLanguageRun() {
        assertEquals(
            listOf(
                VoiceTextSegment("it", "Ciao, "),
                VoiceTextSegment("zh", "你好！ "),
                VoiceTextSegment("it", "come stai?")
            ),
            VoiceLanguageSegmenter.split("Ciao, 你好！ come stai?")
        )
    }

    @Test
    fun numbersAndPunctuationStayWithThePreviousLanguage() {
        assertEquals(
            listOf(VoiceTextSegment("it", "Ciao 123!")),
            VoiceLanguageSegmenter.split("Ciao 123!")
        )
    }

    @Test
    fun numericOnlyTextUsesTheItalianDefaultProfile() {
        assertEquals(
            listOf(VoiceTextSegment("it", "2026")),
            VoiceLanguageSegmenter.split("2026")
        )
    }

    @Test
    fun emptyInputProducesNoSegments() {
        assertTrue(VoiceLanguageSegmenter.split("").isEmpty())
    }
}
