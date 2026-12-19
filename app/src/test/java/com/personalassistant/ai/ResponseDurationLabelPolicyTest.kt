package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResponseDurationLabelPolicyTest {

    private fun input(
        totalMs: Long? = null,
        residency: TurnResidency = TurnResidency.WARM_RESIDENT,
        cancelled: Boolean = false,
        failed: Boolean = false,
        milestonePresent: Boolean = true
    ) = ResponseDurationLabelPolicy.DurationInput(
        totalMs = totalMs,
        residency = residency,
        cancelled = cancelled,
        failed = failed,
        milestonePresent = milestonePresent
    )

    @Test
    fun formatSecondsIsNullForMissingZeroOrNegativeDuration() {
        assertNull(ResponseDurationLabelPolicy.formatSeconds(null))
        assertNull(ResponseDurationLabelPolicy.formatSeconds(0L))
        assertNull(ResponseDurationLabelPolicy.formatSeconds(-5L))
    }

    @Test
    fun formatSecondsRendersOneDecimalSecond() {
        assertEquals("1.8", ResponseDurationLabelPolicy.formatSeconds(1_800L))
        assertEquals("12.4", ResponseDurationLabelPolicy.formatSeconds(12_400L))
        assertEquals("0.4", ResponseDurationLabelPolicy.formatSeconds(420L))
    }

    @Test
    fun cancelledFailedMissingMilestoneOrEmptyDurationRenderNoLabel() {
        assertNull(ResponseDurationLabelPolicy.sentenceLabel(input(cancelled = true)))
        assertNull(ResponseDurationLabelPolicy.sentenceLabel(input(failed = true)))
        assertNull(ResponseDurationLabelPolicy.sentenceLabel(input(milestonePresent = false)))
        assertNull(ResponseDurationLabelPolicy.sentenceLabel(input(totalMs = null)))
        assertNull(ResponseDurationLabelPolicy.sentenceLabel(input(totalMs = 0L)))
        assertNull(ResponseDurationLabelPolicy.sentenceLabel(input(totalMs = -5L)))
        assertNull(ResponseDurationLabelPolicy.compactLabel(input(totalMs = null)))
    }

    @Test
    fun residentSentenceLabelMarksReplyDurationOnly() {
        val label = ResponseDurationLabelPolicy.sentenceLabel(input(1_800L))
        assertEquals("耗时 1.8 秒", label)
        assertEquals("1.8s", ResponseDurationLabelPolicy.compactLabel(input(1_800L)))
    }

    @Test
    fun coldStartLabelSeparatesModelLoadFromResidentReplyLatency() {
        val cold = input(12_400L, TurnResidency.COLD_START)
        assertEquals("含模型加载 12.4 秒", ResponseDurationLabelPolicy.sentenceLabel(cold))
        assertEquals("12.4s", ResponseDurationLabelPolicy.compactLabel(cold))
    }

    @Test
    fun isValidRejectsInvalidTurnStatesButAcceptsCompletedReply() {
        assertFalse(ResponseDurationLabelPolicy.isValid(input(cancelled = true)))
        assertFalse(ResponseDurationLabelPolicy.isValid(input(failed = true)))
        assertFalse(ResponseDurationLabelPolicy.isValid(input(milestonePresent = false)))
        assertTrue(ResponseDurationLabelPolicy.isValid(input(1_800L)))
    }
}
