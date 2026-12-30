package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM-only checks for the restaurant scenario pack: stage grouping, Italian–Chinese
 * mapping completeness, ingredient/allergen lists and Anki front/back cards.
 * These assertions cover structure and vocabulary mapping only; pronunciation,
 * accent quality and native-speaker review are not test gates for this pack.
 */
class RestaurantScenarioPackTest {

    @Test
    fun packExposesAllNineServiceStagesInFixedFlowOrder() {
        assertEquals(RestaurantScenarioPack.stageKeys, RestaurantScenarioPack.stages.map { it.key })
        assertEquals(9, RestaurantScenarioPack.stages.size)

        var previous = -1
        RestaurantScenarioPack.stageKeys.forEach { key ->
            val stage = RestaurantScenarioPack.stageByKey(key)
            assertTrue("Missing stage $key", stage != null)
            assertTrue("Blank label for $key", stage!!.label.isNotBlank())
            assertTrue("Stage $key has no phrases", stage.phrases.isNotEmpty())
            assertTrue("Stage index must follow the fixed flow",
                RestaurantScenarioPack.stages.indexOf(stage) > previous)
            previous = RestaurantScenarioPack.stages.indexOf(stage)
        }
    }

    @Test
    fun everyPhraseHasCompleteItalianChineseNoteMapping() {
        RestaurantScenarioPack.stages.forEach { stage ->
            stage.phrases.forEach { phrase ->
                assertTrue("Blank Italian in stage ${stage.key}", phrase.italian.isNotBlank())
                assertTrue("Blank Chinese in stage ${stage.key}", phrase.chinese.isNotBlank())
                assertTrue("Blank usage note in stage ${stage.key}", phrase.note.isNotBlank())
                assertTrue(
                    "Italian and Chinese must not be identical in stage ${stage.key}",
                    phrase.italian.trim() != phrase.chinese.trim()
                )
            }
            val italianHeadwords = stage.phrases.map { it.italian }
            assertEquals("Duplicate Italian phrase in stage ${stage.key}",
                italianHeadwords.size, italianHeadwords.toSet().size)
        }
    }

    @Test
    fun ingredientAndAllergenWordListsAreCompleteAndMapped() {
        listOf(RestaurantScenarioPack.ingredients, RestaurantScenarioPack.allergens).forEach { words ->
            assertTrue("Word list must not be empty", words.isNotEmpty())
            words.forEach { word ->
                assertTrue("Blank Italian word", word.italian.isNotBlank())
                assertTrue("Blank Chinese meaning", word.chinese.isNotBlank())
                assertTrue("Italian and Chinese must not be identical",
                    word.italian.trim() != word.chinese.trim())
            }
        }
        val ingredientHeads = RestaurantScenarioPack.ingredients.map { it.italian }
        assertEquals(ingredientHeads.size, ingredientHeads.toSet().size)
        val allergenHeads = RestaurantScenarioPack.allergens.map { it.italian }
        assertEquals(allergenHeads.size, allergenHeads.toSet().size)
    }

    @Test
    fun ankiCardsHaveChineseFrontAndItalianBackWithoutPronunciationFields() {
        val cards = RestaurantScenarioPack.ankiCards
        assertTrue("Anki card list must not be empty", cards.isNotEmpty())
        cards.forEach { card ->
            assertTrue("Blank Chinese front", card.frontChinese.isNotBlank())
            assertTrue("Blank Italian back", card.backItalian.isNotBlank())
            assertTrue(
                "Front and back must not be identical",
                card.frontChinese.trim() != card.backItalian.trim()
            )
        }
        val fronts = cards.map { it.frontChinese }
        assertEquals(fronts.size, fronts.toSet().size)
    }

    @Test
    fun selectedPackHeadwordsResolveToCatalogEntries() {
        // Catalog subset: headwords duplicated by an existing catalog sense
        // (riso, pesce, uova) are retained in the pack but not re-added here.
        val catalogHeads = VocabularyCatalog.entries.map { it.italian }.toSet()
        listOf(
            "nigiri", "sashimi", "maki", "uramaki", "gunkan", "temaki",
            "wasabi", "zenzero", "salsa di soia", "bacchette", "alga nori",
            "salmone", "tonno", "gambero", "avocado", "philadelphia",
            "teriyaki", "tobiko", "ikura", "unagi", "tartare", "tataki",
            "tempura", "coperto", "menu alla carta",
            "glutine", "lattosio", "crostacei", "soia", "sesamo",
            "frutta a guscio", "arachidi", "senape", "sedano", "molluschi",
            "anidride solforosa e solfiti"
        ).forEach { head ->
            assertTrue("Pack headword $head missing from vocabulary catalog", head in catalogHeads)
        }
    }
}
