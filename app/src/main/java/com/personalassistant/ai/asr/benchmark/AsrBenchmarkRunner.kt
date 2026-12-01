package com.personalassistant.ai.asr.benchmark

import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import com.personalassistant.ai.OfflineWhisperEngine
import com.personalassistant.ai.SpeechRecognitionMode
import com.personalassistant.ai.WhisperModelFiles
import kotlin.system.measureTimeMillis

/**
 * Runs sequentially on one engine: the first row is the first inference after model load;
 * later rows are warm inferences. No second model is loaded or kept resident.
 */
class AsrBenchmarkRunner(
    private val context: Context,
    private val modelFiles: WhisperModelFiles,
    private val numThreads: Int = 4
) {
    fun run(
        cases: List<AsrBenchmarkCase>,
        environment: AsrBenchmarkEnvironment,
        segmentHypothesis: (AsrBenchmarkCase, String) -> List<AsrLanguageSegment> = { _, _ -> emptyList() }
    ): AsrBenchmarkReport {
        require(cases.isNotEmpty()) { "At least one benchmark case is required" }
        val rows = mutableListOf<AsrBenchmarkRow>()
        lateinit var engine: OfflineWhisperEngine
        val loadMs = measureTimeMillis {
            engine = OfflineWhisperEngine(modelFiles, numThreads)
        }
        // Exclude model loading from the 20-utterance memory-growth acceptance window.
        val initialPss = pssKb()
        var finalPss = initialPss

        try {
            cases.forEachIndexed { index, testCase ->
                val beforePss = pssKb()
                val thermalBefore = thermalStatus()
                val mode = when (testCase.language) {
                    AsrUtteranceLanguage.ITALIAN -> SpeechRecognitionMode.ITALIAN
                    AsrUtteranceLanguage.CHINESE -> SpeechRecognitionMode.CHINESE
                    AsrUtteranceLanguage.MIXED -> SpeechRecognitionMode.AUTO_MIXED
                }
                val transcript = engine.transcribe(testCase.samples, mode)
                val afterPss = pssKb()
                val predictedSegments = segmentHypothesis(testCase, transcript.text)
                val segmentMetrics = if (testCase.referenceSegments.isNotEmpty() &&
                    predictedSegments.isNotEmpty()
                ) {
                    AsrBenchmarkMetrics.languageSegmentMetrics(
                        testCase.referenceSegments, predictedSegments
                    )
                } else emptyMap()

                val isChineseOnly = testCase.language == AsrUtteranceLanguage.CHINESE
                val isItalianOnly = testCase.language == AsrUtteranceLanguage.ITALIAN
                val durationMs = testCase.samples.size * 1000L / 16_000L
                rows += AsrBenchmarkRow(
                    caseId = testCase.id,
                    corpusType = testCase.corpusType,
                    language = testCase.language,
                    inferencePhase = if (index == 0) "first_after_model_load" else "warm",
                    audioDurationMs = durationMs,
                    modelLoadMs = loadMs,
                    inferenceMs = transcript.elapsedMs,
                    rtf = transcript.elapsedMs.toDouble() / durationMs.coerceAtLeast(1L),
                    hypothesis = transcript.text,
                    wordErrorRate = if (isItalianOnly) {
                        AsrBenchmarkMetrics.wer(testCase.referenceText, transcript.text).errorRate
                    } else null,
                    characterErrorRate = if (isChineseOnly) {
                        AsrBenchmarkMetrics.cer(testCase.referenceText, transcript.text).errorRate
                    } else null,
                    mixedSentenceCer = if (testCase.language == AsrUtteranceLanguage.MIXED) {
                        AsrBenchmarkMetrics.mixedSentenceCer(
                            testCase.referenceText, transcript.text
                        ).errorRate
                    } else null,
                    languageSegmentMetrics = segmentMetrics,
                    segmentMetricStatus = when {
                        testCase.language != AsrUtteranceLanguage.MIXED -> "not_applicable"
                        testCase.referenceSegments.isEmpty() -> "missing_reference_segmentation"
                        predictedSegments.isEmpty() -> "hypothesis_requires_manual_segmentation"
                        else -> "scored"
                    },
                    pssBeforeKb = beforePss,
                    pssAfterKb = afterPss,
                    thermalStatusBefore = thermalBefore,
                    thermalStatusAfter = thermalStatus()
                )
                finalPss = afterPss
            }
        } finally {
            engine.close()
        }

        val growth = if (initialPss <= 0) 0.0 else
            (finalPss - initialPss).toDouble() * 100.0 / initialPss
        val hasTwentySamples = rows.size >= 20
        return AsrBenchmarkReport(
            environment = environment,
            rows = rows,
            initialPssKb = initialPss,
            finalPssKb = finalPss,
            pssGrowthPercent = growth,
            memoryGrowthWithinTarget = if (hasTwentySamples) growth <= 15.0 else null,
            memorySampleCount = rows.size,
            completedAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun pssKb(): Int {
        val info = Debug.MemoryInfo()
        Debug.getMemoryInfo(info)
        return info.totalPss
    }

    private fun thermalStatus(): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val powerManager = context.getSystemService(PowerManager::class.java) ?: return null
        return powerManager.currentThermalStatus
    }
}
