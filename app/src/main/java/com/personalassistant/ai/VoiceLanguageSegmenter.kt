package com.personalassistant.ai

internal data class VoiceTextSegment(
    val language: String,
    val text: String
)

/**
 * Splits mixed Chinese/Italian text so each spoken segment can use its own
 * language-specific voice profile. Punctuation, spaces and numbers stay with
 * the preceding language segment to keep the original text readable.
 */
internal object VoiceLanguageSegmenter {
    fun split(text: String): List<VoiceTextSegment> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<VoiceTextSegment>()
        val buffer = StringBuilder()
        var activeLanguage: String? = null

        fun flush() {
            val value = buffer.toString()
            if (value.isNotBlank()) {
                result += VoiceTextSegment(activeLanguage ?: "it", value)
            }
            buffer.setLength(0)
        }

        for (character in text) {
            val nextLanguage = when {
                character.code in 0x4E00..0x9FFF -> "zh"
                character.isLetter() -> "it"
                else -> activeLanguage
            }
            if (nextLanguage != null && activeLanguage != null && nextLanguage != activeLanguage) {
                flush()
            }
            if (nextLanguage != null) activeLanguage = nextLanguage
            buffer.append(character)
        }
        flush()
        return result
    }
}
