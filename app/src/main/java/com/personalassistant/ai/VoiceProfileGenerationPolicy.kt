package com.personalassistant.ai

/** Prevents a speaker embedding from being used with a different prepared reference. */
internal object VoiceProfileGenerationPolicy {
    fun isAllowedImportedSourceName(language: String, name: String?): Boolean {
        if (language != "zh" && language != "it" || name.isNullOrBlank()) return false
        if (name == "imported_reference_$language.venc") return true
        val prefix = "imported_reference_${language}_"
        if (!name.startsWith(prefix) || !name.endsWith(".venc") || name.length > 128) return false
        val id = name.removePrefix(prefix).removeSuffix(".venc")
        return id.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
    }

    fun shouldResumeProfileDeletion(invalidationPending: Boolean, deletionPending: Boolean): Boolean =
        invalidationPending && deletionPending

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
