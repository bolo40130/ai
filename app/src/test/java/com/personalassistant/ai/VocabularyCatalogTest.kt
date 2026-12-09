package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VocabularyCatalogTest {
    @Test
    fun catalogCoversTheCompleteV11CefrRangeAndUsefulCategories() {
        val entries = VocabularyCatalog.entries
        assertTrue("Vocabulary catalog must not be empty", entries.isNotEmpty())

        // 1.1 acceptance is A1-B2. Future enum additions (C1/C2) do not
        // become mandatory until the later-version curriculum/catalog is added.
        val v11Levels = setOf("A1", "A2", "B1", "B2")
        v11Levels.forEach { level ->
            assertTrue("Missing 1.1 vocabulary level $level", entries.any { it.level == level })
        }
        val supportedLevels = VocabularyLevel.values().map { it.name }.toSet()
        entries.forEach { entry ->
            assertTrue("Unknown CEFR level ${entry.level}: ${entry.italian}", entry.level in supportedLevels)
        }

        assertTrue(entries.any { it.level == "A1" && it.category == "VERBS" })
        assertTrue(entries.any { it.level == "A2" && it.category == "PREPOSITIONS" })
        assertTrue(entries.any { it.level == "B1" && it.category == "CONNECTORS" })
        assertTrue(entries.any { it.level == "B2" && it.category == "EXPRESSIONS" })
    }

    @Test
    fun everyCatalogEntryHasUniqueIdentityAndCompleteLearningContent() {
        val entries = VocabularyCatalog.entries
        assertTrue("Vocabulary catalog must not be empty", entries.isNotEmpty())
        assertEquals(entries.size, entries.map { it.id }.toSet().size)
        // Homonyms may share an Italian spelling when their Chinese senses differ.
        assertEquals(entries.size, entries.map {
            ItalianLessonVocabularyIdentity.key(it.italian, it.chinese)
        }.toSet().size)

        val knownLevels = VocabularyLevel.values().map { it.name }.toSet()
        val knownCategories = VocabularyCategory.values().map { it.name }.toSet()
        entries.forEach { entry ->
            assertTrue("Blank Italian headword: ${entry.id}", entry.italian.isNotBlank())
            assertTrue("Blank Chinese meaning: ${entry.italian}", entry.chinese.isNotBlank())
            assertTrue("Blank Italian example: ${entry.italian}", entry.example.isNotBlank())
            assertTrue("Invalid level: ${entry.level}", entry.level in knownLevels)
            assertTrue("Invalid category: ${entry.category}", entry.category in knownCategories)
            assertTrue("Blank part of speech: ${entry.italian}", entry.partOfSpeech.isNotBlank())
            assertTrue("Invalid frequency rank: ${entry.italian}", entry.frequencyRank > 0)
            assertTrue("Entry is not marked as catalog data: ${entry.italian}", entry.isCatalogEntry)
        }
    }

    @Test
    fun tempoHasSeparateTimeAndWeatherSensesWithContextualExamples() {
        val tempo = VocabularyCatalog.entries.filter {
            VocabularyAnswer.normalize(it.italian) == "tempo"
        }
        assertEquals(2, tempo.size)
        assertEquals(setOf("时间", "天气"), tempo.map { it.chinese }.toSet())
        assertTrue(tempo.single { it.chinese == "时间" }.example.contains("Non ho molto tempo"))
        assertTrue(tempo.single { it.chinese == "天气" }.example.contains("Che tempo fa"))
        assertEquals(2, tempo.map { it.id }.toSet().size)
    }

    @Test
    fun b2CatalogUsesDistinctUpperIntermediateConnector() {
        val entry = VocabularyCatalog.entries.single { it.level == "B2" && it.frequencyRank == 11 }
        assertEquals("ciononostante", entry.italian)
        assertEquals("连接副词", entry.partOfSpeech)
    }

    @Test
    fun vocabularyUsedAcrossTheCurrentCurriculumResolvesToCatalogEntries() {
        val catalog = VocabularyCatalog.entries.map { VocabularyAnswer.normalize(it.italian) }.toSet()
        val courseTerms = ItalianCurriculum.lessons.flatMap { lesson ->
            lesson.vocabulary.mapNotNull { item ->
                item.substringBefore(" —").trim().takeIf { it.isNotBlank() }
            }
        }
        assertTrue("Curriculum should expose vocabulary for catalog alignment", courseTerms.isNotEmpty())

        // The lesson may show a conjugated form while the catalog stores its lemma.
        // Keep this small linguistic alias layer separate from catalog counts.
        val aliases = mapOf(
            "sono" to "essere",
            "abito" to "abitare",
            "ho comprato" to "comprare"
        )
        val missing = courseTerms.filter { term ->
            val normalized = VocabularyAnswer.normalize(term)
            normalized !in catalog &&
                aliases[normalized]?.let { VocabularyAnswer.normalize(it) in catalog } != true
        }
        assertTrue("Course terms missing from vocabulary catalog: $missing", missing.isEmpty())
    }
}
