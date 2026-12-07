package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VocabularyCatalogTest {
    @Test
    fun expandedCatalogCoversAllCefrLevelsAndUsefulHighFrequencyCategories() {
        val entries = VocabularyCatalog.entries
        assertTrue(entries.isNotEmpty())
        VocabularyLevel.values().forEach { level ->
            assertTrue("Missing ${level.name}", entries.any { it.level == level.name })
        }
        assertEquals(125, entries.count { it.level == VocabularyLevel.A1.name })
        assertEquals(111, entries.count { it.level == VocabularyLevel.A2.name })
        assertEquals(110, entries.count { it.level == VocabularyLevel.B1.name })
        assertEquals(110, entries.count { it.level == VocabularyLevel.B2.name })
        assertTrue(entries.any { it.level == "A1" && it.category == "VERBS" })
        assertTrue(entries.any { it.level == "A2" && it.category == "PREPOSITIONS" })
        assertTrue(entries.any { it.level == "B1" && it.category == "CONNECTORS" })
        assertTrue(entries.any { it.level == "B2" && it.category == "EXPRESSIONS" })
    }

    @Test
    fun expandedCatalogIdsAreUniqueAndEveryEntryHasChineseMeaningAndExample() {
        val entries = VocabularyCatalog.entries
        assertEquals(entries.size, entries.map { it.id }.toSet().size)
        assertEquals(entries.size, entries.map { VocabularyAnswer.normalize(it.italian) }.toSet().size)
        entries.forEach {
            assertTrue(it.italian.isNotBlank())
            assertTrue(it.chinese.isNotBlank())
            assertTrue(it.example.isNotBlank())
            assertTrue(it.frequencyRank > 0)
            assertTrue(it.isCatalogEntry)
        }
    }

    @Test
    fun levelsAndCategoriesAreRestrictedToKnownValues() {
        VocabularyCatalog.entries.forEach {
            assertTrue(VocabularyLevel.values().any { level -> level.name == it.level })
            assertTrue(VocabularyCategory.values().any { category -> category.name == it.category })
            assertFalse(it.partOfSpeech.isBlank())
        }
    }
    @Test
    fun highFrequencySentencePatternsAreSeparatedAndDistributedAcrossAllLevels() {
        val entries = VocabularyCatalog.entries
        val phrases = entries.filter { it.partOfSpeech == "高频句型" }
        val words = entries.filter { it.partOfSpeech != "高频句型" }
        assertEquals(356, words.size)
        assertEquals(100, phrases.size)
        VocabularyLevel.values().forEach { level ->
            val levelPhrases = phrases.filter { it.level == level.name }
            assertEquals("Unexpected sentence-pattern count for ${level.name}", 20, levelPhrases.size)
            assertEquals((1..25).toList(), levelPhrases.map { it.frequencyRank }.sorted())
        }
        assertTrue(phrases.all { it.category == VocabularyCategory.EXPRESSIONS.name })
        assertTrue(phrases.all { it.italian.endsWith("?") || it.italian.endsWith(".") })
        assertTrue(phrases.all { it.chinese.isNotBlank() && it.example.isNotBlank() })
    }

    @Test
    fun b2CatalogUsesDistinctUpperIntermediateConnector() {
        val entry = VocabularyCatalog.entries.single { it.level == "B2" && it.frequencyRank == 11 && it.partOfSpeech != "高频句型" }
        assertEquals("ciononostante", entry.italian)
        assertEquals("连接副词", entry.partOfSpeech)
    }

}
