package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class TutorImageEditorTest {
    @Test
    fun landscapeSquareCropKeepsCenteredSquare() {
        assertEquals(
            TutorImageEditor.CropBounds(500, 0, 1000, 1000),
            TutorImageEditor.centeredCropBounds(2000, 1000, 1f)
        )
    }

    @Test
    fun portraitFourByThreeCropKeepsCenteredWidth() {
        assertEquals(
            TutorImageEditor.CropBounds(0, 250, 1200, 900),
            TutorImageEditor.centeredCropBounds(1200, 1400, 4f / 3f)
        )
    }

    @Test
    fun wideCropKeepsFullHeightAndCentersHorizontally() {
        assertEquals(
            TutorImageEditor.CropBounds(700, 0, 1600, 900),
            TutorImageEditor.centeredCropBounds(3000, 900, 16f / 9f)
        )
    }


    @Test
    fun extremelyWideAspectRatioStillProducesValidCropBounds() {
        val bounds = TutorImageEditor.centeredCropBounds(4000, 3000, 100000f)
        assertEquals(1, bounds.height)
        assertEquals(4000, bounds.width)
        assertEquals(0, bounds.left)
        assertEquals(1499, bounds.top)
        assertEquals(3000, bounds.top + bounds.height - 1 + 1)
    }

    @Test
    fun extremelyTallAspectRatioStillProducesValidCropBounds() {
        val bounds = TutorImageEditor.centeredCropBounds(4000, 3000, 0.00001f)
        assertEquals(1, bounds.width)
        assertEquals(3000, bounds.height)
        assertEquals(1999, bounds.left)
        assertEquals(0, bounds.top)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNanAspectRatio() {
        TutorImageEditor.centeredCropBounds(100, 100, Float.NaN)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInfiniteAspectRatio() {
        TutorImageEditor.centeredCropBounds(100, 100, Float.POSITIVE_INFINITY)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidAspectRatio() {
        TutorImageEditor.centeredCropBounds(100, 100, 0f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidDimensions() {
        TutorImageEditor.centeredCropBounds(0, 100, 1f)
    }
}
