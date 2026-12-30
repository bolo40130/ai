package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NpuProbePolicyTest {
    private fun context(
        supportedBackends: List<String> = listOf("GPU", "CPU", "NPU"),
        nativeLibraryDirPresent: Boolean = true,
        lowMemory: Boolean = false,
        availableMemoryMb: Int = 3_000,
        thermalStatus: Int = ModelPerformanceAdvisor.THERMAL_NONE,
        otherRuntimesResident: Boolean = false
    ) = NpuProbePolicy.DeviceProbeContext(
        supportedBackends = supportedBackends,
        nativeLibraryDirPresent = nativeLibraryDirPresent,
        lowMemory = lowMemory,
        availableMemoryMb = availableMemoryMb,
        thermalStatus = thermalStatus,
        otherRuntimesResident = otherRuntimesResident
    )

    @Test
    fun baselineOrderRemainsGpuThenCpuAndNpuIsNotBaselineCandidate() {
        assertEquals(listOf(LocalBackendPolicy.GPU, LocalBackendPolicy.CPU), NpuProbePolicy.baselineOrder())
        assertFalse(NpuProbePolicy.npuIsBaselineCandidate())
    }

    @Test
    fun npuProbeSkippedWhenBackendOrVendorLibraryMissing() {
        val noBackend = NpuProbePolicy.evaluate(context(supportedBackends = listOf("GPU", "CPU")))
        assertEquals(NpuProbePolicy.ProbeDecision.SKIPPED_UNSUPPORTED, noBackend.decision)
        assertEquals(NpuProbePolicy.baselineOrder(), noBackend.attemptedOrder)

        val noLib = NpuProbePolicy.evaluate(context(nativeLibraryDirPresent = false))
        assertEquals(NpuProbePolicy.ProbeDecision.SKIPPED_UNSUPPORTED, noLib.decision)
        assertEquals(NpuProbePolicy.baselineOrder(), noLib.attemptedOrder)
    }

    @Test
    fun npuProbeSkippedWhenMemoryOrThermalResourceIsUnsafe() {
        val lowMemory = NpuProbePolicy.evaluate(context(lowMemory = true))
        assertEquals(NpuProbePolicy.ProbeDecision.SKIPPED_RESOURCE, lowMemory.decision)

        val tightMemory = NpuProbePolicy.evaluate(context(availableMemoryMb = 1_500))
        assertEquals(NpuProbePolicy.ProbeDecision.SKIPPED_RESOURCE, tightMemory.decision)

        val hot = NpuProbePolicy.evaluate(context(thermalStatus = ModelPerformanceAdvisor.THERMAL_MODERATE))
        assertEquals(NpuProbePolicy.ProbeDecision.SKIPPED_RESOURCE, hot.decision)
    }

    @Test
    fun readyProbeTriesNpuFirstButKeepsGpuCpuBaselineFallback() {
        val plan = NpuProbePolicy.evaluate(context())
        assertEquals(NpuProbePolicy.ProbeDecision.READY, plan.decision)
        assertEquals(listOf(NpuProbePolicy.NPU, LocalBackendPolicy.GPU, LocalBackendPolicy.CPU), plan.attemptedOrder)
        assertEquals(NpuProbePolicy.baselineOrder(), plan.baselineOrder)
    }

    @Test
    fun fatalNativeErrorStopsFallbackChain() {
        assertEquals(NpuProbePolicy.ProbeDecision.FAILED_FATAL, NpuProbePolicy.classifyFailure(UnsatisfiedLinkError("missing vendor library")))
        assertEquals(NpuProbePolicy.ProbeDecision.FAILED_FATAL, NpuProbePolicy.classifyFailure(OutOfMemoryError("native heap exhausted")))
        assertNull(NpuProbePolicy.nextAfterFailure(NpuProbePolicy.NPU, NpuProbePolicy.ProbeDecision.FAILED_FATAL))
    }

    @Test
    fun retryableErrorMovesThroughBaselineCandidates() {
        val retryable = NpuProbePolicy.classifyFailure(IllegalStateException("NPU initialization rejected"))
        assertEquals(NpuProbePolicy.ProbeDecision.FAILED_RETRYABLE, retryable)
        assertEquals(LocalBackendPolicy.GPU, NpuProbePolicy.nextAfterFailure(NpuProbePolicy.NPU, retryable))
        assertEquals(LocalBackendPolicy.CPU, NpuProbePolicy.nextAfterFailure(LocalBackendPolicy.GPU, retryable))
        assertNull(NpuProbePolicy.nextAfterFailure(LocalBackendPolicy.CPU, retryable))
    }
}
