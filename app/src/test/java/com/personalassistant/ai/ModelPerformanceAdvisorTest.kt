package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelPerformanceAdvisorTest {
    private fun snapshot(
        available: Int = 8_000,
        lowMemory: Boolean = false,
        thermal: Int = ModelPerformanceAdvisor.THERMAL_NONE,
        ttsResident: Boolean = false
    ) = ModelDeviceSnapshot(
        processPssMb = 900,
        availableMemoryMb = available,
        lowMemory = lowMemory,
        thermalStatus = thermal,
        chatResident = true,
        asrResident = true,
        ttsResident = ttsResident
    )

    @Test fun classifiesMemoryPressureInPlainLanguage() {
        assertEquals("紧张", ModelPerformanceAdvisor.memoryLabel(snapshot(1_200)))
        assertEquals("紧张", ModelPerformanceAdvisor.memoryLabel(snapshot(8_000, lowMemory = true)))
        assertEquals("一般", ModelPerformanceAdvisor.memoryLabel(snapshot(2_500)))
        assertEquals("充足", ModelPerformanceAdvisor.memoryLabel(snapshot(8_000)))
    }

    @Test fun blocksAsrProbeWhenMemoryOrThermalHeadroomIsUnsafe() {
        assertTrue(ModelPerformanceAdvisor.canProbeAsr(snapshot(3_000)))
        assertFalse(ModelPerformanceAdvisor.canProbeAsr(snapshot(2_499)))
        assertFalse(ModelPerformanceAdvisor.canProbeAsr(snapshot(8_000, lowMemory = true)))
        assertFalse(ModelPerformanceAdvisor.canProbeAsr(snapshot(8_000, thermal = ModelPerformanceAdvisor.THERMAL_SEVERE)))
        assertTrue(ModelPerformanceAdvisor.canProbeAsr(snapshot(8_000, thermal = -1)))
    }

    @Test fun onlyAllowsTtsStressProbeWithLargeCoolMemoryHeadroom() {
        assertTrue(ModelPerformanceAdvisor.canProbeTts(snapshot(7_000)))
        assertFalse(ModelPerformanceAdvisor.canProbeTts(snapshot(5_999)))
        assertFalse(ModelPerformanceAdvisor.canProbeTts(snapshot(8_000, lowMemory = true)))
        assertFalse(ModelPerformanceAdvisor.canProbeTts(snapshot(8_000, thermal = ModelPerformanceAdvisor.THERMAL_MODERATE)))
        assertFalse(ModelPerformanceAdvisor.canProbeTts(snapshot(8_000, thermal = -1)))
    }

    @Test fun keepsChatAndAsrWithTtsOnlyWhenRemainingHeadroomIsSafe() {
        assertTrue(ModelPerformanceAdvisor.canKeepChatAndAsrResident(snapshot(1_500, thermal = ModelPerformanceAdvisor.THERMAL_LIGHT, ttsResident = true)))
        assertFalse(ModelPerformanceAdvisor.canKeepChatAndAsrResident(snapshot(1_499, thermal = ModelPerformanceAdvisor.THERMAL_LIGHT, ttsResident = true)))
        assertFalse(ModelPerformanceAdvisor.canKeepChatAndAsrResident(snapshot(2_000, thermal = ModelPerformanceAdvisor.THERMAL_MODERATE, ttsResident = true)))
        assertFalse(ModelPerformanceAdvisor.canKeepChatAndAsrResident(snapshot(2_000, thermal = -1, ttsResident = true)))
        assertFalse(ModelPerformanceAdvisor.canKeepChatAndAsrResident(snapshot(2_499, ttsResident = false)))
        assertTrue(ModelPerformanceAdvisor.canKeepChatAndAsrResident(snapshot(2_500, ttsResident = false)))
    }

    @Test fun allowsTtsAttemptWhenLoadedPeersCanBeEvictedButRequiresHeadroomBeforeLoad() {
        assertFalse(ModelPerformanceAdvisor.canAttemptTtsLoad(snapshot(1_500).copy(chatResident = false, asrResident = false)))
        assertTrue(ModelPerformanceAdvisor.canAttemptTtsLoad(snapshot(1_500).copy(chatResident = true, asrResident = true)))
        assertFalse(ModelPerformanceAdvisor.canAttemptTtsLoad(snapshot(1_500, lowMemory = true)))
        assertFalse(ModelPerformanceAdvisor.canAttemptTtsLoad(snapshot(8_000, thermal = ModelPerformanceAdvisor.THERMAL_MODERATE)))
        assertTrue(ModelPerformanceAdvisor.canStartTtsLoad(snapshot(2_500)))
        assertFalse(ModelPerformanceAdvisor.canStartTtsLoad(snapshot(2_499)))
        assertFalse(ModelPerformanceAdvisor.canStartTtsLoad(snapshot(2_500, lowMemory = true)))
    }

    @Test fun postLoadTtsSafetyRequiresRemainingMemoryAndCoolThermalState() {
        assertTrue(ModelPerformanceAdvisor.canKeepTtsResident(snapshot(1_500, thermal = ModelPerformanceAdvisor.THERMAL_LIGHT)))
        assertFalse(ModelPerformanceAdvisor.canKeepTtsResident(snapshot(1_499, thermal = ModelPerformanceAdvisor.THERMAL_LIGHT)))
        assertFalse(ModelPerformanceAdvisor.canKeepTtsResident(snapshot(8_000, thermal = ModelPerformanceAdvisor.THERMAL_MODERATE)))
        assertTrue(ModelPerformanceAdvisor.canKeepTtsResident(snapshot(1_500, thermal = -1)))
        assertFalse(ModelPerformanceAdvisor.canKeepTtsResident(snapshot(8_000, lowMemory = true)))
    }

    @Test fun threeRuntimePassRequiresAllModelsAndSafeHeadroom() {
        assertTrue(ModelPerformanceAdvisor.canKeepThreeRuntimesResident(snapshot(1_800, thermal = ModelPerformanceAdvisor.THERMAL_LIGHT, ttsResident = true)))
        assertFalse(ModelPerformanceAdvisor.canKeepThreeRuntimesResident(snapshot(1_800, thermal = ModelPerformanceAdvisor.THERMAL_LIGHT, ttsResident = false)))
        assertFalse(ModelPerformanceAdvisor.canKeepThreeRuntimesResident(snapshot(1_400, thermal = ModelPerformanceAdvisor.THERMAL_LIGHT, ttsResident = true)))
        assertFalse(ModelPerformanceAdvisor.canKeepThreeRuntimesResident(snapshot(8_000, thermal = ModelPerformanceAdvisor.THERMAL_MODERATE, ttsResident = true)))
        assertFalse(ModelPerformanceAdvisor.canKeepThreeRuntimesResident(snapshot(8_000, thermal = ModelPerformanceAdvisor.THERMAL_LIGHT, ttsResident = true).copy(asrResident = false)))
    }

    @Test fun recommendsOnlyWhatWasActuallyTested() {
        assertTrue(ModelPerformanceAdvisor.recommendation(snapshot(), true, false).contains("聊天模型和语音识别常驻"))
        assertTrue(ModelPerformanceAdvisor.recommendation(snapshot(), true, true).contains("三模型共存测试通过"))
        assertTrue(ModelPerformanceAdvisor.recommendation(snapshot(1_000), true, true).contains("轮流加载"))
    }

    @Test fun thermalLabelsAreReadable() {
        assertEquals("正常", ModelPerformanceAdvisor.thermalLabel(0))
        assertEquals("偏热", ModelPerformanceAdvisor.thermalLabel(2))
        assertEquals("过热", ModelPerformanceAdvisor.thermalLabel(3))
    }
}
