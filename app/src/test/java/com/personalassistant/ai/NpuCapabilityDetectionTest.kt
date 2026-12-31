package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for the production NPU preflight detector. These verify the
 * gating/decision logic only; they do NOT prove that NPU actually initializes or
 * runs on a ROG Phone 7. Real-device activation and operator coverage remain
 * manual verification items.
 */
class NpuCapabilityDetectionTest {

    @Test
    fun noRuntimeSignalSkipsNpuEvenOnQualcommSoc() {
        val result = NpuCapabilityDetection.detect(
            nativeLibraryEntries = listOf("liblitertlm.so", "libc++_shared.so"),
            hardware = "qcom",
            socModel = "SM8550",
            declaredBackends = emptyList(),
            nativeLibraryDirExists = true
        )

        assertTrue(result.socMatched)
        assertTrue(result.supportedBackends.isEmpty())
        assertTrue(result.vendorLibraries.isEmpty())
        assertEquals("qualcomm_soc_detected_but_no_accessible_npu_runtime", result.reason)
    }

    @Test
    fun scansQnnAndHexagonLibrariesAsConcreteRuntimeSignal() {
        val result = NpuCapabilityDetection.detect(
            nativeLibraryEntries = listOf(
                "libQnnHtp.so",
                "libQnnSystem.so",
                "libQnnHtpV68Stub.so",
                "libhexagon_nn_skel.so",
                "liblitertlm.so"
            ),
            hardware = "pineapple",
            socModel = "SM8550",
            declaredBackends = emptyList(),
            nativeLibraryDirExists = true
        )

        assertEquals(listOf(NpuCapabilityDetection.NPU), result.supportedBackends)
        assertEquals(4, result.vendorLibraries.size)
        assertTrue(result.reason.startsWith("accessible_vendor_npu_libraries"))
    }

    @Test
    fun ignoresNonSharedLibraryFilesAndCaseInsensitiveMarkers() {
        val result = NpuCapabilityDetection.detect(
            nativeLibraryEntries = listOf("QNN_README.txt", "LibQnnHtp.So"),
            hardware = null,
            socModel = null,
            declaredBackends = emptyList(),
            nativeLibraryDirExists = true
        )

        // README is not a .so; the mixed-case shared object is matched.
        assertEquals(listOf("LibQnnHtp.So"), result.vendorLibraries)
        assertEquals(listOf(NpuCapabilityDetection.NPU), result.supportedBackends)
    }

    @Test
    fun runtimeDeclaredNpuBackendEnablesProbeWithoutVendorFiles() {
        val result = NpuCapabilityDetection.detect(
            nativeLibraryEntries = emptyList(),
            hardware = null,
            socModel = null,
            declaredBackends = listOf("NPU"),
            nativeLibraryDirExists = true
        )

        assertEquals(listOf(NpuCapabilityDetection.NPU), result.supportedBackends)
        assertEquals("runtime_declared_npu_backend", result.reason)
    }

    @Test
    fun missingNativeDirIsReportedButDoesNotCrash() {
        val result = NpuCapabilityDetection.detect(
            nativeLibraryEntries = emptyList(),
            hardware = null,
            socModel = null,
            declaredBackends = emptyList(),
            nativeLibraryDirExists = false
        )

        assertFalse(result.nativeLibraryDirPresent)
        assertTrue(result.supportedBackends.isEmpty())
        assertEquals("no_npu_capability_signal", result.reason)
    }

    @Test
    fun unrelatedSocStringsDoNotMatch() {
        val result = NpuCapabilityDetection.detect(
            nativeLibraryEntries = emptyList(),
            hardware = "mt6985",
            socModel = "Dimensity 9200",
            declaredBackends = emptyList(),
            nativeLibraryDirExists = true
        )

        assertFalse(result.socMatched)
        assertEquals("no_npu_capability_signal", result.reason)
    }
}
