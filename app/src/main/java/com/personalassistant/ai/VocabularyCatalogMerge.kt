package com.personalassistant.ai

/**
 * Computes only the catalog cards that are missing from the learner's saved cards.
 * Existing cards are never copied over or mutated, so their SRS progress remains owned
 * by the learner's encrypted store.
 */
internal object VocabularyCatalogMerge {
    fun additions(
        existingCards: List<VocabularyCard>,
        catalogEntries: List<VocabularyCard>,
        maximumCards: Int,
        existingCardCount: Int = existingCards.size
    ): List<VocabularyCard> {
        require(existingCardCount >= existingCards.size) { "Existing card count cannot be smaller than parsed cards" }
        val remainingSlots = (maximumCards - existingCardCount).coerceAtLeast(0)
        if (remainingSlots == 0) return emptyList()
        val knownIds = existingCards.mapTo(mutableSetOf()) { it.id }
        val additions = ArrayList<VocabularyCard>(remainingSlots.coerceAtMost(catalogEntries.size))
        for (entry in catalogEntries) {
            if (additions.size >= remainingSlots) break
            if (entry.isCatalogEntry && knownIds.add(entry.id)) additions += entry
        }
        return additions
    }
}
