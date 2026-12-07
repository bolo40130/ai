package com.personalassistant.ai

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream

/** A temporary, upload-ready JPEG. Callers must clear bytes after the request. */
data class PreparedTutorImage(
    val mediaType: String,
    val bytes: ByteArray,
    val width: Int,
    val height: Int
) {
    fun clear() = bytes.fill(0)
}

/**
 * Resizes an already-decoded bitmap and compresses it to a strict byte budget.
 * Decode untrusted content with BitmapFactory bounds/sample-size first; do not
 * decode arbitrarily large camera/gallery files at full resolution.
 */
object TutorImagePreprocessor {
    const val MAX_UPLOAD_BYTES = 1_800_000
    private const val START_QUALITY = 88
    private const val MIN_QUALITY = 48

    fun prepare(source: Bitmap): PreparedTutorImage {
        require(!source.isRecycled) { "图片已失效，请重新选择。" }
        val target = TutorImageSizing.fit(source.width, source.height)
        val scaled = if (target.width == source.width && target.height == source.height) {
            source
        } else {
            Bitmap.createScaledBitmap(source, target.width, target.height, true)
        }
        try {
            var quality = START_QUALITY
            var encoded: ByteArray
            while (true) {
                val output = ByteArrayOutputStream()
                check(scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
                    "图片压缩失败，请重新选择图片。"
                }
                encoded = output.toByteArray()
                if (encoded.size <= MAX_UPLOAD_BYTES) break
                encoded.fill(0)
                if (quality > MIN_QUALITY) {
                    quality = (quality - 8).coerceAtLeast(MIN_QUALITY)
                    continue
                }
                val nextWidth = (scaled.width * 0.82f).toInt().coerceAtLeast(320)
                val nextHeight = (scaled.height * 0.82f).toInt().coerceAtLeast(320)
                require(nextWidth < scaled.width || nextHeight < scaled.height) {
                    "图片压缩后仍超过大小限制，请裁剪后重试。"
                }
                val smaller = Bitmap.createScaledBitmap(scaled, nextWidth, nextHeight, true)
                if (scaled !== source) scaled.recycle()
                return prepare(smaller).also { smaller.recycle() }
            }
            return PreparedTutorImage("image/jpeg", encoded, scaled.width, scaled.height)
        } finally {
            if (scaled !== source && !scaled.isRecycled) scaled.recycle()
        }
    }
}
