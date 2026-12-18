package com.personalassistant.ai

import java.util.concurrent.Executor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TestCenterOrchestratorTest {
    private val directExecutor = Executor { command -> command.run() }

    @Test
    fun runnersExecuteSeriallyAndResultsAreNormalizedToThePlan() {
        val first = definition("STORAGE-PERSISTENCE")
        val second = definition("OCR-LOCAL-IMAGE")
        val collector = Collector()
        val orchestrator = TestCenterOrchestrator(directExecutor, collector)
        val executionOrder = mutableListOf<String>()
        val runners = mapOf(
            first.id to runner { definition, done ->
                executionOrder += definition.id
                done(result("WRONG-ID", TestCenterModule.ASR, TestCenterOutcome.PASSED, TestCenterEvidence.AUTOMATED))
            },
            second.id to runner { definition, done ->
                executionOrder += definition.id
                done(result(definition.id, definition.module, TestCenterOutcome.PASSED, TestCenterEvidence.AUTOMATED))
            }
        )

        assertTrue(orchestrator.start(listOf(first, second), runners))
        assertEquals(
            listOf(first.id, second.id),
            executionOrder
        )
        assertEquals(listOf(first.id, second.id), collector.results.map { it.caseId })
        assertTrue(collector.results.all { it.outcome == TestCenterOutcome.PASSED })
        assertFalse(orchestrator.isRunning())
        assertEquals(1, collector.completionCount)
    }

    @Test
    fun cloudCasesAreNotSentWithoutTheSeparateConsentFlow() {
        val cloudCases = listOf("AI-T01", "AI-T02", "AI-T03", "AI-T04").map(::definition)
        val collector = Collector()
        var invoked = false
        val runners = cloudCases.associate { it.id to runner { _, _ -> invoked = true } }

        TestCenterOrchestrator(directExecutor, collector).start(cloudCases, runners)

        assertFalse(invoked)
        assertEquals(4, collector.results.size)
        assertTrue(collector.results.all { it.outcome == TestCenterOutcome.NOT_TESTED })
        assertTrue(collector.results.all { it.reason.orEmpty().contains("单独选择") })
    }

    @Test
    fun cloudCasesRunThroughTheSharedOrchestratorOnlyAfterExplicitAuthorization() {
        val cloudCases = listOf("AI-T01", "AI-T02", "AI-T03", "AI-T04").map(::definition)
        val collector = Collector()
        val invoked = mutableListOf<String>()
        val runners = cloudCases.associate { case ->
            case.id to runner { definition, done ->
                invoked += definition.id
                done(result(definition.id, definition.module, TestCenterOutcome.PASSED, TestCenterEvidence.AUTOMATED))
            }
        }

        TestCenterOrchestrator(directExecutor, collector).start(
            cloudCases,
            runners,
            authorizedCloudCaseIds = cloudCases.map { it.id }.toSet()
        )

        assertEquals(cloudCases.map { it.id }, invoked)
        assertEquals(cloudCases.map { it.id }, collector.results.map { it.caseId })
        assertTrue(collector.results.all { it.outcome == TestCenterOutcome.PASSED })
        assertEquals(1, collector.completionCount)
    }

    @Test
    fun partialCloudAuthorizationDoesNotAuthorizeOtherProviderCases() {
        val cloudCases = listOf("AI-T01", "AI-T02", "AI-T03", "AI-T04").map(::definition)
        val collector = Collector()
        val invoked = mutableListOf<String>()
        val runners = cloudCases.associate { case ->
            case.id to runner { definition, done ->
                invoked += definition.id
                done(result(definition.id, definition.module, TestCenterOutcome.PASSED, TestCenterEvidence.AUTOMATED))
            }
        }

        TestCenterOrchestrator(directExecutor, collector).start(
            cloudCases,
            runners,
            authorizedCloudCaseIds = setOf("AI-T02")
        )

        assertEquals(listOf("AI-T02"), invoked)
        assertEquals(TestCenterOutcome.NOT_TESTED, collector.results.first().outcome)
        assertEquals(TestCenterOutcome.PASSED, collector.results[1].outcome)
        assertTrue(collector.results.drop(2).all { it.outcome == TestCenterOutcome.NOT_TESTED })
    }

    @Test
    fun physicalDeviceCasesAreHeldForHumanVerification() {
        val physical = definition("TTS-AUDIBLE-QUALITY")
        val collector = Collector()
        var invoked = false

        TestCenterOrchestrator(directExecutor, collector).start(
            listOf(physical),
            mapOf(physical.id to runner { _, _ -> invoked = true })
        )

        assertFalse(invoked)
        assertEquals(TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK, collector.results.single().outcome)
    }

    @Test
    fun microphoneLanguageCasesAreHeldForUserLedDeviceVerification() {
        val cases = listOf(definition("ASR-IT-INFERENCE"), definition("ASR-ZH-INFERENCE"))
        val collector = Collector()
        var invoked = false

        TestCenterOrchestrator(directExecutor, collector).start(
            cases,
            cases.associate { it.id to runner { _, _ -> invoked = true } }
        )

        assertFalse(invoked)
        assertEquals(2, collector.results.size)
        assertTrue(collector.results.all {
            it.outcome == TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK
        })
    }

    @Test
    fun missingRunnerRemainsNotTestedAndCannotBeReportedAsPass() {
        val case = definition("SPEAKER-TTS-USABILITY")
        val collector = Collector()

        TestCenterOrchestrator(directExecutor, collector).start(listOf(case), emptyMap())

        assertEquals(TestCenterOutcome.NOT_TESTED, collector.results.single().outcome)
        assertFalse(TestCenterPlan.summarize(collector.results).isCompletePass)
    }

    @Test
    fun passWithoutEvidenceIsDowngraded() {
        val case = definition("STORAGE-PERSISTENCE")
        val collector = Collector()

        TestCenterOrchestrator(directExecutor, collector).start(
            listOf(case),
            mapOf(case.id to runner { definition, done ->
                done(result(definition.id, definition.module, TestCenterOutcome.PASSED, TestCenterEvidence.NONE))
            })
        )

        assertEquals(TestCenterOutcome.NOT_TESTED, collector.results.single().outcome)
    }

    @Test
    fun cancellationMarksCurrentAndRemainingCasesWithoutStartingRunner() {
        val cases = listOf(definition("STORAGE-PERSISTENCE"), definition("OCR-LOCAL-IMAGE"))
        lateinit var orchestrator: TestCenterOrchestrator
        val collector = object : TestCenterOrchestrator.Listener {
            override fun onProgress(index: Int, total: Int, definition: TestCaseDefinition) {
                orchestrator.cancel()
            }
            override fun onCaseResult(index: Int, total: Int, result: TestCaseResult) {
                results += result
            }
            override fun onComplete(results: List<TestCaseResult>) {
                completionCount++
            }
            val results = mutableListOf<TestCaseResult>()
            var completionCount = 0
        }
        var invoked = false
        orchestrator = TestCenterOrchestrator(directExecutor, collector)

        orchestrator.start(cases, cases.associate { it.id to runner { _, _ -> invoked = true } })

        assertFalse(invoked)
        assertEquals(2, collector.results.size)
        assertTrue(collector.results.all { it.outcome == TestCenterOutcome.CANCELLED })
        assertEquals(1, collector.completionCount)
    }

    @Test
    fun duplicateRunnerCallbacksAreIgnored() {
        val case = definition("STORAGE-PERSISTENCE")
        val collector = Collector()
        TestCenterOrchestrator(directExecutor, collector).start(
            listOf(case),
            mapOf(case.id to runner { definition, done ->
                done(result(definition.id, definition.module, TestCenterOutcome.PASSED, TestCenterEvidence.AUTOMATED))
                done(result(definition.id, definition.module, TestCenterOutcome.FAILED, TestCenterEvidence.AUTOMATED))
            })
        )
        assertEquals(1, collector.results.size)
        assertEquals(TestCenterOutcome.PASSED, collector.results.single().outcome)
    }

    private class Collector : TestCenterOrchestrator.Listener {
        val results = mutableListOf<TestCaseResult>()
        var completionCount = 0
        override fun onProgress(index: Int, total: Int, definition: TestCaseDefinition) = Unit
        override fun onCaseResult(index: Int, total: Int, result: TestCaseResult) {
            results += result
        }
        override fun onComplete(results: List<TestCaseResult>) {
            completionCount++
        }
    }

    private fun definition(id: String): TestCaseDefinition =
        (TestCenterPlan.fullSystemCases + TestCenterPlan.activationCases).first { it.id == id }

    private fun runner(
        action: (TestCaseDefinition, (TestCaseResult) -> Unit) -> Unit
    ) = object : TestCenterOrchestrator.Runner {
        override fun run(definition: TestCaseDefinition, completion: (TestCaseResult) -> Unit) {
            action(definition, completion)
        }
    }

    private fun result(
        id: String,
        module: TestCenterModule,
        outcome: TestCenterOutcome,
        evidence: TestCenterEvidence
    ) = TestCaseResult(
        caseId = id,
        revision = 1,
        module = module,
        outcome = outcome,
        evidence = evidence
    )

    @Test
    fun runnerStartupExceptionIsRecordedAsFailureAndFollowingCaseStillRuns() {
        val first = definition("STORAGE-PERSISTENCE")
        val second = definition("OCR-LOCAL-IMAGE")
        val collector = Collector()
        val secondInvoked = mutableListOf<String>()
        val orchestrator = TestCenterOrchestrator(directExecutor, collector)
        val runners = mapOf(
            first.id to object : TestCenterOrchestrator.Runner {
                override fun run(
                    definition: TestCaseDefinition,
                    completion: (TestCaseResult) -> Unit
                ) {
                    throw IllegalStateException("runner unavailable")
                }
            },
            second.id to runner { definition, done ->
                secondInvoked += definition.id
                done(result(
                    definition.id,
                    definition.module,
                    TestCenterOutcome.PASSED,
                    TestCenterEvidence.AUTOMATED
                ))
            }
        )

        assertTrue(orchestrator.start(listOf(first, second), runners))

        assertEquals(TestCenterOutcome.FAILED, collector.results[0].outcome)
        assertEquals("runner unavailable", collector.results[0].error)
        assertEquals(listOf(second.id), secondInvoked)
        assertEquals(TestCenterOutcome.PASSED, collector.results[1].outcome)
        assertEquals(1, collector.completionCount)
    }


    @Test
    fun fatalErrorFromRunnerIsNotConvertedIntoAnOrdinaryFailedCase() {
        val case = definition("STORAGE-PERSISTENCE")
        val collector = Collector()
        val fatal = AssertionError("fatal runner error")
        val runner = object : TestCenterOrchestrator.Runner {
            override fun run(
                definition: TestCaseDefinition,
                completion: (TestCaseResult) -> Unit
            ) {
                throw fatal
            }
        }

        var propagated: AssertionError? = null
        try {
            TestCenterOrchestrator(directExecutor, collector)
                .start(listOf(case), mapOf(case.id to runner))
        } catch (failure: AssertionError) {
            propagated = failure
        }

        assertTrue(propagated === fatal)
        assertTrue(collector.results.isEmpty())
        assertEquals(0, collector.completionCount)
    }

    @Test
    fun ordinaryRunnerCancellationExceptionDoesNotPreventCancellationCompletion() {
        val case = definition("STORAGE-PERSISTENCE")
        val collector = Collector()
        lateinit var orchestrator: TestCenterOrchestrator
        val runner = object : TestCenterOrchestrator.Runner {
            override fun run(
                definition: TestCaseDefinition,
                completion: (TestCaseResult) -> Unit
            ) {
                orchestrator.cancel()
                completion(result(
                    definition.id,
                    definition.module,
                    TestCenterOutcome.PASSED,
                    TestCenterEvidence.AUTOMATED
                ))
            }

            override fun cancel() {
                throw IllegalStateException("cancel hook failed")
            }
        }
        orchestrator = TestCenterOrchestrator(directExecutor, collector)

        assertTrue(orchestrator.start(listOf(case), mapOf(case.id to runner)))

        assertEquals(1, collector.results.size)
        assertEquals(TestCenterOutcome.CANCELLED, collector.results.single().outcome)
        assertEquals(1, collector.completionCount)
        assertFalse(orchestrator.isRunning())
    }

    @Test
    fun fatalErrorFromRunnerCancellationPropagatesAfterRemainderIsFinalized() {
        val case = definition("STORAGE-PERSISTENCE")
        val collector = Collector()
        lateinit var orchestrator: TestCenterOrchestrator
        val fatal = AssertionError("fatal cancel error")
        val runner = object : TestCenterOrchestrator.Runner {
            override fun run(
                definition: TestCaseDefinition,
                completion: (TestCaseResult) -> Unit
            ) {
                orchestrator.cancel()
            }

            override fun cancel() {
                throw fatal
            }
        }
        orchestrator = TestCenterOrchestrator(directExecutor, collector)

        var propagated: AssertionError? = null
        try {
            orchestrator.start(listOf(case), mapOf(case.id to runner))
        } catch (failure: AssertionError) {
            propagated = failure
        }

        assertTrue(propagated === fatal)
        assertEquals(1, collector.results.size)
        assertEquals(TestCenterOutcome.CANCELLED, collector.results.single().outcome)
        assertEquals(1, collector.completionCount)
        assertFalse(orchestrator.isRunning())
    }

    @Test
    fun cancellationDuringRunnerInvalidatesLateCompletionAndCancelsRunner() {
        val case = definition("STORAGE-PERSISTENCE")
        val collector = Collector()
        lateinit var orchestrator: TestCenterOrchestrator
        var cancelCalls = 0
        val runner = object : TestCenterOrchestrator.Runner {
            override fun run(
                definition: TestCaseDefinition,
                completion: (TestCaseResult) -> Unit
            ) {
                orchestrator.cancel()
                completion(result(
                    definition.id,
                    definition.module,
                    TestCenterOutcome.PASSED,
                    TestCenterEvidence.AUTOMATED
                ))
            }

            override fun cancel() {
                cancelCalls++
            }
        }
        orchestrator = TestCenterOrchestrator(directExecutor, collector)

        assertTrue(orchestrator.start(listOf(case), mapOf(case.id to runner)))

        assertEquals(1, cancelCalls)
        assertEquals(1, collector.results.size)
        assertEquals(TestCenterOutcome.CANCELLED, collector.results.single().outcome)
        assertEquals(1, collector.completionCount)
    }


    @Test
    fun cancellationFollowedByRunnerStartupExceptionDoesNotAppendLateFailure() {
        val case = definition("STORAGE-PERSISTENCE")
        val collector = Collector()
        lateinit var orchestrator: TestCenterOrchestrator
        val runner = object : TestCenterOrchestrator.Runner {
            override fun run(
                definition: TestCaseDefinition,
                completion: (TestCaseResult) -> Unit
            ) {
                orchestrator.cancel()
                throw IllegalStateException("runner stopped during cancellation")
            }
        }
        orchestrator = TestCenterOrchestrator(directExecutor, collector)

        assertTrue(orchestrator.start(listOf(case), mapOf(case.id to runner)))

        assertEquals(1, collector.results.size)
        assertEquals(TestCenterOutcome.CANCELLED, collector.results.single().outcome)
        assertEquals(1, collector.completionCount)
        assertFalse(orchestrator.isRunning())
    }


}
