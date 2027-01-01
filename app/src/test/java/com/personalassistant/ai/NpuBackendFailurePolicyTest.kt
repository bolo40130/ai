package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.OutOfMemoryError
import java.lang.UnsatisfiedLinkError

/**
 * JVM-only classification of NPU backend construction/initialization failures.
 *
 * These tests verify the pure fallback policy. They do NOT load native code,
 * initialize a real NPU, or prove real inference acceleration on a ROG Phone 7;
 * those remain device verification items.
 */
class NpuBackendFailurePolicyTest {

    private fun classify(backend: String, error: Throwable) =
        NpuBackendFailurePolicy.classify(backend, error)

    @Test
    fun npuVendorNativeLibraryErrorIsRecoverableAndTagged() {
        val error = UnsatisfiedLinkError(
            "dlopen failed: library \"libQNNHtp.so\" not found"
        )
        val decision = classify(LocalBackendPolicy.NPU, error)

        assertTrue(decision.fallbackAllowed)
        assertEquals(NpuBackendFailurePolicy.NativeErrorKind.VENDOR_NPU_LIBRARY, decision.kind)
        assertEquals("vendor_npu_library", decision.code)
    }

    @Test
    fun npuVendorErrorWrappedInRuntimeExceptionIsDetectedThroughCauseChain() {
        val wrapped = RuntimeException(
            "NPU delegate initialization failed",
            UnsatisfiedLinkError("libhexagon_interface.so: cannot open shared object file")
        )
        val decision = classify(LocalBackendPolicy.NPU, wrapped)

        assertTrue(decision.fallbackAllowed)
        assertEquals(NpuBackendFailurePolicy.NativeErrorKind.VENDOR_NPU_LIBRARY, decision.kind)
    }

    @Test
    fun ambiguousNpuInitializationExceptionAlsoFallsBackToBaseline() {
        val decision = classify(
            LocalBackendPolicy.NPU,
            RuntimeException("NPU engine create returned an error")
        )

        assertTrue(decision.fallbackAllowed)
        assertEquals(NpuBackendFailurePolicy.NativeErrorKind.UNKNOWN, decision.kind)
    }

    @Test
    fun npuCoreLitertRuntimeLinkageErrorIsFatalAndNotMislabeledAsVendor() {
        val error = UnsatisfiedLinkError(
            "dlopen failed: library \"liblitertlm.so\" not found"
        )
        val decision = classify(LocalBackendPolicy.NPU, error)

        assertFalse("A broken shared LiteRT-LM core cannot be fixed by GPU/CPU fallback", decision.fallbackAllowed)
        assertEquals(NpuBackendFailurePolicy.NativeErrorKind.CORE_LITERT_RUNTIME, decision.kind)
    }

    @Test
    fun gpuLinkageErrorRemainsFatalWhileGpuExceptionMayAdvanceToCpu() {
        val linkage = classify(
            LocalBackendPolicy.GPU,
            UnsatisfiedLinkError("dlopen failed: liblitert.so not found")
        )
        assertFalse(linkage.fallbackAllowed)
        assertEquals(NpuBackendFailurePolicy.NativeErrorKind.CORE_LITERT_RUNTIME, linkage.kind)

        val ordinary = classify(LocalBackendPolicy.GPU, RuntimeException("GPU init failed"))
        assertTrue(ordinary.fallbackAllowed)
    }

    @Test
    fun outOfMemoryIsNeverFallbackRegardlessOfBackend() {
        val npuOom = classify(LocalBackendPolicy.NPU, OutOfMemoryError("no memory for NPU buffer"))
        assertFalse(npuOom.fallbackAllowed)
        assertEquals(NpuBackendFailurePolicy.NativeErrorKind.MEMORY_PRESSURE, npuOom.kind)

        val cpuOom = classify(LocalBackendPolicy.CPU, OutOfMemoryError())
        assertFalse(cpuOom.fallbackAllowed)
    }

    @Test
    fun severeJvmErrorsAreNeverTreatedAsRecoverableNpuLibraryFailures() {
        val stackOverflow = NpuBackendFailurePolicy.classify(
            LocalBackendPolicy.NPU,
            StackOverflowError("recursive native call"),
            NpuBackendFailurePolicy.LoadStage.INITIALIZE
        )
        assertFalse(stackOverflow.fallbackAllowed)
        assertEquals(
            NpuBackendFailurePolicy.NativeErrorKind.MEMORY_PRESSURE,
            stackOverflow.kind
        )
        assertEquals("StackOverflowError", stackOverflow.errorType)

        val threadDeath = NpuBackendFailurePolicy.classify(
            LocalBackendPolicy.NPU,
            ThreadDeath(),
            NpuBackendFailurePolicy.LoadStage.CONVERSATION
        )
        assertFalse(threadDeath.fallbackAllowed)
        assertEquals(
            NpuBackendFailurePolicy.NativeErrorKind.MEMORY_PRESSURE,
            threadDeath.kind
        )
    }

