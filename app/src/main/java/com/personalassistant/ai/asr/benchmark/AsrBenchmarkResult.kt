package com.personalassistant.ai.asr.benchmark

enum class AsrCorpusType { STANDARD_PRONUNCIATION, USER_RECORDED }
enum class AsrUtteranceLanguage { ITALIAN, CHINESE, MIXED }

data class AsrBenchmarkEnvironment(
    val ambientTemperatureC: Double? = null,
    val charging: Boolean? = null,
    val screenBrightnessPercent: Int? = null,
    val phoneCaseOn: Boolean? = null,
    val deviceLabel: String = "",
    val modelLabel: String = "whisper-tiny-int8",
    val notes: String = ""
)

data class AsrBenchmarkCase(
    val id: String,
    val corpusType: AsrCorpusType,
    val language: AsrUtteranceLanguage,
    val samples: FloatArray,
    val referenceText: String,
    /** Human-annotated language spans, retained separately from the whole sentence. */
    val referenceSegments: List<AsrLanguageSegment> = emptyList()
) {
    init {
        require(id.isNotBlank())
        require(samples.isNotEmpty())
        require(referenceText.isNotBlank())
        require(samples.size <= 16_000 * 90) { "Audio exceeds the 90-second safety limit" }
    }
}

data class AsrBenchmarkRow(
    val caseId: String,
    val corpusType: AsrCorpusType,
    val language: AsrUtteranceLanguage,
    val inferencePhase: String,
    val audioDurationMs: Long,
    val modelLoadMs: Long,
    val inferenceMs: Long,
    val rtf: Double,
    val hypothesis: String,
    val wordErrorRate: Double?,
    val characterErrorRate: Double?,
    val mixedSentenceCer: Double?,
    val languageSegmentMetrics: Map<String, AsrErrorMetrics>,
    val segmentMetricStatus: String,
    val pssBeforeKb: Int,
    val pssAfterKb: Int,
    val thermalStatusBefore: Int?,
    val thermalStatusAfter: Int?
)

data class AsrBenchmarkReport(
    val environment: AsrBenchmarkEnvironment,
    val rows: List<AsrBenchmarkRow>,
    val initialPssKb: Int,
    val finalPssKb: Int,
    val pssGrowthPercent: Double,
    /** Null until at least 20 consecutive utterances have been measured. */
    val memoryGrowthWithinTarget: Boolean?,
    val memorySampleCount: Int,
    val completedAtEpochMs: Long
)
