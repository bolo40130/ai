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
    fun commonPolysemousEntriesHaveSeparateContextualCards() {
        val expected = mapOf(
            "cucina" to mapOf("厨房" to "La cucina è", "烹饪；菜系" to "cucina italiana"),
            "macchina" to mapOf("汽车" to "in macchina", "机器" to "produce caffè"),
            "paese" to mapOf("城镇；小镇" to "piccolo paese", "国家" to "paese europeo"),
            "ricetta" to mapOf("处方" to "Il medico", "食谱；做法" to "facile da preparare"),
            "binario" to mapOf("站台" to "parte dal binario", "铁轨；轨道" to "binario principale"),
            "ricordare" to mapOf("记得" to "Ricordo bene", "提醒" to "Ricordami di"),
            "piatto" to mapOf("盘子" to "Metti il piatto", "菜肴；一道菜" to "Questo piatto"),
            "resto" to mapOf("找零" to "Ecco il suo resto", "剩余部分" to "resto del lavoro"),
            "visita" to mapOf("就诊；体检" to "fissare una visita", "参观；拜访" to "visita al museo"),
            "mancare" to mapOf("缺少" to "manca un documento", "想念" to "manca la mia famiglia"),
            "sostenere" to mapOf("支持" to "Sostengo questa proposta", "主张；认为" to "sostiene che"),
            "riconoscere" to mapOf("承认" to "Riconosco di aver", "认出；辨认" to "Riconosco la sua voce"),
            "prevedere" to mapOf("规定" to "Il contratto prevede", "预料/计划" to "prevedono un aumento"),
            "provare" to mapOf("试穿" to "provare questa giacca", "尝试" to "provare un metodo"),
            "esperienza" to mapOf("经历" to "bella esperienza", "经验" to "molta esperienza"),
            "raggiungere" to mapOf("达成" to "raggiungere il mio obiettivo", "到达" to "raggiunge Roma"),
            "perché" to mapOf("因为" to "Studio perché", "为什么" to "Perché studi"),
            "prendere" to mapOf("点（餐）" to "Prendo un caffè", "拿；取" to "Prendo il libro", "乘坐" to "Prendo l'autobus"),
            "servire" to mapOf("需要" to "Mi serve una penna", "服务" to "serve i clienti"),
            "comune" to mapOf("常见的" to "problema abbastanza comune", "共同的" to "interesse comune"),
            "assumere" to mapOf("采取" to "assumere un atteggiamento", "承担" to "assunto la responsabilità", "假定" to "assumere che", "雇用" to "assumere due persone"),
            "disponibile" to mapOf("可用的" to "disponibile un tavolo", "有空的" to "disponibile domani"),
            "libero" to mapOf("有空的" to "libero sabato", "自由的" to "libero di scegliere"),
            "condizione" to mapOf("状况" to "condizione dell'appartamento", "条件" to "condizione necessaria"),
            "disponibilità" to mapOf("意愿；乐于帮忙" to "tua disponibilità", "可用性" to "disponibilità dei posti"),
            "confronto" to mapOf("讨论；交流" to "Dopo il confronto", "比较" to "A confronto con"),
            "occasione" to mapOf("机会" to "occasione per imparare", "场合；时机" to "In quell'occasione"),
            "ragione" to mapOf("有道理；正确" to "Hai ragione", "原因；理由" to "ragione del ritardo")
        )
        expected.forEach { (italian, senses) ->
            val cards = VocabularyCatalog.entries.filter {
                VocabularyAnswer.normalize(it.italian) == italian
            }
            assertEquals("$italian should have one card per distinct sense", senses.size, cards.size)
            senses.forEach { (meaning, exampleFragment) ->
                val card = cards.single { it.chinese == meaning }
                assertTrue("$italian / $meaning has the wrong context example",
                    card.example.contains(exampleFragment, ignoreCase = true))
                assertTrue("$italian / $meaning needs a distinct stable ID", card.id.isNotBlank())
            }
        }
    }

    @Test
    fun curriculumUsesTheIntendedSenseForSplitCatalogWords() {
        val expected = mapOf(
            "binario" to "站台",
            "visita" to "就诊；体检",
            "prevedere" to "预料/计划",
            "provare" to "试穿",
            "esperienza" to "经历",
            "raggiungere" to "达成",
            "consegna" to "提交；交付",
            "secondo" to "根据；按照"
        )
        expected.forEach { (italian, chinese) ->
            assertTrue(
                "Course term $italian should resolve to its exact catalog sense",
                VocabularyCatalog.entries.any {
                    VocabularyAnswer.normalize(it.italian) == italian && it.chinese == chinese
                }
            )
        }
    }

    @Test
    fun additionalPolysemousEntriesHaveSeparateSenseCardsAndExamples() {
        val expected = mapOf(
            "appena" to mapOf("刚刚" to "Sono appena arrivato", "一……就" to "Appena arrivo a casa"),
            "ancora" to mapOf("还；仍然" to "Aspetto ancora", "再；又" to "ripetere ancora una volta"),
            "spostare" to mapOf("移动" to "spostare la sedia", "改期" to "spostare l'appuntamento"),
            "concludere" to mapOf("结束" to "concludere il lavoro", "得出结论" to "concludere che")
        )
        expected.forEach { (italian, senses) ->
            val cards = VocabularyCatalog.entries.filter {
                VocabularyAnswer.normalize(it.italian) == italian
            }
            assertEquals("$italian should have distinct cards", senses.size, cards.size)
            senses.forEach { (meaning, fragment) ->
                val card = cards.single { it.chinese == meaning }
                assertTrue("$italian / $meaning has the wrong example",
                    card.example.contains(fragment, ignoreCase = true))
            }
        }
        val camera = VocabularyCatalog.entries.single {
            VocabularyAnswer.normalize(it.italian) == "camera"
        }
        assertEquals("房间", camera.chinese)
    }

    @Test
    fun occupiedAndRequiredSensesHaveDistinctContextualCards() {
        val expected = mapOf(
            "occupato" to mapOf(
                "忙碌的" to "sono occupato",
                "被占用的" to "Questo tavolo è occupato"
            ),
            "richiedere" to mapOf(
                "申请；请求" to "richiedere un documento",
                "需要；要求" to "richiede molta pazienza"
            )
        )
        expected.forEach { (italian, senses) ->
            val cards = VocabularyCatalog.entries.filter {
                VocabularyAnswer.normalize(it.italian) == italian
            }
            assertEquals("$italian should have separate sense cards", senses.size, cards.size)
            senses.forEach { (meaning, fragment) ->
                val card = cards.single { it.chinese == meaning }
                assertTrue("$italian / $meaning has a mismatched example",
                    card.example.contains(fragment, ignoreCase = true))
            }
        }
    }

    @Test
    fun restaurantServiceExpressionsIngredientsAndAllergensAreCataloguedAndQueryable() {
        val entries = VocabularyCatalog.entries

        val serviceExpressions = setOf(
            "Buonasera! Benvenuti.", "Avete prenotato?", "Vi accomodate, prego.",
            "Posso portarvi il menu?", "Siete pronti per ordinare?",
            "Posso prendere il vostro ordine?", "Cosa desidera?", "Desiderate altro?",
            "È tutto?", "Ecco a voi.", "Buon appetito!", "Mi dispiace per l'attesa.",
            "Posso portarvi il conto?", "Come desidera pagare?",
            "Mi dispiace, provvedo subito.", "Lo vuole da asporto?",
            "Grazie e arrivederci, buona serata!"
        )
        val expressionCards = entries.filter { it.italian in serviceExpressions }
        assertEquals(serviceExpressions.size, expressionCards.size)
        expressionCards.forEach { card ->
            assertEquals("A1", card.level)
            assertEquals("EXPRESSIONS", card.category)
            assertTrue("Service expression example must be a natural Italian short sentence",
                card.example.isNotBlank())
        }
        assertEquals(expressionCards.size, expressionCards.map { it.frequencyRank }.toSet().size)

        val ingredientHeads = setOf(
            "nigiri", "sashimi", "maki", "uramaki", "gunkan", "temaki", "wasabi",
            "zenzero", "salsa di soia", "bacchette", "alga nori", "salmone", "tonno",
            "gambero", "avocado", "philadelphia", "teriyaki", "tobiko", "ikura",
            "unagi", "tartare", "tataki", "tempura", "coperto", "menu alla carta"
        )
        val ingredientCards = entries.filter { it.italian in ingredientHeads }
        assertEquals(ingredientHeads.size, ingredientCards.size)
        ingredientCards.forEach { card ->
            assertEquals("A2", card.level)
            assertEquals("NOUNS", card.category)
        }
        assertEquals(ingredientCards.size, ingredientCards.map { it.frequencyRank }.toSet().size)

        val allergenHeads = setOf(
            "glutine", "lattosio", "crostacei", "soia", "sesamo", "frutta a guscio",
            "arachidi", "senape", "sedano", "molluschi", "anidride solforosa e solfiti"
        )
        val allergenCards = entries.filter { it.italian in allergenHeads }
        assertEquals(allergenHeads.size, allergenCards.size)
        allergenCards.forEach { card ->
            assertEquals("B1", card.level)
            assertEquals("NOUNS", card.category)
        }
        assertEquals(allergenCards.size, allergenCards.map { it.frequencyRank }.toSet().size)
    }

    @Test
    fun b2CatalogUsesDistinctUpperIntermediateConnector() {
        val entry = VocabularyCatalog.entries.single { it.level == "B2" && it.frequencyRank == 11 }
        assertEquals("ciononostante", entry.italian)
        assertEquals("连接副词", entry.partOfSpeech)
    }

    @Test
    fun everyCatalogEntryHasValidLevelCategoryPartOfSpeechRankAndReviewDefaults() {
        val entries = VocabularyCatalog.entries
        assertTrue("Vocabulary catalog must not be empty", entries.isNotEmpty())

        val knownLevels = VocabularyLevel.values().map { it.name }.toSet()
        val knownCategories = VocabularyCategory.values().map { it.name }.toSet()

        entries.forEach { entry ->
            assertTrue("Unknown level ${entry.level}: ${entry.id}", entry.level in knownLevels)
            assertTrue("Unknown category ${entry.category}: ${entry.id}", entry.category in knownCategories)
            assertTrue("Blank part of speech: ${entry.id}", entry.partOfSpeech.isNotBlank())
            assertTrue("Frequency rank must be positive: ${entry.id}", entry.frequencyRank > 0)
            assertTrue("Catalog entry must be flagged as catalog data: ${entry.id}", entry.isCatalogEntry)
            assertEquals("Unexpected intervalDays on ${entry.id}", 0, entry.intervalDays)
            assertEquals("Unexpected repetitions on ${entry.id}", 0, entry.repetitions)
            assertEquals("Unexpected lapses on ${entry.id}", 0, entry.lapses)
            assertEquals("Unexpected easeFactor on ${entry.id}", 2.5, entry.easeFactor, 1e-9)
            assertFalse("Catalog card must not carry an active mistake: ${entry.id}", entry.mistakeActive)
            assertEquals("Unexpected correctStreak on ${entry.id}", 0, entry.correctStreak)
        }
    }

    @Test
    fun catalogIdsFollowTheStableCefrSlugSchemeAndAreUnique() {
        val entries = VocabularyCatalog.entries
        entries.forEach { entry ->
            assertTrue("Catalog id must be non-blank: ${entry.id}", entry.id.isNotBlank())
            assertTrue("Catalog id must start with the cefr_ prefix: ${entry.id}",
                entry.id.startsWith("cefr_"))
            assertTrue("Catalog id must not contain whitespace: ${entry.id}",
                entry.id.none { it.isWhitespace() })
        }
        assertEquals("Catalog ids must be unique", entries.size, entries.map { it.id }.toSet().size)
    }

    @Test
    fun italianHeadwordChineseSenseAndExampleAreNonBlankAndConsistent() {
        val entries = VocabularyCatalog.entries
        entries.forEach { entry ->
            assertTrue("Blank Italian headword: ${entry.id}", entry.italian.isNotBlank())
            assertTrue("Blank Chinese meaning: ${entry.id}", entry.chinese.isNotBlank())
            assertTrue("Blank Italian example sentence: ${entry.id}", entry.example.isNotBlank())
            assertTrue("Example must contain more than the headword: ${entry.id}",
                entry.example.trim().length > entry.italian.trim().length)
        }
    }

    @Test
    fun levelTenExpansionAddsTwentyUniqueCardsPerCefrLevelWithDefaults() {
        val baselineMaxRank = mapOf("A1" to 174, "A2" to 171, "B1" to 142, "B2" to 139)
        baselineMaxRank.keys.forEach { level ->
            val added = VocabularyCatalog.entries.filter {
                it.level == level && it.frequencyRank > baselineMaxRank.getValue(level)
            }
            assertEquals("Expected twenty added cards for $level", 20, added.size)
            assertEquals(added.size, added.map { it.id }.toSet().size)
            added.forEach { card ->
                assertTrue(card.id.startsWith("cefr_"))
                assertTrue(card.italian.isNotBlank() && card.chinese.isNotBlank() && card.example.isNotBlank())
                assertTrue(card.isCatalogEntry)
                assertEquals(0, card.intervalDays)
                assertEquals(0, card.repetitions)
                assertEquals(0, card.lapses)
                assertEquals(2.5, card.easeFactor, 1e-9)
                assertFalse(card.mistakeActive)
                assertEquals(0, card.correctStreak)
            }
        }
    }

    @Test
    fun vocabularyUsedAcrossTheCurrentCurriculumResolvesToCatalogEntries() {        val catalog = VocabularyCatalog.entries.map { VocabularyAnswer.normalize(it.italian) }.toSet()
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
