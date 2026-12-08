package com.personalassistant.ai

import android.graphics.Bitmap
import android.graphics.Matrix

/** Pixel-level editing helpers for the tutor's temporary image attachment. */
internal object TutorImageEditor {
    data class CropBounds(val left: Int, val top: Int, val width: Int, val height: Int)

    /** Returns a centered crop rectangle without changing or upscaling the source. */
    fun centeredCropBounds(width: Int, height: Int, targetAspectRatio: Float): CropBounds {
        require(width > 0 && height > 0) { "图片尺寸无效。" }
        require(targetAspectRatio.isFinite() && targetAspectRatio > 0f) { "裁剪比例无效。" }
        val sourceRatio = width.toFloat() / height.toFloat()
        return if (sourceRatio > targetAspectRatio) {
            val cropWidth = (height * targetAspectRatio).toInt().coerceIn(1, width)
            CropBounds((width - cropWidth) / 2, 0, cropWidth, height)
        } else {
            val cropHeight = (width / targetAspectRatio).toInt().coerceIn(1, height)
            CropBounds(0, (height - cropHeight) / 2, width, cropHeight)
        }
    }

    fun rotate(source: Bitmap, degrees: Int): Bitmap {
        require(!source.isRecycled) { "图片已失效，请重新选择。" }
        require(degrees % 90 == 0) { "图片只能按 90 度旋转。" }
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0) return source
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun cropCenter(source: Bitmap, targetAspectRatio: Float): Bitmap {
        require(!source.isRecycled) { "图片已失效，请重新选择。" }
        val bounds = centeredCropBounds(source.width, source.height, targetAspectRatio)
        if (bounds.left == 0 && bounds.top == 0 &&
            bounds.width == source.width && bounds.height == source.height
        ) return source
        return Bitmap.createBitmap(
            source, bounds.left, bounds.top, bounds.width, bounds.height
        )
    }
}
