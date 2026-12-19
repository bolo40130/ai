package com.personalassistant.ai

import java.util.concurrent.Executor

/**
 * Dedicated-executor benchmark runner.
 *
 * The runner executes the fixed sample schedule sequentially on the supplied
 * independent executor so benchmark work never blocks the chat thread or the UI
 * thread. Cancellation is cooperative between turns; the device turn executor
 * receives a cancellation token it can observe during a turn. This class holds
 * no Android framework reference.
 */
internal class BenchmarkRunner(
    private val executor: Executor,
    private val listener: Listener
) {
    interface Listener {
        fun onStateChange(state: BenchmarkRunPolicy.RunState)
        fun onTurnRecorded(record: BenchmarkTurnRecord)
        fun onComplete(records: List<BenchmarkTurnRecord>)
    }

    fun interface TurnExecutor {
        fun executeTurn(
            slot: BenchmarkTurnSlot,
            cancellationToken: CancellationToken
        ): BenchmarkTurnRecord
    }

    class CancellationToken(@Volatile var cancelled: Boolean = false)

    private val lock = Any()
    private val records = mutableListOf<BenchmarkTurnRecord>()

    @Volatile
    private var state: BenchmarkRunPolicy.RunState = BenchmarkRunPolicy.RunState.IDLE

    @Volatile
    private var cancelled = false

    fun currentState(): BenchmarkRunPolicy.RunState = state

    fun start(modelDownloaded: Boolean, turnExecutor: TurnExecutor): Boolean {
        synchronized(lock) {
            if (!BenchmarkRunPolicy.canStart(modelDownloaded, state)) {
                state = BenchmarkRunPolicy.preconditionState(modelDownloaded)
                listener.onStateChange(state)
                return false
            }
            state = BenchmarkRunPolicy.RunState.RUNNING
            cancelled = false
            records.clear()
        }
        listener.onStateChange(BenchmarkRunPolicy.RunState.RUNNING)
        executor.execute { runBenchmark(turnExecutor) }
        return true
    }

    fun cancel() {
        synchronized(lock) {
            if (state == BenchmarkRunPolicy.RunState.RUNNING) cancelled = true
        }
    }

    private fun runBenchmark(turnExecutor: TurnExecutor) {
        val token = CancellationToken()
        val slots = BenchmarkSampleKit.allSlots()
        for (slot in slots) {
            synchronized(lock) {
                if (cancelled) {
                    state = BenchmarkRunPolicy.RunState.CANCELLED
                    break
                }
            }
            val record = runCatching { turnExecutor.executeTurn(slot, token) }
                .getOrElse { failure ->
                    BenchmarkTurnRecord(
                        sequence = slot.sequence,
                        residency = slot.residency,
                        sampleId = slot.sample.id,
                        category = slot.sample.category,
                        prompt = slot.sample.prompt,
                        cancelled = cancelled,
                        error = failure.message ?: failure.javaClass.simpleName
                    )
                }
            synchronized(lock) { records += record }
            listener.onTurnRecorded(record)
            if (record.cancelled || record.hasError) {
                synchronized(lock) { if (record.cancelled) cancelled = true }
                break
            }
        }
        val finalState = synchronized(lock) {
            state = when {
                records.any { it.hasError } -> BenchmarkRunPolicy.RunState.ERROR
                cancelled -> BenchmarkRunPolicy.RunState.CANCELLED
                else -> BenchmarkRunPolicy.RunState.COMPLETED
            }
            state
        }
        listener.onStateChange(finalState)
        listener.onComplete(records.toList())
    }
}
