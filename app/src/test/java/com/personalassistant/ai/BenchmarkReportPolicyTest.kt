package com.personalassistant.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkReportPolicyTest {

    private fun sampleRecord() = BenchmarkTurnRecord(
        sequence = 0,
        residency = TurnResidency.COLD_START,
        sampleId = "BMK-GREETING",
        category = BenchmarkSampleCategory.GREETING,
        prompt = "Ciao, come stai?",
        ttftMs = 400L,
        totalResponseMs = 1_800L,
        characterCount = 120,
        charsPerSecond = BenchmarkTurnRecord.proxyThroughput(120, 1_800L),
        throughputBasis = ThroughputPolicy.BASIS_CHARACTERS,
        backend = "GPU",
        fileValidationMs = 120L,
        engineInitMs = 300L,
        conversationCreationMs = 60L
    )

    private fun metadata() = BenchmarkReportMetadata(
        appVersion = "0.10.0",
        branch = "perf/local-offline-voice-v1",
        sourceSha = "07025dccbebdb5936e653650f678175881765dae",
        apkSha256 = "ae22fe048695a9020af34b60ca8e0ab6609e8f900122d54c81f8d2beb043de99",
        testCaseCount = 545,
        testFailureCount = 0,
        generatedAtEpochMs = 1_700_000_000_000L
    )

    @Test
    fun reportIncludesVersionBranchCommitApkHashAndTestCounts() {
        val records = listOf(sampleRecord())
        val summary = BenchmarkRunPolicy.summarize(records)
        val report = BenchmarkReportPolicy.buildReport(metadata(), records, summary)

        assertTrue(report.contains("应用版本：0.10.0"))
        assertTrue(report.contains("分支：perf/local-offline-voice-v1"))
        assertTrue(report.contains("Commit：07025dccbebdb5936e653650f678175881765dae"))
        assertTrue(report.contains("APK SHA-256：ae22fe048695a9020af34b60ca8e0ab6609e8f900122d54c81f8d2beb043de99"))
        assertTrue(report.contains("单元测试用例数：545"))
        assertTrue(report.contains("单元测试失败数：0"))
    }

    @Test
    fun missingMetricsRenderAsUncollectedWithoutZeroFill() {
        val record = sampleRecord().copy(
            heapUsedKb = null, heapPeakKb = null, nativeHeapKb = null,
            processPssKb = null, availableMemoryMb = null, lowMemory = null,
            thermalStatus = null, ttsFirstSegmentReadyMs = null,
            ttsFirstSegmentPlaybackMs = null, ttsTotalPlaybackMs = null, ttsSegmentCount = null
        )
        val summary = BenchmarkRunPolicy.summarize(listOf(record))
        val report = BenchmarkReportPolicy.buildReport(metadata(), listOf(record), summary)

        assertTrue(report.contains(BenchmarkReportPolicy.MISSING_LABEL))
        assertTrue(report.contains(ThroughputPolicy.basisLabel(ThroughputPolicy.BASIS_CHARACTERS)))
        assertTrue(report.contains("待 ROG Phone 7 实测"))
    }

    @Test
    fun structuredJsonPreservesNullMetricsAndMetadataCounts() {
        val record = sampleRecord()
        val summary = BenchmarkRunPolicy.summarize(listOf(record))
        val root = JSONObject(BenchmarkReportPolicy.buildStructuredJson(metadata(), listOf(record), summary))

        val meta = root.getJSONObject("metadata")
        assertEquals(545, meta.getInt("test_case_count"))
        assertEquals(0, meta.getInt("test_failure_count"))
        assertEquals(1, root.getJSONArray("turns").length())

        val turn = root.getJSONArray("turns").getJSONObject(0)
        assertEquals(JSONObject.NULL, turn.get("heap_used_kb"))
        assertEquals(JSONObject.NULL, turn.get("tts_segment_count"))
        assertEquals("COLD_START", turn.getString("residency"))
        assertEquals("BMK-GREETING", turn.getString("sample_id"))

        val summaryJson = root.getJSONObject("summary")
        assertEquals(1, summaryJson.getInt("cold_count"))
        assertEquals(0, summaryJson.getInt("resident_count"))
        assertNull(turn.opt("fallback_reason").takeIf { it !== JSONObject.NULL })
    }
}
