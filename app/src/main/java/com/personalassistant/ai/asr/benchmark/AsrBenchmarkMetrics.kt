package com.personalassistant.ai.asr.benchmark

import java.text.Normalizer
import java.util.Locale
import kotlin.math.max

enum class AsrMetricKind { WER, CER }

data class AsrLanguageSegment(
    /** Use ISO language tags "it" or "zh" so scoring selects WER or CER consistently. */
    val language: String,
    val text: String
)

data class AsrErrorMetrics(
    val errors: Int,
    val referenceUnits: Int,
    val errorRate: Double
)

/** Deterministic text metrics; Chinese uses Unicode code points, not whitespace words. */
object AsrBenchmarkMetrics {
    fun wer(reference: String, hypothesis: String): AsrErrorMetrics =
        errorRate(tokens(reference, AsrMetricKind.WER), tokens(hypothesis, AsrMetricKind.WER))

    fun cer(reference: String, hypothesis: String): AsrErrorMetrics =
        errorRate(tokens(reference, AsrMetricKind.CER), tokens(hypothesis, AsrMetricKind.CER))

    fun languageSegmentMetrics(
        reference: List<AsrLanguageSegment>,
        hypothesis: List<AsrLanguageSegment>
    ): Map<String, AsrErrorMetrics> {
        val languages = (reference.map { it.language } + hypothesis.map { it.language }).distinct()
        return languages.associateWith { language ->
            val ref = reference.filter { it.language == language }.joinToString(" ") { it.text }
            val hyp = hypothesis.filter { it.language == language }.joinToString(" ") { it.text }
            if (language.equals("zh", ignoreCase = true)) cer(ref, hyp) else wer(ref, hyp)
        }
    }

    /** Sentence-level mixed score is a separate CER over the complete utterance. */
    fun mixedSentenceCer(reference: String, hypothesis: String): AsrErrorMetrics =
        cer(reference, hypothesis)

    private fun tokens(value: String, kind: AsrMetricKind): List<String> {
        val normalized = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFKC)
            .replace(Regex("[\\p{P}\\p{S}]+"), " ")
            .trim()
        if (normalized.isEmpty()) return emptyList()
        return when (kind) {
            AsrMetricKind.WER -> normalized.split(Regex("\\s+")).filter(String::isNotBlank)
            AsrMetricKind.CER -> normalized.replace(Regex("\\s+"), "")
                .codePoints().toArray().map { String(Character.toChars(it)) }
        }
    }

    private fun errorRate(reference: List<String>, hypothesis: List<String>): AsrErrorMetrics {
        val distance = levenshtein(reference, hypothesis)
        val denominator = reference.size
        return AsrErrorMetrics(
            errors = distance,
            referenceUnits = denominator,
            errorRate = if (denominator == 0) {
                if (hypothesis.isEmpty()) 0.0 else 1.0
            } else distance.toDouble() / denominator
        )
    }

    private fun levenshtein(a: List<String>, b: List<String>): Int {
        if (a.isEmpty()) return b.size
        if (b.isEmpty()) return a.size
        var previous = IntArray(b.size + 1) { it }
        for (i in a.indices) {
            val current = IntArray(b.size + 1)
            current[0] = i + 1
            for (j in b.indices) {
                current[j + 1] = minOf(
                    current[j] + 1,
                    previous[j + 1] + 1,
                    previous[j] + if (a[i] == b[j]) 0 else 1
                )
            }
            previous = current
        }
        return max(0, previous[b.size])
    }
}
