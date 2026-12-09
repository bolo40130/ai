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
        assertEquals(135, entries.count { it.level == VocabularyLevel.A1.name })
        assertEquals(121, entries.count { it.level == VocabularyLevel.A2.name })
        assertEquals(107, entries.count { it.level == VocabularyLevel.B1.name })
        assertEquals(107, entries.count { it.level == VocabularyLevel.B2.name })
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
    fun b2CatalogUsesDistinctUpperIntermediateConnector() {
        val entry = VocabularyCatalog.entries.single { it.level == "B2" && it.frequencyRank == 11 }
        assertEquals("ciononostante", entry.italian)
        assertEquals("连接副词", entry.partOfSpeech)
    }

}
