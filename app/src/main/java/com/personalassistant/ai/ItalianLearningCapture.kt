package com.personalassistant.ai

/**
 * Extract only explicit Italian–Chinese pairs from tutor replies.
 * A candidate must be presented as a bilingual pair, avoiding guesses from prose.
 */
data class ItalianLearningCandidate(
    val italian: String,
    val chinese: String,
    val category: String,
    val partOfSpeech: String,
    val example: String = ""
)

object ItalianLearningCapture {
    private val pairSeparator = Regex("\\s*[—–→|：:]\\s*")
    private val cjk = Regex("[\\u4E00-\\u9FFF]")
    private val italianLetters = Regex("[A-Za-zÀ-ÖØ-öø-ÿ]")
    private val exampleLine = Regex("^(?:例句|示例)\\s*[:：]\\s*(.+)$")

    fun extract(reply: String, limit: Int = 8): List<ItalianLearningCandidate> {
        if (reply.isBlank() || limit <= 0) return emptyList()
        val found = LinkedHashMap<String, ItalianLearningCandidate>()
        for (rawLine in reply.lineSequence()) {
            val line = rawLine.trim()
                .removePrefix("- ").removePrefix("* ").removePrefix("• ")
                .replace(Regex("[*_]"), "")
            val exampleMatch = exampleLine.find(line)
            if (exampleMatch != null) {
                val example = exampleMatch.groupValues[1]
                    .substringBefore("（").substringBefore("(")
                    .substringBefore(" — ").trim()
                val lastKey = found.keys.lastOrNull()
                if (lastKey != null && example.length in 3..300 &&
                    italianLetters.containsMatchIn(example) && !cjk.containsMatchIn(example)
                ) {
                    found[lastKey]?.let { found[lastKey] = it.copy(example = example) }
                }
                continue
            }
            if (found.size >= limit) continue
            val normalizedLine = line.replace(
                Regex("^(意大利语|Italiano|词汇|固定句型|固定表达)\\s*[:：]\\s*", RegexOption.IGNORE_CASE), ""
            )
            val parts = pairSeparator.split(normalizedLine, limit = 2)
            if (parts.size != 2) continue
            var left = cleanSide(parts[0])
            var right = cleanSide(parts[1])
            if (cjk.containsMatchIn(left) && italianLetters.containsMatchIn(right)) {
                val swap = left
                left = right
                right = swap
            }
            if (!cjk.containsMatchIn(right) || !italianLetters.containsMatchIn(left)) continue
            val italian = left.trim().trim('"', '\'', '“', '”', '.', ';')
            val chinese = right.trim().take(200)
            val wordCount = italian.split(Regex("\\s+")).size
            if (italian.length !in 2..100 || wordCount > 8 || chinese.isBlank()) continue
            if (italian.any { it.isDigit() } || italian.startsWith("http", ignoreCase = true)) continue
            // Keep homonyms with different Chinese meanings as separate learning cards.
            val key = ItalianLessonVocabularyIdentity.key(italian, chinese)
            val phrase = wordCount > 1
            found.putIfAbsent(
                key,
                ItalianLearningCandidate(
                    italian = italian,
                    chinese = chinese,
                    category = if (phrase) VocabularyCategory.EXPRESSIONS.name else VocabularyCategory.DAILY.name,
                    partOfSpeech = if (phrase) "固定句型/表达" else "待识别"
                )
            )
        }
        return found.values.toList()
    }

    private fun cleanSide(value: String): String = value.trim()
        .replace(Regex("^(意大利语|Italiano|中文|释义|解释|固定句型|固定表达|词汇)\\s*[:：]?\\s*", RegexOption.IGNORE_CASE), "")
        .trim()
}
