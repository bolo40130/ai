package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnProfilePolicyTest {

    private fun snapshot(thermalStatus: Int = ModelPerformanceAdvisor.THERMAL_NONE) = ModelDeviceSnapshot(
        processPssMb = 900,
        availableMemoryMb = 3_200,
        lowMemory = false,
        thermalStatus = thermalStatus,
        chatResident = true,
        asrResident = false,
        ttsResident = false
    )

    @Test
    fun classifyResidentAndColdStartByEngineResidency() {
        assertEquals(TurnResidency.WARM_RESIDENT, TurnProfilePolicy.classify(engineResident = true, conversationReused = true))
        assertEquals(TurnResidency.COLD_START, TurnProfilePolicy.classify(engineResident = false, conversationReused = false))
    }

    @Test
    fun coldStartProfileIncludesModelLoadResidentDoesNot() {
        assertTrue(TurnProfilePolicy.includesModelLoad(TurnResidency.COLD_START))
        assertFalse(TurnProfilePolicy.includesModelLoad(TurnResidency.WARM_RESIDENT))
    }

    @Test
    fun coldAndResidentPhaseListsAreDisjointAndComplete() {
        val cold = TurnProfilePolicy.coldStartPhases().toSet()
        val resident = TurnProfilePolicy.residentPhases().toSet()
        assertTrue(cold.intersect(resident).isEmpty())
        assertTrue(cold.contains(TurnProfilePolicy.PHASE_VALIDATION))
        assertTrue(cold.contains(TurnProfilePolicy.PHASE_ENGINE_INIT))
        assertTrue(cold.contains(TurnProfilePolicy.PHASE_CONVERSATION))
        assertTrue(resident.contains(TurnProfilePolicy.PHASE_TTFT))
        assertTrue(resident.contains(TurnProfilePolicy.PHASE_DECODE))
        assertTrue(resident.contains(TurnProfilePolicy.PHASE_TEXT_TOTAL))
    }

    @Test
    fun memorySummaryPassesThroughSnapshotAndThermalLabel() {
        val summary = TurnProfilePolicy.summarizeMemory(snapshot(ModelPerformanceAdvisor.THERMAL_SEVERE))
        assertEquals(900, summary.processPssMb)
        assertEquals(3_200, summary.availableMemoryMb)
        assertFalse(summary.lowMemory)
        assertEquals("过热", summary.thermalLabel)
    }

    @Test
    fun profileCarriesBackendFallbackReasonAndPhases() {
        val phases = mapOf(TurnProfilePolicy.PHASE_TTFT to 420L, TurnProfilePolicy.PHASE_TEXT_TOTAL to 1_800L)
        val profile = TurnProfilePolicy.build(
            residency = TurnResidency.WARM_RESIDENT,
            backend = "GPU",
            fallbackReason = null,
            phases = phases,
            memory = TurnProfilePolicy.summarizeMemory(snapshot())
        )
        assertEquals(TurnResidency.WARM_RESIDENT, profile.residency)
        assertEquals("GPU", profile.backend)
        assertEquals(phases, profile.phases)
        assertNull(profile.fallbackReason)
        assertFalse(profile.includesModelLoad)
    }
}
