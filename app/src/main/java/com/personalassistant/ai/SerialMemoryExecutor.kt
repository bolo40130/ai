package com.personalassistant.ai

import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Serializes disk-backed memory operations and dispatches their results separately.
 * A process-wide worker preserves ordering across Activity recreation as well as
 * between a user turn and the context read that follows it.
 */
internal class SerialMemoryExecutor(
    private val callbackExecutor: Executor,
    private val worker: ExecutorService = Executors.newSingleThreadExecutor(),
    private val ownsWorker: Boolean = true
) : AutoCloseable {

    fun <T> execute(operation: () -> T, callback: (Result<T>) -> Unit) {
        worker.execute {
            val result = runCatching(operation)
            callbackExecutor.execute { callback(result) }
        }
    }

    override fun close() {
        // Activity-scoped wrappers do not own the shared worker. Test instances do.
        if (ownsWorker) worker.shutdown()
    }

    companion object {
        private val processWorker = Executors.newSingleThreadExecutor()

        fun processWide(callbackExecutor: Executor): SerialMemoryExecutor =
            SerialMemoryExecutor(callbackExecutor, processWorker, ownsWorker = false)
    }
}
