package com.personalassistant.ai

/**
 * Prevents heavyweight local inference pipelines from competing for CPU and memory.
 * This is a lightweight admission check, not a scheduler: existing work is never
 * interrupted and the user can stop an active recording explicitly.
 */
internal object AppWorkGate {
    fun canStartOfflineAsr(
        modelGenerating: Boolean,
        memoryOperationInProgress: Boolean,
        nativeTtsInProgress: Boolean,
        backupOrRestoreInProgress: Boolean,
        voiceImportInProgress: Boolean,
        voicePrepareInProgress: Boolean,
        asrModelInstallInProgress: Boolean,
        speechPlaybackInProgress: Boolean
    ): Boolean = !(
        modelGenerating ||
            memoryOperationInProgress ||
            nativeTtsInProgress ||
            backupOrRestoreInProgress ||
            voiceImportInProgress ||
            voicePrepareInProgress ||
            asrModelInstallInProgress ||
            speechPlaybackInProgress
    )

    fun canStartChat(
        asrRecording: Boolean,
        asrBusy: Boolean,
        nativeTtsInProgress: Boolean,
        speechPlaybackInProgress: Boolean
    ): Boolean = !(
        asrRecording || asrBusy || nativeTtsInProgress || speechPlaybackInProgress
    )

    fun canStartManualTts(
        asrRecording: Boolean,
        asrBusy: Boolean,
        modelGenerating: Boolean,
        memoryOperationInProgress: Boolean,
        nativeTtsInProgress: Boolean,
        speechPlaybackInProgress: Boolean
    ): Boolean = !(
        asrRecording || asrBusy || modelGenerating ||
            memoryOperationInProgress || nativeTtsInProgress || speechPlaybackInProgress
    )

    /**
     * Atomic process-wide admission for heavyweight pipelines.
     *
     * The legacy canStart* methods remain as advisory UI checks. Actual task
     * owners must acquire a lease immediately before starting work and hold it
     * until the full pipeline (including callbacks/teardown) has terminated.
     */
    enum class Task { CHAT, OFFLINE_ASR, MANUAL_TTS, EXCLUSIVE }

    class Lease internal constructor(
        private val task: Task,
        private val token: Long
    ) : AutoCloseable {
        private val released = java.util.concurrent.atomic.AtomicBoolean(false)

        override fun close() {
            if (released.compareAndSet(false, true)) release(task, token)
        }
    }

    private val leaseLock = Any()
    private var activeLease: Pair<Task, Long>? = null
    private var nextLeaseToken = 1L

    /** Returns null when another heavyweight pipeline currently owns the gate. */
    fun tryAcquire(task: Task): Lease? = synchronized(leaseLock) {
        if (activeLease != null) return@synchronized null
        val token = nextLeaseToken++
        activeLease = task to token
        Lease(task, token)
    }

    private fun release(task: Task, token: Long) = synchronized(leaseLock) {
        // A stale or duplicate lease must never release a newer owner's lease.
        if (activeLease == (task to token)) activeLease = null
    }

    internal fun activeTaskForTest(): Task? = synchronized(leaseLock) { activeLease?.first }


    /**
     * Atomic process-wide admission for heavyweight pipelines.
     *
     * Legacy canStart* methods are advisory UI checks only. Every pipeline owner
     * must acquire a lease immediately before starting and release it after its
     * final callback/resource teardown. EXCLUSIVE shares the same single-owner
     * gate, excluding chat, ASR and TTS as well as other exclusive work.
     */
    enum class Task { CHAT, OFFLINE_ASR, MANUAL_TTS, EXCLUSIVE }

    class Lease internal constructor(
        private val task: Task,
        private val token: Long
    ) : AutoCloseable {
        private val released = java.util.concurrent.atomic.AtomicBoolean(false)

        override fun close() {
            if (released.compareAndSet(false, true)) release(task, token)
        }
    }

    private val leaseLock = Any()
    private var activeLease: Pair<Task, Long>? = null
    private var nextLeaseToken = 1L

    /** Returns null when another heavyweight pipeline currently owns the gate. */
    fun tryAcquire(task: Task): Lease? = synchronized(leaseLock) {
        if (activeLease != null) return@synchronized null
        val token = nextLeaseToken++
        activeLease = task to token
        Lease(task, token)
    }

    private fun release(task: Task, token: Long) = synchronized(leaseLock) {
        if (activeLease == (task to token)) activeLease = null
    }

    internal fun activeTaskForTest(): Task? = synchronized(leaseLock) { activeLease?.first }

}
