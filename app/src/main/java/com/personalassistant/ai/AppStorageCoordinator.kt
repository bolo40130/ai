package com.personalassistant.ai

/**
 * Process-wide guards for file operations that must not overlap Activity recreation.
 * Actual work remains serialized on the memory / verification executors.
 */
internal object AppStorageCoordinator {
    private val restoreListeners = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()
    @Volatile var restoreGeneration: Long = 0L
        private set

    fun addRestoreListener(listener: () -> Unit) {
        restoreListeners.add(listener)
        listener()
    }

    fun removeRestoreListener(listener: () -> Unit) {
        restoreListeners.remove(listener)
    }

    fun notifyRestoreCompleted() {
        restoreGeneration += 1L
        restoreListeners.forEach { listener -> runCatching { listener() } }
    }

    @Volatile var backupRestoreInProgress: Boolean = false
    @Volatile var restoreRecoveryInProgress: Boolean = false
    @Volatile var backupRecoveryFailed: Boolean = false
    @Volatile var voiceImportInProgress: Boolean = false
    @Volatile var voicePrepareInProgress: Boolean = false
    @Volatile var nativeTtsInProgress: Boolean = false
}
