package com.personalassistant.ai

import java.util.Locale

/** Shared, truthful formatting for model transfer speed and ETA. */
internal object TransferRateFormatter {
    fun speed(bytesPerSecond: Long): String {
        if (bytesPerSecond <= 0L) return ""
        return if (bytesPerSecond >= 1024L * 1024L) {
            String.format(Locale.ROOT, "%.1f MB/s", bytesPerSecond / (1024.0 * 1024.0))
        } else if (bytesPerSecond >= 1024L) {
            "${bytesPerSecond / 1024L} KB/s"
        } else {
            "$bytesPerSecond B/s"
        }
    }

    fun eta(secondsRemaining: Long): String {
        if (secondsRemaining <= 0L) return ""
        return "剩余 ${secondsRemaining / 60L}分${secondsRemaining % 60L}秒"
    }
}
