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
    fun manualTtsWaitsUntilAllInferenceAndPlaybackTasksAreIdle() {
        fun canStart(
            recording: Boolean = false,
            recognizing: Boolean = false,
            model: Boolean = false,
            memory: Boolean = false,
            nativeTts: Boolean = false,
            playback: Boolean = false
        ) = AppWorkGate.canStartManualTts(recording, recognizing, model, memory, nativeTts, playback)

        assertTrue(canStart())
        assertFalse(canStart(recording = true))
        assertFalse(canStart(recognizing = true))
        assertFalse(canStart(model = true))
        assertFalse(canStart(memory = true))
        assertFalse(canStart(nativeTts = true))
        assertFalse(canStart(playback = true))
    }

    @Test
    fun chatWaitsUntilRecordingAndRecognitionHaveBothStopped() {
        fun canStart(
            recording: Boolean = false,
            recognizing: Boolean = false,
            nativeTts: Boolean = false,
            playback: Boolean = false
        ) = AppWorkGate.canStartChat(recording, recognizing, nativeTts, playback)

        assertTrue(canStart())
        assertFalse(canStart(recording = true))
        assertFalse(canStart(recognizing = true))
        assertFalse(canStart(nativeTts = true))
        assertFalse(canStart(playback = true))
        assertFalse(canStart(recording = true, recognizing = true))
    }
}
