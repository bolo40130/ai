package com.personalassistant.ai

import java.util.Locale

/**
 * Pure formatting policy for the user-visible reply-duration label.
 *
 * Only the text reply total is shown next to the chat bubble. TTFT, prefill,
 * decode throughput, memory, thermal state, backend and fallback reason remain
 * diagnostic metrics and are not rendered into the bubble.
 *
 * Rules:
 * - A cancelled, failed, Activity-destroyed or milestone-missing turn renders
 *   no label; the duration must not be filled with zero or estimated.
 * - Durations are non-negative seconds with one decimal place.
 * - A cold-start total that includes model loading uses a separate wording so it
 *   cannot be mistaken for an everyday resident reply latency.
 */
internal object ResponseDurationLabelPolicy {

    data class DurationInput(
        val totalMs: Long?,
        val residency: TurnResidency,
        val cancelled: Boolean,
        val failed: Boolean,
        val milestonePresent: Boolean
    )

    /** True only when a real, completed, non-empty resident or cold total exists. */
    fun isValid(input: DurationInput): Boolean =
        !input.cancelled && !input.failed && input.milestonePresent &&
            input.totalMs != null && input.totalMs > 0L

    /** Seconds with one decimal; null for a missing, zero or negative duration. */
    fun formatSeconds(totalMs: Long?): String? {
        if (totalMs == null || totalMs <= 0L) return null
        val seconds = totalMs / 1000.0
        return String.format(Locale.ROOT, "%.1f", seconds)
    }

    /** Compact `1.8s` form; null when the input is not valid. */
    fun compactLabel(input: DurationInput): String? {
        if (!isValid(input)) return null
        return formatSeconds(input.totalMs)?.let { "${it}s" }
    }

    /**
     * Sentence label for the bubble: resident replies read `耗时 1.8 秒`; a
     * cold-start turn reads `含模型加载 12.4 秒` to mark that loading is included.
     */
    fun sentenceLabel(input: DurationInput): String? {
        if (!isValid(input)) return null
        val seconds = formatSeconds(input.totalMs) ?: return null
        return when (input.residency) {
            TurnResidency.WARM_RESIDENT -> "耗时 $seconds 秒"
            TurnResidency.COLD_START -> "含模型加载 $seconds 秒"
        }
    }
}
