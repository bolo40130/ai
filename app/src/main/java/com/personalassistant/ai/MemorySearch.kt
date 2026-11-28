package com.personalassistant.ai

import java.text.Normalizer
import java.util.Locale
import kotlin.math.ln

/** Bilingual BM25 retrieval over already-decrypted in-memory candidates only. */
internal object MemorySearch {
    data class Candidate(val text: String, val timestamp: Long = 0L)

    private val stopWords = setOf(
        "the", "and", "for", "that", "this", "with", "you", "are", "was",
        "una", "che", "per", "con", "del", "della", "gli", "il", "la", "un",
        "le", "di", "da", "in", "su", "e", "a",
        "的", "了", "是", "我", "你", "他", "她"
    )
    private val tokenRegex = Regex("[\\p{IsHan}]+|[\\p{L}\\p{N}]+")
    private val combiningMarksRegex = Regex("\\p{Mn}+")
    private val nonWordRegex = Regex("[^\\p{L}\\p{N}]+")
    private val whitespaceRegex = Regex("\\s+")
    private const val K1 = 1.2
    private const val B = 0.75
    private const val MAX_QUERY_TERMS = 96

    private data class DocumentStats(
        val tokenCount: Int,
        val queryFrequencies: Map<String, Int>
    )

    /** Returns indexes ordered by corpus BM25 relevance, then recency, then original order. */
    fun rank(candidates: List<Candidate>, query: String, limit: Int): List<Int> {
        if (limit <= 0 || candidates.isEmpty()) return emptyList()
        val normalizedQuery = normalize(query)
        val queryTerms = tokenListNormalized(normalizedQuery).distinct().take(MAX_QUERY_TERMS).toSet()
        if (queryTerms.isEmpty()) return emptyList()

        // Retain only counts for query terms, not every token from every old message.
        // This keeps retrieval memory proportional to (documents × query terms), rather
        // than (documents × all tokens), which matters for a 500-message Chinese history.
        val documents = ArrayList<DocumentStats>(candidates.size)
        val documentFrequency = HashMap<String, Int>(queryTerms.size)
        var totalTokenCount = 0L
        val phraseMatches = BooleanArray(candidates.size)
        for ((index, candidate) in candidates.withIndex()) {
            val normalizedText = normalize(candidate.text)
            val stats = documentStatsNormalized(normalizedText, queryTerms)
            documents += stats
            totalTokenCount += stats.tokenCount
            for (term in stats.queryFrequencies.keys) {
                documentFrequency[term] = (documentFrequency[term] ?: 0) + 1
            }
            phraseMatches[index] = queryTerms.size > 1 &&
                normalizedQuery.isNotBlank() && normalizedText.contains(normalizedQuery)
        }

        val averageLength = (totalTokenCount.toDouble() / documents.size).coerceAtLeast(1.0)
        return documents.mapIndexedNotNull { index, stats ->
            val phrase = if (phraseMatches[index]) 0.35 else 0.0
            val score = bm25(stats, queryTerms, documents.size, documentFrequency, averageLength) + phrase
            if (score <= 0.0) null else Ranked(index, score, candidates[index].timestamp)
        }.sortedWith(
            compareByDescending<Ranked> { it.score }
                .thenByDescending { it.timestamp }
                .thenByDescending { it.index }
        ).take(limit).map { it.index }
    }

    /** Expand a bilingual query using only learner-confirmed vocabulary pairs. */
    fun expandQuery(query: String, vocabulary: List<VocabularyCard>, maxExpansions: Int = 8): String {
        if (query.isBlank() || maxExpansions <= 0) return query
        val normalizedQuery = normalize(query)
        val additions = vocabulary.asSequence().filter { card ->
            val italian = normalize(card.italian)
            val chinese = normalize(card.chinese)
            (italian.length >= 2 && normalizedQuery.contains(italian)) ||
                (chinese.length >= 2 && normalizedQuery.contains(chinese))
        }.flatMap { sequenceOf(it.italian, it.chinese) }
            .distinct()
            .take(maxExpansions)
            .toList()
        return (listOf(query) + additions).distinct().joinToString(" ")
    }

