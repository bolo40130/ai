package com.personalassistant.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TestCenterDiagnosticReportTest {
    private val device = TestCenterDiagnosticReport.DeviceInfo(
        appVersion = "1.1.2",
        sourceSha = "source-test",
        buildSha = "build-test",
        manufacturer = "ASUS",
        model = "ROG Phone",
        androidVersion = "15",
        sdkInt = 35,
        supportedAbis = listOf("arm64-v8a")
    )

    private fun sampleResult() = TestCaseResult(
        caseId = "TTS-NATIVE-PCM",
        revision = 1,
        module = TestCenterModule.TTS,
        outcome = TestCenterOutcome.PASSED,
        startedAtEpochMs = 1000L,
        durationMs = 2500L,
        reason = "PCM generated",
        evidence = TestCenterEvidence.AUTOMATED,
        modelArtifact = "ZONOS3",
        backend = "CPU"
    )

    @Test
    fun jsonContainsCaseEvidenceAndExplicitlyUncollectedMetrics() {
        val json = JSONObject(TestCenterDiagnosticReport.toJson(listOf(sampleResult()), device, 2000L))
        assertEquals(1, json.getInt("schema_version"))
        assertEquals("AI_ITALIAN_TEST_CENTER", json.getString("report_type"))
        assertEquals(1, json.getJSONArray("cases").length())
        assertEquals("TTS-NATIVE-PCM", json.getJSONArray("cases").getJSONObject(0).getString("case_id"))
        val metrics = json.getJSONObject("performance_metrics")
        assertEquals("NOT_COLLECTED_IN_THIS_REPORT_VERSION", metrics.getString("collection_status"))
        assertTrue(metrics.isNull("first_audio_chunk_ms"))
        assertEquals("ASUS", json.getJSONObject("device").getString("manufacturer"))
    }

    @Test
    fun reportDoesNotContainSensitiveConversationOrVoicePayloadFields() {
        val json = TestCenterDiagnosticReport.toJson(listOf(sampleResult()), device, 2000L)
        val lower = json.lowercase()
        listOf("prompt", "transcript", "conversation_history", "speaker_embedding", "api_key", "pcm_data").forEach {
            assertFalse("Unexpected sensitive field: $it", lower.contains("\"$it\""))
        }
        val privacy = JSONObject(json).getJSONObject("privacy")
        assertFalse(privacy.getBoolean("contains_prompts"))
        assertFalse(privacy.getBoolean("contains_audio_or_pcm"))
        assertFalse(privacy.getBoolean("contains_speaker_embeddings"))
    }

    @Test
    fun textReportLabelsUnknownMetricsAndDoesNotInventSingleRunScope() {
        val report = TestCenterDiagnosticReport.toText(listOf(sampleResult()), device, 2000L)
        assertTrue(report.contains("all retained case evidence"))
        assertTrue(report.contains("未采集"))
        assertTrue(report.contains("TTS-NATIVE-PCM"))
        assertTrue(report.contains("does not prove subjective voice similarity"))
    }
}
