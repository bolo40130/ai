package com.personalassistant.ai

/**
 * Backend-aware classification of candidate load failures.
 *
 * The candidate lifecycle has distinct stages:
 * [LoadStage.CONSTRUCT] (`Backend.NPU(...)`), [LoadStage.INITIALIZE]
 * (`Engine.initialize()`), [LoadStage.CONVERSATION] (`createConversation`) and
 * [LoadStage.FIRST_INFERENCE] (a controlled startup probe / first real request).
 *
 * NPU is an optional controlled probe, never part of the GPU→CPU baseline. A
 * vendor-specific NPU native-library problem (QNN/Hexagon/HTP/FastRPC/CDSP), or a
 * recoverable initialization/conversation failure, advances to the baseline. A
 * shared LiteRT-LM core failure is not fixed by switching compute backend.
 * GPU/CPU retain the historical split: an ordinary [Exception] may advance to
 * the next baseline candidate; a [LinkageError] or other [Error] is fatal.
 *
 * Severe JVM errors ([OutOfMemoryError], [StackOverflowError], [ThreadDeath],
 * other [VirtualMachineError]) are always fatal regardless of backend or stage:
 * retrying another native backend cannot repair them and may worsen memory
 * pressure. The classification separates the thrown type, the deepest causal
 * type and the inferred native source; it does not rely on a single string
 * match. This object is Android-free and never loads native code.
 */
object NpuBackendFailurePolicy {
    enum class NativeErrorKind {
        /** NPU vendor runtime missing/incompatible (QNN, Hexagon, HTP, FastRPC…). */
        VENDOR_NPU_LIBRARY,

        /** Shared LiteRT-LM/TensorFlow native core runtime failure. */
        CORE_LITERT_RUNTIME,

        /** Process memory exhaustion or another JVM virtual-machine failure. */
        MEMORY_PRESSURE,

        /** Conversation creation failed on a candidate backend. */
        CONVERSATION_INIT,

        /** First controlled inference/probe failed before any user-visible token. */
        FIRST_INFERENCE,

        /** Unclassified initialization failure. */
        UNKNOWN
    }

    enum class LoadStage {
        CONSTRUCT,
        INITIALIZE,
        CONVERSATION,
        FIRST_INFERENCE,
        UNKNOWN
    }

    enum class NativeSource {
        VENDOR_NPU,
        CORE_RUNTIME,
        NONE
    }

    data class Decision(
        val fallbackAllowed: Boolean,
        val kind: NativeErrorKind,
        val code: String,
        val errorType: String,
        val causeType: String?,
        val nativeSource: NativeSource,
        /**
         * True only for load-time stages where releasing the candidate and
         * trying the next backend is safe. A failure after output has started
         * ([LoadStage.FIRST_INFERENCE] mid-stream) must not silently replay a
         * partial reply on another backend; the caller surfaces a retryable
         * error instead.
         */
        val allowLoadTimeFallback: Boolean
    )

    private val vendorNpuMarkers = listOf(
        "qnn", "hexagon", "htp", "libnpu", "npu_", "cdsp", "fastrpc",
        "adsprpc", "snpe", "qti", "qualcomm", "dsp"
    )

    private val coreRuntimeMarkers = listOf(
        "litert", "lite_rt", "litertlm", "liblitert", "tensorflow",
        "tflite", "org.tensorflow", "libtensorflow"
    )

    /** Backward-compatible entry point without an explicit stage. */
    fun classify(backend: String, error: Throwable): Decision =
        classify(backend, error, LoadStage.UNKNOWN)

