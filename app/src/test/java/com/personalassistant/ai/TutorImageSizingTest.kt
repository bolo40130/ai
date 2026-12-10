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

    @Test fun extremePixelCountIsRejectedBeforeScaling() {
        try {
            TutorImageSizing.fit(20_000, 20_000)
            throw AssertionError("oversized source should be rejected")
        } catch (_: IllegalArgumentException) { }
    }
}
