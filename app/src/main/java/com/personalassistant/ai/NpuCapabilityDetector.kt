package com.personalassistant.ai

import java.io.File

/**
 * Production device-side NPU capability detection.
 *
 * The LiteRT-LM 0.18.0 Kotlin surface does not enumerate `ModelInfo.supportedBackends`
 * (see [NpuProbePolicy] / [LocalBackendPolicy]). The only concrete, verifiable
 * software signals available before a native load are:
 *
 *  1. a runtime-declared NPU backend token (forward-compatible if the SDK exposes one), or
 *  2. accessible Qualcomm QNN/Hexagon vendor libraries in the app native library dir.
 *
 * A matching SoC (e.g. Snapdragon 8 Gen2 / SM8550) is recorded as telemetry only:
 * the hardware identity alone does NOT prove that the QNN/HTP runtime is bundled,
 * licensed, ABI-matched or that Qwen3-0.6B operators are covered. NPU is therefore
 * still a controlled probe; [LocalModelEngine] performs the real activation and
 * falls back to GPU then CPU on any retryable failure. No successful NPU load is
 * claimed from this preflight.
 */
object NpuCapabilityDetector {

    /** Android file-system entry point. Safe on every API level; never throws. */
    fun detect(
        nativeLibraryDir: File?,
        hardware: String?,
        socModel: String?,
        declaredBackends: List<String> = emptyList()
    ): NpuCapabilityDetection.Result {
        val entries = runCatching { nativeLibraryDir?.list()?.toList() }.getOrNull().orEmpty()
        val dirPresent = nativeLibraryDir != null && nativeLibraryDir.exists()
        return NpuCapabilityDetection.detect(
            nativeLibraryEntries = entries,
            hardware = hardware,
            socModel = socModel,
            declaredBackends = declaredBackends,
            nativeLibraryDirExists = dirPresent
        )
    }
}

/** Pure, Android-free decision logic so detection rules are unit-testable on the JVM. */
object NpuCapabilityDetection {
    const val NPU = LocalBackendPolicy.NPU

    /** Filename markers for Qualcomm QNN / Hexagon runtime libraries. */
    private val VENDOR_LIBRARY_MARKERS = listOf("qnn", "hexagon")

    /**
     * SoC identifiers for Qualcomm Snapdragon 8 Gen2 (SM8550 / internal codename
     * "pineapple"), used only for reporting, never as an enable condition.
     */
    private val QUALCOMM_SOC_MARKERS = listOf("sm8550", "pineapple", "qcom", "qualcomm")

    data class Result(
        /** Backend tokens to feed [NpuProbePolicy.DeviceProbeContext.supportedBackends]. */
        val supportedBackends: List<String>,
        val nativeLibraryDirPresent: Boolean,
        /** QNN/Hexagon libraries actually found in the accessible native dir. */
        val vendorLibraries: List<String>,
        /** True when the device reports a Qualcomm SoC (telemetry only). */
        val socMatched: Boolean,
        /** Machine-readable reason for the detected state. */
        val reason: String
    )

    fun detect(
        nativeLibraryEntries: List<String>,
        hardware: String?,
        socModel: String?,
        declaredBackends: List<String> = emptyList(),
        nativeLibraryDirExists: Boolean
    ): Result {
        val vendorLibraries = nativeLibraryEntries.filter { name ->
            val lower = name.lowercase()
            lower.endsWith(".so") && VENDOR_LIBRARY_MARKERS.any { lower.contains(it) }
        }
        val declaredNpu = declaredBackends.any { backend ->
            backend.equals(NPU, ignoreCase = true) || backend.contains(NPU, ignoreCase = true)
        }
        val socIdentity = listOfNotNull(hardware, socModel).joinToString(" ").lowercase()
        val socMatched = QUALCOMM_SOC_MARKERS.any { marker -> socIdentity.contains(marker) }

        val supportedBackends = if (declaredNpu || vendorLibraries.isNotEmpty()) {
            listOf(NPU)
        } else {
            emptyList()
        }

        val reason = when {
            declaredNpu -> "runtime_declared_npu_backend"
            vendorLibraries.isNotEmpty() ->
                "accessible_vendor_npu_libraries:${vendorLibraries.size}"
            socMatched -> "qualcomm_soc_detected_but_no_accessible_npu_runtime"
            else -> "no_npu_capability_signal"
        }

        return Result(
            supportedBackends = supportedBackends,
            nativeLibraryDirPresent = nativeLibraryDirExists,
            vendorLibraries = vendorLibraries,
            socMatched = socMatched,
            reason = reason
        )
    }
}
