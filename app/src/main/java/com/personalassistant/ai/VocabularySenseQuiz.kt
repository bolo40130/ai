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
    fun question(card: VocabularyCard, catalog: List<VocabularyCard>): VocabularySenseQuestion? {
        val meaning = card.chinese.trim()
        val example = card.example.trim()
        if (meaning.isBlank() || example.isBlank()) return null

        fun normalized(value: String): String =
            java.text.Normalizer.normalize(value.trim(), java.text.Normalizer.Form.NFC)
                .replace(Regex("\\s+"), " ")

        val targetMeaning = normalized(meaning)
        val sameWordSenses = catalog.asSequence()
            .filter { it.id != card.id && normalized(it.italian) == normalized(card.italian) }
            .map { normalized(it.chinese) }
            .filter { it.isNotBlank() && it != targetMeaning }
            .distinct()
            .toList()
        val otherMeanings = catalog.asSequence()
            .filter { it.id != card.id }
            .sortedWith(compareBy<VocabularyCard>({ if (it.level == card.level) 0 else 1 }, { it.frequencyRank }))
            .map { normalized(it.chinese) }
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
