package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceExtractionSpeedPolicyTest {

    @Test
    fun stageOrderIsFixed() {
        assertEquals(
            listOf(
                VoiceExtractionSpeedPolicy.STAGE_RESAMPLE,
                VoiceExtractionSpeedPolicy.STAGE_NORMALIZE,
                VoiceExtractionSpeedPolicy.STAGE_ANALYZE,
                VoiceExtractionSpeedPolicy.STAGE_PREPARE_REFERENCE,
                VoiceExtractionSpeedPolicy.STAGE_EXTRACT_EMBEDDING
            ),
            VoiceExtractionSpeedPolicy.stageOrder()
        )
    }

    @Test
    fun skipPreparedReferenceOnlyWhenAllValidAndGenerationMatches() {
        assertTrue(
            VoiceExtractionSpeedPolicy.maySkipPreparedReference(
                preparedReferenceValid = true,
                embeddingValid = true,
                generationMatch = true
            )
        )
        assertFalse(
            VoiceExtractionSpeedPolicy.maySkipPreparedReference(
                preparedReferenceValid = false,
                embeddingValid = true,
                generationMatch = true
            )
        )
        assertFalse(
            VoiceExtractionSpeedPolicy.maySkipPreparedReference(
                preparedReferenceValid = true,
                embeddingValid = false,
                generationMatch = true
            )
        )
        assertFalse(
            VoiceExtractionSpeedPolicy.maySkipPreparedReference(
                preparedReferenceValid = true,
                embeddingValid = true,
                generationMatch = false
            )
        )
    }

    @Test
    fun stageBudgetsAreDefinedAndOverallBudgetCoversStages() {
        val stages = VoiceExtractionSpeedPolicy.stageOrder()
        stages.forEach { stage ->
            val budget = VoiceExtractionSpeedPolicy.stageBudgetMs(stage)
            requireNotNull(budget)
            assertTrue(budget > 0L)
        }
        val stageTotal = stages.sumOf { VoiceExtractionSpeedPolicy.stageBudgetMs(it) ?: 0L }
        assertTrue(stageTotal <= VoiceExtractionSpeedPolicy.OVERALL_EXTRACTION_BUDGET_MS)
    }

    @Test
    fun withinBudgetRespectsStageBoundaries() {
        val embeddingStage = VoiceExtractionSpeedPolicy.STAGE_EXTRACT_EMBEDDING
        val budget = VoiceExtractionSpeedPolicy.stageBudgetMs(embeddingStage)!!

        assertTrue(VoiceExtractionSpeedPolicy.withinBudget(budget, embeddingStage))
        assertFalse(VoiceExtractionSpeedPolicy.withinBudget(budget + 1L, embeddingStage))

        val resampleStage = VoiceExtractionSpeedPolicy.STAGE_RESAMPLE
        val resampleBudget = VoiceExtractionSpeedPolicy.stageBudgetMs(resampleStage)!!
        assertTrue(VoiceExtractionSpeedPolicy.withinBudget(resampleBudget, resampleStage))
        assertFalse(VoiceExtractionSpeedPolicy.withinBudget(resampleBudget + 1L, resampleStage))
    }

    @Test
    fun unknownStageFallsBackToOverallBudgetAndNegativeElapsedIsCoerced() {
        assertTrue(VoiceExtractionSpeedPolicy.withinBudget(0L, "unknown-stage"))
        assertTrue(
            VoiceExtractionSpeedPolicy.withinBudget(
                VoiceExtractionSpeedPolicy.OVERALL_EXTRACTION_BUDGET_MS,
                "unknown-stage"
            )
        )
        assertFalse(
            VoiceExtractionSpeedPolicy.withinBudget(
                VoiceExtractionSpeedPolicy.OVERALL_EXTRACTION_BUDGET_MS + 1L,
                "unknown-stage"
            )
        )
        assertTrue(VoiceExtractionSpeedPolicy.withinBudget(-50L, VoiceExtractionSpeedPolicy.STAGE_ANALYZE))
        assertTrue(VoiceExtractionSpeedPolicy.withinOverallBudget(-10L))
    }

    @Test
    fun bufferReuseHintsFollowStageRole() {
        assertTrue(VoiceExtractionSpeedPolicy.shouldReuseBuffer(VoiceExtractionSpeedPolicy.STAGE_RESAMPLE))
        assertTrue(VoiceExtractionSpeedPolicy.shouldReuseBuffer(VoiceExtractionSpeedPolicy.STAGE_NORMALIZE))

        assertFalse(VoiceExtractionSpeedPolicy.shouldReuseBuffer(VoiceExtractionSpeedPolicy.STAGE_ANALYZE))
        assertFalse(VoiceExtractionSpeedPolicy.shouldReuseBuffer(VoiceExtractionSpeedPolicy.STAGE_PREPARE_REFERENCE))
        assertFalse(VoiceExtractionSpeedPolicy.shouldReuseBuffer(VoiceExtractionSpeedPolicy.STAGE_EXTRACT_EMBEDDING))
        assertFalse(VoiceExtractionSpeedPolicy.shouldReuseBuffer("unknown-stage"))
    }
}
