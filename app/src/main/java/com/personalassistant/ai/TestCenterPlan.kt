package com.personalassistant.ai

/**
 * Versioned, side-effect-free registry for the 1.1.2 unified test center.
 *
 * This registry describes what a suite must execute; it does not pretend that a
 * declared case has run. Runtime executors must attach real evidence before a
 * case can become Passed.
 */
internal enum class TestCenterModule(val label: String) {
    AI_ROUTING("AI 与服务商"),
    LOCAL_MODEL("本地模型"),
    ASR("语音识别 ASR"),
    TTS("语音合成 TTS"),
    SPEAKER("声音档案"),
    OCR("图片与 OCR"),
    STORAGE("数据与存储"),
    STABILITY("稳定性与生命周期")
}

internal enum class TestCenterMode {
    FULL_SYSTEM,
    INDIVIDUAL_MODULE,
    MODEL_ACTIVATION
}

internal enum class TestCenterOutcome {
    PASSED,
    FAILED,
    NOT_TESTED,
    SKIPPED,
    NEEDS_PHYSICAL_DEVICE_CHECK,
    CANCELLED
}

internal enum class TestCenterEvidence {
    AUTOMATED,
    EMULATOR,
    PHYSICAL_DEVICE,
    NONE
}

internal data class TestCaseDefinition(
    val id: String,
    val revision: Int,
    val module: TestCenterModule,
    val title: String,
    val expectedDurationMs: Long,
    val physicalDeviceOnly: Boolean = false,
    val automaticActivationCase: Boolean = false
)

internal data class TestCaseResult(
    val caseId: String,
    val revision: Int,
    val module: TestCenterModule,
    val outcome: TestCenterOutcome,
    val startedAtEpochMs: Long? = null,
    val durationMs: Long? = null,
    val reason: String? = null,
    val error: String? = null,
    val evidence: TestCenterEvidence = TestCenterEvidence.NONE,
    val appVersion: String? = null,
    val sourceSha: String? = BuildConfig.SOURCE_SHA.takeIf { it.isNotBlank() && it != "local-unknown" },
    val buildSha: String? = BuildConfig.BUILD_SHA.takeIf { it.isNotBlank() && it != "local-unknown" },
    val deviceModel: String? = null,
    val androidVersion: String? = null,
    val modelArtifact: String? = null,
    val backend: String? = null
)

internal data class TestCenterSummary(
    val outcome: TestCenterOutcome,
    val passed: Int,
    val failed: Int,
    val notTested: Int,
    val skipped: Int,
    val needsPhysicalDevice: Int,
    val cancelled: Int,
    val total: Int
) {
    val isCompletePass: Boolean
        get() = total > 0 && outcome == TestCenterOutcome.PASSED && passed == total
}

internal object TestCenterPlan {
    const val PLAN_ID = "AI-ITALIAN-1.1.2"
    const val PLAN_REVISION = 1

    private fun case(
        id: String,
        module: TestCenterModule,
        title: String,
        durationMs: Long,
        physicalDeviceOnly: Boolean = false,
        automaticActivationCase: Boolean = false,
        revision: Int = 1
    ) = TestCaseDefinition(
        id = id,
        revision = revision,
        module = module,
        title = title,
        expectedDurationMs = durationMs,
        physicalDeviceOnly = physicalDeviceOnly,
        automaticActivationCase = automaticActivationCase
    )

