package com.personalassistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicrophonePermissionPolicyTest {
    @Test fun systemDictationAndOfflineVoiceCannotOwnTheMicrophoneTogether() {
        assertTrue(MicrophonePermissionPolicy.canStartOfflineVoice(false))
        assertFalse(MicrophonePermissionPolicy.canStartOfflineVoice(true))
        assertTrue(MicrophonePermissionPolicy.canStartSystemSpeechInput(false))
        assertFalse(MicrophonePermissionPolicy.canStartSystemSpeechInput(true))
    }

    @Test fun grantedPermissionResumesOfflineVoiceOnlyWhileItsConversationIsStillActive() {
        assertTrue(MicrophonePermissionPolicy.shouldResumeOfflineVoice(true, true, true, false))
        assertFalse(MicrophonePermissionPolicy.shouldResumeOfflineVoice(true, false, true, false))
        assertFalse(MicrophonePermissionPolicy.shouldResumeOfflineVoice(true, true, false, false))
        assertFalse(MicrophonePermissionPolicy.shouldResumeOfflineVoice(true, true, true, true))
        assertFalse(MicrophonePermissionPolicy.shouldResumeOfflineVoice(false, true, true, false))
    }

    @Test fun grantedPermissionResumesSystemSpeechInputThatRequestedIt() {
        assertTrue(MicrophonePermissionPolicy.shouldResumeSystemSpeechInput(true, true, true, false))
        assertFalse(MicrophonePermissionPolicy.shouldResumeSystemSpeechInput(false, true, true, false))
        assertFalse(MicrophonePermissionPolicy.shouldResumeSystemSpeechInput(true, false, true, false))
        assertFalse(MicrophonePermissionPolicy.shouldResumeSystemSpeechInput(true, true, false, false))
        assertFalse(MicrophonePermissionPolicy.shouldResumeSystemSpeechInput(true, true, true, true))
    }
}
