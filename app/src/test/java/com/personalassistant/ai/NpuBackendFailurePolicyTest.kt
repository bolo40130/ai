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
