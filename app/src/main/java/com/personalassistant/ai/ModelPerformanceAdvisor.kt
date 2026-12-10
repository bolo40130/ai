package com.personalassistant.ai

/** Small, user-facing interpretation of live Android memory and thermal signals. */
internal data class ModelDeviceSnapshot(
    val processPssMb: Int,
    val availableMemoryMb: Int,
    val lowMemory: Boolean,
    val thermalStatus: Int,
    val chatResident: Boolean,
    val asrResident: Boolean,
    val ttsResident: Boolean
)

internal object ModelPerformanceAdvisor {
    const val THERMAL_NONE = 0
    const val THERMAL_LIGHT = 1
    const val THERMAL_MODERATE = 2
    const val THERMAL_SEVERE = 3

    fun memoryLabel(snapshot: ModelDeviceSnapshot): String = when {
        snapshot.lowMemory || snapshot.availableMemoryMb < 1_500 -> "紧张"
        snapshot.availableMemoryMb < 3_000 -> "一般"
        else -> "充足"
    }

    fun thermalLabel(status: Int): String = when {
        status < 0 -> "暂不可用"
        status == THERMAL_NONE -> "正常"
        status == THERMAL_LIGHT -> "轻微"
        status == THERMAL_MODERATE -> "偏热"
        status == THERMAL_SEVERE -> "过热"
        status >= 4 -> "危险"
        else -> "未知"
    }

    /**
     * When TTS is already resident, allow the three-runtime voice path only with
     * at least 1.5 GB free and a cool device. Without TTS, chat + Whisper use a
     * 2.5 GB headroom threshold and tolerate moderate thermal status.
     */
    fun canKeepChatAndAsrResident(snapshot: ModelDeviceSnapshot): Boolean {
        val minimumMemoryMb = if (snapshot.ttsResident) 1_500 else 2_500
        val maximumThermal = if (snapshot.ttsResident) THERMAL_LIGHT else THERMAL_MODERATE
        val thermalSafe = if (snapshot.thermalStatus < 0) {
            !snapshot.ttsResident
        } else {
            snapshot.thermalStatus <= maximumThermal
        }
        return !snapshot.lowMemory && snapshot.availableMemoryMb >= minimumMemoryMb && thermalSafe
    }

    fun canProbeAsr(snapshot: ModelDeviceSnapshot): Boolean =
        canKeepChatAndAsrResident(snapshot)

    /** Allow an attempt if TTS can run alone, or if loaded peers may be evicted first. */
    fun canAttemptTtsLoad(snapshot: ModelDeviceSnapshot): Boolean =
        !snapshot.lowMemory &&
            (snapshot.availableMemoryMb >= 2_500 || snapshot.chatResident || snapshot.asrResident) &&
            (snapshot.thermalStatus < 0 || snapshot.thermalStatus <= THERMAL_LIGHT)

    /** Required headroom after any peer runtimes have been evicted and before native load. */
    fun canStartTtsLoad(snapshot: ModelDeviceSnapshot): Boolean =
        !snapshot.lowMemory &&
            snapshot.availableMemoryMb >= 2_500 &&
            (snapshot.thermalStatus < 0 || snapshot.thermalStatus <= THERMAL_LIGHT)

    /** Preflight threshold before adding the large TTS runtime to other models. */
    fun canProbeTts(snapshot: ModelDeviceSnapshot): Boolean =
        !snapshot.lowMemory &&
            snapshot.availableMemoryMb >= 6_000 &&
            snapshot.thermalStatus in THERMAL_NONE..THERMAL_LIGHT

    /** True only when all three runtimes are actually resident and within safe headroom. */
    fun canKeepThreeRuntimesResident(snapshot: ModelDeviceSnapshot): Boolean =
        snapshot.chatResident && snapshot.asrResident && snapshot.ttsResident &&
            canKeepChatAndAsrResident(snapshot) && canKeepTtsResident(snapshot)

    /** Post-load safety check; unlike preflight this measures remaining headroom. */
    fun canKeepTtsResident(snapshot: ModelDeviceSnapshot): Boolean =
        !snapshot.lowMemory &&
            snapshot.availableMemoryMb >= 1_500 &&
            (snapshot.thermalStatus < 0 || snapshot.thermalStatus in THERMAL_NONE..THERMAL_LIGHT)

    fun recommendation(
        snapshot: ModelDeviceSnapshot,
        chatAsrProbePassed: Boolean,
        threeRuntimeProbePassed: Boolean
    ): String = when {
        snapshot.lowMemory ||
            snapshot.availableMemoryMb < 1_500 ||
            snapshot.thermalStatus >= THERMAL_SEVERE ->
            "保守模式：建议轮流加载模型，优先保证应用稳定。"
        threeRuntimeProbePassed ->
            "三模型共存测试通过：这台设备具备同时驻留的初步条件；仍需长时间使用验证。"
        chatAsrProbePassed ->
            "平衡模式：建议聊天模型和语音识别常驻，语音合成按需加载。"
        snapshot.availableMemoryMb < 3_000 ||
            snapshot.thermalStatus >= THERMAL_MODERATE ->
            "平衡模式：暂时不要同时加载多个大型模型。"
        else ->
            "尚未完成共存测试：先加载聊天模型和离线识别模型，再运行一键测试。"
    }
}
