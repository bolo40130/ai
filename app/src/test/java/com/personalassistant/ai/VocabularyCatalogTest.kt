package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VocabularyCatalogTest {
    @Test
    fun expandedCatalogCoversAllCefrLevelsAndUsefulHighFrequencyCategories() {
        val entries = VocabularyCatalog.entries
        assertEquals(776, entries.size)
        assertTrue(entries.isNotEmpty())
        VocabularyLevel.values().forEach { level ->
            assertTrue("Missing ${level.name}", entries.any { it.level == level.name })
        }
        assertEquals(205, entries.count { it.level == VocabularyLevel.A1.name })
        assertEquals(155, entries.count { it.level == VocabularyLevel.A1.name && it.partOfSpeech != "高频句型" })
        assertEquals(191, entries.count { it.level == VocabularyLevel.A2.name })
        assertEquals(141, entries.count { it.level == VocabularyLevel.A2.name && it.partOfSpeech != "高频句型" })
        assertEquals(190, entries.count { it.level == VocabularyLevel.B1.name })
        assertEquals(140, entries.count { it.level == VocabularyLevel.B1.name && it.partOfSpeech != "高频句型" })
        assertEquals(190, entries.count { it.level == VocabularyLevel.B2.name })
        assertEquals(140, entries.count { it.level == VocabularyLevel.B2.name && it.partOfSpeech != "高频句型" })
        assertTrue(entries.any { it.level == "A1" && it.category == "VERBS" })
        assertTrue(entries.any { it.level == "A2" && it.category == "PREPOSITIONS" })
        assertTrue(entries.any { it.level == "B1" && it.category == "CONNECTORS" })
        assertTrue(entries.any { it.level == "B2" && it.category == "EXPRESSIONS" })
        VocabularyLevel.values().forEach { level ->
            val levelWords = entries.filter {
                it.level == level.name && it.partOfSpeech != "高频句型"
            }
            assertEquals(
                "Duplicate word frequency rank for ${level.name}",
                levelWords.size,
                levelWords.map { it.frequencyRank }.toSet().size
            )
            assertEquals(
                "Word frequency ranks must be continuous for ${level.name}",
                (1..levelWords.size).toList(),
                levelWords.map { it.frequencyRank }.sorted()
            )
        }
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
    fun similarChineseGlossesDisambiguateItalianFormsAndUsage() {
        val entries = VocabularyCatalog.entries
        fun meaning(italian: String) = entries.single { it.italian == italian }.chinese

        val pairs = listOf(
            "scegliere" to "scelta",
            "prenotare" to "prenotazione",
            "rapporto" to "relazione",
            "valutare" to "valutazione",
            "rinnovare" to "rinnovo",
            "dimettersi" to "dimissioni"
        )
        pairs.forEach { (first, second) ->
            assertNotEquals(
                "Chinese glosses should distinguish $first and $second",
                meaning(first),
                meaning(second)
            )
        }
        assertTrue(meaning("scegliere").contains("动词"))
        assertTrue(meaning("scelta").contains("名词"))
        assertTrue(meaning("prenotare").contains("动词"))
        assertTrue(meaning("prenotazione").contains("名词"))
        assertTrue(meaning("valutare").contains("动词"))
        assertTrue(meaning("valutazione").contains("名词"))
        assertTrue(meaning("rinnovare").contains("动词"))
        assertTrue(meaning("rinnovo").contains("名词"))
        assertTrue(meaning("dimettersi").contains("动词"))
        assertTrue(meaning("dimissioni").contains("名词"))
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
        assertEquals(576, words.size)
        assertEquals(200, phrases.size)
        VocabularyLevel.values().forEach { level ->
            val levelPhrases = phrases.filter { it.level == level.name }
            assertEquals("Unexpected sentence-pattern count for ${level.name}", 50, levelPhrases.size)
            assertEquals((1..50).toList(), levelPhrases.map { it.frequencyRank }.sorted())
            assertTrue(levelPhrases.all { it.id.startsWith("phrase_${level.name}_") })
        }
        assertTrue(phrases.all { it.category == VocabularyCategory.EXPRESSIONS.name })
        assertTrue(phrases.all { it.italian.endsWith("?") || it.italian.endsWith(".") || it.italian.endsWith("!") })
        assertTrue(phrases.all { it.chinese.isNotBlank() && it.example.isNotBlank() })
    }

    @Test
    fun b2CatalogUsesDistinctUpperIntermediateConnector() {
        val entry = VocabularyCatalog.entries.single { it.level == "B2" && it.frequencyRank == 11 && it.partOfSpeech != "高频句型" }
        assertEquals("ciononostante", entry.italian)
        assertEquals("连接副词", entry.partOfSpeech)
    }

}
