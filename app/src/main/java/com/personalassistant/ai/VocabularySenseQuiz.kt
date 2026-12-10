package com.personalassistant.ai

/** A multiple-choice question that checks a vocabulary sense in its Italian sentence context. */
data class VocabularySenseQuestion(
    val cardId: String,
    val italian: String,
    val example: String,
    val correctMeaning: String,
    val options: List<String>
)

/**
 * Builds contextual meaning questions. Other senses of the same Italian headword are
 * preferred distractors, so a learner must understand the sentence rather than recall
 * an isolated Chinese translation.
 */
object VocabularySenseQuiz {
    private fun normalize(value: String): String =
        java.text.Normalizer.normalize(
            value.trim().lowercase(java.util.Locale.ITALIAN),
            java.text.Normalizer.Form.NFC
        ).replace(Regex("\\s+"), " ")

    /** Return only cards whose Italian headword has at least two distinct meanings. */
    fun polysemousCards(catalog: List<VocabularyCard>): List<VocabularyCard> {
        val groups = catalog.filter { it.isCatalogEntry && it.italian.isNotBlank() && it.chinese.isNotBlank() }
            .groupBy { normalize(it.italian) }
        return groups.values
            .filter { senses -> senses.map { normalize(it.chinese) }.distinct().size > 1 }
            .flatten()
            .sortedWith(compareBy<VocabularyCard>(
                { when (it.level) { "A1" -> 1; "A2" -> 2; "B1" -> 3; "B2" -> 4; else -> 5 } },
                { it.frequencyRank }, { it.italian }, { it.chinese }
            ))
            // Do not count cards in the practice total if they cannot form a complete
            // four-choice question from the currently available, distinct meanings.
            .filter { question(it, catalog) != null }
    }

    fun question(card: VocabularyCard, catalog: List<VocabularyCard>): VocabularySenseQuestion? {
        val meaning = card.chinese.trim()
        val example = card.example.trim()
        if (meaning.isBlank() || example.isBlank()) return null

        val targetMeaning = normalize(meaning)
        val sameWordSenses = catalog.asSequence()
            .filter { it.id != card.id && normalize(it.italian) == normalize(card.italian) }
            .map { normalize(it.chinese) }
            .filter { it.isNotBlank() && it != targetMeaning }
            .distinct()
            .toList()
        val otherMeanings = catalog.asSequence()
            .filter { it.id != card.id }
            .sortedWith(compareBy<VocabularyCard>({ if (it.level == card.level) 0 else 1 }, { it.frequencyRank }))
            .map { normalize(it.chinese) }
            .filter { it.isNotBlank() && it != targetMeaning }
            .distinct()
            .toList()
        val distractors = (sameWordSenses + otherMeanings).distinct().take(3)
        if (distractors.size < 3) return null
        return VocabularySenseQuestion(
            cardId = card.id,
            italian = card.italian,
            example = example,
            correctMeaning = meaning,
            options = (distractors + meaning).shuffled()
        )
    }
}
