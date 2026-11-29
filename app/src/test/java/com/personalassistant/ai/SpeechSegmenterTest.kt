package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeechSegmenterTest {
    @Test
    fun chineseTextUsesShorterNativeTtsChunks() {
        assertEquals(42, SpeechSegmenter.maxChunkChars("这是一段中文语音"))
    }

    @Test
    fun italianTextKeepsTheDefaultChunkLimit() {
        assertEquals(90, SpeechSegmenter.maxChunkChars("Questa è una frase italiana."))
    }

    @Test
    fun longChineseTextIsBoundedEvenWithoutPunctuation() {
        val text = "这".repeat(100)
        assertEquals(42, SpeechSegmenter.nextSafeBoundary(text, flush = false))
    }

    @Test
    fun sentenceBoundaryBeforeLimitIsPreferred() {
        val text = "你好。".repeat(30)
        assertEquals(3, SpeechSegmenter.nextSafeBoundary(text, flush = false))
    }

    @Test
    fun splitAllBoundsLongChineseManualSpeech() {
        val text = "这".repeat(100)
        val chunks = SpeechSegmenter.splitAll(text)
        assertEquals(text, chunks.joinToString(""))
        assertEquals(true, chunks.all { it.length <= 42 })
        assertEquals(3, chunks.size)
    }

    @Test
    fun splitAllPreservesItalianSentenceBoundaries() {
        assertEquals(
            listOf("Buongiorno.", "Come stai?"),
            SpeechSegmenter.splitAll("Buongiorno. Come stai?")
        )
    }

    @Test
    fun shortPendingTextWaitsUntilFlush() {
        assertNull(SpeechSegmenter.nextSafeBoundary("Ciao", flush = false))
        assertEquals(4, SpeechSegmenter.nextSafeBoundary("Ciao", flush = true))
    }
}
