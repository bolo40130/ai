package com.personalassistant.ai

/**
 * Process-wide admission and fair priority scheduling for heavyweight local work.
 *
 * Only one memory-intensive inference/runtime operation owns the gate at a time.
 * Interactive requests may wait in a bounded queue; maintenance callers can keep
 * using tryAcquire when they should fail fast rather than silently wait.
 */
internal object AppWorkGate {
    enum class Task(val priority: Int) {
        MODEL_LOAD(105),
        CHAT(100),
        OFFLINE_ASR(90),
        MANUAL_TTS(80),
        EXCLUSIVE(10)
    }

    data class Diagnostics(
        val activeTask: Task?,
        val activeLeaseAgeMs: Long,
        val pendingCount: Int,
        val oldestPendingTask: Task?,
        val oldestPendingWaitMs: Long
    )

    private data class ActiveLease(
        val task: Task,
        val token: Long,
        val acquiredAtNanos: Long
    )

    class Lease internal constructor(
        private val task: Task,
        private val token: Long,
        internal val acquiredAtNanos: Long
    ) : AutoCloseable {
        fun ageMillis(nowNanos: Long = System.nanoTime()): Long =
            ((nowNanos - acquiredAtNanos).coerceAtLeast(0L) / 1_000_000L)
        private val released = java.util.concurrent.atomic.AtomicBoolean(false)

        override fun close() {
            if (released.compareAndSet(false, true)) release(task, token)
        }
    }

    /** A cancellable handle for a request that may still be waiting for the gate. */
    class Request internal constructor(
        private val requestId: Long
    ) : AutoCloseable {
        // 0 = pending, 1 = granted, 2 = cancelled/rejected.
        private val state = java.util.concurrent.atomic.AtomicInteger(0)

        override fun close() {
            if (state.compareAndSet(0, 2)) cancelRequest(requestId)
        }

        fun cancel() = close()
        internal fun markGranted(): Boolean = state.compareAndSet(0, 1)
        internal fun markRejected() { state.compareAndSet(0, 2) }
        val isPending: Boolean get() = state.get() == 0
        val isGranted: Boolean get() = state.get() == 1
    }

    private data class Pending(
        val id: Long,
        val task: Task,
        val sequence: Long,
        val enqueuedAtNanos: Long,
        val onGranted: (Lease) -> Unit,
        val onRejected: (() -> Unit)?,
        val handle: Request,
        var timeout: java.util.concurrent.ScheduledFuture<*>? = null
    )

    private const val MAX_PENDING_REQUESTS = 16
    private const val QUEUE_TIMEOUT_MS = 120_000L
    // Aging prevents low-priority maintenance/ASR requests from starving when
    // interactive work keeps arriving. At 10 points per 5 seconds, every queued
    // class can eventually outrank a newly-arrived interactive request.
    private const val PRIORITY_AGING_INTERVAL_NANOS = 5_000_000_000L
    private const val PRIORITY_AGING_STEP = 10L
    private const val MAX_PRIORITY_AGING_BOOST = 1_000L
    private val timeoutExecutor = java.util.concurrent.ScheduledThreadPoolExecutor(1) { runnable ->
        Thread(runnable, "AppWorkGateTimeout").apply { isDaemon = true }
    }.apply { removeOnCancelPolicy = true }
    private val leaseLock = Any()
    private var activeLease: ActiveLease? = null
    private var nextLeaseToken = 1L
    private var nextRequestId = 1L
    private var nextSequence = 1L
    private val pending = mutableListOf<Pending>()

    /** Fast, non-queuing acquisition. Never bypasses requests already waiting. */
    fun tryAcquire(task: Task): Lease? = synchronized(leaseLock) {
        if (activeLease != null || pending.isNotEmpty()) return@synchronized null
        createLeaseLocked(task)
    }

    /**
     * Acquires immediately when possible, otherwise queues by priority (FIFO within
     * the same priority). The callback is always invoked outside the internal lock.
     * Queue overflow is reported through onRejected and does not retain the callback.
     */
    fun request(
        task: Task,
        timeoutMs: Long = QUEUE_TIMEOUT_MS,
        onRejected: (() -> Unit)? = null,
        onGranted: (Lease) -> Unit
    ): Request {
        var immediate: Lease? = null
        var rejected = false
        lateinit var handle: Request
        synchronized(leaseLock) {
            val requestId = nextRequestId++
            handle = Request(requestId)
            if (activeLease == null && pending.isEmpty()) {
                immediate = createLeaseLocked(task)
            } else if (pending.size >= MAX_PENDING_REQUESTS) {
                rejected = true
                handle.markRejected()
            } else {
                val queued = Pending(
                    requestId, task, nextSequence++, System.nanoTime(),
                    onGranted, onRejected, handle
                )
                pending += queued
                queued.timeout = timeoutExecutor.schedule(
                    { expireRequest(requestId) },
                    timeoutMs.coerceAtLeast(1L),
                    java.util.concurrent.TimeUnit.MILLISECONDS
                )
            }
        }
        if (immediate != null) deliver(handle, onGranted, immediate!!)
        else if (rejected) runCatching { onRejected?.invoke() }
        return handle
    }

