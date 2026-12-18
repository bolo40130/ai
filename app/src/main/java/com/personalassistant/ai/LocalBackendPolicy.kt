package com.personalassistant.ai

/**
 * Pure JVM backend candidate policy for the LiteRT-LM local chat model.
 *
 * The baseline depends on `com.google.ai.edge.litertlm:litertlm-android:0.18.0`.
 * The only backend delegates referenced in the real source imports are
 * [Backend.GPU] and [Backend.CPU]; this object deliberately keeps no LiteRT-LM
 * import so ordering and failure-classification rules remain unit-testable on
 * the plain JVM. The engine maps a candidate label onto the corresponding
 * `Backend` instance at native load time.
 *
 * Failure classification is reused from [ModelLoadFailurePolicy]: an ordinary
 * initialization `Exception` may fall back to CPU; a `LinkageError`, `Error`
 * or OOM must not be retried through another backend. The partially initialized
 * candidate is closed by the engine before the next candidate is attempted.
 */
internal object LocalBackendPolicy {
    const val GPU = "GPU"
    const val CPU = "CPU"

    /** Confirmed candidate order for this device/runtime: GPU first, CPU fallback. */
    fun candidateOrder(): List<String> = listOf(GPU, CPU)

    fun label(useGpu: Boolean): String = if (useGpu) GPU else CPU

    /** Next candidate after [current]; null when the last candidate has failed. */
    fun nextCandidate(current: String): String? {
        val order = candidateOrder()
        val index = order.indexOf(current)
        return if (index < 0 || index >= order.size - 1) null else order[index + 1]
    }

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
            "No generic NPU backend API is exposed by the pinned LiteRT-LM revision; chipset NPU capability " +
                "alone does not make a runtime path available."
        ),
        UnavailableDelegate(
            "QNN",
            "Qualcomm QNN SDK integration (model conversion, ABI, runtime packaging, license) is a separate " +
                "heavy project and is not included; no QNN delegate class or dependency is referenced."
        ),
        UnavailableDelegate(
            "HTP",
            "Hexagon Tensor Processor (HTP) execution would require QNN/HTP runtime support and verified " +
                "operator coverage; neither exists on this baseline, so it stays fail-closed to GPU then CPU."
        )
    )
}
