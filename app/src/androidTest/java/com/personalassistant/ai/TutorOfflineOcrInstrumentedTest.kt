package com.personalassistant.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TutorOfflineOcrInstrumentedTest {
    @Test
    fun bundledLatinRecognizerReadsItalianTextWithoutNetworkModelDownload() {
        val bitmap = Bitmap.createBitmap(1200, 360, Bitmap.Config.ARGB_8888)
        val jpeg = java.io.ByteArrayOutputStream()
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 112f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText("CIAO MONDO", 64f, 220f, paint)
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, jpeg))

            val recognized = TutorOfflineOcr.recognize(jpeg.toByteArray())
            assertFalse("Bundled on-device OCR returned no text for a clear Italian sample.", recognized.isBlank())
        } finally {
            jpeg.reset()
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    @Test
    fun bundledRecognizerHandlesAValidImageWithoutText() {
        val bitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        val jpeg = java.io.ByteArrayOutputStream()
        try {
            bitmap.eraseColor(Color.WHITE)
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, jpeg))
            // A blank result is valid here; the important contract is that OCR
            // completes safely and returns an empty string instead of crashing.
            val recognized = TutorOfflineOcr.recognize(jpeg.toByteArray())
            assertTrue("A blank white image should not produce recognized text: $recognized", recognized.isBlank())
        } finally {
            jpeg.reset()
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }
}
