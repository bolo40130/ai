package com.personalassistant.ai

/** Pure image bounds policy shared by photo preprocessing and its unit tests. */
data class TutorImageDimensions(val width: Int, val height: Int)

object TutorImageSizing {
    const val MAX_SOURCE_PIXELS = 40_000_000L
    const val MAX_EDGE_PIXELS = 1_600

    fun fit(width: Int, height: Int, maxEdge: Int = MAX_EDGE_PIXELS): TutorImageDimensions {
        require(width > 0 && height > 0) { "图片尺寸无效。" }
        require(width.toLong() * height.toLong() <= MAX_SOURCE_PIXELS) {
            "图片像素过多，请选择较小的图片。"
        }
        require(maxEdge in 320..MAX_EDGE_PIXELS) { "图片缩放上限无效。" }
        val longest = maxOf(width, height)
        if (longest <= maxEdge) return TutorImageDimensions(width, height)
        val scale = maxEdge.toDouble() / longest.toDouble()
        return TutorImageDimensions(
            width = (width * scale).toInt().coerceAtLeast(1),
            height = (height * scale).toInt().coerceAtLeast(1)
        )
    }
}
