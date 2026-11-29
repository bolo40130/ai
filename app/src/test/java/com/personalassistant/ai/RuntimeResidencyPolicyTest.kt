package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class RuntimeResidencyPolicyTest {
    @Test
    fun loadingChatReleasesResidentTts() {
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.TTS),
            RuntimeResidencyPolicy.evictionsFor(RuntimeResidencyPolicy.Target.CHAT)
        )
    }

    @Test
    fun loadingTtsReleasesResidentChat() {
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.CHAT),
            RuntimeResidencyPolicy.evictionsFor(RuntimeResidencyPolicy.Target.TTS)
        )
    }

    @Test
    fun speakerEmbeddingExtractionReleasesBothLongLivedRuntimes() {
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.CHAT, RuntimeResidencyPolicy.Runtime.TTS, RuntimeResidencyPolicy.Runtime.ASR),
            RuntimeResidencyPolicy.evictionsFor(RuntimeResidencyPolicy.Target.SPEAKER_ENCODER)
        )
    }
}
