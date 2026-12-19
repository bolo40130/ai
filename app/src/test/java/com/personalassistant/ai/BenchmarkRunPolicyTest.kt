package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkRunPolicyTest {

    private fun record(
        sequence: Int = 0,
        residency: TurnResidency = TurnResidency.WARM_RESIDENT,
        ttftMs: Long? = 400L,
        totalResponseMs: Long? = 1_800L,
        cancelled: Boolean = false,
        error: String? = null,
        characterCount: Int? = 120
    ) = BenchmarkTurnRecord(
        sequence = sequence,
        residency = residency,
        sampleId = "BMK-GREETING",
        category = BenchmarkSampleCategory.GREETING,
        prompt = "Ciao, come stai?",
        ttftMs = ttftMs,
        totalResponseMs = totalResponseMs,
        characterCount = characterCount,
        cancelled = cancelled,
        error = error
    )

    @Test
    fun startRequiresDownloadedModelAndIdleState() {
        assertTrue(BenchmarkRunPolicy.canStart(true, BenchmarkRunPolicy.RunState.IDLE))
        assertFalse(BenchmarkRunPolicy.canStart(false, BenchmarkRunPolicy.RunState.IDLE))
        assertFalse(BenchmarkRunPolicy.canStart(true, BenchmarkRunPolicy.RunState.RUNNING))
        assertEquals(
            BenchmarkRunPolicy.RunState.MODEL_NOT_DOWNLOADED,
            BenchmarkRunPolicy.preconditionState(modelDownloaded = false)
        )
        assertEquals(
            BenchmarkRunPolicy.RunState.IDLE,
            BenchmarkRunPolicy.preconditionState(modelDownloaded = true)
        )
    }

    @Test
    fun benchmarkFlowNeverAllowsBulkModelDownload() {
        assertFalse(BenchmarkRunPolicy.batchDownloadAllowed())
    }

    @Test
    fun residentRoundCountStaysWithinTwoToFour() {
        val rounds = BenchmarkRunPolicy.residentRoundCount()
        assertTrue(rounds in BenchmarkSampleKit.MIN_RESIDENT_ROUNDS..BenchmarkSampleKit.MAX_RESIDENT_ROUNDS)
    }

    @Test
    fun validationRejectsNegativeMetricsButAcceptsMissingOnes() {
        assertTrue(BenchmarkRunPolicy.validate(record(ttftMs = -1L)).isNotEmpty())
        assertTrue(BenchmarkRunPolicy.validate(record(characterCount = -3)).isNotEmpty())
        assertTrue(BenchmarkRunPolicy.validate(record(sequence = -1)).isNotEmpty())
        assertTrue(BenchmarkRunPolicy.validate(record(ttftMs = null, totalResponseMs = null)).isEmpty())
    }

    @Test
    fun medianIgnoresNullsAndHandlesOddEvenCounts() {
        assertNull(BenchmarkRunPolicy.medianLong(emptyList()))
        assertNull(BenchmarkRunPolicy.medianLong(listOf(null, null)))
        assertEquals(5L, BenchmarkRunPolicy.medianLong(listOf(5L)))
        assertEquals(4L, BenchmarkRunPolicy.medianLong(listOf(3L, 5L)))
        assertEquals(5L, BenchmarkRunPolicy.medianLong(listOf(3L, 5L, 7L)))
        assertEquals(5L, BenchmarkRunPolicy.medianLong(listOf(null, 5L, null, 3L, 7L)))
    }

    @Test
    fun summaryCountsColdResidentCancelledErrorAndCompletedTurns() {
        val records = listOf(
            record(sequence = 0, residency = TurnResidency.COLD_START),
            record(sequence = 1, residency = TurnResidency.WARM_RESIDENT),
            record(sequence = 2, cancelled = true),
            record(sequence = 3, error = "engine failed")
        )
        val summary = BenchmarkRunPolicy.summarize(records)
        assertEquals(4, summary.totalCount)
        assertEquals(1, summary.coldCount)
        assertEquals(3, summary.residentCount)
        assertEquals(1, summary.cancelledCount)
        assertEquals(1, summary.errorCount)
        assertEquals(2, summary.completedCount)
        assertEquals(400L, summary.medianTtftMs)
    }

    @Test
    fun throughputProxyIsNullWithoutPositiveCountOrDuration() {
        assertNull(BenchmarkTurnRecord.proxyThroughput(null, 1_800L))
        assertNull(BenchmarkTurnRecord.proxyThroughput(120, null))
        assertNull(BenchmarkTurnRecord.proxyThroughput(0, 1_800L))
        assertNull(BenchmarkTurnRecord.proxyThroughput(120, 0L))
        assertEquals(
            120.0 * 1000.0 / 1_800.0,
            BenchmarkTurnRecord.proxyThroughput(120, 1_800L)!!,
            1e-9
        )
    }
}
