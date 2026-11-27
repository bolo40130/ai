package com.personalassistant.ai

import java.text.Normalizer
import java.util.Locale

/** Approximate ASR text-match score for shadowing practice; not phoneme-level pronunciation grading. */
internal object PronunciationScorer {
    data class Result(
        val accuracyPercent: Int,
        val substitutions: Int,
        val deletions: Int,
        val insertions: Int,
        val expectedUnits: Int,
        val recognizedUnits: Int
    )

    fun compare(expected: String, recognized: String): Result {
        val reference = tokenize(expected)
        val hypothesis = tokenize(recognized)
        if (reference.isEmpty()) return Result(0, 0, 0, 0, 0, hypothesis.size)
        require(reference.size <= MAX_UNITS && hypothesis.size <= MAX_UNITS) {
            "跟读文本过长，请缩短练习句。"
        }

        val dp = Array(reference.size + 1) { IntArray(hypothesis.size + 1) }
        for (i in 0..reference.size) dp[i][0] = i
        for (j in 0..hypothesis.size) dp[0][j] = j
        for (i in 1..reference.size) {
            for (j in 1..hypothesis.size) {
                val substitution = dp[i - 1][j - 1] + if (reference[i - 1] == hypothesis[j - 1]) 0 else 1
                dp[i][j] = minOf(substitution, dp[i - 1][j] + 1, dp[i][j - 1] + 1)
            }
        }

        var substitutions = 0
        var deletions = 0
        var insertions = 0
        var i = reference.size
        var j = hypothesis.size
        while (i > 0 || j > 0) {
            if (i > 0 && j > 0 && reference[i - 1] == hypothesis[j - 1] &&
                dp[i][j] == dp[i - 1][j - 1]
            ) {
                i--; j--
            } else if (i > 0 && j > 0 && dp[i][j] == dp[i - 1][j - 1] + 1) {
                substitutions++; i--; j--
            } else if (i > 0 && dp[i][j] == dp[i - 1][j] + 1) {
                deletions++; i--
            } else {
                insertions++; j--
            }
        }
        val errors = substitutions + deletions + insertions
        val accuracy = ((reference.size - errors).coerceAtLeast(0) * 100.0 / reference.size).toInt()
        return Result(accuracy.coerceIn(0, 100), substitutions, deletions, insertions,
            reference.size, hypothesis.size)
    }

    private fun tokenize(text: String): List<String> {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT)
        return Regex("[\\p{IsHan}]|[\\p{L}\\p{N}]+")
            .findAll(normalized)
            .map { it.value }
            .toList()
    }

    private const val MAX_UNITS = 256
}