    @Test
    fun conversationCreationNpuFailureIsRecoverableAndReleasesCandidate() {
        val error = UnsatisfiedLinkError("libqnnhtp.so not found during createConversation")
        val decision = NpuBackendFailurePolicy.classify(
            LocalBackendPolicy.NPU,
            error,
            NpuBackendFailurePolicy.LoadStage.CONVERSATION
        )
        assertTrue(decision.fallbackAllowed)
        assertTrue(decision.allowLoadTimeFallback)
        assertEquals(
            NpuBackendFailurePolicy.NativeErrorKind.CONVERSATION_INIT,
            decision.kind
        )
        assertEquals(
            NpuBackendFailurePolicy.NativeSource.VENDOR_NPU,
            decision.nativeSource
        )
    }

    @Test
    fun firstInferenceFailureIsClassifiedSeparatelyAndNeverReplayedMidStream() {
        val decision = NpuBackendFailurePolicy.classify(
            LocalBackendPolicy.NPU,
            RuntimeException("probe inference returned error"),
            NpuBackendFailurePolicy.LoadStage.FIRST_INFERENCE
        )
        assertEquals(
            NpuBackendFailurePolicy.NativeErrorKind.FIRST_INFERENCE,
            decision.kind
        )
        // The policy flags it as a probe-stage candidate error, but the engine
        // must not auto-fallback after user-visible output has started; the
        // load-time flag is intentionally false for the streaming path.
        assertFalse(decision.allowLoadTimeFallback)
    }

    @Test
    fun coreRuntimeFailureAtConversationStageRemainsFatal() {
        val wrapped = RuntimeException(
            "LiteRT-LM conversation failed",
            UnsatisfiedLinkError("liblitertlm.so missing")
        )
        val decision = NpuBackendFailurePolicy.classify(
            LocalBackendPolicy.NPU,
            wrapped,
            NpuBackendFailurePolicy.LoadStage.CONVERSATION
        )
        assertFalse(decision.fallbackAllowed)
        assertEquals(
            NpuBackendFailurePolicy.NativeErrorKind.CORE_LITERT_RUNTIME,
            decision.kind
        )
        assertEquals(
            NpuBackendFailurePolicy.NativeSource.CORE_RUNTIME,
            decision.nativeSource
        )
        assertEquals("RuntimeException", decision.errorType)
        assertEquals("UnsatisfiedLinkError", decision.causeType)
    }

    @Test
    fun gpuConversationExceptionMayAdvanceToCpuButCpuLinkageIsFatal() {
        val gpu = NpuBackendFailurePolicy.classify(
            LocalBackendPolicy.GPU,
            RuntimeException("GPU conversation init failed"),
            NpuBackendFailurePolicy.LoadStage.CONVERSATION
        )
        assertTrue(gpu.fallbackAllowed)
        assertTrue(gpu.allowLoadTimeFallback)

        val cpuLinkage = NpuBackendFailurePolicy.classify(
            LocalBackendPolicy.CPU,
            UnsatisfiedLinkError("liblitertlm.so not found"),
            NpuBackendFailurePolicy.LoadStage.CONVERSATION
        )
        assertFalse(cpuLinkage.fallbackAllowed)
        assertEquals(
            NpuBackendFailurePolicy.NativeErrorKind.CORE_LITERT_RUNTIME,
            cpuLinkage.kind
        )
    }

    @Test
    fun activationStagesAreDistinctAndOnlyRealInferenceCanClaimAcceleration() {
        val filesOnly = NpuActivationEvidence(
            libraryFilesPresent = true,
            backendInitialized = false,
            acceleratedInferenceVerified = false
        )
        assertEquals(NpuActivationStage.LIBRARY_FILES_PRESENT, filesOnly.stage)
        assertFalse(filesOnly.canClaimInferenceAcceleration())

        val initialized = NpuActivationEvidence(
            libraryFilesPresent = true,
            backendInitialized = true,
            acceleratedInferenceVerified = false
        )
        assertEquals(NpuActivationStage.BACKEND_INITIALIZED, initialized.stage)
        assertFalse("Initialization success is not inference acceleration", initialized.canClaimInferenceAcceleration())

        val accelerated = NpuActivationEvidence(
            libraryFilesPresent = true,
            backendInitialized = true,
            acceleratedInferenceVerified = true
        )
        assertEquals(NpuActivationStage.INFERENCE_ACCELERATED, accelerated.stage)
        assertTrue(accelerated.canClaimInferenceAcceleration())

        val none = NpuActivationEvidence(false, false, false)
        assertEquals(NpuActivationStage.NOT_AVAILABLE, none.stage)
    }
}
