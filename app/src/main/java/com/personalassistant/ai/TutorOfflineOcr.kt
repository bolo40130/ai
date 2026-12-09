package com.personalassistant.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.TimeUnit

/**
 * Bundled Latin-script OCR. The recognizer model is packaged with the app,
 * so recognizing Italian text does not require network access or a model download.
 */
object TutorOfflineOcr {
    private const val MAX_DECODE_SIDE = 2560
    private const val OCR_TIMEOUT_SECONDS = 20L

    fun recognize(context: Context, jpegBytes: ByteArray): String {
        require(jpegBytes.isNotEmpty()) { "图片数据为空。" }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "无法读取图片尺寸。" }

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > MAX_DECODE_SIDE ||
            bounds.outHeight / sampleSize > MAX_DECODE_SIDE
        ) {
            sampleSize *= 2
        }
        val bitmap = BitmapFactory.decodeByteArray(
            jpegBytes, 0, jpegBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: throw IllegalArgumentException("图片解码失败。")

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val result = Tasks.await(
                recognizer.process(InputImage.fromBitmap(bitmap, 0)),
                OCR_TIMEOUT_SECONDS,
                TimeUnit.SECONDS
            )
            return result.textBlocks
                .map { block -> block.text.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
                .take(12_000)
        } finally {
            recognizer.close()
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }
}