    private val registry = listOf(
        case("AI-T01", TestCenterModule.AI_ROUTING, "固定用例：翻译", 12_000L),
        case("AI-T02", TestCenterModule.AI_ROUTING, "固定用例：语法解释", 15_000L),
        case("AI-T03", TestCenterModule.AI_ROUTING, "固定用例：纠错", 15_000L),
        case("AI-T04", TestCenterModule.AI_ROUTING, "固定用例：上下文保持", 20_000L),
        case("AI-T05", TestCenterModule.AI_ROUTING, "固定用例：离线回答", 20_000L),
        case("LOCAL-MODEL-LOAD", TestCenterModule.LOCAL_MODEL, "本地模型加载与身份确认", 30_000L),
        case("LOCAL-MODEL-INFERENCE", TestCenterModule.LOCAL_MODEL, "本地模型最小真实推理", 15_000L),
        case("ASR-MODEL-LOAD", TestCenterModule.ASR, "离线识别模型加载与释放", 25_000L),
        case("ASR-IT-INFERENCE", TestCenterModule.ASR, "意大利语真实识别推理（需现场朗读）", 20_000L, physicalDeviceOnly = true),
        case("ASR-ZH-INFERENCE", TestCenterModule.ASR, "中文真实识别推理（需现场朗读）", 20_000L, physicalDeviceOnly = true),
        case("ASR-DEVICE-RECORDING", TestCenterModule.ASR, "真实麦克风录音与识别", 30_000L, physicalDeviceOnly = true),
        case("TTS-NATIVE-PCM", TestCenterModule.TTS, "原生 TTS PCM 生成与有效性", 20_000L),
        case("TTS-PLAYBACK-STATE", TestCenterModule.TTS, "所有已配置语言的 AudioTrack 播放状态", 30_000L, physicalDeviceOnly = true, revision = 2),
        case("TTS-AUDIBLE-QUALITY", TestCenterModule.TTS, "语音自然度与可懂度听测", 60_000L, physicalDeviceOnly = true),
        case("SPEAKER-IMPORT-READBACK", TestCenterModule.SPEAKER, "声音档案加密保存与回读", 45_000L),
        case("SPEAKER-TTS-USABILITY", TestCenterModule.SPEAKER, "档案绑定与 TTS 可用性", 30_000L),
        case("OCR-LOCAL-IMAGE", TestCenterModule.OCR, "本地代表性图片 OCR", 20_000L),
        case("STORAGE-PERSISTENCE", TestCenterModule.STORAGE, "本地数据持久化", 10_000L),
        case("STORAGE-BACKUP-RECOVERY", TestCenterModule.STORAGE, "备份与恢复安全检查（需用户手动确认）", 30_000L, physicalDeviceOnly = true),
        case("STABILITY-CANCELLATION", TestCenterModule.STABILITY, "任务取消与资源释放", 15_000L),
        case("STABILITY-RESTORE", TestCenterModule.STABILITY, "进程恢复与任务连续性", 30_000L, physicalDeviceOnly = true),
        case("MODEL-ACTIVATION-IDENTITY", TestCenterModule.LOCAL_MODEL, "模型文件身份与完整性", 3_000L, automaticActivationCase = true),
        case("MODEL-ACTIVATION-LOAD", TestCenterModule.LOCAL_MODEL, "模型运行时加载", 15_000L, automaticActivationCase = true),
        case("MODEL-ACTIVATION-INFERENCE", TestCenterModule.LOCAL_MODEL, "最小真实推理与输出检查", 8_000L, automaticActivationCase = true)
    )

    val fullSystemCases: List<TestCaseDefinition> = registry
        .filterNot { it.automaticActivationCase }
        .toList()

    val activationCases: List<TestCaseDefinition> = registry
        .filter { it.automaticActivationCase }
        .toList()

    fun individualModuleCases(module: TestCenterModule): List<TestCaseDefinition> =
        fullSystemCases.filter { it.module == module }


    /**
     * A stored result is reusable only for the exact registered case revision and
     * module. Older evidence remains in history, but must not satisfy a newer case.
     */
    fun latestCompatibleResults(
        definitions: List<TestCaseDefinition>,
        results: List<TestCaseResult>,
        currentSourceSha: String? = BuildConfig.SOURCE_SHA
            .takeIf { it.isNotBlank() && it != "local-unknown" },
        currentBuildSha: String? = BuildConfig.BUILD_SHA
            .takeIf { it.isNotBlank() && it != "local-unknown" }
    ): Map<String, TestCaseResult> {
        // Missing provenance is not proof of compatibility. Keep historical
        // records in the ledger, but never let an unknown/older build satisfy
        // the current module status.
        val sourceSha = currentSourceSha?.takeIf { it.isNotBlank() } ?: return emptyMap()
        val buildSha = currentBuildSha?.takeIf { it.isNotBlank() } ?: return emptyMap()
        return definitions.mapNotNull { definition ->
            results.lastOrNull {
                it.caseId == definition.id &&
                    it.revision == definition.revision &&
                    it.module == definition.module &&
                    it.sourceSha == sourceSha &&
                    it.buildSha == buildSha
            }?.let { definition.id to it }
        }.toMap()
    }