    fun classify(backend: String, error: Throwable, stage: LoadStage): Decision {
        val errorType = error.javaClass.simpleName
        val cause = deepestCause(error)
        val causeType = cause?.javaClass?.simpleName
        val chain = messageChain(error)

        // 1. Severe JVM/virtual-machine errors are never a backend-library issue.
        if (error is ThreadDeath || error is VirtualMachineError) {
            return Decision(
                fallbackAllowed = false,
                kind = NativeErrorKind.MEMORY_PRESSURE,
                code = "severe_jvm_error",
                errorType = errorType,
                causeType = causeType,
                nativeSource = NativeSource.NONE,
                allowLoadTimeFallback = false
            )
        }

        val isCoreRuntime = coreRuntimeMarkers.any { chain.contains(it) }
        val isVendorNpu = !isCoreRuntime && vendorNpuMarkers.any { chain.contains(it) }
        val nativeSource = when {
            isCoreRuntime -> NativeSource.CORE_RUNTIME
            isVendorNpu -> NativeSource.VENDOR_NPU
            else -> NativeSource.NONE
        }

        // 2. Shared core runtime failure is fatal on every backend.
        if (isCoreRuntime) {
            return Decision(
                fallbackAllowed = false,
                kind = NativeErrorKind.CORE_LITERT_RUNTIME,
                code = "core_litert_runtime",
                errorType = errorType,
                causeType = causeType,
                nativeSource = nativeSource,
                allowLoadTimeFallback = false
            )
        }

        val isNpu = backend == LocalBackendPolicy.NPU
        val isLoadTimeStage = stage == LoadStage.CONSTRUCT ||
            stage == LoadStage.INITIALIZE ||
            stage == LoadStage.CONVERSATION

        val stageKind = when (stage) {
            LoadStage.CONVERSATION -> NativeErrorKind.CONVERSATION_INIT
            LoadStage.FIRST_INFERENCE -> NativeErrorKind.FIRST_INFERENCE
            else -> if (isVendorNpu) NativeErrorKind.VENDOR_NPU_LIBRARY else NativeErrorKind.UNKNOWN
        }

        // 3. NPU candidate usability failures are recoverable. Conversation
        // creation and a controlled first-inference probe are both candidate
        // failures; the engine must only use this before any user-visible token
        // was streamed (after output starts it must not replay on another
        // backend). An unspecified-stage vendor native error stays recoverable
        // for backward compatibility.
        if (isNpu) {
            val recoverable = when {
                isLoadTimeStage -> true
                stage == LoadStage.FIRST_INFERENCE -> true
                stage == LoadStage.UNKNOWN -> error is Exception || isVendorNpu
                else -> false
            }
            return Decision(
                fallbackAllowed = recoverable,
                kind = stageKind,
                code = when (stage) {
                    LoadStage.CONVERSATION -> "npu_conversation_init"
                    LoadStage.FIRST_INFERENCE -> "npu_first_inference"
                    else -> if (isVendorNpu) "vendor_npu_library" else "npu_initialization_recoverable"
                },
                errorType = errorType,
                causeType = causeType,
                nativeSource = nativeSource,
                allowLoadTimeFallback = recoverable && stage != LoadStage.FIRST_INFERENCE
            )
        }

        // 4. Baseline GPU/CPU: ordinary exceptions advance at load time; a native
        // linkage/other Error is fatal. FIRST_INFERENCE fallback is only valid
        // for a pre-output controlled probe and is gated by the caller.
        val recoverableException = error is Exception
        val fallback = recoverableException &&
            (isLoadTimeStage || stage == LoadStage.UNKNOWN || stage == LoadStage.FIRST_INFERENCE)
        return Decision(
            fallbackAllowed = fallback,
            kind = stageKind,
            code = if (fallback) "baseline_init_retryable" else "baseline_native_fatal",
            errorType = errorType,
            causeType = causeType,
            nativeSource = nativeSource,
            allowLoadTimeFallback = fallback && isLoadTimeStage
        )
    }

    private fun deepestCause(error: Throwable): Throwable? {
        var current: Throwable? = error
        var depth = 0
        while (current?.cause != null && depth < 8) {
            current = current.cause
            depth++
        }
        return current?.takeIf { it !== error }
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
 * 2. [BACKEND_INITIALIZED] — Engine construction and `initialize()` succeeded.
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

    /** Acceleration may only be claimed with real inference evidence. */
    fun canClaimInferenceAcceleration(): Boolean = acceleratedInferenceVerified
}
