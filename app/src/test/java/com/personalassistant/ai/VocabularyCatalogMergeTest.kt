package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VocabularyCatalogMergeTest {
    private fun card(
        id: String,
        isCatalogEntry: Boolean = true,
        repetitions: Int = 0,
        lapses: Int = 0,
        dueAt: Long = 1L
    ) = VocabularyCard(
        id = id,
        italian = "parola_$id",
        chinese = "词条 $id",
        example = "Uso la parola $id.",
        createdAt = 10L,
        dueAt = dueAt,
        intervalDays = repetitions,
        repetitions = repetitions,
        lapses = lapses,
        easeFactor = 2.5,
        isCatalogEntry = isCatalogEntry,
        mistakeActive = lapses > 0,
        correctStreak = if (lapses > 0) 1 else 0
    )

    @Test
    fun catalogExpansionAddsOnlyMissingIdsAndLeavesLearnerProgressUntouched() {
        val learned = card(
            id = "phrase_a1_ciao",
            repetitions = 4,
            lapses = 2,
            dueAt = 9_999L
        )
        val personal = card("personal_custom", isCatalogEntry = false)
        val catalog = listOf(
            card("phrase_a1_ciao", repetitions = 0),
            card("new_word"),
            card("new_phrase"),
            card("personal_custom", isCatalogEntry = true)
        )

        val additions = VocabularyCatalogMerge.additions(
            existingCards = listOf(learned, personal),
            catalogEntries = catalog,
            maximumCards = 2_000
        )

        assertEquals(listOf("new_word", "new_phrase"), additions.map { it.id })
        assertEquals(4, learned.repetitions)
        assertEquals(2, learned.lapses)
        assertEquals(9_999L, learned.dueAt)
        assertEquals(1, learned.correctStreak)
        assertTrue(learned.mistakeActive)
        assertEquals("personal_custom", personal.id)
    }

    @Test
    fun duplicateIncomingIdsAreAddedOnlyOnceAndNonCatalogCardsAreIgnored() {
        val additions = VocabularyCatalogMerge.additions(
            existingCards = emptyList(),
            catalogEntries = listOf(
                card("same"),
                card("same", repetitions = 3),
                card("personal", isCatalogEntry = false),
                card("another")
            ),
            maximumCards = 10
        )

        assertEquals(listOf("same", "another"), additions.map { it.id })
    }

    @Test
    fun additionsRespectRemainingCapacityWithoutDroppingExistingCards() {
        val existing = listOf(card("old-1", repetitions = 3), card("old-2", lapses = 1))
        val additions = VocabularyCatalogMerge.additions(
            existingCards = existing,
            catalogEntries = listOf(card("new-1"), card("new-2"), card("new-3")),
            maximumCards = 3
        )

        assertEquals(listOf("new-1"), additions.map { it.id })
        assertEquals(listOf("old-1", "old-2"), existing.map { it.id })
        assertEquals(3, existing.size + additions.size)
    }

    @Test
    fun fullStoreDoesNotMutateOrReplaceExistingProgress() {
        val existing = listOf(card("learned", repetitions = 8, lapses = 3))
        val additions = VocabularyCatalogMerge.additions(
            existingCards = existing,
            catalogEntries = listOf(card("new-entry")),
            maximumCards = 1
        )

        assertTrue(additions.isEmpty())
        assertEquals(8, existing.single().repetitions)
        assertEquals(3, existing.single().lapses)
    }
    @Test
    fun malformedStoredEntriesStillConsumeVocabularyCapacity() {
        val parsedExisting = listOf(card("valid-old"))
        val additions = VocabularyCatalogMerge.additions(
            existingCards = parsedExisting,
            catalogEntries = listOf(card("new-entry")),
            maximumCards = 2,
            existingCardCount = 2
        )

        assertTrue(additions.isEmpty())
        assertEquals(1, parsedExisting.size)
    }


}