    fun estimatedDurationMs(cases: List<TestCaseDefinition>): Long =
        cases.sumOf { it.expectedDurationMs }

    /**
     * Every existing language profile must pass read-back; one valid profile
     * must not hide a corrupt or mismatched profile in the other language.
     */
    fun resolveSpeakerTtsUsabilityOutcome(
        profileCount: Int,
        usableProfileCount: Int,
        nativeRuntimeReady: Boolean
    ): TestCenterOutcome {
        require(profileCount >= 0) { "profileCount must not be negative" }
        require(usableProfileCount in 0..profileCount) {
            "usableProfileCount must be within profileCount"
        }
        return when {
            profileCount == 0 -> TestCenterOutcome.NOT_TESTED
            usableProfileCount != profileCount -> TestCenterOutcome.FAILED
            !nativeRuntimeReady -> TestCenterOutcome.NOT_TESTED
            else -> TestCenterOutcome.PASSED
        }
    }

    fun resolveProfileReadbackOutcome(candidateCount: Int, verifiedCount: Int): TestCenterOutcome {
        require(candidateCount >= 0) { "candidateCount must not be negative" }
        require(verifiedCount in 0..candidateCount) { "verifiedCount must be within candidateCount" }
        return when {
            candidateCount == 0 -> TestCenterOutcome.NOT_TESTED
            verifiedCount == candidateCount -> TestCenterOutcome.PASSED
            else -> TestCenterOutcome.FAILED
        }
    }

    fun summarize(results: List<TestCaseResult>): TestCenterSummary {
        val passed = results.count { it.outcome == TestCenterOutcome.PASSED }
        val failed = results.count { it.outcome == TestCenterOutcome.FAILED }
        val notTested = results.count { it.outcome == TestCenterOutcome.NOT_TESTED }
        val skipped = results.count { it.outcome == TestCenterOutcome.SKIPPED }
        val needsDevice = results.count {
            it.outcome == TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK
        }
        val cancelled = results.count { it.outcome == TestCenterOutcome.CANCELLED }
        val outcome = when {
            results.isEmpty() -> TestCenterOutcome.NOT_TESTED
            failed > 0 -> TestCenterOutcome.FAILED
            cancelled > 0 -> TestCenterOutcome.CANCELLED
            needsDevice > 0 -> TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK
            passed == results.size -> TestCenterOutcome.PASSED
            skipped == results.size -> TestCenterOutcome.SKIPPED
            else -> TestCenterOutcome.NOT_TESTED
        }
        return TestCenterSummary(
            outcome = outcome,
            passed = passed,
            failed = failed,
            notTested = notTested,
            skipped = skipped,
            needsPhysicalDevice = needsDevice,
            cancelled = cancelled,
            total = results.size
        )
    }

    /** A physical-device-only case can never be upgraded by emulator evidence. */
    fun resolveOutcome(
        definition: TestCaseDefinition,
        requestedOutcome: TestCenterOutcome,
        evidence: TestCenterEvidence
    ): TestCenterOutcome {
        if (definition.physicalDeviceOnly &&
            requestedOutcome == TestCenterOutcome.PASSED &&
            evidence != TestCenterEvidence.PHYSICAL_DEVICE
        ) {
            return TestCenterOutcome.NEEDS_PHYSICAL_DEVICE_CHECK
        }
        if (requestedOutcome == TestCenterOutcome.PASSED && evidence == TestCenterEvidence.NONE) {
            return TestCenterOutcome.NOT_TESTED
        }
        return requestedOutcome
    }
}
