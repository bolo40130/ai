package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceOutputControlPolicyTest {

    @Test
    fun inRangeValuesPassThroughUnchanged() {
        val control = VoiceOutputControlPolicy.sanitize(rate = 0.95, pitch = -2)
        assertEquals(0.95, control.rate, 0.0)
        assertEquals(-2, control.pitchSemitones)

        val fast = VoiceOutputControlPolicy.sanitize(rate = 1.15, pitch = 3)
        assertEquals(1.15, fast.rate, 0.0)
        assertEquals(3, fast.pitchSemitones)
    }

    @Test
    fun nullValuesResolveToNeutralDefaults() {
        val control = VoiceOutputControlPolicy.sanitize(rate = null, pitch = null)
        assertEquals(VoiceOutputControlPolicy.RATE_DEFAULT, control.rate, 0.0)
        assertEquals(VoiceOutputControlPolicy.PITCH_DEFAULT, control.pitchSemitones)
    }

    @Test
    fun outOfRangeValuesResolveToDefaults() {
        val slow = VoiceOutputControlPolicy.sanitize(rate = 0.50, pitch = -5)
        assertEquals(VoiceOutputControlPolicy.RATE_DEFAULT, slow.rate, 0.0)
        assertEquals(VoiceOutputControlPolicy.PITCH_DEFAULT, slow.pitchSemitones)

        val fast = VoiceOutputControlPolicy.sanitize(rate = 1.50, pitch = 5)
        assertEquals(VoiceOutputControlPolicy.RATE_DEFAULT, fast.rate, 0.0)
        assertEquals(VoiceOutputControlPolicy.PITCH_DEFAULT, fast.pitchSemitones)
    }

    @Test
    fun boundaryValuesAreAccepted() {
        val lower = VoiceOutputControlPolicy.sanitize(rate = VoiceOutputControlPolicy.RATE_MIN, pitch = VoiceOutputControlPolicy.PITCH_MIN)
        assertEquals(VoiceOutputControlPolicy.RATE_MIN, lower.rate, 0.0)
        assertEquals(VoiceOutputControlPolicy.PITCH_MIN, lower.pitchSemitones)

        val upper = VoiceOutputControlPolicy.sanitize(rate = VoiceOutputControlPolicy.RATE_MAX, pitch = VoiceOutputControlPolicy.PITCH_MAX)
        assertEquals(VoiceOutputControlPolicy.RATE_MAX, upper.rate, 0.0)
        assertEquals(VoiceOutputControlPolicy.PITCH_MAX, upper.pitchSemitones)
    }

    @Test
    fun neutralControlIsDetected() {
        val neutral = VoiceOutputControlPolicy.sanitize(rate = null, pitch = null)
        assertTrue(VoiceOutputControlPolicy.isNeutral(neutral))

        val slower = VoiceOutputControlPolicy.sanitize(rate = 0.90, pitch = 0)
        assertFalse(VoiceOutputControlPolicy.isNeutral(slower))

        val higher = VoiceOutputControlPolicy.sanitize(rate = 1.00, pitch = 2)
        assertFalse(VoiceOutputControlPolicy.isNeutral(higher))
    }
}
