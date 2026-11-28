package com.personalassistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppWorkGateTest {
    private fun canStartAsr(blocked: String? = null): Boolean = AppWorkGate.canStartOfflineAsr(
        modelGenerating = blocked == "model",
        memoryOperationInProgress = blocked == "memory",
        nativeTtsInProgress = blocked == "native-tts",
        backupOrRestoreInProgress = blocked == "backup",
        voiceImportInProgress = blocked == "voice-import",
        voicePrepareInProgress = blocked == "voice-prepare",
        asrModelInstallInProgress = blocked == "asr-install",
        speechPlaybackInProgress = blocked == "playback"
    )

    @Test
    fun asrStartsWhenNoConflictingWorkIsActive() {
        assertTrue(canStartAsr())
    }

    @Test
    fun eachHeavyweightOperationBlocksAsrAdmission() {
        listOf(
            "model", "memory", "native-tts", "backup", "voice-import",
            "voice-prepare", "asr-install", "playback"
        ).forEach { operation ->
            assertFalse("$operation must block ASR admission", canStartAsr(operation))
        }
    }

    @Test
    fun chatWaitsUntilRecordingAndRecognitionHaveBothStopped() {
        assertTrue(AppWorkGate.canStartChat(asrRecording = false, asrBusy = false))
        assertFalse(AppWorkGate.canStartChat(asrRecording = true, asrBusy = false))
        assertFalse(AppWorkGate.canStartChat(asrRecording = false, asrBusy = true))
        assertFalse(AppWorkGate.canStartChat(asrRecording = true, asrBusy = true))
    }
}
