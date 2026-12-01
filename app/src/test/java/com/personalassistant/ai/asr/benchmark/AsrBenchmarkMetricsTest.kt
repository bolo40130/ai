package com.personalassistant.ai.asr.benchmark

import org.junit.Assert.assertEquals
import org.junit.Test

class AsrBenchmarkMetricsTest {
    @Test
    fun chineseCerCountsUnicodeCharactersRatherThanWhitespaceWords() {
        val score = AsrBenchmarkMetrics.cer("你好世界", "你好世")
        assertEquals(1, score.errors)
        assertEquals(4, score.referenceUnits)
        assertEquals(0.25, score.errorRate, 0.0001)
    }

    @Test
    fun italianWerUsesWordTokens() {
        val score = AsrBenchmarkMetrics.wer("Io studio italiano oggi", "Io studio inglese oggi")
        assertEquals(1, score.errors)
        assertEquals(4, score.referenceUnits)
        assertEquals(0.25, score.errorRate, 0.0001)
    }

    @Test
    fun mixedLanguageSegmentsAreScoredSeparatelyByLanguage() {
        val scores = AsrBenchmarkMetrics.languageSegmentMetrics(
            listOf(AsrLanguageSegment("it", "Buongiorno come stai"), AsrLanguageSegment("zh", "你好吗")),
            listOf(AsrLanguageSegment("it", "Buongiorno come va"), AsrLanguageSegment("zh", "你好吗"))
        )
        assertEquals(1, scores["it"]?.errors)
        assertEquals(0, scores["zh"]?.errors)
    }

    @Test
    fun punctuationAndCaseDoNotInflateErrorRate() {
        assertEquals(
            0.0,
            AsrBenchmarkMetrics.wer("Ciao, Mondo!", "ciao mondo").errorRate,
            0.0001
        )
    }
}
