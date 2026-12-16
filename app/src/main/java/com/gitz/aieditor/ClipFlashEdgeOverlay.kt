package com.gitz.aieditor

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay

/**
 * A short white flash attached to one side of a timeline cut.
 * Incoming footage fades down from a flash; outgoing footage flashes up to the cut.
 */
@UnstableApi
class ClipFlashEdgeOverlay(
    private val clipDurationUs: Long,
    private val flashDurationUs: Long,
    private val incoming: Boolean
) : CanvasOverlay(true) {
    private val paint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.FILL
        isAntiAlias = false
    }
    private var firstPresentationTimeUs: Long? = null

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        // CanvasOverlay reuses its bitmap; clear the previous frame before drawing this one.
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val origin = firstPresentationTimeUs ?: presentationTimeUs.also {
            firstPresentationTimeUs = it
        }
        val clipDuration = clipDurationUs.coerceAtLeast(1L)
        val duration = flashDurationUs.coerceAtLeast(1L).coerceAtMost(clipDuration)
        val time = (presentationTimeUs - origin).coerceIn(0L, clipDuration)
        val progress = if (incoming) {
            (1f - smoothRenderTransitionProgress(time.toFloat() / duration.toFloat())).coerceIn(0f, 1f)
        } else {
            val start = (clipDuration - duration).coerceAtLeast(0L)
            smoothRenderTransitionProgress((time - start).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        }
        // Match preview's fixed 0.78 white-flash opacity exactly.
        paint.alpha = (255f * 0.78f * progress).toInt()
        if (paint.alpha > 0) {
            canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)
        }
    }
}
