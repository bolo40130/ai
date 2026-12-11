package com.personalassistant.ai

internal object MicrophonePermissionPolicy {
    fun canStartOfflineVoice(systemSpeechInputActive: Boolean): Boolean =
        !systemSpeechInputActive

    fun canStartSystemSpeechInput(offlineVoiceActive: Boolean): Boolean =
        !offlineVoiceActive

    fun shouldResumeOfflineVoice(
        granted: Boolean,
        voiceConversationActive: Boolean,
        activityForeground: Boolean,
        activityDestroyed: Boolean
    ): Boolean =
        granted && voiceConversationActive && activityForeground && !activityDestroyed

    fun shouldResumeSystemSpeechInput(
        granted: Boolean,
        requestPending: Boolean,
        activityForeground: Boolean,
        activityDestroyed: Boolean
    ): Boolean =
        granted && requestPending && activityForeground && !activityDestroyed
}
