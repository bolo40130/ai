package com.personalassistant.ai

import java.text.Normalizer
import java.util.Locale

/** Bilingual, privacy-preserving ranking over already-decrypted in-memory candidates. */
internal object MemorySearch {
    data class Candidate(val text: String, val timestamp: Long = 0L)

    private val stopWords = setOf(
        "the", "and", "for", "that", "this", "with", "you", "are", "was",
        "una", "che", "per", "con", "del", "della", "gli", "il", "la", "un",
        "le", "di", "da", "in", "su", "e", "a",
        "的", "了", "是", "我", "你", "他", "她"
    )

    /** Returns candidate indexes, ordered by relevance, then timestamp, then original order. */
    fun rank(candidates: List<Candidate>, query: String, limit: Int): List<Int> {
        if (limit <= 0 || tokens(query).isEmpty()) return emptyList()
        return candidates.mapIndexedNotNull { index, candidate ->
            val score = score(candidate.text, query)
            if (score <= 0) null else Ranked(index, score, candidate.timestamp)
        }
            .sortedWith(
                compareByDescending<Ranked> { it.score }
                    .thenByDescending { it.timestamp }
                    .thenByDescending { it.index }
            )
            .take(limit)
            .map { it.index }
    }

    /** Duplicate query words count once; negation words such as "non" and "不" are retained. */
    fun score(text: String, query: String): Int {
        val queryTokens = tokens(query)
        if (queryTokens.isEmpty()) return 0
        val contentTokens = tokens(text)
        val overlap = queryTokens.intersect(contentTokens).size
        val normalizedQuery = normalize(query)
        val phraseBonus = if (
            queryTokens.size > 1 &&
            normalizedQuery.isNotBlank() &&
            normalize(text).contains(normalizedQuery)
        ) 20 else 0
        return overlap * 10 + phraseBonus
    }

    internal fun tokens(text: String): Set<String> {
        val normalized = normalize(text)
        return Regex("[\\p{IsHan}]+|[\\p{L}\\p{N}]+")
            .findAll(normalized)
            .flatMap { match ->
                val token = match.value
                if (token.all { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }) {
                    if (token.length == 1) sequenceOf(token)
                    else token.asSequence().map { it.toString() } + token.windowed(2, 1).asSequence()
                } else if (token.length >= 2) {
                    sequenceOf(token)
                } else {
                    emptySequence()
                }
            }
            .filter { it !in stopWords }
            .toSet()
    }

    private fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    private data class Ranked(val index: Int, val score: Int, val timestamp: Long)
}
