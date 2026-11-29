package com.personalassistant.ai

/** Pure storage-capacity policy so download preflight boundaries can be unit tested. */
internal object ModelDownloadStoragePolicy {
    fun requiredBytes(estimatedDownloadBytes: Long, safetyMarginBytes: Long): Long {
        val download = estimatedDownloadBytes.coerceAtLeast(0L)
        val margin = safetyMarginBytes.coerceAtLeast(0L)
        return if (Long.MAX_VALUE - download < margin) Long.MAX_VALUE else download + margin
    }

    fun hasEnoughSpace(
        availableBytes: Long,
        estimatedDownloadBytes: Long,
        safetyMarginBytes: Long
    ): Boolean = availableBytes >= requiredBytes(estimatedDownloadBytes, safetyMarginBytes)
}
