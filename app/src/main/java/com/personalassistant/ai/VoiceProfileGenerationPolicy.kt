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

    /**
     * Returns a deterministic playback order only when every configured language
     * has a usable profile. Null means a configured profile is incomplete or invalid.
     */
    fun playbackLanguages(
        configuredLanguages: List<String>,
        usableLanguages: Set<String>
    ): List<String>? {
        val supportedOrder = listOf("it", "zh")
        val configured = configuredLanguages.toSet()
        require(configured.all { it in supportedOrder }) { "Unsupported voice profile language" }
        require(usableLanguages.all { it in supportedOrder }) { "Unsupported usable voice profile language" }
        if (configured.isEmpty()) return emptyList()
        if (!usableLanguages.containsAll(configured)) return null
        return supportedOrder.filter { it in configured }
    }

    /** Clone-only gate: every language segment must have its matching cloned profile and native runtime. */
    fun canUseClonedOutput(
        nativeRuntimeReady: Boolean,
        requiredLanguages: List<String>,
        usableLanguages: Set<String>
    ): Boolean {
        if (!nativeRuntimeReady || requiredLanguages.isEmpty()) return false
        val required = requiredLanguages.toSet()
        if (required.any { it != "zh" && it != "it" }) return false
        if (usableLanguages.any { it != "zh" && it != "it" }) return false
        return usableLanguages.containsAll(required)
    }

    fun isUsable(
        preparedExists: Boolean,
        embeddingExists: Boolean,
        invalidationPending: Boolean,
        preparedGeneration: String?,
        embeddingGeneration: String?,
        deletionPending: Boolean = false
    ): Boolean =
        preparedExists &&
            embeddingExists &&
            !invalidationPending &&
            !deletionPending &&
            !preparedGeneration.isNullOrBlank() &&
            embeddingGeneration == preparedGeneration
}
