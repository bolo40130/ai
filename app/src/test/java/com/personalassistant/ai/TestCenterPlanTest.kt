package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TestCenterPlanTest {
    @Test
    fun fullSystemPlanCoversEveryFrozenModuleWithoutActivationCases() {
        val modules = TestCenterPlan.fullSystemCases.map { it.module }.toSet()
        assertEquals(TestCenterModule.values().toSet(), modules)
        assertTrue(TestCenterPlan.fullSystemCases.none { it.automaticActivationCase })
        assertTrue(TestCenterPlan.fullSystemCases.any { it.id == "AI-T01" })
        assertTrue(TestCenterPlan.fullSystemCases.any { it.id == "AI-T05" })
    }

    @Test
    fun caseIdsAreUniqueAndRevisioned() {
        val all = TestCenterPlan.fullSystemCases + TestCenterPlan.activationCases
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(all.all { it.revision > 0 })
    }

    @Test
    fun individualModuleSelectionDoesNotIncludeUnrelatedCases() {
        val asr = TestCenterPlan.individualModuleCases(TestCenterModule.ASR)
        assertTrue(asr.isNotEmpty())
        assertTrue(asr.all { it.module == TestCenterModule.ASR })
        assertFalse(asr.any { it.id.startsWith("TTS-") })
    }

    @Test
    fun activationPlanIsSmallAndSeparateFromFullSystemBenchmark() {
        assertEquals(3, TestCenterPlan.activationCases.size)
        assertTrue(TestCenterPlan.activationCases.all { it.automaticActivationCase })
        assertTrue(TestCenterPlan.fullSystemCases.none { it.automaticActivationCase })
        assertTrue(TestCenterPlan.estimatedDurationMs(TestCenterPlan.activationCases) < 60_000L)
    }

    @Test
    fun skippedAndNotTestedCasesCanNeverProducePassingSummary() {
        val results = listOf(
            result("AI-T01", TestCenterModule.AI_ROUTING, TestCenterOutcome.PASSED),
            result("AI-T02", TestCenterModule.AI_ROUTING, TestCenterOutcome.SKIPPED),
            result("AI-T03", TestCenterModule.AI_ROUTING, TestCenterOutcome.NOT_TESTED)
        )
        val summary = TestCenterPlan.summarize(results)
        assertFalse(summary.isCompletePass)
        assertEquals(TestCenterOutcome.NOT_TESTED, summary.outcome)
        assertEquals(1, summary.skipped)
        assertEquals(1, summary.notTested)
    }

    @Test
    fun failedCaseDominatesPartialSuccess() {
        val summary = TestCenterPlan.summarize(
            listOf(
                result("AI-T01", TestCenterModule.AI_ROUTING, TestCenterOutcome.PASSED),
                result("AI-T02", TestCenterModule.AI_ROUTING, TestCenterOutcome.FAILED)
            )
        )
        assertEquals(TestCenterOutcome.FAILED, summary.outcome)
        assertFalse(summary.isCompletePass)
    }

    @Test
    fun physicalDeviceOnlyCaseCannotPassWithAutomatedOrEmulatorEvidence() {
        val definition = TestCenterPlan.fullSystemCases.first { it.id == "TTS-AUDIBLE-QUALITY" }
        assertEquals(
            TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK,
            TestCenterPlan.resolveOutcome(
                definition, TestCenterOutcome.PASSED, TestCenterEvidence.AUTOMATED
            )
        )
        assertEquals(
            TestCenterOutcome.PASSED,
            TestCenterPlan.resolveOutcome(
                definition, TestCenterOutcome.PASSED, TestCenterEvidence.PHYSICAL_DEVICE
            )
        )
    }

    @Test
    fun aPassWithoutEvidenceIsDowngradedToNotTested() {
        val definition = TestCenterPlan.fullSystemCases.first()
        assertEquals(
            TestCenterOutcome.NOT_TESTED,
            TestCenterPlan.resolveOutcome(
                definition, TestCenterOutcome.PASSED, TestCenterEvidence.NONE
            )
        )
    }

    private fun result(
        id: String,
        module: TestCenterModule,
        outcome: TestCenterOutcome
    ) = TestCaseResult(
        caseId = id,
        revision = 1,
        module = module,
        outcome = outcome,
        evidence = if (outcome == TestCenterOutcome.PASSED) {
            TestCenterEvidence.AUTOMATED
        } else TestCenterEvidence.NONE
    )
}
