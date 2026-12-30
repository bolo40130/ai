package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalBackendPolicyTest {
    @Test
    fun candidateOrderIsGpuThenCpuOnly() {
        assertEquals(listOf(LocalBackendPolicy.GPU, LocalBackendPolicy.CPU), LocalBackendPolicy.candidateOrder())
        assertEquals("GPU", LocalBackendPolicy.label(true))
        assertEquals("CPU", LocalBackendPolicy.label(false))
    }

    @Test
    fun nextCandidateMovesForwardAndEndsAfterCpu() {
        assertEquals(LocalBackendPolicy.CPU, LocalBackendPolicy.nextCandidate(LocalBackendPolicy.GPU))
        assertNull(LocalBackendPolicy.nextCandidate(LocalBackendPolicy.CPU))
        assertNull(LocalBackendPolicy.nextCandidate("NNAPI"))
    }

    @Test
    fun ordinaryInitExceptionMayFallbackToCpu() {
        assertTrue(LocalBackendPolicy.fallbackAllowed(IllegalStateException("GPU init failed")))
        assertTrue(LocalBackendPolicy.fallbackAllowed(RuntimeException("allocator rejected")))
    }

    @Test
    fun linkageNativeAndFatalErrorsAreNotRetriedOnAnotherBackend() {
        assertTrue(LocalBackendPolicy.nonRetryable(UnsatisfiedLinkError("missing lite rt gpu native")))
        assertTrue(LocalBackendPolicy.nonRetryable(OutOfMemoryError("native heap exhausted")))
        assertTrue(LocalBackendPolicy.nonRetryable(AssertionError("runtime invariant")))
        assertFalse(LocalBackendPolicy.fallbackAllowed(UnsatisfiedLinkError("linker failed")))
    }

    @Test
    fun unavailableDelegatesAreDocumentedButNotConstructed() {
        val names = LocalBackendPolicy.unavailableDelegates.map { it.name }
        assertEquals(listOf("NNAPI", "NPU", "QNN", "HTP"), names)
        assertTrue(LocalBackendPolicy.unavailableDelegates.all { it.reason.isNotBlank() })
    }

    @Test
    fun npuProbeRequiresDeclaredBackendAndAvailableNativeLibraryDir() {
        assertFalse(LocalBackendPolicy.npuProbeAllowed(emptyList(), nativeLibraryDirPresent = true))
        assertFalse(LocalBackendPolicy.npuProbeAllowed(listOf("GPU", "CPU"), nativeLibraryDirPresent = false))
        assertTrue(LocalBackendPolicy.npuProbeAllowed(listOf("NPU"), nativeLibraryDirPresent = true))
        assertTrue(LocalBackendPolicy.npuProbeAllowed(listOf("QUALCOMM_NPU"), nativeLibraryDirPresent = true))
    }

    @Test
    fun npuStaysOutOfGpuCpuBaselineCandidateOrder() {
        assertFalse(LocalBackendPolicy.npuIsBaselineCandidate())
        assertEquals(listOf(LocalBackendPolicy.GPU, LocalBackendPolicy.CPU), LocalBackendPolicy.candidateOrder())
    }

    @Test
    fun cpuThreadComparisonHasNoWinnerBeforeMeasuredBaselineData() {
        assertEquals(listOf(2, 4, 6), CpuThreadPolicy.candidateThreads)
        assertTrue(CpuThreadPolicy.requiresBaselineData(measuredBaseline = null))
        assertFalse(CpuThreadPolicy.requiresBaselineData(measuredBaseline = 4))
        assertNull(CpuThreadPolicy.selectThreads(measuredBaseline = null, measuredLatencyByThread = mapOf(2 to 900L)))
        assertNull(CpuThreadPolicy.selectThreads(measuredBaseline = 4, measuredLatencyByThread = null))
        assertEquals(
            4,
            CpuThreadPolicy.selectThreads(4, mapOf(2 to 900L, 4 to 700L, 6 to 800L))
        )
    }
}
