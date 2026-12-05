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
}
