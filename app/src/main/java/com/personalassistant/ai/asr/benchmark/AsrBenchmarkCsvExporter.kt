package com.personalassistant.ai.asr.benchmark

import java.io.File

/** Exports transcript and device diagnostics for local, offline review. */
object AsrBenchmarkCsvExporter {
    fun write(report: AsrBenchmarkReport, destination: File) {
        destination.parentFile?.let { parent ->
            check(parent.exists() || parent.mkdirs()) { "Cannot create benchmark export directory" }
        }
        val header = listOf(
            "case_id", "corpus_type", "language", "inference_phase", "audio_duration_ms",
            "model_load_ms", "inference_ms", "rtf", "hypothesis", "wer", "cer",
            "mixed_sentence_cer", "segment_metrics", "segment_metric_status",
            "pss_before_kb", "pss_after_kb", "thermal_before", "thermal_after",
            "ambient_temperature_c", "charging", "screen_brightness_percent", "phone_case_on",
            "device_label", "model_label", "notes", "report_pss_growth_percent",
            "memory_sample_count", "memory_growth_within_target"
        )
        destination.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.appendLine(header.joinToString(","))
            report.rows.forEach { row ->
                val env = report.environment
                val values = listOf(
                    row.caseId, row.corpusType.name, row.language.name, row.inferencePhase,
                    row.audioDurationMs.toString(), row.modelLoadMs.toString(),
                    row.inferenceMs.toString(), row.rtf.toString(), row.hypothesis,
                    row.wordErrorRate?.toString().orEmpty(),
                    row.characterErrorRate?.toString().orEmpty(),
                    row.mixedSentenceCer?.toString().orEmpty(),
                    row.languageSegmentMetrics.entries.joinToString(";") {
                        "${it.key}:${it.value.errorRate} (${it.value.errors}/${it.value.referenceUnits})"
                    },
                    row.segmentMetricStatus, row.pssBeforeKb.toString(), row.pssAfterKb.toString(),
                    row.thermalStatusBefore?.toString().orEmpty(),
                    row.thermalStatusAfter?.toString().orEmpty(),
                    env.ambientTemperatureC?.toString().orEmpty(),
                    env.charging?.toString().orEmpty(),
                    env.screenBrightnessPercent?.toString().orEmpty(),
                    env.phoneCaseOn?.toString().orEmpty(), env.deviceLabel, env.modelLabel, env.notes,
                    report.pssGrowthPercent.toString(), report.memorySampleCount.toString(),
                    report.memoryGrowthWithinTarget?.toString().orEmpty()
                )
                writer.appendLine(values.joinToString(",") { csv(it) })
            }
        }
    }

    private fun csv(value: String): String = "\"${value.replace("\"", "\"\"")}\""
}