    private fun createLeaseLocked(task: Task): Lease {
        val token = nextLeaseToken++
        val acquiredAtNanos = System.nanoTime()
        activeLease = ActiveLease(task, token, acquiredAtNanos)
        return Lease(task, token, acquiredAtNanos)
    }

    private fun cancelRequest(requestId: Long) {
        synchronized(leaseLock) {
            pending.firstOrNull { it.id == requestId }?.let {
                pending.remove(it)
                it.timeout?.cancel(false)
            }
        }
    }

    private fun expireRequest(requestId: Long) {
        val expired = synchronized(leaseLock) {
            pending.firstOrNull { it.id == requestId }?.also {
                pending.remove(it)
                it.timeout = null
                it.handle.markRejected()
            }
        }
        if (expired != null) runCatching { expired.onRejected?.invoke() }
    }

    private fun release(task: Task, token: Long) {
        val next = synchronized(leaseLock) {
            val current = activeLease
            if (current == null || current.task != task || current.token != token) return@synchronized null
            activeLease = null
            val nowNanos = System.nanoTime()
            val selected = pending
                .sortedWith(
                    compareByDescending<Pending> { effectivePriority(it, nowNanos) }
                        .thenBy { it.sequence }
                )
                .firstOrNull()
            if (selected == null) null
            else {
                pending.remove(selected)
                selected.timeout?.cancel(false)
                selected.timeout = null
                val lease = createLeaseLocked(selected.task)
                selected to lease
            }
        }
        if (next != null) deliver(next.first.handle, next.first.onGranted, next.second)
    }

    private fun deliver(handle: Request, callback: (Lease) -> Unit, lease: Lease) {
        if (!handle.markGranted()) {
            lease.close()
            return
        }
        try {
            callback(lease)
        } catch (_: Throwable) {
            // A failed/cancelled owner callback must never strand the process gate.
            lease.close()
        }
    }

    private fun effectivePriority(pending: Pending, nowNanos: Long): Long {
        val waitedNanos = (nowNanos - pending.enqueuedAtNanos).coerceAtLeast(0L)
        val agingSteps = waitedNanos / PRIORITY_AGING_INTERVAL_NANOS
        val boost = (agingSteps * PRIORITY_AGING_STEP).coerceAtMost(MAX_PRIORITY_AGING_BOOST)
        return pending.task.priority.toLong() + boost
    }

    internal fun effectivePriorityForTest(task: Task, waitedMs: Long): Long {
        val steps = (waitedMs.coerceAtLeast(0L) * 1_000_000L) / PRIORITY_AGING_INTERVAL_NANOS
        return task.priority.toLong() +
            (steps * PRIORITY_AGING_STEP).coerceAtMost(MAX_PRIORITY_AGING_BOOST)
    }

    internal fun hasPendingTaskOtherThan(task: Task): Boolean =
        synchronized(leaseLock) { pending.any { it.task != task } }

    internal fun activeTaskForTest(): Task? = synchronized(leaseLock) { activeLease?.task }
    internal fun pendingCountForTest(): Int = synchronized(leaseLock) { pending.size }
    fun diagnosticsSnapshot(): Diagnostics = synchronized(leaseLock) {
        val now = System.nanoTime()
        val oldest = pending.minByOrNull { it.enqueuedAtNanos }
        val active = activeLease
        Diagnostics(
            activeTask = active?.task,
            activeLeaseAgeMs = active?.let { ((now - it.acquiredAtNanos).coerceAtLeast(0L) / 1_000_000L) } ?: 0L,
            pendingCount = pending.size,
            oldestPendingTask = oldest?.task,
            oldestPendingWaitMs = oldest?.let { ((now - it.enqueuedAtNanos).coerceAtLeast(0L) / 1_000_000L) } ?: 0L
        )
    }

    fun activeTaskForDiagnostics(): Task? = diagnosticsSnapshot().activeTask
    fun pendingCountForDiagnostics(): Int = diagnosticsSnapshot().pendingCount
}
