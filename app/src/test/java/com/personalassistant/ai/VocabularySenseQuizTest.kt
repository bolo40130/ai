package com.personalassistant.ai

import org.junit.Assert.*
import org.junit.Test

class VocabularySenseQuizTest {
    @Test
    fun tempoWeatherQuestionIncludesTimeAsSameWordDistractor() {
        val weather = VocabularyCatalog.entries.single { it.italian == "tempo" && it.chinese == "天气" }
        val question = VocabularySenseQuiz.question(weather, VocabularyCatalog.entries)

        assertNotNull(question)
        assertEquals(weather.id, question!!.cardId)
        assertEquals(weather.example, question.example)
        assertEquals("天气", question.correctMeaning)
        assertTrue(question.options.contains("时间"))
        assertEquals(4, question.options.size)
        assertEquals(4, question.options.distinct().size)
        assertEquals(1, question.options.count { it == question.correctMeaning })
    }

    @Test
    fun eachDistinctSenseGetsItsOwnQuestionIdentityAndMeaning() {
        val time = VocabularyCatalog.entries.single { it.italian == "tempo" && it.chinese == "时间" }
        val weather = VocabularyCatalog.entries.single { it.italian == "tempo" && it.chinese == "天气" }

        val timeQuestion = VocabularySenseQuiz.question(time, VocabularyCatalog.entries)
        val weatherQuestion = VocabularySenseQuiz.question(weather, VocabularyCatalog.entries)

        assertNotNull(timeQuestion)
        assertNotNull(weatherQuestion)
        assertNotEquals(timeQuestion!!.cardId, weatherQuestion!!.cardId)
        assertNotEquals(timeQuestion.correctMeaning, weatherQuestion.correctMeaning)
    }

    @Test
    fun practiceSetContainsOnlyGenuinelyPolysemousCatalogCards() {
        val practice = VocabularySenseQuiz.polysemousCards(VocabularyCatalog.entries)

        assertTrue(practice.any { it.italian == "tempo" && it.chinese == "时间" })
        assertTrue(practice.any { it.italian == "tempo" && it.chinese == "天气" })
        assertFalse(practice.any { it.italian == "casa" })
        assertTrue(practice.all { it.isCatalogEntry })
    }

    @Test
    fun questionRequiresAnExampleAndEnoughDistinctMeanings() {
        val card = VocabularyCatalog.entries.first()
        assertNull(VocabularySenseQuiz.question(card.copy(example = ""), VocabularyCatalog.entries))
        assertNull(VocabularySenseQuiz.question(card, listOf(card, card.copy(id = "duplicate"))))
    }

    @Test
    fun practiceSetExcludesPolysemousCardsWithoutEnoughDistinctChoices() {
        fun card(id: String, italian: String, chinese: String) = VocabularyCard(
            id = id, italian = italian, chinese = chinese, example = "Esempio.",
            createdAt = 1L, dueAt = 1L, intervalDays = 0, repetitions = 0,
            lapses = 0, easeFactor = 2.5, isCatalogEntry = true
        )
        val limitedCatalog = listOf(
            card("tempo_time", "tempo", "时间"),
            card("tempo_weather", "tempo", "天气"),
            card("casa", "casa", "房子"),
            card("lavoro", "lavoro", "工作")
        )

        assertTrue(VocabularySenseQuiz.polysemousCards(limitedCatalog).isEmpty())
    }

    @Test
    fun everyCardInPracticeSetCanProduceACompleteQuestion() {
        val practice = VocabularySenseQuiz.polysemousCards(VocabularyCatalog.entries)

        assertTrue(practice.isNotEmpty())
        assertTrue(practice.all { VocabularySenseQuiz.question(it, VocabularyCatalog.entries) != null })
    }
}
