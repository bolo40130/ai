package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TestCenterPlanTest {

    @Test
    fun moduleSummaryIgnoresEvidenceFromOlderCaseRevisions() {
        val definition = TestCenterPlan.fullSystemCases.first { it.id == "TTS-PLAYBACK-STATE" }
        assertEquals(2, definition.revision)
        val stale = result(
            definition.id,
            definition.module,
            TestCenterOutcome.PASSED
        ).copy(revision = 1)
        val latest = TestCenterPlan.latestCompatibleResults(
            listOf(definition),
            listOf(stale),
            currentSourceSha = "source-current",
            currentBuildSha = "build-current"
        )
        assertFalse(latest.containsKey(definition.id))
    }

    @Test
    fun moduleSummaryUsesNewestEvidenceMatchingCurrentRevisionAndModule() {
        val definition = TestCenterPlan.fullSystemCases.first { it.id == "TTS-PLAYBACK-STATE" }
        val compatible = result(
            definition.id,
            definition.module,
            TestCenterOutcome.FAILED
        ).copy(revision = definition.revision)
        val newerButStale = result(
            definition.id,
            definition.module,
            TestCenterOutcome.PASSED
        ).copy(revision = definition.revision - 1)
        val wrongModule = compatible.copy(module = TestCenterModule.ASR)
        val latest = TestCenterPlan.latestCompatibleResults(
            listOf(definition),
            listOf(compatible, newerButStale, wrongModule),
            currentSourceSha = "source-current",
            currentBuildSha = "build-current"
        )
        assertEquals(TestCenterOutcome.FAILED, latest[definition.id]?.outcome)
        assertEquals(definition.revision, latest[definition.id]?.revision)
    }

    @Test
    fun moduleSummaryRejectsEvidenceFromDifferentOrMissingBuildProvenance() {
        val definition = TestCenterPlan.fullSystemCases.first { it.id == "STORAGE-PERSISTENCE" }
        val staleSource = result(
            definition.id, definition.module, TestCenterOutcome.PASSED
        ).copy(
            revision = definition.revision,
            sourceSha = "source-old",
            buildSha = "build-current"
        )
        val staleBuild = result(
            definition.id, definition.module, TestCenterOutcome.PASSED
        ).copy(
            revision = definition.revision,
            sourceSha = "source-current",
            buildSha = "build-old"
        )
        val unknownProvenance = result(
            definition.id, definition.module, TestCenterOutcome.PASSED
        ).copy(
            revision = definition.revision,
            sourceSha = null,
            buildSha = null
        )

        val latest = TestCenterPlan.latestCompatibleResults(
            listOf(definition),
            listOf(staleSource, staleBuild, unknownProvenance),
            currentSourceSha = "source-current",
            currentBuildSha = "build-current"
        )

        assertFalse("Old source evidence must not be reused", latest.containsKey(definition.id))
    }

    @Test
    fun moduleSummaryDoesNotReuseEvidenceWhenCurrentBuildIdentityIsUnknown() {
        val definition = TestCenterPlan.fullSystemCases.first { it.id == "STORAGE-PERSISTENCE" }
        val oldPass = result(
            definition.id, definition.module, TestCenterOutcome.PASSED
        ).copy(
            revision = definition.revision,
            sourceSha = null,
            buildSha = null
        )

        val latest = TestCenterPlan.latestCompatibleResults(
            listOf(definition),
            listOf(oldPass),
            currentSourceSha = null,
            currentBuildSha = null
        )

        assertTrue(latest.isEmpty())
    }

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
    fun backupRecoveryIsExplicitlyHeldForUserLedAcceptance() {
        val definition = TestCenterPlan.fullSystemCases.first {
            it.id == "STORAGE-BACKUP-RECOVERY"
        }
        assertTrue(definition.physicalDeviceOnly)
        assertTrue(definition.title.contains("用户手动确认"))
        assertEquals(
            TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK,
            TestCenterPlan.resolveOutcome(
                definition,
                TestCenterOutcome.PASSED,
                TestCenterEvidence.AUTOMATED
            )
        )
    }

    @Test
    fun activationPlanIsSmallAndSeparateFromFullSystemBenchmark() {
        assertEquals(3, TestCenterPlan.activationCases.size)
        assertTrue(TestCenterPlan.activationCases.all { it.automaticActivationCase })
        assertTrue(TestCenterPlan.fullSystemCases.none { it.automaticActivationCase })
        assertTrue(TestCenterPlan.estimatedDurationMs(TestCenterPlan.activationCases) < 60_000L)
    }

    @Test
    fun speakerTtsUsabilityRequiresEveryExistingProfileAndReadyNativeRuntime() {
        assertEquals(
            TestCenterOutcome.NOT_TESTED,
            TestCenterPlan.resolveSpeakerTtsUsabilityOutcome(0, 0, nativeRuntimeReady = true)
        )
        assertEquals(
            TestCenterOutcome.NOT_TESTED,
            TestCenterPlan.resolveSpeakerTtsUsabilityOutcome(1, 1, nativeRuntimeReady = false)
        )
        assertEquals(
            TestCenterOutcome.PASSED,
            TestCenterPlan.resolveSpeakerTtsUsabilityOutcome(2, 2, nativeRuntimeReady = true)
        )
        assertEquals(
            TestCenterOutcome.FAILED,
            TestCenterPlan.resolveSpeakerTtsUsabilityOutcome(2, 1, nativeRuntimeReady = true)
        )
        assertEquals(
            TestCenterOutcome.FAILED,
            TestCenterPlan.resolveSpeakerTtsUsabilityOutcome(1, 0, nativeRuntimeReady = false)
        )
    }

    @Test
    fun speakerProfileReadbackRequiresEveryExistingLanguageProfileToPass() {
        assertEquals(TestCenterOutcome.NOT_TESTED, TestCenterPlan.resolveProfileReadbackOutcome(0, 0))
        assertEquals(TestCenterOutcome.PASSED, TestCenterPlan.resolveProfileReadbackOutcome(1, 1))
        assertEquals(TestCenterOutcome.PASSED, TestCenterPlan.resolveProfileReadbackOutcome(2, 2))
        assertEquals(TestCenterOutcome.FAILED, TestCenterPlan.resolveProfileReadbackOutcome(2, 1))
        assertEquals(TestCenterOutcome.FAILED, TestCenterPlan.resolveProfileReadbackOutcome(2, 0))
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
    ).copy(sourceSha = "source-current", buildSha = "build-current")

    @Test
    fun testResultsDefaultToExactBuildProvenanceWhenAvailable() {
        val result = TestCaseResult(
            caseId = "AI-T05",
            revision = 1,
            module = TestCenterModule.AI_ROUTING,
            outcome = TestCenterOutcome.NOT_TESTED
        )
        assertEquals(
            BuildConfig.SOURCE_SHA.takeIf { it.isNotBlank() && it != "local-unknown" },
            result.sourceSha
        )
        assertEquals(
            BuildConfig.BUILD_SHA.takeIf { it.isNotBlank() && it != "local-unknown" },
            result.buildSha
        )
    }

    @Test
    fun evidenceLedgerRoundTripsAllEvidenceMetadata() {
        val expected = TestCaseResult(
            caseId = "ASR-IT-INFERENCE",
            revision = 1,
            module = TestCenterModule.ASR,
            outcome = TestCenterOutcome.PASSED,
            startedAtEpochMs = 1_800_000_000_000L,
            durationMs = 842L,
            reason = "Synthetic Italian probe completed",
            evidence = TestCenterEvidence.AUTOMATED,
            appVersion = "1.1.2",
            sourceSha = "abc123",
            buildSha = "def456",
            deviceModel = "ROG Phone 7",
            androidVersion = "15",
            modelArtifact = "whisper-it",
            backend = "offline-whisper"
        )
        val decoded = TestCenterResultLedger.decode(TestCenterResultLedger.encode(listOf(expected)))
        assertEquals(listOf(expected), decoded)
    }

    @Test
    fun evidenceLedgerKeepsNewestEntriesWithinBoundedCapacity() {
        val first = result("AI-T01", TestCenterModule.AI_ROUTING, TestCenterOutcome.NOT_TESTED)
        val second = result("AI-T02", TestCenterModule.AI_ROUTING, TestCenterOutcome.SKIPPED)
        val third = result("AI-T03", TestCenterModule.AI_ROUTING, TestCenterOutcome.FAILED)
        val encoded = TestCenterResultLedger.append(
            TestCenterResultLedger.encode(listOf(first, second)),
            listOf(third),
            maxEntries = 2
        )
        assertEquals(listOf(second, third), TestCenterResultLedger.decode(encoded))
    }

    @Test
    fun evidenceLedgerTreatsCorruptOrUnknownSchemaAsEmptyWithoutCrashing() {
        assertTrue(TestCenterResultLedger.decode("not-json").isEmpty())
        val unknownSchema = """[{"schema":99,"case_id":"AI-T01"}]"""
        assertTrue(TestCenterResultLedger.decode(unknownSchema).isEmpty())
    }

    @Test
    fun asrRuntimeLoadCaseIsSeparateFromLanguageAccuracyCases() {
        val asrCases = TestCenterPlan.individualModuleCases(TestCenterModule.ASR)
        assertTrue(asrCases.any { it.id == "ASR-MODEL-LOAD" })
        assertTrue(asrCases.any { it.id == "ASR-IT-INFERENCE" })
        assertTrue(asrCases.any { it.id == "ASR-ZH-INFERENCE" })
        assertTrue(asrCases.first { it.id == "ASR-IT-INFERENCE" }.physicalDeviceOnly)
        assertTrue(asrCases.first { it.id == "ASR-ZH-INFERENCE" }.physicalDeviceOnly)
        assertFalse(asrCases.first { it.id == "ASR-MODEL-LOAD" }.physicalDeviceOnly)
        assertTrue(asrCases.first { it.id == "ASR-MODEL-LOAD" }.title.contains("加载"))
        assertEquals(4, asrCases.size)
    }

}
