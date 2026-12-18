package com.personalassistant.ai

import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Serial coordinator for the frozen Test Center plan.
 *
 * It never fabricates a passing result: cases without an attached runner remain
 * NOT_TESTED, cloud cases require a separate explicit-consent flow, and cases
 * requiring human/device interaction are held for that check.
 */
internal class TestCenterOrchestrator(
    private val executor: Executor,
    private val listener: Listener
) {
    interface Runner {
        fun run(definition: TestCaseDefinition, completion: (TestCaseResult) -> Unit)
        fun cancel() = Unit
    }

    interface Listener {
        fun onProgress(index: Int, total: Int, definition: TestCaseDefinition)
        fun onCaseResult(index: Int, total: Int, result: TestCaseResult)
        fun onComplete(results: List<TestCaseResult>)
    }

    private val lock = Any()
    private var definitions: List<TestCaseDefinition> = emptyList()
    private var runners: Map<String, Runner> = emptyMap()
    private var authorizedCloudCases: Set<String> = emptySet()
    private val results = mutableListOf<TestCaseResult>()
    private var index = 0
    private var activeRunner: Runner? = null
    private var activeCompletion: AtomicBoolean? = null
    private var generation = 0L
    @Volatile private var running = false
    @Volatile private var cancellationRequested = false

    fun start(
        cases: List<TestCaseDefinition>,
        runnersByCaseId: Map<String, Runner>,
        authorizedCloudCaseIds: Set<String> = emptySet()
    ): Boolean {
        synchronized(lock) {
            if (running || cases.isEmpty()) return false
            definitions = cases.toList()
            runners = runnersByCaseId.toMap()
            authorizedCloudCases = authorizedCloudCaseIds.intersect(CLOUD_CONSENT_CASE_IDS)
            results.clear()
            index = 0
            activeRunner = null
            activeCompletion = null
            cancellationRequested = false
            running = true
            generation += 1L
        }
        executor.execute { advance() }
        return true
    }

    fun cancel(): Boolean {
        val runner: Runner?
        synchronized(lock) {
            if (!running || cancellationRequested) return false
            cancellationRequested = true
            generation += 1L
            runner = activeRunner
            activeRunner = null
            activeCompletion = null
        }
        try {
            runner?.cancel()
        } catch (_: Exception) {
            // Ordinary cancellation errors must not prevent the remaining cases from settling.
        } finally {
            // Also schedule completion if a fatal Error propagates from the runner's cancel hook.
            executor.execute { finishCancelledRemainder() }
        }
        return true
    }

    fun isRunning(): Boolean = running

    private fun advance() {
        if (!running) return
        if (cancellationRequested) {
            finishCancelledRemainder()
            return
        }
        val definition = synchronized(lock) {
            if (index >= definitions.size) null else definitions[index]
        }
        if (definition == null) {
            completeRun()
            return
        }
        val currentIndex = index
        listener.onProgress(currentIndex + 1, definitions.size, definition)
        if (cancellationRequested) {
            finishCancelledRemainder()
            return
        }

        when {
            isCloudConsentCase(definition.id) && definition.id !in authorizedCloudCases -> emitImmediate(
                definition,
                TestCenterOutcome.NOT_TESTED,
                "云端用例需要单独选择服务商并二次确认；统一测试流程不会自动发送网络请求。"
            )
            definition.physicalDeviceOnly -> emitImmediate(
                definition,
                TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK,
                if (definition.id == "STORAGE-BACKUP-RECOVERY") {
                    "需要用户手动选择备份文件并核对恢复前后数据；统一流程不会自动覆盖真实学习数据。"
                } else {
                    "该用例需要真机现场操作或人工听测；统一测试流程未自动触发硬件或麦克风。"
                }
            )
            else -> {
                val runner = runners[definition.id]
                if (runner == null) {
                    emitImmediate(
                        definition,
                        TestCenterOutcome.NOT_TESTED,
                        "当前版本尚未为该用例接入统一调度执行器；未用其他模块结果代替。"
                    )
                } else {
                    executeRunner(definition, runner, currentIndex)
                }
            }
        }
    }

    private fun executeRunner(
        definition: TestCaseDefinition,
        runner: Runner,
        caseIndex: Int
    ) {
        val token: Long
        val once = AtomicBoolean(false)
        synchronized(lock) {
            token = generation
            activeRunner = runner
            activeCompletion = once
        }
        try {
            runner.run(definition) { result ->
                if (!once.compareAndSet(false, true)) return@run
                executor.execute {
                    val stillCurrent = synchronized(lock) {
                        running && !cancellationRequested &&
                            generation == token && index == caseIndex
                    }
                    if (!stillCurrent) return@execute
                    synchronized(lock) {
                        activeRunner = null
                        activeCompletion = null
                    }
                    val normalized = normalizeResult(definition, result)
                    index = caseIndex + 1
                    record(normalized)
                    advance()
                }
            }
        } catch (failure: Exception) {
            if (once.compareAndSet(false, true)) {
                // A runner can request cancellation and then throw while unwinding.
                // Only record startup failure if this runner still owns the active
                // generation; otherwise cancellation has already accounted for it.
                val shouldRecordFailure = synchronized(lock) {
                    val isCurrent = running && !cancellationRequested &&
                        generation == token && index == caseIndex
                    if (isCurrent) {
                        activeRunner = null
                        activeCompletion = null
                        index = caseIndex + 1
                    }
                    isCurrent
                }
                if (shouldRecordFailure) {
                    record(
                        TestCaseResult(
                            caseId = definition.id,
                            revision = definition.revision,
                            module = definition.module,
                            outcome = TestCenterOutcome.FAILED,
                            reason = "执行器启动失败。",
                            error = failure.message ?: failure.javaClass.simpleName,
                            evidence = TestCenterEvidence.NONE
                        )
                    )
                    advance()
                }
            }
        }
    }

    private fun emitImmediate(
        definition: TestCaseDefinition,
        outcome: TestCenterOutcome,
        reason: String
    ) {
        index += 1
        record(
            TestCaseResult(
                caseId = definition.id,
                revision = definition.revision,
                module = definition.module,
                outcome = outcome,
                reason = reason,
                evidence = TestCenterEvidence.NONE
            )
        )
        advance()
    }

    private fun normalizeResult(
        definition: TestCaseDefinition,
        result: TestCaseResult
    ): TestCaseResult {
        val resolved = TestCenterPlan.resolveOutcome(
            definition, result.outcome, result.evidence
        )
        return result.copy(
            caseId = definition.id,
            revision = definition.revision,
            module = definition.module,
            outcome = resolved
        )
    }

    private fun record(result: TestCaseResult) {
        val position = synchronized(lock) {
            results += result
            results.size
        }
        listener.onCaseResult(position, definitions.size, result)
    }

    private fun finishCancelledRemainder() {
        if (!running) return
        while (index < definitions.size) {
            val definition = definitions[index]
            record(
                TestCaseResult(
                    caseId = definition.id,
                    revision = definition.revision,
                    module = definition.module,
                    outcome = TestCenterOutcome.CANCELLED,
                    reason = "用户取消了统一测试流程；该用例未继续执行。",
                    evidence = TestCenterEvidence.NONE
                )
            )
            index += 1
        }
        completeRun()
    }

    private fun completeRun() {
        val snapshot = synchronized(lock) {
            if (!running) return
            running = false
            activeRunner = null
            activeCompletion = null
            results.toList()
        }
        listener.onComplete(snapshot)
    }

    private fun isCloudConsentCase(caseId: String): Boolean =
        caseId in CLOUD_CONSENT_CASE_IDS

    private companion object {
        val CLOUD_CONSENT_CASE_IDS = setOf("AI-T01", "AI-T02", "AI-T03", "AI-T04")
    }
}
