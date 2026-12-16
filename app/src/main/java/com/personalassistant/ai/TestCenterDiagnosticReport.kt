package com.personalassistant.ai

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Privacy-safe portable export for the unified Test Center.
 * Contains test metadata and outcomes only; never prompts, transcripts, audio or embeddings.
 */
internal object TestCenterDiagnosticReport {
    const val SCHEMA_VERSION = 1

    data class DeviceInfo(
        val appVersion: String?,
        val sourceSha: String?,
        val buildSha: String?,
        val manufacturer: String,
        val model: String,
        val androidVersion: String,
        val sdkInt: Int,
        val supportedAbis: List<String>
    )

    fun toJson(results: List<TestCaseResult>, device: DeviceInfo, generatedAtMs: Long): String {
        val summary = TestCenterPlan.summarize(results)
        val cases = JSONArray()
        results.forEach { result ->
            cases.put(JSONObject().apply {
                put("case_id", result.caseId)
                put("revision", result.revision)
                put("module", result.module.name)
                put("module_label", result.module.label)
                put("outcome", result.outcome.name)
                put("started_at_epoch_ms", result.startedAtEpochMs ?: JSONObject.NULL)
                put("duration_ms", result.durationMs ?: JSONObject.NULL)
                put("reason", result.reason ?: JSONObject.NULL)
                put("error", result.error ?: JSONObject.NULL)
                put("evidence", result.evidence.name)
                put("model_artifact", result.modelArtifact ?: JSONObject.NULL)
                put("backend", result.backend ?: JSONObject.NULL)
                put("app_version_at_test", result.appVersion ?: JSONObject.NULL)
                put("source_sha_at_test", result.sourceSha ?: JSONObject.NULL)
                put("build_sha_at_test", result.buildSha ?: JSONObject.NULL)
                put("device_model_at_test", result.deviceModel ?: JSONObject.NULL)
                put("android_version_at_test", result.androidVersion ?: JSONObject.NULL)
            })
        }
        return JSONObject().apply {
            put("report_type", "AI_ITALIAN_TEST_CENTER")
            put("schema_version", SCHEMA_VERSION)
            put("generated_at_epoch_ms", generatedAtMs)
            put("generated_at_local", SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(Date(generatedAtMs)))
            put("plan_id", TestCenterPlan.PLAN_ID)
            put("plan_revision", TestCenterPlan.PLAN_REVISION)
            put("scope", "ALL_RETAINED_CASE_EVIDENCE")
            put("privacy", JSONObject().apply {
                put("contains_prompts", false)
                put("contains_conversations", false)
                put("contains_audio_or_pcm", false)
                put("contains_speaker_embeddings", false)
                put("contains_secrets", false)
            })
            put("device", JSONObject().apply {
                put("app_version", device.appVersion ?: JSONObject.NULL)
                put("source_sha", device.sourceSha ?: JSONObject.NULL)
                put("build_sha", device.buildSha ?: JSONObject.NULL)
                put("manufacturer", device.manufacturer)
                put("model", device.model)
                put("android_version", device.androidVersion)
                put("sdk_int", device.sdkInt)
                put("supported_abis", JSONArray(device.supportedAbis))
            })
            put("summary", JSONObject().apply {
                put("total", summary.total)
                put("passed", summary.passed)
                put("failed", summary.failed)
                put("not_tested", summary.notTested)
                put("skipped", summary.skipped)
                put("needs_physical_device_check", summary.needsPhysicalDevice)
                put("cancelled", summary.cancelled)
                put("overall_outcome", summary.outcome.name)
            })
            put("performance_metrics", JSONObject().apply {
                put("collection_status", "NOT_COLLECTED_IN_THIS_REPORT_VERSION")
                put("tts_model_load_ms", JSONObject.NULL)
                put("speaker_feature_load_ms", JSONObject.NULL)
                put("text_preprocessing_ms", JSONObject.NULL)
                put("tts_synthesis_ms", JSONObject.NULL)
                put("first_audio_chunk_ms", JSONObject.NULL)
                put("audio_decode_ms", JSONObject.NULL)
                put("playback_start_ms", JSONObject.NULL)
                put("generated_pcm_duration_ms", JSONObject.NULL)
                put("realtime_factor", JSONObject.NULL)
                put("app_pss_kb", JSONObject.NULL)
                put("peak_pss_kb", JSONObject.NULL)
                put("thermal_status", JSONObject.NULL)
                put("inference_backend", JSONObject.NULL)
                put("thread_configuration", JSONObject.NULL)
            })
            put("cases", cases)
        }.toString(2)
    }

    fun toText(results: List<TestCaseResult>, device: DeviceInfo, generatedAtMs: Long): String {
        val summary = TestCenterPlan.summarize(results)
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(Date(generatedAtMs))
        return buildString {
            appendLine("AI Italian — Test Center Diagnostic Report")
            appendLine("Schema: $SCHEMA_VERSION")
            appendLine("Generated: $timestamp")
            appendLine("Plan: ${TestCenterPlan.PLAN_ID} / revision ${TestCenterPlan.PLAN_REVISION}")
            appendLine("Scope: all retained case evidence; this is not necessarily one single run.")
            appendLine()
            appendLine("Device")
            appendLine("App version: ${device.appVersion ?: "未采集"}")
            appendLine("Source SHA: ${device.sourceSha ?: "未采集"}")
            appendLine("Build SHA: ${device.buildSha ?: "未采集"}")
            appendLine("Device: ${device.manufacturer} ${device.model}")
            appendLine("Android: ${device.androidVersion} (SDK ${device.sdkInt})")
            appendLine("ABIs: ${device.supportedAbis.joinToString(", ").ifBlank { "未采集" }}")
            appendLine()
            appendLine("Summary: ${summary.outcome.name}")
            appendLine("Total=${summary.total}, Passed=${summary.passed}, Failed=${summary.failed}, NotTested=${summary.notTested}, Skipped=${summary.skipped}, NeedsDevice=${summary.needsPhysicalDevice}, Cancelled=${summary.cancelled}")
            appendLine()
            appendLine("Case evidence")
            results.forEach { result ->
                appendLine("[${result.outcome.name}] ${result.caseId} r${result.revision} — ${result.module.label}")
                appendLine("  Evidence: ${result.evidence.name}")
                appendLine("  Duration: ${result.durationMs?.let { "${it} ms" } ?: "未采集"}")
                result.reason?.takeIf { it.isNotBlank() }?.let { appendLine("  Reason: $it") }
                result.error?.takeIf { it.isNotBlank() }?.let { appendLine("  Error: $it") }
                appendLine("  Model/backend: ${result.modelArtifact ?: "未采集"} / ${result.backend ?: "未采集"}")
            }
            appendLine()
            appendLine("Performance metrics: 未采集（本报告版本尚未接入分阶段 TTS 性能采集）")
            appendLine("Privacy: no prompts, replies, chat history, audio, PCM, speaker embeddings, API keys, tokens or learning records are included.")
            appendLine("Evidence types distinguish automated, emulator and physical-device checks. PCM validity does not prove subjective voice similarity.")
        }
    }
}
