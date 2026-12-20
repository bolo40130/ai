package com.personalassistant.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * Human-readable report and structured JSON generator for the benchmark.
 *
 * The report never renders a pass/达标 verdict: it records what was sampled,
 * keeps missing metrics as "未采集", and carries the required caveats that all
 * performance conclusions await ROG Phone 7 measurement.
 */
internal data class BenchmarkReportMetadata(
    val appVersion: String?,
    val branch: String?,
    val sourceSha: String?,
    val apkSha256: String?,
    val testCaseCount: Int,
    val testFailureCount: Int,
    val generatedAtEpochMs: Long?
)

internal object BenchmarkReportPolicy {
    const val MISSING_LABEL = "未采集"

    private fun msLabel(value: Long?): String = value?.let { "$it ms" } ?: MISSING_LABEL
    private fun intLabel(value: Int?): String = value?.toString() ?: MISSING_LABEL
    private fun doubleLabel(value: Double?): String =
        value?.let { String.format(java.util.Locale.ROOT, "%.1f", it) } ?: MISSING_LABEL
    private fun boolLabel(value: Boolean?): String = when (value) {
        true -> "是"
        false -> "否"
        null -> MISSING_LABEL
    }

    private fun residencyLabel(residency: TurnResidency): String = when (residency) {
        TurnResidency.COLD_START -> "冷启动（含模型加载）"
        TurnResidency.WARM_RESIDENT -> "常驻回复"
    }

    private fun categoryLabel(category: BenchmarkSampleCategory): String = when (category) {
        BenchmarkSampleCategory.GREETING -> "问候寒暄"
        BenchmarkSampleCategory.TRANSLATION_ZH_IT -> "中意翻译"
        BenchmarkSampleCategory.RESTAURANT_PHRASE -> "餐厅短句"
        BenchmarkSampleCategory.KNOWLEDGE_QA -> "知识/教学问答"
    }

    private fun optionalText(value: String?): String = value?.takeIf { it.isNotBlank() } ?: MISSING_LABEL

    fun buildReport(
        metadata: BenchmarkReportMetadata,
        records: List<BenchmarkTurnRecord>,
        summary: BenchmarkSummary
    ): String {
        val lines = mutableListOf<String>()
        lines += "本地模型基准测试报告"
        lines += "===================="
        lines += ""
        lines += "## 测试版本与构建信息"
        lines += "应用版本：${optionalText(metadata.appVersion)}"
        lines += "分支：${optionalText(metadata.branch)}"
        lines += "Commit：${optionalText(metadata.sourceSha)}"
        lines += "APK SHA-256：${optionalText(metadata.apkSha256)}"
        lines += "单元测试用例数：${metadata.testCaseCount}"
        lines += "单元测试失败数：${metadata.testFailureCount}"
        lines += "报告生成时间：${metadata.generatedAtEpochMs?.let { "$it ms epoch" } ?: MISSING_LABEL}"
        lines += ""
        lines += "## 轮次汇总"
        lines += "总轮次：${summary.totalCount}；冷启动：${summary.coldCount}；常驻回复：${summary.residentCount}"
        lines += "取消：${summary.cancelledCount}；错误：${summary.errorCount}；完成：${summary.completedCount}"
        lines += "TTFT 中位数：${msLabel(summary.medianTtftMs)}"
        lines += "文本总响应中位数：${msLabel(summary.medianTotalResponseMs)}"
        lines += ""
        lines += "## 逐轮记录"
        records.forEach { record -> lines += turnBlock(record) }
        lines += ""
        lines += "## 口径说明"
        lines += "1. 本报告记录离线策略层与编译/单元测试结果；延迟、内存、发热、后端与 NPU 结论均待 ROG Phone 7 实测，不构成性能达标结论。"
        lines += "2. 字符/秒为代理指标（char/s proxy），不是 token/s；缺失指标保持「$MISSING_LABEL」，未填 0 或估算。"
        lines += "3. NPU 强制启用、CPU 线程数最终取值、模型替换、常驻内存/温度阈值标定，均需等待真机基线反馈后再决定。"
        return lines.joinToString("\n")
    }

