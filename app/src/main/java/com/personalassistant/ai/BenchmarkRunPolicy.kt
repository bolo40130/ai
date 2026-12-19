package com.personalassistant.ai

/**
 * Pure JVM run-state and validation policy for the one-click benchmark.
 *
 * The benchmark runs on a dedicated executor supplied by the device runner; this
 * object owns only the state transitions, record sanity checks and summary
 * aggregation. It holds no Android framework reference and performs no model
 * download or inference itself.
 */
internal object BenchmarkRunPolicy {
    enum class RunState {
        IDLE,
        RUNNING,
        COMPLETED,
        CANCELLED,
        ERROR,
        MODEL_NOT_DOWNLOADED
    }

    /** Benchmark never triggers a bulk model download from this flow. */
    fun batchDownloadAllowed(): Boolean = false

    fun preconditionState(modelDownloaded: Boolean): RunState =
        if (modelDownloaded) RunState.IDLE else RunState.MODEL_NOT_DOWNLOADED

    fun canStart(modelDownloaded: Boolean, state: RunState): Boolean =
        modelDownloaded && state == RunState.IDLE

    fun residentRoundCount(): Int =
        BenchmarkSampleKit.RESIDENT_REPEAT_ROUNDS.coerceIn(
            BenchmarkSampleKit.MIN_RESIDENT_ROUNDS,
            BenchmarkSampleKit.MAX_RESIDENT_ROUNDS
        )

    /**
     * Sanity violations for a recorded turn. Missing metrics are valid (`null`);
     * only negative durations/counts and an invalid sequence are rejected.
     */
    fun validate(record: BenchmarkTurnRecord): List<String> {
        val issues = mutableListOf<String>()
        if (record.sequence < 0) issues += "sequence must not be negative"
        val durationFields = listOf(
            record.fileValidationMs, record.engineInitMs, record.conversationCreationMs,
            record.contextPrepMs, record.ttftMs, record.totalResponseMs,
            record.heapUsedKb, record.heapPeakKb, record.nativeHeapKb, record.processPssKb,
            record.ttsFirstSegmentReadyMs, record.ttsFirstSegmentPlaybackMs, record.ttsTotalPlaybackMs
        )
        if (durationFields.any { it != null && it < 0L }) issues += "duration metric must not be negative"
        val countFields = listOf(record.characterCount, record.ttsSegmentCount)
        if (countFields.any { it != null && it < 0 }) issues += "count metric must not be negative"
        return issues
    }

    /** Median of present non-null values; `null` when no value was recorded. */
    fun medianLong(values: List<Long?>): Long? {
        val present = values.filterNotNull().sorted()
        if (present.isEmpty()) return null
        val mid = present.size / 2
        return if (present.size % 2 == 1) present[mid] else (present[mid - 1] + present[mid]) / 2
    }

    fun summarize(records: List<BenchmarkTurnRecord>): BenchmarkSummary {
        val cold = records.count { it.residency == TurnResidency.COLD_START }
        val resident = records.count { it.residency == TurnResidency.WARM_RESIDENT }
        val cancelled = records.count { it.cancelled }
        val errored = records.count { it.hasError }
        val completed = records.count { !it.cancelled && !it.hasError }
        return BenchmarkSummary(
            totalCount = records.size,
            coldCount = cold,
            residentCount = resident,
            cancelledCount = cancelled,
            errorCount = errored,
            completedCount = completed,
            medianTtftMs = medianLong(records.map { it.ttftMs }),
            medianTotalResponseMs = medianLong(records.map { it.totalResponseMs })
        )
    }
}

internal data class BenchmarkSummary(
    val totalCount: Int,
    val coldCount: Int,
    val residentCount: Int,
    val cancelledCount: Int,
    val errorCount: Int,
    val completedCount: Int,
    val medianTtftMs: Long?,
    val medianTotalResponseMs: Long?
)
