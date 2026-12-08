package com.personalassistant.ai

/** Distinguishes the two microphone workflows that share Android's permission request code. */
internal enum class MicrophonePermissionPurpose {
    OFFLINE_VOICE_CONVERSATION,
    SYSTEM_SPEECH_INPUT
}

internal object MicrophonePermissionPolicy {
    fun shouldResumeOfflineVoice(
        granted: Boolean,
        voiceConversationActive: Boolean,
        activityForeground: Boolean,
        activityDestroyed: Boolean
    ): Boolean =
        granted && voiceConversationActive && activityForeground && !activityDestroyed

    fun shouldResumeSystemSpeechInput(
        granted: Boolean,
        activityForeground: Boolean,
        activityDestroyed: Boolean
    ): Boolean =
        granted && activityForeground && !activityDestroyed
}
