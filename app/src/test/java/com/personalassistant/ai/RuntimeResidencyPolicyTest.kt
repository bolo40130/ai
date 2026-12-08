package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class RuntimeResidencyPolicyTest {
    @Test
    fun loadingChatKeepsWhisperResidentAndReleasesTts() {
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.TTS),
            RuntimeResidencyPolicy.evictionsFor(RuntimeResidencyPolicy.Target.CHAT)
        )
    }

    @Test
    fun loadingTtsReleasesChatAndWhisper() {
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.CHAT, RuntimeResidencyPolicy.Runtime.ASR),
            RuntimeResidencyPolicy.evictionsFor(RuntimeResidencyPolicy.Target.TTS)
        )
    }

    @Test
    fun loadingAsrKeepsChatResidentAndReleasesTts() {
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.TTS),
            RuntimeResidencyPolicy.evictionsFor(RuntimeResidencyPolicy.Target.ASR)
        )
    }

    @Test
    fun speakerEmbeddingExtractionReleasesAllInferenceRuntimes() {
        assertEquals(
            listOf(
                RuntimeResidencyPolicy.Runtime.CHAT,
                RuntimeResidencyPolicy.Runtime.TTS,
                RuntimeResidencyPolicy.Runtime.ASR
            ),
            RuntimeResidencyPolicy.evictionsFor(RuntimeResidencyPolicy.Target.SPEAKER_ENCODER)
        )
    }

    @Test
    fun lowMemoryEvictsWhisperBeforeLoadingChat() {
        val snapshot = ModelDeviceSnapshot(1_800, 1_900, false, 0, false, true, false)
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.ASR),
            RuntimeResidencyPolicy.memoryPressureEvictionsFor(RuntimeResidencyPolicy.Target.CHAT, snapshot)
        )
    }

    @Test
    fun lowMemoryEvictsChatBeforeStartingWhisper() {
        val snapshot = ModelDeviceSnapshot(2_400, 2_100, false, 1, true, false, false)
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.CHAT),
            RuntimeResidencyPolicy.memoryPressureEvictionsFor(RuntimeResidencyPolicy.Target.ASR, snapshot)
        )
    }

    @Test
    fun sufficientMemoryAllowsChatAndWhisperToCoexist() {
        val snapshot = ModelDeviceSnapshot(1_600, 4_000, false, 0, true, true, false)
        assertEquals(
            emptyList<RuntimeResidencyPolicy.Runtime>(),
            RuntimeResidencyPolicy.memoryPressureEvictionsFor(RuntimeResidencyPolicy.Target.ASR, snapshot)
        )
    }
}
