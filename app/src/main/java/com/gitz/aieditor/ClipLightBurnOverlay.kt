package com.gitz.aieditor

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay

/**
 * Lightweight animated color wash used by the two Light Leak and two Film Burn presets.
 * The incoming side fades the wash away; the outgoing side builds it toward the edit point.
 */
@UnstableApi
class ClipLightBurnOverlay(
    private val clipDurationUs: Long,
    private val effectDurationUs: Long,
    private val style: String,
    private val incoming: Boolean,
    private val effectStartUs: Long
) : CanvasOverlay(true) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var firstPresentationTimeUs: Long? = null

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        // CanvasOverlay reuses its bitmap; clear the previous frame before drawing this one.
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val origin = firstPresentationTimeUs ?: presentationTimeUs.also {
            firstPresentationTimeUs = it
        }
        val clipDuration = clipDurationUs.coerceAtLeast(1L)
        val effectDuration = effectDurationUs.coerceAtLeast(1L).coerceAtMost(clipDuration)
        val time = (presentationTimeUs - origin).coerceIn(0L, clipDuration)
        val start = effectStartUs.coerceIn(0L, clipDuration)
        if (incoming && time < start) return
        val elapsed = (time - start).coerceAtLeast(0L)
        // Light Leak / Film Burn preview uses a linear intensity envelope.
        // Keep export linear as well so its timing and peak match the preview exactly.
        val linearProgress = (elapsed.toFloat() / effectDuration.toFloat()).coerceIn(0f, 1f)
        val progress = if (incoming) 1f - linearProgress else linearProgress
        if (progress <= 0f || canvas.width <= 0 || canvas.height <= 0) return

        val colors = when (style) {
            "Film Burn 1" -> intArrayOf(0x00FFB347, 0xD9FF7A24.toInt(), 0xBFFF3B20.toInt(), 0x00A31F16)
            "Film Burn 2" -> intArrayOf(0x00FFF1B8, 0xE8FFD36A.toInt(), 0xCFFF5A24.toInt(), 0x009A1D22)
            "Light Leak 1" -> intArrayOf(0x00FFF2A8, 0xA8FFB347.toInt(), 0x88FF6B35.toInt(), 0x00FF3D2E)
            else -> intArrayOf(0x00B7E8FF, 0xA8F472B6.toInt(), 0x887A8CFF.toInt(), 0x003A6EA5)
        }
        paint.shader = LinearGradient(
            0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(),
            colors, null, Shader.TileMode.CLAMP
        )
        // Match preview's 0.72 peak opacity.
        paint.alpha = (255f * 0.72f * progress.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)
        paint.shader = null
    }
}
