package com.personalassistant.ai

/**
 * Pure JVM milestone recorder for one model voice turn.
 *
 * The time supplier is injected so the same clamping and aggregation rules can
 * be covered by local unit tests without an Android `SystemClock` instance.
 * Every delta is clamped to a non-negative value; a missing milestone produces
 * `null` instead of a negative or fabricated duration.
 */
internal class PerformanceTimeline(
    private val now: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    object Milestone {
        const val REQUEST_QUEUED = "requestQueued"
        const val WORKER_START = "workerStart"
        const val FIRST_CHUNK = "firstChunk"
        const val GENERATION_DONE = "generationDone"
    }

    private val marks = LinkedHashMap<String, Long>()

    /** Record the current time under [name]. A repeated mark keeps the first time. */
    fun mark(name: String) {
        if (!marks.containsKey(name)) marks[name] = now()
    }

    fun absolute(name: String): Long? = marks[name]

    fun present(name: String): Boolean = marks.containsKey(name)

    /** Elapsed wall-clock time from [from] to [to]; null if either milestone is missing. */
    fun elapsed(from: String, to: String): Long? {
        val start = marks[from] ?: return null
        val end = marks[to] ?: return null
        return (end - start).coerceAtLeast(0L)
    }

    /** Milliseconds from request queueing to the worker actually starting. */
    fun queueWaitMs(): Long? =
        elapsed(Milestone.REQUEST_QUEUED, Milestone.WORKER_START)

    /** Milliseconds from worker start to the first streamed chunk; null if no chunk arrived. */
    fun inferenceToFirstChunkMs(): Long? =
        elapsed(Milestone.WORKER_START, Milestone.FIRST_CHUNK)

    /** Milliseconds from first chunk to generation completion; null on cancel/error/no chunk. */
    fun firstChunkToDoneMs(): Long? =
        elapsed(Milestone.FIRST_CHUNK, Milestone.GENERATION_DONE)

    /** Total recorded turn length from queueing to completion; null if done mark is absent. */
    fun totalFromQueuedMs(): Long? =
        elapsed(Milestone.REQUEST_QUEUED, Milestone.GENERATION_DONE)
}

/**
 * Honest throughput accounting.
 *
 * The LiteRT-LM callback used by this baseline exposes streamed message text
 * but no token-usage counter. Character throughput is therefore reported as a
 * characters-per-second proxy and must never be relabeled as tokens per second.
 * When a token count is supplied by a future callback path, token throughput is
 * derived separately and the basis label switches accordingly.
 */
internal object ThroughputPolicy {
    const val BASIS_CHARACTERS = "character_per_second"
    const val BASIS_TOKENS = "token_per_second"

    /** Characters per second over [totalMs]; 0.0 for a non-positive duration. */
    fun charactersPerSecond(characterCount: Int, totalMs: Long): Double =
        if (totalMs <= 0L) 0.0 else characterCount * 1000.0 / totalMs

    /** Tokens per second; null when no token count was exposed for this turn. */
    fun tokensPerSecond(tokenCount: Int?, totalMs: Long): Double? {
        val tokens = tokenCount ?: return null
        if (tokens <= 0 || totalMs <= 0L) return null
        return tokens * 1000.0 / totalMs
    }

    /** Human-readable basis used in diagnostics; the char basis is explicitly a proxy. */
    fun basisLabel(basis: String): String = when (basis) {
        BASIS_TOKENS -> "token/s"
        else -> "char/s (proxy; not token/s)"
    }

    fun isValidBasis(basis: String): Boolean =
        basis == BASIS_CHARACTERS || basis == BASIS_TOKENS
}
