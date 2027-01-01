package com.gitz.aieditor

import android.graphics.Bitmap
import android.media.Image

/**
 * Native fast path for converting MediaCodec YUV_420_888 frames to ARGB.
 * Returns null when the native library or direct plane buffers are unavailable.
 */
internal object BackgroundYuvConverter {
    private val available = try {
        System.loadLibrary("gitz_whisper")
        true
    } catch (_: Throwable) {
        false
    }

    private external fun nativeConvert(
        y: java.nio.ByteBuffer,
        u: java.nio.ByteBuffer,
        v: java.nio.ByteBuffer,
        width: Int,
        height: Int,
        cropLeft: Int,
        cropTop: Int,
        yRowStride: Int,
        yPixelStride: Int,
        uRowStride: Int,
        uPixelStride: Int,
        vRowStride: Int,
        vPixelStride: Int,
        yPosition: Int,
        uPosition: Int,
        vPosition: Int,
        outputPixels: IntArray
    ): Boolean

    private external fun nativeApplyMask(
        pixels: IntArray,
        confidence: FloatArray,
        xMap: IntArray,
        yMap: IntArray,
        width: Int,
        height: Int,
        maskWidth: Int
    ): Boolean

    fun applyMask(
        pixels: IntArray,
        confidence: FloatArray,
        xMap: IntArray,
        yMap: IntArray,
        width: Int,
        height: Int,
        maskWidth: Int
    ): Boolean {
        if (!available) return false
        return try {
            nativeApplyMask(pixels, confidence, xMap, yMap, width, height, maskWidth)
        } catch (_: Throwable) {
            false
        }
    }

    fun convert(image: Image, outputPixels: IntArray): Bitmap? {
        if (!available || image.planes.size < 3) return null
        val crop = image.cropRect
        val width = crop.width()
        val height = crop.height()
        val y = image.planes[0]
        val u = image.planes[1]
        val v = image.planes[2]
        return try {
            val converted = nativeConvert(
                y.buffer, u.buffer, v.buffer,
                width, height, crop.left, crop.top,
                y.rowStride, y.pixelStride,
                u.rowStride, u.pixelStride,
                v.rowStride, v.pixelStride,
                y.buffer.position(), u.buffer.position(), v.buffer.position(),
                outputPixels
            )
            if (!converted) return null
            Bitmap.createBitmap(outputPixels, width, height, Bitmap.Config.ARGB_8888)
        } catch (_: Throwable) {
            null
        }
    }
}