    /** Single-document BM25 score; duplicate query terms count once. */
    fun score(text: String, query: String): Double {
        val normalizedQuery = normalize(query)
        val queryTerms = tokenListNormalized(normalizedQuery).distinct().take(MAX_QUERY_TERMS).toSet()
        if (queryTerms.isEmpty()) return 0.0
        val normalizedText = normalize(text)
        val stats = documentStatsNormalized(normalizedText, queryTerms)
        val documentFrequency = queryTerms.associateWith { term ->
            if (term in stats.queryFrequencies) 1 else 0
        }
        val phrase = if (queryTerms.size > 1 && normalizedQuery.isNotBlank() &&
            normalizedText.contains(normalizedQuery)
        ) 0.35 else 0.0
        return bm25(
            stats, queryTerms, 1, documentFrequency,
            stats.tokenCount.toDouble().coerceAtLeast(1.0)
        ) + phrase
    }

    internal fun tokens(text: String): Set<String> = tokenListNormalized(normalize(text)).toSet()

    private fun documentStatsNormalized(
        normalized: String,
        queryTerms: Set<String>
    ): DocumentStats {
        var frequencies: HashMap<String, Int>? = null
        var tokenCount = 0
        fun addToken(token: String) {
            if (token in stopWords) return
            tokenCount++
            if (token in queryTerms) {
                val counts = frequencies ?: HashMap<String, Int>(queryTerms.size).also {
                    frequencies = it
                }
                counts[token] = (counts[token] ?: 0) + 1
            }
        }

        for (match in tokenRegex.findAll(normalized)) {
            val token = match.value
            if (Character.UnicodeScript.of(token.first().code) == Character.UnicodeScript.HAN) {
                if (token.length == 1) {
                    addToken(token)
                } else {
                    for (index in token.indices) {
                        addToken(token.substring(index, index + 1))
                        if (index < token.lastIndex) addToken(token.substring(index, index + 2))
                    }
                }
            } else if (token.length >= 2) {
                addToken(token)
            }
        }
        return DocumentStats(tokenCount, frequencies ?: emptyMap())
    }

    private fun bm25(
        document: DocumentStats,
        queryTerms: Set<String>,
        documentCount: Int,
        documentFrequency: Map<String, Int>,
        averageLength: Double
    ): Double {
        if (document.tokenCount == 0) return 0.0
        val lengthNorm = K1 * (1.0 - B + B * document.tokenCount / averageLength)
        var score = 0.0
        for (term in queryTerms) {
            val tf = document.queryFrequencies[term] ?: continue
            val df = documentFrequency[term] ?: 0
            if (df == 0) continue
            val idf = ln(1.0 + (documentCount - df + 0.5) / (df + 0.5))
            score += idf * (tf * (K1 + 1.0)) / (tf + lengthNorm)
        }
        return score
    }

    private fun tokenListNormalized(normalized: String): Sequence<String> =
        tokenRegex.findAll(normalized)
            .flatMap { match ->
                val token = match.value
                if (Character.UnicodeScript.of(token.first().code) == Character.UnicodeScript.HAN) {
                    if (token.length == 1) sequenceOf(token)
                    else token.asSequence().map { it.toString() } +
                        (0 until token.length - 1).asSequence().map { token.substring(it, it + 2) }
                } else if (token.length >= 2) sequenceOf(token) else emptySequence()
            }
            .filter { it !in stopWords }

    private fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return whitespaceRegex.replace(
            nonWordRegex.replace(
                combiningMarksRegex.replace(decomposed, "").lowercase(Locale.ROOT),
                " "
            ).trim(),
            " "
        )
    }

    private data class Ranked(val index: Int, val score: Double, val timestamp: Long)
}
