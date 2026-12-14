package com.personalassistant.ai

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/**
 * Consistent, lightweight outline icons for the six Tool Center categories.
 * The view is decorative; its parent card supplies the accessible label and action.
 */
internal class ToolCategoryIconView(
    context: Context,
    private val icon: String
) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AppDesignSystem.Colors.accentStrong
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val save = canvas.save()
        val side = minOf(width, height).toFloat()
        canvas.translate((width - side) / 2f, (height - side) / 2f)
        canvas.scale(side / (40f * density), side / (40f * density))
        when (icon) {
            "ai" -> drawAi(canvas)
            "voice" -> drawVoice(canvas)
            "image" -> drawImage(canvas)
            "data" -> drawData(canvas)
            "settings" -> drawSettings(canvas)
            "test" -> drawTest(canvas)
        }
        canvas.restoreToCount(save)
    }

    private fun drawAi(c: Canvas) {
        val p = Path().apply {
            moveTo(20f, 4f); lineTo(23f, 15f); lineTo(34f, 18f)
            lineTo(23f, 21f); lineTo(20f, 32f); lineTo(17f, 21f)
            lineTo(6f, 18f); lineTo(17f, 15f); close()
        }
        c.drawPath(p, paint)
        c.drawLine(31f, 5f, 31f, 11f, paint)
        c.drawLine(28f, 8f, 34f, 8f, paint)
        c.drawLine(8f, 29f, 8f, 35f, paint)
        c.drawLine(5f, 32f, 11f, 32f, paint)
    }

    private fun drawVoice(c: Canvas) {
        c.drawRoundRect(RectF(15f, 4f, 25f, 25f), 5f, 5f, paint)
        c.drawArc(RectF(9f, 12f, 31f, 32f), 0f, 180f, false, paint)
        c.drawLine(20f, 32f, 20f, 37f, paint)
        c.drawLine(13f, 37f, 27f, 37f, paint)
    }

    private fun drawImage(c: Canvas) {
        c.drawRoundRect(RectF(4f, 7f, 36f, 33f), 4f, 4f, paint)
        c.drawCircle(27f, 15f, 3f, paint)
        val path = Path().apply {
            moveTo(7f, 29f); lineTo(16f, 20f); lineTo(22f, 26f); lineTo(27f, 21f); lineTo(34f, 29f)
        }
        c.drawPath(path, paint)
    }

    private fun drawData(c: Canvas) {
        c.drawOval(RectF(7f, 5f, 33f, 15f), paint)
        c.drawLine(7f, 10f, 7f, 29f, paint)
        c.drawLine(33f, 10f, 33f, 29f, paint)
        c.drawArc(RectF(7f, 14f, 33f, 24f), 0f, 180f, false, paint)
        c.drawArc(RectF(7f, 24f, 33f, 34f), 0f, 180f, false, paint)
        c.drawArc(RectF(7f, 24f, 33f, 34f), 0f, -180f, false, paint)
    }

    private fun drawSettings(c: Canvas) {
        c.drawCircle(20f, 20f, 7f, paint)
        val angles = floatArrayOf(0f, 45f, 90f, 135f, 180f, 225f, 270f, 315f)
        angles.forEach { angle ->
            val radians = Math.toRadians(angle.toDouble())
            val x1 = 20f + kotlin.math.cos(radians).toFloat() * 11f
            val y1 = 20f + kotlin.math.sin(radians).toFloat() * 11f
            val x2 = 20f + kotlin.math.cos(radians).toFloat() * 15f
            val y2 = 20f + kotlin.math.sin(radians).toFloat() * 15f
            c.drawLine(x1, y1, x2, y2, paint)
        }
    }

    private fun drawTest(c: Canvas) {
        c.drawRoundRect(RectF(5f, 6f, 35f, 34f), 5f, 5f, paint)
        val path = Path().apply {
            moveTo(11f, 21f); lineTo(16f, 26f); lineTo(27f, 14f)
        }
        c.drawPath(path, paint)
        c.drawLine(12f, 11f, 19f, 11f, paint)
    }
}
