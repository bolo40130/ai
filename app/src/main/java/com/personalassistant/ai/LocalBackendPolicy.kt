package com.personalassistant.ai

/**
 * Pure JVM backend candidate policy for the LiteRT-LM local chat model.
 *
 * The baseline depends on `com.google.ai.edge.litertlm:litertlm-android:0.18.0`.
 * The 0.18.0 `Backend` sealed hierarchy exposes CPU, GPU, NPU and GOOGLE_TENSOR
 * variants, but this repo currently instantiates only GPU and CPU; those two
 * are the active candidates in fixed GPU-to-CPU order. This object deliberately
 * keeps no LiteRT-LM import so ordering and failure-classification rules remain
 * unit-testable on the plain JVM. The engine maps a candidate label onto the
 * corresponding `Backend` instance at native load time; NPU is not wired as a
 * candidate and no NPU `Engine` is constructed here.
 *
 * Failure classification is reused from [ModelLoadFailurePolicy]: an ordinary
 * initialization `Exception` may fall back to CPU; a `LinkageError`, `Error`
 * or OOM must not be retried through another backend. The partially initialized
 * candidate is closed by the engine before the next candidate is attempted.
 */
internal object LocalBackendPolicy {
    const val GPU = "GPU"
    const val CPU = "CPU"
    const val NPU = "NPU"

    /** Confirmed baseline candidate order for this device/runtime: GPU first, CPU fallback. */
    fun candidateOrder(): List<String> = listOf(GPU, CPU)

    fun label(useGpu: Boolean): String = if (useGpu) GPU else CPU

    /** Next candidate after [current]; null when the last candidate has failed. */
    fun nextCandidate(current: String): String? {
        val order = candidateOrder()
        val index = order.indexOf(current)
        return if (index < 0 || index >= order.size - 1) null else order[index + 1]
    }

    /**
     * NPU is a controlled experimental probe only, never a baseline candidate.
     * Probing requires both a device-declared NPU backend in the supported list
     * and an available vendor native library directory; either missing condition
     * skips NPU. A failed probe closes the partial candidate and returns to the
     * GPU→CPU baseline. No QNN/HTP/NNAPI delegate is constructed here.
     */
    fun npuProbeAllowed(supportedBackends: List<String>, nativeLibraryDirPresent: Boolean): Boolean {
        if (!nativeLibraryDirPresent) return false
        return supportedBackends.any { backend ->
            backend.equals(NPU, ignoreCase = true) || backend.contains(NPU, ignoreCase = true)
        }
    }

    /** NPU does not enter the default baseline candidate order. */
    fun npuIsBaselineCandidate(): Boolean = false

    /** Reuse the existing retryable-vs-fatal split; do not introduce a second policy. */
    fun fallbackAllowed(error: Throwable): Boolean =
        ModelLoadFailurePolicy.shouldFallbackToCpu(error)

    /** Fatal runtime/linkage/native failures that must not be retried on another backend. */
    fun nonRetryable(error: Throwable): Boolean = !fallbackAllowed(error)

    /**
     * Delegates that are NOT available at this dependency revision. Recorded as a
     * documented no-go rather than constructed or forced: the 0.18.0 source
     * imports expose no NNAPI/NPU/QNN/HTP entry point, and no Qualcomm runtime
     * SDK is bundled or licensed in this repo.
     */
    data class UnavailableDelegate(val name: String, val reason: String)

    val unavailableDelegates: List<UnavailableDelegate> = listOf(
        UnavailableDelegate(
            "NNAPI",
            "No NNAPI delegate appears in the litertlm-android 0.18.0 imports used by this repo; " +
                "operator coverage for Qwen3-0.6B is unverified, so no NNAPI EngineConfig backend is constructed."
        ),
        UnavailableDelegate(
            "NPU",
            "The NPU wrapper backend exists in the 0.18.0 API (Backend.NPU with an empty default native library dir), " +
                "but it is a controlled probe only: it requires a device-declared NPU backend and an available vendor " +
                "native library directory, and Qwen3-0.6B INT8 operator coverage on the NPU is unverified on this " +
                "Snapdragon 8 Gen2 baseline. NPU stays out of the GPU→CPU baseline candidate order; a failed probe " +
                "falls back to the baseline."
        ),
        UnavailableDelegate(
            "QNN",
            "There is no direct QNN delegate object or constructor in the 0.18.0 Kotlin API; Qualcomm appears only " +
                "through the `NpuBrand.QUALCOMM` metadata label. QNN SDK model conversion, ABI, runtime packaging " +
                "and licensing are a separate heavy project and are not referenced as a dependency here."
        ),
        UnavailableDelegate(
            "HTP",
            "There is no Hexagon Tensor Processor (HTP) delegate object or constructor in the 0.18.0 Kotlin API; it " +
                "would require QNN/HTP runtime support and verified operator coverage, neither of which exists on " +
                "this baseline, so execution stays fail-closed to GPU then CPU."
        )
    )
}

/**
 * CPU thread-count comparison policy.
 *
 * The 2/4/6-thread candidates are recorded for a future baseline measurement.
 * No thread count is selected or declared faster before real-device latency
 * data exists; chat, ASR and speaker-extraction workers stay isolated so the
 * CPU threads are not shared across runtimes.
 */
internal object CpuThreadPolicy {
    val candidateThreads: List<Int> = listOf(2, 4, 6)

    /** Measured baseline thread count; null until a baseline run records it. */
    fun baselineThreads(measuredBaseline: Int?): Int? = measuredBaseline

    /** A thread comparison conclusion requires measured baseline data first. */
    fun requiresBaselineData(measuredBaseline: Int?): Boolean = measuredBaseline == null

    /**
     * Pick the lowest-latency measured candidate; returns null when baseline
     * data or measured latencies are missing, so no winner is assumed offline.
     */
    fun selectThreads(
        measuredBaseline: Int?,
        measuredLatencyByThread: Map<Int, Long>?
    ): Int? {
        if (measuredBaseline == null || measuredLatencyByThread.isNullOrEmpty()) return null
        return measuredLatencyByThread
            .minByOrNull { it.value }
            ?.key
            ?.takeIf { it in candidateThreads }
    }
}

