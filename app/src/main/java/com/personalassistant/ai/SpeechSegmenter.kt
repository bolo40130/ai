package com.personalassistant.ai

/**
 * Finds safe text boundaries for incremental TTS.
 *
 * Avoids splitting Italian abbreviations and decimal numbers at a period.
 * This is intentionally a lightweight boundary detector, not a full linguistic
 * sentence parser; the LLM output remains untouched.
 */
internal object SpeechSegmenter {
    private val italianAbbreviations = setOf(
        "sig", "sigg", "sig.ra", "sig.na", "dott", "dr", "prof",
        "ing", "avv", "arch", "geom", "rag", "ecc", "es", "p.es",
        "cfr", "n", "nr", "art", "cap", "pag", "vol", "tel",
        "mr", "mrs", "ms", "e.g", "i.e", "etc", "vs"
    )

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