    private fun turnBlock(record: BenchmarkTurnRecord): String {
        val lines = mutableListOf<String>()
        lines += "--- 轮次 ${record.sequence} · ${residencyLabel(record.residency)} · ${categoryLabel(record.category)}"
        lines += "样本：${record.sampleId}；提示词：${record.prompt}"
        lines += "文件校验：${msLabel(record.fileValidationMs)}；引擎初始化：${msLabel(record.engineInitMs)}；会话创建：${msLabel(record.conversationCreationMs)}"
        lines += "上下文准备：${msLabel(record.contextPrepMs)}；TTFT：${msLabel(record.ttftMs)}；文本总响应：${msLabel(record.totalResponseMs)}"
        lines += "输出字符数：${intLabel(record.characterCount)}；吞吐：${doubleLabel(record.charsPerSecond)} ${ThroughputPolicy.basisLabel(record.throughputBasis)}"
        lines += "后端：${optionalText(record.backend)}；回退原因：${optionalText(record.fallbackReason)}"
        lines += "取消：${boolLabel(record.cancelled)}；错误：${optionalText(record.error)}"
        lines += "Java heap：${msLabel(record.heapUsedKb)}（峰值 ${msLabel(record.heapPeakKb)}）；Native heap：${msLabel(record.nativeHeapKb)}；PSS：${msLabel(record.processPssKb)}"
        lines += "可用内存：${intLabel(record.availableMemoryMb)} MB；低内存：${boolLabel(record.lowMemory)}；温度档位：${intLabel(record.thermalStatus)}"
        lines += "TTS 首段就绪：${msLabel(record.ttsFirstSegmentReadyMs)}；首段播放：${msLabel(record.ttsFirstSegmentPlaybackMs)}；总播放：${msLabel(record.ttsTotalPlaybackMs)}；分段数：${intLabel(record.ttsSegmentCount)}"
        return lines.joinToString("\n")
    }

    fun buildStructuredJson(
        metadata: BenchmarkReportMetadata,
        records: List<BenchmarkTurnRecord>,
        summary: BenchmarkSummary
    ): String {
        val root = JSONObject()
        val meta = JSONObject()
        meta.put("app_version", metadata.appVersion ?: JSONObject.NULL)
        meta.put("branch", metadata.branch ?: JSONObject.NULL)
        meta.put("source_sha", metadata.sourceSha ?: JSONObject.NULL)
        meta.put("apk_sha256", metadata.apkSha256 ?: JSONObject.NULL)
        meta.put("test_case_count", metadata.testCaseCount)
        meta.put("test_failure_count", metadata.testFailureCount)
        meta.put("generated_at_ms", metadata.generatedAtEpochMs ?: JSONObject.NULL)
        root.put("metadata", meta)

        val summaryJson = JSONObject()
        summaryJson.put("total_count", summary.totalCount)
        summaryJson.put("cold_count", summary.coldCount)
        summaryJson.put("resident_count", summary.residentCount)
        summaryJson.put("cancelled_count", summary.cancelledCount)
        summaryJson.put("error_count", summary.errorCount)
        summaryJson.put("completed_count", summary.completedCount)
        summaryJson.put("median_ttft_ms", summary.medianTtftMs ?: JSONObject.NULL)
        summaryJson.put("median_total_response_ms", summary.medianTotalResponseMs ?: JSONObject.NULL)
        root.put("summary", summaryJson)

        val turns = JSONArray()
        records.forEach { record -> turns.put(turnJson(record)) }
        root.put("turns", turns)
        return root.toString()
    }

    private fun turnJson(record: BenchmarkTurnRecord): JSONObject {
        val json = JSONObject()
        json.put("sequence", record.sequence)
        json.put("residency", record.residency.name)
        json.put("sample_id", record.sampleId)
        json.put("category", record.category.name)
        json.put("prompt", record.prompt)
        json.put("file_validation_ms", record.fileValidationMs ?: JSONObject.NULL)
        json.put("engine_init_ms", record.engineInitMs ?: JSONObject.NULL)
        json.put("conversation_creation_ms", record.conversationCreationMs ?: JSONObject.NULL)
        json.put("context_prep_ms", record.contextPrepMs ?: JSONObject.NULL)
        json.put("ttft_ms", record.ttftMs ?: JSONObject.NULL)
        json.put("total_response_ms", record.totalResponseMs ?: JSONObject.NULL)
        json.put("character_count", record.characterCount ?: JSONObject.NULL)
        json.put("chars_per_second", record.charsPerSecond ?: JSONObject.NULL)
        json.put("throughput_basis", record.throughputBasis)
        json.put("backend", record.backend ?: JSONObject.NULL)
        json.put("fallback_reason", record.fallbackReason ?: JSONObject.NULL)
        json.put("cancelled", record.cancelled)
        json.put("error", record.error ?: JSONObject.NULL)
        json.put("heap_used_kb", record.heapUsedKb ?: JSONObject.NULL)
        json.put("heap_peak_kb", record.heapPeakKb ?: JSONObject.NULL)
        json.put("native_heap_kb", record.nativeHeapKb ?: JSONObject.NULL)
        json.put("process_pss_kb", record.processPssKb ?: JSONObject.NULL)
        json.put("available_memory_mb", record.availableMemoryMb ?: JSONObject.NULL)
        json.put("low_memory", record.lowMemory ?: JSONObject.NULL)
        json.put("thermal_status", record.thermalStatus ?: JSONObject.NULL)
        json.put("tts_first_segment_ready_ms", record.ttsFirstSegmentReadyMs ?: JSONObject.NULL)
        json.put("tts_first_segment_playback_ms", record.ttsFirstSegmentPlaybackMs ?: JSONObject.NULL)
        json.put("tts_total_playback_ms", record.ttsTotalPlaybackMs ?: JSONObject.NULL)
        json.put("tts_segment_count", record.ttsSegmentCount ?: JSONObject.NULL)
        return json
    }
}
