package com.personalassistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTurnDetectorTest {
    @Test
    fun silenceBeforeSpeechDoesNotEndTurn() {
        val detector = SpeechTurnDetector()
        repeat(100) { assertFalse(detector.accept(false, 256)) }
        assertFalse(detector.speechStarted)
    }

    @Test
    fun endpointRequiresSpeechThenConfiguredSilenceHangover() {
        val detector = SpeechTurnDetector()
        repeat(16) { assertFalse(detector.accept(true, 256)) }
        assertTrue(detector.speechStarted)
        repeat(55) { assertFalse(detector.accept(false, 256)) }
        assertTrue(detector.accept(false, 256))
    }

    @Test
    fun renewedSpeechResetsSilenceHangover() {
        val detector = SpeechTurnDetector()
        repeat(16) { detector.accept(true, 256) }
        repeat(30) { detector.accept(false, 256) }
        assertFalse(detector.accept(true, 256))
        repeat(55) { assertFalse(detector.accept(false, 256)) }
        assertTrue(detector.accept(false, 256))
    }

    @Test
    fun energyFallbackSeparatesQuietNoiseFromSpeech() {
        assertFalse(VoiceEnergyGate.isVoiced(ShortArray(256) { 80 }))
        assertTrue(VoiceEnergyGate.isVoiced(ShortArray(256) { 2_000 }))
    }
}
