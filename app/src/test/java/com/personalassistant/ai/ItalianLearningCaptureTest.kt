package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianLearningCaptureTest {
    @Test
    fun capturesExplicitSingleWordsAndFixedExpressions() {
        val found = ItalianLearningCapture.extract(
            """
            今天重点词汇：
            - prenotare — 预订
            - Mi serve una mano — 我需要帮个忙
            """.trimIndent()
        )
        assertEquals(2, found.size)
        assertEquals("prenotare", found[0].italian)
        assertEquals(VocabularyCategory.DAILY.name, found[0].category)
        assertEquals("Mi serve una mano", found[1].italian)
        assertEquals(VocabularyCategory.EXPRESSIONS.name, found[1].category)
    }

    @Test
    fun supportsChineseFirstPairsAndChineseColonSeparators() {
        val found = ItalianLearningCapture.extract(
            """
            预订：prenotare
            意大利语：Non riesco a trovare la strada — 我找不到路
            """.trimIndent()
        )
        assertEquals(2, found.size)
        assertEquals("prenotare", found[0].italian)
        assertEquals("Non riesco a trovare la strada", found[1].italian)
    }

    @Test
    fun ignoresUnpairedChatAndDeduplicatesCandidates() {
        val found = ItalianLearningCapture.extract(
            """
            今天我们讨论如何点餐。
            - grazie — 谢谢
            - GRAZIE — 多谢
            https://example.com
            """.trimIndent()
        )
        assertEquals(1, found.size)
        assertTrue(found.single().chinese.contains("谢"))
    }

    @Test
    fun limitsCandidatesPerReply() {
        val reply = (1..12).joinToString("\n") { "- parola$it — 词语$it" }
        assertEquals(5, ItalianLearningCapture.extract(reply, limit = 5).size)
    }
}
