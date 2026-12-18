package com.personalassistant.ai

import java.util.Locale

internal data class AsrLanguageProbeEvaluation(
    val passed: Boolean,
    val missingTerms: List<String>,
    val normalizedTranscript: String
)

/** Evaluates only the fixed, user-spoken ASR phrase; transcript data is transient. */
internal object AsrLanguageProbePolicy {
    private val italianTerms = listOf("buongiorno", "supermercato", "lavoro")
    private val chineseTerms = listOf("今天", "下班", "超市")

    fun prompt(language: String): String = when (language.lowercase(Locale.ROOT)) {
        "it" -> "Buongiorno, oggi vado al supermercato dopo il lavoro."
        "zh" -> "你好，我今天下班后要去超市。"
        else -> throw IllegalArgumentException("Unsupported ASR probe language: $language")
    }

    fun evaluate(language: String, transcript: String): AsrLanguageProbeEvaluation {
        val terms = when (language.lowercase(Locale.ROOT)) {
            "it" -> italianTerms
            "zh" -> chineseTerms
            else -> throw IllegalArgumentException("Unsupported ASR probe language: $language")
        }
        val normalized = normalize(transcript)
        val missing = terms.filter { !normalized.contains(normalize(it)) }
        return AsrLanguageProbeEvaluation(normalized.isNotBlank() && missing.isEmpty(), missing, normalized)
    }

    internal fun normalize(value: String): String = value.lowercase(Locale.ROOT)
        .filter { it.isLetterOrDigit() || it.isWhitespace() }
        .replace(Regex("\\s+"), " ")
        .trim()
}
