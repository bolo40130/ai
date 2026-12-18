package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelPerformanceMetricsTest {
    private fun metrics(
        characterCount: Int = 96,
        tokenCount: Int? = null,
        basis: String = ThroughputPolicy.BASIS_CHARACTERS
    ) = ModelPerformanceMetrics(
        timeToFirstChunkMs = 320L,
        totalMs = 1_200L,
        chunkCount = 8,
        characterCount = characterCount,
        tokenCount = tokenCount,
        throughputBasis = basis
    )

    @Test
    fun defaultTurnHasNoTokenUsageAndCharProxyBasis() {
        val metrics = metrics()
        assertFalse(metrics.hasTokenUsage)
        assertNull(metrics.tokensPerSecond)
        assertEquals(ThroughputPolicy.BASIS_CHARACTERS, metrics.throughputBasis)
        assertEquals(80.0, metrics.charactersPerSecond, 1e-9)
    }

    @Test
    fun explicitTokenCountEnablesTokenThroughputWithoutChangingCharProxy() {
        val metrics = metrics(characterCount = 96, tokenCount = 30)
        assertTrue(metrics.hasTokenUsage)
        assertEquals(25.0, metrics.tokensPerSecond!!, 1e-9)
        assertEquals(80.0, metrics.charactersPerSecond, 1e-9)
    }

    @Test
    fun retainedExistingFieldsKeepTheirNamesAndUnits() {
        val metrics = ModelPerformanceMetrics(
            timeToFirstChunkMs = 320L,
            totalMs = 1_200L,
            chunkCount = 8,
            characterCount = 96,
            processPssKb = 10_000L,
            processPssDeltaKb = 1_000L,
            peakProcessPssKb = 12_000L,
            queueAndContextMs = 40L,
            inferenceTimeToFirstChunkMs = 280L,
            memoryPreparationMs = 90L,
            workerQueueWaitMs = 20L,
            backendName = "GPU",
            modelLoadMs = 2_300L,
            promptCharacterCount = 210
        )
        assertEquals(320L, metrics.timeToFirstChunkMs)
        assertEquals(1_200L, metrics.totalMs)
        assertEquals(8, metrics.chunkCount)
        assertEquals(96, metrics.characterCount)
        assertEquals(10_000L, metrics.processPssKb)
        assertEquals(1_000L, metrics.processPssDeltaKb)
        assertEquals(12_000L, metrics.peakProcessPssKb)
        assertEquals(40L, metrics.queueAndContextMs)
        assertEquals(280L, metrics.inferenceTimeToFirstChunkMs)
        assertEquals(90L, metrics.memoryPreparationMs)
        assertEquals(20L, metrics.workerQueueWaitMs)
        assertEquals("GPU", metrics.backendName)
        assertEquals(2_300L, metrics.modelLoadMs)
        assertEquals(210, metrics.promptCharacterCount)
    }

    @Test
    fun optionalStageZeroSamplesDefaultToNullSoCancelOrDestroyPathStaysSafe() {
        val metrics = metrics()
        assertNull(metrics.requestQueuedAtMs)
        assertNull(metrics.workerStartedAtMs)
        assertNull(metrics.generationDoneAtMs)
        assertNull(metrics.heapUsedKb)
        assertNull(metrics.heapPeakKb)
        assertNull(metrics.nativeHeapKb)
        assertNull(metrics.nativeHeapPeakKb)
        assertNull(metrics.availableMemoryMbStart)
        assertNull(metrics.availableMemoryMbEnd)
        assertNull(metrics.lowMemoryStart)
        assertNull(metrics.lowMemoryEnd)
        assertNull(metrics.thermalStatusStart)
        assertNull(metrics.thermalStatusEnd)
        assertTrue(metrics.backendCandidateOrder.isEmpty())
        assertNull(metrics.backendFailureReason)
    }
}
