package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

class BenchmarkRunnerTest {

    private fun recordFor(slot: BenchmarkTurnSlot) = BenchmarkTurnRecord(
        sequence = slot.sequence,
        residency = slot.residency,
        sampleId = slot.sample.id,
        category = slot.sample.category,
        prompt = slot.sample.prompt,
        ttftMs = 300L,
        totalResponseMs = 1_500L,
        characterCount = 100
    )

    private class RecordingListener : BenchmarkRunner.Listener {
        val states = mutableListOf<BenchmarkRunPolicy.RunState>()
        val recorded = mutableListOf<BenchmarkTurnRecord>()
        var completed: List<BenchmarkTurnRecord>? = null

        override fun onStateChange(state: BenchmarkRunPolicy.RunState) {
            states += state
        }

        override fun onTurnRecorded(record: BenchmarkTurnRecord) {
            recorded += record
        }

        override fun onComplete(records: List<BenchmarkTurnRecord>) {
            completed = records
        }
    }

    private val synchronousExecutor = Executor { runnable -> runnable.run() }

    @Test
    fun completedRunExecutesEveryFixedSlotOnIndependentExecutor() {
        val listener = RecordingListener()
        val runner = BenchmarkRunner(synchronousExecutor, listener)
        val turnExecutor = BenchmarkRunner.TurnExecutor { slot, _ -> recordFor(slot) }

        assertTrue(runner.start(modelDownloaded = true, turnExecutor))
        assertEquals(BenchmarkRunPolicy.RunState.COMPLETED, runner.currentState())
        assertEquals(BenchmarkSampleKit.allSlots().size, listener.recorded.size)
        assertEquals(listener.recorded.size, listener.completed?.size)
        assertTrue(listener.states.contains(BenchmarkRunPolicy.RunState.RUNNING))
    }

    @Test
    fun missingModelDownloadHoldsRunnerInNotDownloadedStateWithoutRunning() {
        val listener = RecordingListener()
        val runner = BenchmarkRunner(synchronousExecutor, listener)
        val turnExecutor = BenchmarkRunner.TurnExecutor { slot, _ -> recordFor(slot) }

        assertFalse(runner.start(modelDownloaded = false, turnExecutor))
        assertEquals(BenchmarkRunPolicy.RunState.MODEL_NOT_DOWNLOADED, runner.currentState())
        assertTrue(listener.recorded.isEmpty())
        assertTrue(listener.completed?.isEmpty() ?: true)
    }

    @Test
    fun cancellationStopsAfterCurrentTurnAndReportsCancelledState() {
        val listener = RecordingListener()
        val runner = BenchmarkRunner(synchronousExecutor, listener)
        val turnExecutor = BenchmarkRunner.TurnExecutor { slot, _ ->
            if (slot.sequence == 0) runner.cancel()
            recordFor(slot)
        }

        runner.start(modelDownloaded = true, turnExecutor)
        assertEquals(BenchmarkRunPolicy.RunState.CANCELLED, runner.currentState())
        assertEquals(1, listener.recorded.size)
    }

    @Test
    fun failedTurnIsCapturedAsErrorRecordAndRunStops() {
        val listener = RecordingListener()
        val runner = BenchmarkRunner(synchronousExecutor, listener)
        val turnExecutor = BenchmarkRunner.TurnExecutor { slot, _ ->
            if (slot.sequence == 0) throw IllegalStateException("engine unavailable")
            recordFor(slot)
        }

        runner.start(modelDownloaded = true, turnExecutor)
        assertEquals(BenchmarkRunPolicy.RunState.ERROR, runner.currentState())
        assertEquals(1, listener.recorded.size)
        assertTrue(listener.recorded.first().hasError)
    }
}
