package com.personalassistant.ai

/**
 * Bounded, FIFO ordered queue shared by the Stage 2 TTS synth/playback split
 * and the Stage 3 ordered ASR segment pipeline.
 *
 * Order is the insertion order (sequence assigned on [offer]); a single
 * producer enqueues tasks so playback/recognition see segments in text order.
 * The capacity bounds retained audio/segment work: a full queue rejects new
 * offers and the caller keeps the existing backpressure behavior. No text or
 * PCM cache grows without a bound.
 *
 * Each entry carries the stream epoch. When the epoch advances (cancel, new
 * utterance, Activity recreation), stale entries are dropped instead of being
 * synthesized, decoded or played.
 */
internal class OrderedBoundedQueue<T>(private val capacity: Int) {
    init {
        require(capacity >= 1) { "Queue capacity must be at least 1" }
    }

    private data class Entry<T>(val epoch: Long, val sequence: Long, val item: T)

    private val lock = Any()
    private val entries = ArrayDeque<Entry<T>>()
    private var nextSequence = 0L

    /** Enqueue [item] for [epoch]. Returns false when the queue is at capacity. */
    fun offer(item: T, epoch: Long): Boolean = synchronized(lock) {
        if (entries.size >= capacity) return false
        entries.addLast(Entry(epoch, nextSequence++, item))
        true
    }

    /**
     * Remove and return the next entry matching [epoch]. Stale-head entries
     * (older epoch) are discarded. Returns null when the queue is empty or
     * holds only stale entries.
     */
    fun poll(epoch: Long): T? = synchronized(lock) {
        while (entries.isNotEmpty() && entries.first().epoch != epoch) {
            entries.removeFirst()
        }
        if (entries.isEmpty()) return null
        entries.removeFirst().item
    }

    /** Drop every entry that does not belong to [currentEpoch]. */
    fun discardStale(currentEpoch: Long) = synchronized(lock) {
        entries.removeAll { it.epoch != currentEpoch }
    }

    fun clear() = synchronized(lock) { entries.clear() }

    fun size(): Int = synchronized(lock) { entries.size }

    fun remainingCapacity(): Int = synchronized(lock) { capacity - entries.size }

    fun isEmpty(): Boolean = synchronized(lock) { entries.isEmpty() }

    /** Diagnostic snapshot in FIFO order; does not mutate the queue. */
    fun snapshot(): List<T> = synchronized(lock) { entries.map { it.item } }
}
