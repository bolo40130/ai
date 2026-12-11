package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorImageSizingTest {
    @Test fun smallImageKeepsItsDimensions() {
        assertEquals(TutorImageDimensions(800, 600), TutorImageSizing.fit(800, 600))
    }

    @Test fun largeLandscapeAndPortraitImagesFitWithinEdgeLimit() {
        val landscape = TutorImageSizing.fit(4000, 3000)
        val portrait = TutorImageSizing.fit(3000, 4000)
        assertEquals(1600, landscape.width)
        assertTrue(landscape.height < 1600)
        assertEquals(1600, portrait.height)
        assertTrue(portrait.width < 1600)
    }

    @Test fun singlePixelShortEdgeNeverRoundsDownToZero() {
        val fitted = TutorImageSizing.fit(40_000_000, 1)
        assertEquals(1600, fitted.width)
        assertEquals(1, fitted.height)
    }

    @Test fun customEdgeLimitIsAppliedToLongestDimension() {
        assertEquals(
            TutorImageDimensions(640, 480),
            TutorImageSizing.fit(1280, 960, maxEdge = 640)
        )
    }

    @Test fun rejectsEdgeLimitsOutsideSupportedRange() {
        listOf(0, 319, 1601).forEach { invalid ->
            try {
                TutorImageSizing.fit(800, 600, maxEdge = invalid)
                throw AssertionError("unsupported edge limit should be rejected: $invalid")
            } catch (_: IllegalArgumentException) { }
        }
    }

    @Test fun extremePixelCountIsRejectedBeforeScaling() {
        try {
            TutorImageSizing.fit(20_000, 20_000)
            throw AssertionError("oversized source should be rejected")
        } catch (_: IllegalArgumentException) { }
    }
}
