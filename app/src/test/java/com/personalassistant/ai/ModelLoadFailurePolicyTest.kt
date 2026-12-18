package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelLoadFailurePolicyTest {
    @Test
    fun ordinaryBackendInitializationExceptionMayFallbackToCpu() {
        assertTrue(ModelLoadFailurePolicy.shouldFallbackToCpu(IllegalStateException("GPU init failed")))
    }

    @Test
    fun nativeLinkageAndFatalErrorsMustNotFallbackToCpu() {
        assertFalse(ModelLoadFailurePolicy.shouldFallbackToCpu(UnsatisfiedLinkError("missing native library")))
        assertFalse(ModelLoadFailurePolicy.shouldFallbackToCpu(OutOfMemoryError("native heap exhausted")))
        assertFalse(ModelLoadFailurePolicy.shouldFallbackToCpu(AssertionError("runtime invariant failed")))
    }

    @Test
    fun linkageFailureMessagePreservesActionableCause() {
        assertEquals(
            "模型运行库加载失败：libLiteRtGpu.so not found",
            ModelLoadFailurePolicy.statusMessage(UnsatisfiedLinkError("libLiteRtGpu.so not found"))
        )
    }

    @Test
    fun linkageFailureMessageDoesNotExposePrivateInstallPath() {
        val message = ModelLoadFailurePolicy.statusMessage(
            UnsatisfiedLinkError("library /data/app/com.example-abc/lib/arm64/libLiteRtGpu.so not found")
        )
        assertFalse(message.contains("/data/app/"))
        assertTrue(message.contains("<app-library>"))
    }

    @Test
    fun linkageFailureWithoutMessageUsesErrorType() {
        assertEquals(
            "模型运行库加载失败：UnsatisfiedLinkError",
            ModelLoadFailurePolicy.statusMessage(UnsatisfiedLinkError())
        )
    }
}
