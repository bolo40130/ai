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
}
