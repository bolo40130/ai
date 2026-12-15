package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class RuntimeResidencyPolicyTest {
    @Test
    fun chatModelLoadRequiresLiveForegroundActivity() {
        assertEquals(true, RuntimeResidencyPolicy.mayContinueChatLoad(false, true))
        assertEquals(false, RuntimeResidencyPolicy.mayContinueChatLoad(false, false))
        assertEquals(false, RuntimeResidencyPolicy.mayContinueChatLoad(true, true))
    }

    private fun snapshot(
        available: Int = 8_000,
        lowMemory: Boolean = false,
        thermal: Int = ModelPerformanceAdvisor.THERMAL_NONE,
        chatResident: Boolean = true,
        asrResident: Boolean = true,
        ttsResident: Boolean = false
    ) = ModelDeviceSnapshot(
        processPssMb = 900,
        availableMemoryMb = available,
        lowMemory = lowMemory,
        thermalStatus = thermal,
        chatResident = chatResident,
        asrResident = asrResident,
        ttsResident = ttsResident
    )

    @Test
    fun ttsPreparationRequiresLiveForegroundActivity() {
        assertEquals(true, RuntimeResidencyPolicy.mayContinueTtsPreparation(false, true))
        assertEquals(false, RuntimeResidencyPolicy.mayContinueTtsPreparation(false, false))
        assertEquals(false, RuntimeResidencyPolicy.mayContinueTtsPreparation(true, true))
    }

    @Test
    fun asrPreparationRequiresForegroundLiveUncancelledRequest() {
        assertEquals(true, RuntimeResidencyPolicy.mayContinueAsrPreparation(false, true, false))
        assertEquals(false, RuntimeResidencyPolicy.mayContinueAsrPreparation(false, false, false))
        assertEquals(false, RuntimeResidencyPolicy.mayContinueAsrPreparation(false, true, true))
        assertEquals(false, RuntimeResidencyPolicy.mayContinueAsrPreparation(true, true, false))
    }

    @Test
    fun speakerPreparationRequiresLiveForegroundActivity() {
        assertEquals(true, RuntimeResidencyPolicy.mayContinueSpeakerPreparation(false, true))
        assertEquals(false, RuntimeResidencyPolicy.mayContinueSpeakerPreparation(false, false))
        assertEquals(false, RuntimeResidencyPolicy.mayContinueSpeakerPreparation(true, true))
    }

    @Test
    fun loadingChatKeepsTtsAndWhisperWhenThreeRuntimeHeadroomIsSafe() {
        assertEquals(
            emptyList<RuntimeResidencyPolicy.Runtime>(),
            RuntimeResidencyPolicy.evictionsFor(
                RuntimeResidencyPolicy.Target.CHAT,
                snapshot(available = 1_800, thermal = ModelPerformanceAdvisor.THERMAL_LIGHT, chatResident = false, ttsResident = true)
            )
        )
    }

    @Test
    fun loadingChatReleasesTtsWhenThreeRuntimeHeadroomIsUnsafe() {
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.TTS),
            RuntimeResidencyPolicy.evictionsFor(
                RuntimeResidencyPolicy.Target.CHAT,
                snapshot(available = 1_400, chatResident = false, ttsResident = true)
            )
        )
    }

    @Test
    fun loadingAsrKeepsTtsAndChatWhenThreeRuntimeHeadroomIsSafe() {
        assertEquals(
            emptyList<RuntimeResidencyPolicy.Runtime>(),
            RuntimeResidencyPolicy.evictionsFor(
                RuntimeResidencyPolicy.Target.ASR,
                snapshot(available = 1_800, thermal = ModelPerformanceAdvisor.THERMAL_LIGHT, asrResident = false, ttsResident = true)
            )
        )
    }

    @Test
    fun loadingAsrReleasesTtsWhenThermalHeadroomIsUnsafe() {
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.TTS),
            RuntimeResidencyPolicy.evictionsFor(
                RuntimeResidencyPolicy.Target.ASR,
                snapshot(available = 2_200, thermal = ModelPerformanceAdvisor.THERMAL_MODERATE, asrResident = false, ttsResident = true)
            )
        )
    }

    @Test
    fun loadingTtsKeepsChatAndWhisperWhenPreflightPasses() {
        assertEquals(
            emptyList<RuntimeResidencyPolicy.Runtime>(),
            RuntimeResidencyPolicy.evictionsFor(
                RuntimeResidencyPolicy.Target.TTS,
                snapshot(available = 6_000, thermal = ModelPerformanceAdvisor.THERMAL_LIGHT, ttsResident = false)
            )
        )
    }

    @Test
    fun loadingTtsReleasesWhisperButPreservesChatWhenThreeRuntimePreflightFails() {
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.ASR),
            RuntimeResidencyPolicy.evictionsFor(
                RuntimeResidencyPolicy.Target.TTS,
                snapshot(available = 5_999, ttsResident = false)
            )
        )
    }

    @Test
    fun loadingTtsDoesNotEvictChatWhenWhisperIsNotResident() {
        assertEquals(
            emptyList<RuntimeResidencyPolicy.Runtime>(),
            RuntimeResidencyPolicy.evictionsFor(
                RuntimeResidencyPolicy.Target.TTS,
                snapshot(available = 2_500, asrResident = false, ttsResident = false)
            )
        )
    }

    @Test
    fun lowMemoryEvictsWhisperBeforeLoadingChat() {
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.ASR),
            RuntimeResidencyPolicy.memoryPressureEvictionsFor(
                RuntimeResidencyPolicy.Target.CHAT,
                snapshot(available = 1_900, chatResident = false, asrResident = true)
            )
        )
    }

    @Test
    fun lowMemoryEvictsChatBeforeStartingWhisper() {
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.CHAT),
            RuntimeResidencyPolicy.memoryPressureEvictionsFor(
                RuntimeResidencyPolicy.Target.ASR,
                snapshot(available = 2_100, chatResident = true, asrResident = false)
            )
        )
    }

    @Test
    fun sufficientMemoryAllowsChatAndWhisperToCoexist() {
        assertEquals(
            emptyList<RuntimeResidencyPolicy.Runtime>(),
            RuntimeResidencyPolicy.memoryPressureEvictionsFor(
                RuntimeResidencyPolicy.Target.ASR,
                snapshot(available = 4_000, chatResident = true, asrResident = false)
            )
        )
    }

    @Test
    fun memoryPressureKeepsChatAndAsrWithTtsWhenThreeRuntimeHeadroomIsSafe() {
        assertEquals(
            emptyList<RuntimeResidencyPolicy.Runtime>(),
            RuntimeResidencyPolicy.memoryPressureEvictionsFor(
                RuntimeResidencyPolicy.Target.ASR,
                snapshot(available = 1_800, thermal = ModelPerformanceAdvisor.THERMAL_LIGHT, chatResident = true, asrResident = false, ttsResident = true)
            )
        )
    }

    @Test
    fun memoryPressureReleasesPeerWhenTtsThermalStateIsUnknown() {
        assertEquals(
            listOf(RuntimeResidencyPolicy.Runtime.CHAT),
            RuntimeResidencyPolicy.memoryPressureEvictionsFor(
                RuntimeResidencyPolicy.Target.ASR,
                snapshot(available = 1_800, thermal = -1, chatResident = true, asrResident = false, ttsResident = true)
            )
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
            RuntimeResidencyPolicy.evictionsFor(
                RuntimeResidencyPolicy.Target.SPEAKER_ENCODER,
                snapshot()
            )
        )
    }
}
