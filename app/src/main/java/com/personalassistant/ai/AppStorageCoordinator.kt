package com.personalassistant.ai

/**
 * Process-wide guards for file operations that must not overlap Activity recreation.
 * Actual work remains serialized on the memory / verification executors.
 */
internal object AppStorageCoordinator {
    @Volatile var backupRestoreInProgress: Boolean = false
    @Volatile var voiceImportInProgress: Boolean = false
    @Volatile var voicePrepareInProgress: Boolean = false
    @Volatile var nativeTtsInProgress: Boolean = false
}
