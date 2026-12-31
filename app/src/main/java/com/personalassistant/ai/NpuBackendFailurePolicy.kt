package com.personalassistant.ai

/**
 * Backend-aware classification of an Engine construction/initialization failure.
 *
 * NPU is an optional controlled probe, never part of the GPU→CPU baseline.
 * A vendor-specific NPU native-library problem (missing QNN/Hexagon/HTP runtime)
 * must not abort the baseline load: it is recorded and the next candidate is
 * attempted. A failure of the shared LiteRT-LM core runtime is not fixed by
 * switching compute backend, so it stays fatal for the whole load. GPU/CPU
 * retain the historical split: an ordinary initialization [Exception] may
 * advance to the next baseline candidate; a [LinkageError] or other [Error] is
 * fatal. [OutOfMemoryError] is always fatal because it is a memory-pressure
 * signal rather than a missing-library signal.
 *
 * This object is Android-free and only classifies throwables; it does not load
 * any native library and does not claim that NPU inference was accelerated.
 */
object NpuBackendFailurePolicy {
    enum class NativeErrorKind {
        /** NPU vendor runtime missing/incompatible (QNN, Hexagon, HTP, FastRPC…). */
        VENDOR_NPU_LIBRARY,

        /** Shared LiteRT-LM/TensorFlow native core runtime failure. */
        CORE_LITERT_RUNTIME,

        /** Process memory exhaustion; retrying another backend is not a fix. */
        MEMORY_PRESSURE,

        /** Unclassified initialization failure. */
        UNKNOWN
    }

    data class Decision(
        val fallbackAllowed: Boolean,
        val kind: NativeErrorKind,
        val code: String
    )

    private val vendorNpuMarkers = listOf(
        "qnn", "hexagon", "htp", "libnpu", "npu_", "cdsp", "fastrpc",
        "adsprpc", "snpe", "qti", "qualcomm", "dsp"
    )

    private val coreRuntimeMarkers = listOf(
        "litert", "lite_rt", "litertlm", "liblitert", "tensorflow",
        "tflite", "org.tensorflow", "libtensorflow"
    )

    /**
     * Classify one candidate's failure.
     *
     * @param backend one of [LocalBackendPolicy.NPU]/GPU/CPU.
     * @param error the throwable surfaced from backend construction or
     *  [com.google.ai.edge.litertlm.Engine.initialize].
     */
    fun classify(backend: String, error: Throwable): Decision {
        if (error is OutOfMemoryError) {
            return Decision(false, NativeErrorKind.MEMORY_PRESSURE, "npu_or_runtime_oom")
        }

        val chain = messageChain(error)
        val isCoreRuntime = coreRuntimeMarkers.any { chain.contains(it) }
        val isVendorNpu = vendorNpuMarkers.any { chain.contains(it) }

        if (isCoreRuntime && !isVendorNpu) {
            // The shared LiteRT-LM native core is broken; GPU/CPU cannot repair
            // a missing core library. Keep the historical fatal semantics.
            return Decision(false, NativeErrorKind.CORE_LITERT_RUNTIME, "core_litert_runtime")
        }

        return if (backend == LocalBackendPolicy.NPU) {
            // An optional NPU probe failure — vendor library or an ambiguous
            // initialization error — must never block the GPU→CPU baseline.
            if (isVendorNpu) {
                Decision(true, NativeErrorKind.VENDOR_NPU_LIBRARY, "vendor_npu_library")
            } else {
                Decision(true, NativeErrorKind.UNKNOWN, "npu_initialization_recoverable")
            }
        } else {
            // Baseline candidates: ordinary exceptions may try the next backend;
            // linkage/native errors are fatal because the runtime itself is broken.
            val recoverable = error is Exception
            Decision(
                recoverable,
                if (recoverable) NativeErrorKind.UNKNOWN else NativeErrorKind.CORE_LITERT_RUNTIME,
                if (recoverable) "baseline_init_retryable" else "baseline_native_fatal"
            )
        }
    }

    /** Walk the causal chain so a wrapped [LinkageError] is still detected. */
    internal fun messageChain(error: Throwable): String {
        val parts = mutableListOf<String>()
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 8) {
            parts += current.javaClass.simpleName.lowercase()
            current.message?.let { parts += it.lowercase() }
            current = current.cause
            depth++
        }
        return parts.joinToString(" ")
    }
}

/**
 * Three distinct NPU capability levels. They must not be conflated in logs,
 * reports or user-facing status:
 *
 * 1. [LIBRARY_FILES_PRESENT] — vendor libraries exist in the native dir.
 * 2. [BACKEND_INITIALIZED] — [com.google.ai.edge.litertlm.Engine] construction
 *    and `initialize()` succeeded on the device.
 * 3. [INFERENCE_ACCELERATED] — a real model inference was observed running on
 *    the NPU (requires device-side backend/telemetry evidence). JVM unit tests
 *    can never establish this level.
 */
enum class NpuActivationStage {
    NOT_AVAILABLE,
    LIBRARY_FILES_PRESENT,
    BACKEND_INITIALIZED,
    INFERENCE_ACCELERATED
}

data class NpuActivationEvidence(
    val libraryFilesPresent: Boolean,
    val backendInitialized: Boolean,
    val acceleratedInferenceVerified: Boolean
) {
    val stage: NpuActivationStage
        get() = when {
            acceleratedInferenceVerified -> NpuActivationStage.INFERENCE_ACCELERATED
            backendInitialized -> NpuActivationStage.BACKEND_INITIALIZED
            libraryFilesPresent -> NpuActivationStage.LIBRARY_FILES_PRESENT
            else -> NpuActivationStage.NOT_AVAILABLE
        }

    /**
     * Acceleration may only be claimed with real inference evidence. File
     * presence or successful initialization alone must not report NPU speedup.
     */
    fun canClaimInferenceAcceleration(): Boolean = acceleratedInferenceVerified
}
