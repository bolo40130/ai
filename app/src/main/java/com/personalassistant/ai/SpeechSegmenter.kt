package com.personalassistant.ai

/**
 * Finds safe text boundaries for incremental TTS.
 *
 * Avoids splitting Italian abbreviations and decimal numbers at a period.
 * This is intentionally a lightweight boundary detector, not a full linguistic
 * sentence parser; the LLM output remains untouched.
 */
internal object SpeechSegmenter {
    private const val DEFAULT_MAX_CHUNK_CHARS = 90
    private const val CJK_MAX_CHUNK_CHARS = 42

    /**
     * ZONOS3 is capped at roughly 12 seconds of generated frames per call.
     * Chinese text is denser per character than Italian, so use shorter chunks
     * whenever the pending text contains CJK characters.
     */
    fun maxChunkChars(text: CharSequence): Int =
        if (text.any { it.code in 0x4E00..0x9FFF }) CJK_MAX_CHUNK_CHARS
        else DEFAULT_MAX_CHUNK_CHARS

    private val italianAbbreviations = setOf(
        "sig", "sigg", "sig.ra", "sig.na", "dott", "dr", "prof",
        "ing", "avv", "arch", "geom", "rag", "ecc", "es", "p.es",
        "cfr", "n", "nr", "art", "cap", "pag", "vol", "tel",
        "mr", "mrs", "ms", "e.g", "i.e", "etc", "vs"
    )

    fun nextSafeBoundary(text: CharSequence, flush: Boolean): Int? {
        if (text.isEmpty()) return null
        val maxChars = maxChunkChars(text)
        val sentenceBoundary = nextBoundary(text)
        if (sentenceBoundary != null && sentenceBoundary <= maxChars) return sentenceBoundary
        if (text.length >= maxChars) {
            return nextBoundary(text.subSequence(0, maxChars))
                ?: fallbackBoundary(text, maxChars)
        }
        return if (flush) text.length else null
    }

    fun splitAll(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val pending = StringBuilder(text)
        val result = mutableListOf<String>()
        while (pending.isNotEmpty()) {
            val splitAt = nextSafeBoundary(pending, flush = true) ?: break
            val segment = pending.substring(0, splitAt).trim()
            pending.delete(0, splitAt)
            if (segment.isNotEmpty()) result += segment
        }
        return result
    }

    fun nextBoundary(text: CharSequence, commaAfter: Int = 45): Int? {
        for (index in text.indices) {
            val char = text[index]
            when (char) {
                '\n', '。', '！', '？', '!', '?', '；', ';' -> return index + 1
                '.', '．' -> {
                    if (isDecimalPoint(text, index) || isAbbreviationPeriod(text, index)) continue
                    if (isSentencePeriod(text, index)) return index + 1
                }
                '，', ',', '、' -> if (index >= commaAfter) return index + 1
            }
        }
        return null
    }

    fun fallbackBoundary(text: CharSequence, maxChars: Int): Int {
        if (text.length <= maxChars) return text.length
        val limit = maxChars.coerceAtMost(text.length)
        val preferred = (limit - 1 downTo maxOf(1, limit / 3)).firstOrNull {
            text[it].isWhitespace() || text[it] in charArrayOf(',', '，', '、', ';', '；')
        }
        return (preferred?.plus(1) ?: limit)
    }

    private fun isDecimalPoint(text: CharSequence, index: Int): Boolean =
        index > 0 && index + 1 < text.length &&
            text[index - 1].isDigit() && text[index + 1].isDigit()

    private fun isAbbreviationPeriod(text: CharSequence, index: Int): Boolean {
        val start = run {
            var cursor = index - 1
            while (cursor >= 0 && (text[cursor].isLetter() || text[cursor] == '.')) cursor--
            cursor + 1
        }
        val token = text.subSequence(start, index).toString().lowercase()
        if (token in italianAbbreviations) return true
        // Initials such as "L. Rossi" should not create a separate spoken fragment.
        return token.length == 1 && token[0].isLetter() &&
            index + 1 < text.length && text[index + 1].isWhitespace()
    }

    private fun isSentencePeriod(text: CharSequence, index: Int): Boolean {
        if (index + 1 == text.length) return true
        val next = text[index + 1]
        return next.isWhitespace() || next in charArrayOf('"', '\'', '”', ')', ']', '»')
    }
}
