package com.personalassistant.ai

/**
 * Pure JVM NPU probe gating for the local chat runtime.
 *
 * NPU/HTP/QNN remains a controlled experimental probe, not a default baseline
 * candidate. The baseline LLM order stays GPU then CPU. This policy owns only
 * preflight conditions, attempt ordering and failure classification; it does
 * not construct a LiteRT-LM `Backend.NPU`, vendor delegate or native runtime.
 *
 * The policy stays Android-free so the probe rules can be verified by plain JVM
 * unit tests. Actual device capability (`ModelInfo.supportedBackends`), vendor
 * native library availability, operator coverage and measured speed must be
 * supplied by the device orchestration layer before any NPU `Engine` load.
 */
object NpuProbePolicy {
    const val NPU = LocalBackendPolicy.NPU
    const val GPU = LocalBackendPolicy.GPU
    const val CPU = LocalBackendPolicy.CPU

    /** Minimum free memory before an NPU probe may run alongside other runtimes. */
    const val MIN_AVAILABLE_MEMORY_MB = 2_500

    /** Probe is allowed only when thermal state is unknown or no warmer than light. */
    const val MAX_PROBE_THERMAL = ModelPerformanceAdvisor.THERMAL_LIGHT

    enum class ProbeDecision {
        /** Device does not declare an NPU backend or the vendor library directory is unavailable. */
        SKIPPED_UNSUPPORTED,

        /** Memory, thermal state or resident peers make the probe unsafe on this launch. */
        SKIPPED_RESOURCE,

        /** Preflight passed; the device layer may attempt a closed NPU probe before baseline fallback. */
        READY,

        /** Linkage, OOM or another fatal native failure; do not retry another backend for that failure. */
        FAILED_FATAL,

        /** Ordinary initialization failure; continue to the GPU→CPU baseline order. */
        FAILED_RETRYABLE
    }

    data class DeviceProbeContext(
        val supportedBackends: List<String>,
        val nativeLibraryDirPresent: Boolean,
        val lowMemory: Boolean,
        val availableMemoryMb: Int,
        val thermalStatus: Int,
        val otherRuntimesResident: Boolean
    )

    data class ProbePlan(
        val decision: ProbeDecision,
        val attemptedOrder: List<String>,
        val baselineOrder: List<String>,
        val reason: String
    )

    fun baselineOrder(): List<String> = LocalBackendPolicy.candidateOrder()

    /** NPU never enters the persisted baseline candidate order. */
    fun npuIsBaselineCandidate(): Boolean = false

    fun evaluate(context: DeviceProbeContext): ProbePlan {
        if (!LocalBackendPolicy.npuProbeAllowed(context.supportedBackends, context.nativeLibraryDirPresent)) {
            return ProbePlan(
                decision = ProbeDecision.SKIPPED_UNSUPPORTED,
                attemptedOrder = baselineOrder(),
                baselineOrder = baselineOrder(),
                reason = "npu_backend_or_vendor_library_unavailable"
            )
        }

        val resourceSafe = !context.lowMemory &&
            context.availableMemoryMb >= MIN_AVAILABLE_MEMORY_MB &&
            (context.thermalStatus < 0 || context.thermalStatus <= MAX_PROBE_THERMAL)

        if (!resourceSafe) {
            return ProbePlan(
                decision = ProbeDecision.SKIPPED_RESOURCE,
                attemptedOrder = baselineOrder(),
                baselineOrder = baselineOrder(),
                reason = if (context.otherRuntimesResident) {
                    "evict_peers_or_free_memory_before_npu_probe"
                } else {
                    "memory_or_thermal_state_unsafe_for_npu_probe"
                }
            )
        }

        return ProbePlan(
            decision = ProbeDecision.READY,
            attemptedOrder = listOf(NPU) + baselineOrder(),
            baselineOrder = baselineOrder(),
            reason = "controlled_npu_probe_only_fallback_to_gpu_cpu"
        )
    }

    fun classifyFailure(error: Throwable): ProbeDecision =
        if (LocalBackendPolicy.nonRetryable(error)) ProbeDecision.FAILED_FATAL else ProbeDecision.FAILED_RETRYABLE

    /**
     * Next backend after a probe failure. A fatal LinkageError/OOM/Error stops
     * the fallback chain; a retryable ordinary exception moves to the next
     * baseline candidate. If the NPU probe fails retryably, the next candidate
     * is GPU. If GPU fails retryably, the next candidate is CPU.
     */
    fun nextAfterFailure(current: String, failure: ProbeDecision): String? {
        if (failure == ProbeDecision.FAILED_FATAL) return null
        return when (current) {
            NPU -> GPU
            GPU -> CPU
            else -> null
        }
    }
}
