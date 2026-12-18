package com.personalassistant.ai

import java.io.File

/**
 * Process-wide guards for file operations that must not overlap Activity recreation.
 * Actual work remains serialized on the memory / verification executors.
 */
internal object AppStorageCoordinator {
    private val restoreListeners = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()
    private val conversationListeners = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()

    @Volatile var conversationGeneration: Long = 0L
        private set

    @Volatile var restoreGeneration: Long = 0L
        private set
    @Volatile var backupRestoreInProgress: Boolean = false
    @Volatile var restoreRecoveryInProgress: Boolean = false
        private set
    @Volatile var backupRecoveryFailed: Boolean = false
    /** All data/profile operations stay blocked until backup/restore and crash recovery are safe. */
    val storageOperationsBlocked: Boolean
        get() = backupRestoreInProgress || restoreRecoveryInProgress || backupRecoveryFailed

    @Volatile var voiceImportInProgress: Boolean = false
    @Volatile var voicePrepareInProgress: Boolean = false
    @Volatile var nativeTtsInProgress: Boolean = false
    @Volatile var nativeTtsRuntimeReady: Boolean = false
    @Volatile var nativeTtsLoadInProgress: Boolean = false
    @Volatile var asrModelInstallInProgress: Boolean = false
    @Volatile var asrModelInstallStatus: String = ""

    // Keep the manager process-scoped: an Activity recreation must retain the
    // same cancellation registry as the worker performing the active download.
    @Volatile private var sharedAsrModelManager: OfflineAsrModelManager? = null

    @Synchronized
    fun asrModelManager(modelDirectory: File): OfflineAsrModelManager {
        return sharedAsrModelManager ?: OfflineAsrModelManager(modelDirectory).also {
            sharedAsrModelManager = it
        }
    }

    @Synchronized
    fun beginRestoreRecovery(): Boolean {
        if (restoreRecoveryInProgress) return false
        restoreRecoveryInProgress = true
        return true
    }

    @Synchronized
    fun completeRestoreRecovery(recovered: Boolean) {
        if (recovered) restoreGeneration += 1L
        restoreRecoveryInProgress = false
        notifyListeners()
    }

    fun addRestoreListener(listener: () -> Unit) {
        restoreListeners.add(listener)
        runCatching { listener() }
    }

    fun addConversationListener(listener: () -> Unit) {
        conversationListeners.add(listener)
    }

    fun removeConversationListener(listener: () -> Unit) {
        conversationListeners.remove(listener)
    }

    @Synchronized
    fun notifyConversationChanged() {
        conversationGeneration += 1L
        conversationListeners.forEach { listener -> runCatching { listener() } }
    }

    fun removeRestoreListener(listener: () -> Unit) {
        restoreListeners.remove(listener)
    }

    fun notifyRestoreCompleted() {
        restoreGeneration += 1L
        notifyListeners()
    }

    private fun notifyListeners() {
        restoreListeners.forEach { listener -> runCatching { listener() } }
    }
}
