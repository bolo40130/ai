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
    private const val K1 = 1.2
    private const val B = 0.75

    /** Returns indexes ordered by corpus BM25 relevance, then recency, then original order. */
    fun rank(candidates: List<Candidate>, query: String, limit: Int): List<Int> {
        val queryTerms = tokens(query)
        if (limit <= 0 || queryTerms.isEmpty() || candidates.isEmpty()) return emptyList()
        val documents = candidates.map { tokenList(it.text) }
        val averageLength = (documents.sumOf { it.size }.toDouble() / documents.size).coerceAtLeast(1.0)
        val documentFrequency = queryTerms.associateWith { term ->
            documents.count { term in it }
        }
        return documents.mapIndexedNotNull { index, terms ->
            val score = bm25(terms, queryTerms, documents.size, documentFrequency, averageLength) +
                phraseBonus(candidates[index].text, query, queryTerms.size)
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
        val queryTerms = tokens(query)
        if (queryTerms.isEmpty()) return 0.0
        val terms = tokenList(text)
        val df = queryTerms.associateWith { term -> if (term in terms) 1 else 0 }
        return bm25(terms, queryTerms, 1, df, terms.size.toDouble().coerceAtLeast(1.0)) +
            phraseBonus(text, query, queryTerms.size)
    }

    internal fun tokens(text: String): Set<String> = tokenList(text).toSet()

    private fun bm25(
        document: List<String>,
        queryTerms: Set<String>,
        documentCount: Int,
        documentFrequency: Map<String, Int>,
        averageLength: Double
    ): Double {
        if (document.isEmpty()) return 0.0
        val frequencies = document.groupingBy { it }.eachCount()
        val lengthNorm = K1 * (1.0 - B + B * document.size / averageLength)
        var score = 0.0
        for (term in queryTerms) {
            val tf = frequencies[term] ?: continue
            val df = documentFrequency[term] ?: 0
            if (df == 0) continue
            val idf = ln(1.0 + (documentCount - df + 0.5) / (df + 0.5))
            score += idf * (tf * (K1 + 1.0)) / (tf + lengthNorm)
        }
        return score
    }

    private fun phraseBonus(text: String, query: String, querySize: Int): Double {
        val normalizedQuery = normalize(query)
        return if (querySize > 1 && normalizedQuery.isNotBlank() &&
            normalize(text).contains(normalizedQuery)
        ) 0.35 else 0.0
    }

    private fun tokenList(text: String): List<String> {
        val normalized = normalize(text)
        return Regex("[\\p{IsHan}]+|[\\p{L}\\p{N}]+")
            .findAll(normalized)
            .flatMap { match ->
                val token = match.value
                if (token.all { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }) {
                    if (token.length == 1) sequenceOf(token)
                    else token.asSequence().map { it.toString() } + token.windowed(2, 1).asSequence()
                } else if (token.length >= 2) sequenceOf(token) else emptySequence()
            }
            .filter { it !in stopWords }
            .toList()
    }

    private fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    private data class Ranked(val index: Int, val score: Double, val timestamp: Long)
}
