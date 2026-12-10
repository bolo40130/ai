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

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidAspectRatio() {
        TutorImageEditor.centeredCropBounds(100, 100, 0f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidDimensions() {
        TutorImageEditor.centeredCropBounds(0, 100, 1f)
    }
}
