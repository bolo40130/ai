package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerReferencePolicyTest {

    private fun clip(
        id: String,
        language: String = "it",
        duration: Double = 5.0,
        silence: Double = 0.10,
        clipping: Double = 0.01,
        hash: String = id
    ) = SpeakerReferencePolicy.ReferenceClip(
        clipId = id,
        language = language,
        durationSeconds = duration,
        silenceRatio = silence,
        clippingRatio = clipping,
        audioHash = hash
    )

    @Test
    fun validClipIsAccepted() {
        val result = SpeakerReferencePolicy.validateClip(clip("c1"))
        assertTrue(result.valid)
        assertEquals(null, result.reason)
    }

    @Test
    fun unsupportedLanguageIsRejected() {
        val result = SpeakerReferencePolicy.validateClip(clip("c1", language = "en"))
        assertFalse(result.valid)
        assertEquals("unsupported_language", result.reason)
    }

    @Test
    fun durationOutsideRangeIsRejected() {
        val tooShort = SpeakerReferencePolicy.validateClip(clip("short", duration = 1.0))
        assertFalse(tooShort.valid)
        assertEquals("duration_out_of_range", tooShort.reason)

        val tooLong = SpeakerReferencePolicy.validateClip(clip("long", duration = 25.0))
        assertFalse(tooLong.valid)
        assertEquals("duration_out_of_range", tooLong.reason)
    }

    @Test
    fun excessiveSilenceIsRejected() {
        val result = SpeakerReferencePolicy.validateClip(clip("quiet", silence = 0.50))
        assertFalse(result.valid)
        assertEquals("excessive_silence", result.reason)
    }

    @Test
    fun excessiveClippingIsRejected() {
        val result = SpeakerReferencePolicy.validateClip(clip("clipped", clipping = 0.20))
        assertFalse(result.valid)
        assertEquals("excessive_clipping", result.reason)
    }

    @Test
    fun duplicateAudioHashIsRejected() {
        val first = clip("first", hash = "same-hash")
        val duplicate = clip("second", hash = "same-hash")
        assertTrue(SpeakerReferencePolicy.validateClip(first).valid)

        val result = SpeakerReferencePolicy.validateClip(duplicate, seenHashes = setOf("same-hash"))
        assertFalse(result.valid)
        assertEquals("duplicate_audio_hash", result.reason)
    }

    @Test
    fun selectionIsDeterministicAndCapped() {
        // Input order deliberately reversed against the quality ranking.
        val clips = listOf(
            clip("worst", duration = 12.0, silence = 0.25, clipping = 0.04),
            clip("middle", duration = 8.0, silence = 0.18, clipping = 0.02),
            clip("best", duration = 4.0, silence = 0.08, clipping = 0.01),
            clip("extra1", duration = 3.0, silence = 0.12, clipping = 0.01),
            clip("extra2", duration = 3.5, silence = 0.14, clipping = 0.02)
        )
        val selected = SpeakerReferencePolicy.selectClips(clips, "it")

        assertEquals(SpeakerReferencePolicy.MAX_RETAINED_CLIPS, selected.size)
        assertEquals("best", selected[0].clipId)
        assertEquals("extra1", selected[1].clipId)
        assertEquals("extra2", selected[2].clipId)
    }

    @Test
    fun selectionExcludesWrongLanguageAndInvalidClips() {
        val clips = listOf(
            clip("zh-only", language = "zh"),
            clip("bad-silence", silence = 0.40),
            clip("valid-it")
        )
        val selected = SpeakerReferencePolicy.selectClips(clips, "it")
        assertEquals(1, selected.size)
        assertEquals("valid-it", selected[0].clipId)
    }

    @Test
    fun aggregationPlanIsEqualWeightAndSingleClipAllowed() {
        val clips = listOf(clip("a"), clip("b"))
        val plan = SpeakerReferencePolicy.aggregationPlan(clips, "it")

        assertTrue(plan.valid)
        assertEquals("it", plan.language)
        assertTrue(plan.equalWeight)
        assertEquals(listOf("a", "b"), plan.clipIds)

        val single = SpeakerReferencePolicy.aggregationPlan(listOf(clip("alone")), "it")
        assertTrue(single.valid)
        assertEquals(true, single.equalWeight)
        assertEquals(listOf("alone"), single.clipIds)
    }

    @Test
    fun emptyOrAllInvalidAggregationPlanIsInvalid() {
        val empty = SpeakerReferencePolicy.aggregationPlan(emptyList(), "it")
        assertFalse(empty.valid)
        assertEquals(null, empty.language)
        assertTrue(empty.clipIds.isEmpty())
        assertFalse(empty.equalWeight)

        val invalid = SpeakerReferencePolicy.aggregationPlan(
            listOf(clip("bad", silence = 0.50)),
            "it"
        )
        assertFalse(invalid.valid)
    }

    @Test
    fun aggregationPlanExcludesOtherLanguageClips() {
        val mixed = listOf(clip("zh", language = "zh"), clip("it", language = "it"))
        val plan = SpeakerReferencePolicy.aggregationPlan(mixed, "it")
        assertTrue(plan.valid)
        assertEquals(listOf("it"), plan.clipIds)

        val zhOnly = SpeakerReferencePolicy.aggregationPlan(listOf(clip("zh", language = "zh")), "it")
        assertFalse(zhOnly.valid)
    }

    @Test
    fun languageIsolationAllowsOnlySupportedSubset() {
        assertTrue(SpeakerReferencePolicy.languageIsolationConsistent(emptySet()))
        assertTrue(SpeakerReferencePolicy.languageIsolationConsistent(setOf("zh")))
        assertTrue(SpeakerReferencePolicy.languageIsolationConsistent(setOf("it")))
        assertTrue(SpeakerReferencePolicy.languageIsolationConsistent(setOf("zh", "it")))

        assertFalse(SpeakerReferencePolicy.languageIsolationConsistent(setOf("en")))
        assertFalse(SpeakerReferencePolicy.languageIsolationConsistent(setOf("zh", "en")))
    }
}
