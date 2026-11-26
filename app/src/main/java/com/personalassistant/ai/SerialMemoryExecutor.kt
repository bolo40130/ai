package com.personalassistant.ai

import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Serializes disk-backed memory operations and dispatches their results separately.
 * A single worker preserves submission order so a user turn is persisted before its
 * context is read and before the following assistant turn is appended.
 */
internal class SerialMemoryExecutor(
    private val worker: ExecutorService = Executors.newSingleThreadExecutor(),
    private val callbackExecutor: Executor
) : AutoCloseable {

    fun <T> execute(operation: () -> T, callback: (Result<T>) -> Unit) {
        worker.execute {
            val result = runCatching(operation)
            callbackExecutor.execute { callback(result) }
        }
    }

    override fun close() {
        // shutdown() drains queued writes; shutdownNow() could discard a final user turn.
        worker.shutdown()
    }
}
