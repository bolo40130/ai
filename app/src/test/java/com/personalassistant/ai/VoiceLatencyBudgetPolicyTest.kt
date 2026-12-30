package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLatencyBudgetPolicyTest {
    private fun input(overlapsAsr: Boolean = false) = VoiceLatencyBudgetPolicy.TurnInput(
        asrPreprocessMs = 80L,
        asrRecognizeMs = 500L,
        preparationMs = 100L,
        preparationOverlapsAsr = overlapsAsr,
        llmFirstChunkMs = 400L,
        ttsFirstSegmentReadyMs = 500L,
        ttsPlaybackStartMs = 80L,
        llmRemainingMs = 600L,
        ttsRemainingMs = 450L,
        audioSeconds = 2.0
    )

    @Test
    fun firstSentencySumsSerialPhaseWallTimes() {
        val result = VoiceLatencyBudgetPolicy.firstSentence(input())
        assertEquals(1_660L, result.wallMs)
        assertEquals(100L, result.preparationWallMs)
        assertFalse(result.overlapApplied)
    }

    @Test
    fun prepOverlapIsCappedAtZeroWhenAsrRecognizeCoversPreparation() {
        val result = VoiceLatencyBudgetPolicy.firstSentence(input(overlapsAsr = true))
        assertEquals(0L, result.preparationWallMs)
        assertEquals(1_560L, result.wallMs)
        assertTrue(result.overlapApplied)
    }

    @Test
    fun steadyCompletionTakesLaterRemainingWork() {
        val first = VoiceLatencyBudgetPolicy.firstSentence(input())
        assertEquals(2_260L, VoiceLatencyBudgetPolicy.steadyStateCompletionMs(first.wallMs, input()))
    }

    @Test
    fun ttsRtfIsMeasuredAgainstAudioDurationAndNullWithoutDuration() {
        assertEquals(0.25, VoiceLatencyBudgetPolicy.ttsRtf(500L, 2.0)!!, 0.0001)
        assertNull(VoiceLatencyBudgetPolicy.ttsRtf(500L, 0.0))
    }

    @Test
    fun planningAssumptionRangeStaysInsideThreeSecondFirstSentenceBudget() {
        val (low, high) = VoiceLatencyBudgetPolicy.PlanningAssumptions.firstSentenceRange()
        assertEquals(900L, low)
        assertEquals(2_920L, high)
        assertEquals("目标区间", VoiceLatencyBudgetPolicy.classifyFirstSentence(high))
        assertEquals("快速", VoiceLatencyBudgetPolicy.classifyFirstSentence(low))
    }
}
