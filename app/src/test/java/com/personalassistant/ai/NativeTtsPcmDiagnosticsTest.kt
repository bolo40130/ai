package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeTtsPcmDiagnosticsTest {
    @Test
    fun acceptsRealisticNonSilentItalianPcmAndMeasuresDuration() {
        val samples = FloatArray(44_100) { index ->
            if (index % 2 == 0) 0.18f else -0.18f
        }

        val result = NativeTtsPcmDiagnostics.validate(samples)

        assertEquals(44_100, result.sampleCount)
        assertEquals(1_000L, result.durationMs)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyPcm() {
        NativeTtsPcmDiagnostics.validate(floatArrayOf())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsSilentPcm() {
        NativeTtsPcmDiagnostics.validate(FloatArray(4_410))
    }

    @Test
    fun acceptsQuietButClearlyNonSilentPcm() {
        val result = NativeTtsPcmDiagnostics.validate(FloatArray(100) { 0.001f })
        assertEquals(2L, result.durationMs)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNearSilentPcm() {
        NativeTtsPcmDiagnostics.validate(floatArrayOf(0.00001f, -0.00001f))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNanSamples() {
        NativeTtsPcmDiagnostics.validate(floatArrayOf(0.1f, Float.NaN))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInfiniteSamples() {
        NativeTtsPcmDiagnostics.validate(floatArrayOf(0.1f, Float.POSITIVE_INFINITY))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidSampleRate() {
        NativeTtsPcmDiagnostics.validate(floatArrayOf(0.1f), 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnexpectedSampleRate() {
        NativeTtsPcmDiagnostics.validate(floatArrayOf(0.1f, 0.2f), 48_000)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsSamplesAboveNormalizedPcmRange() {
        NativeTtsPcmDiagnostics.validate(floatArrayOf(0.1f, 1.01f))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsSamplesBelowNormalizedPcmRange() {
        NativeTtsPcmDiagnostics.validate(floatArrayOf(-1.01f, -0.1f))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsPcmShorterThanOneMillisecondAtTheConfiguredRate() {
        NativeTtsPcmDiagnostics.validate(floatArrayOf(0.1f))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsPcmLongerThanFifteenSeconds() {
        NativeTtsPcmDiagnostics.validate(FloatArray(44_100 * 15 + 1) { 0.1f })
    }
}
