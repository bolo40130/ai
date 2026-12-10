package com.personalassistant.ai

import android.graphics.BitmapFactory
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Bundled Latin-script OCR. The recognizer model is packaged with the app,
 * so recognizing Italian text does not require network access or a model download.
 */
object TutorOfflineOcr {
    private const val MAX_DECODE_SIDE = 2560

    fun recognize(jpegBytes: ByteArray): String {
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

        val recognizer = try {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        } catch (error: Throwable) {
            if (!bitmap.isRecycled) bitmap.recycle()
            throw error
        }
        var interrupted = false
        try {
            val task = recognizer.process(InputImage.fromBitmap(bitmap, 0))
            var extractedText = ""
            var completed = false
            // Do not recycle the bitmap while ML Kit may still be reading it.
            // If Activity teardown interrupts this worker, wait for task completion,
            // release native resources, then restore the interrupt flag.
            while (!completed) {
                try {
                    val result = Tasks.await(task)
                    extractedText = result.textBlocks
                        .map { block -> block.text.trim() }
                        .filter { it.isNotEmpty() }
                        .joinToString("\n")
                        .take(12_000)
                    completed = true
                } catch (_: InterruptedException) {
                    interrupted = true
                }
            }
            return extractedText
        } finally {
            recognizer.close()
            if (!bitmap.isRecycled) bitmap.recycle()
            if (interrupted) Thread.currentThread().interrupt()
        }
    }
}
