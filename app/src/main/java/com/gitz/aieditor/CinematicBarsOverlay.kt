package com.gitz.aieditor

import android.graphics.Canvas
import android.graphics.Paint
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay

/**
 * Adds restrained cinematic letterbox bars to the exported video.
 * Bars are drawn over the image and do not crop or distort the source.
 */
@UnstableApi
class CinematicBarsOverlay : CanvasOverlay(true) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        val height = canvas.height.toFloat()
        val width = canvas.width.toFloat()
        if (height <= 0f || width <= 0f) return
        val barHeight = height * 0.075f
        canvas.drawRect(0f, 0f, width, barHeight, paint)
        canvas.drawRect(0f, height - barHeight, width, height, paint)
    }
}
