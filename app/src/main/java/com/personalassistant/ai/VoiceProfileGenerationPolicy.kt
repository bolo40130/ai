package com.personalassistant.ai

/** Prevents a speaker embedding from being used with a different prepared reference. */
internal object VoiceProfileGenerationPolicy {
    fun mayUseProfile(
        restoreRecoveryInProgress: Boolean,
        backupRecoveryFailed: Boolean,
        backupRestoreInProgress: Boolean = false
    ): Boolean = !restoreRecoveryInProgress && !backupRecoveryFailed && !backupRestoreInProgress

    fun canMigrateLegacy(preparedModifiedAt: Long, embeddingModifiedAt: Long): Boolean =
        embeddingModifiedAt >= preparedModifiedAt

    fun isUsable(
        preparedExists: Boolean,
        embeddingExists: Boolean,
        invalidationPending: Boolean,
        preparedGeneration: String?,
        embeddingGeneration: String?
    ): Boolean =
        preparedExists &&
            embeddingExists &&
            !invalidationPending &&
            !preparedGeneration.isNullOrBlank() &&
            embeddingGeneration == preparedGeneration
}
