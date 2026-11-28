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
}
