package com.gitz.aieditor

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayPersonSegmentationEffectTest {
    @Test
    fun softAlphaKeepsConfidentBackgroundTransparentAndPersonOpaque() {
        val mask = PersonMask(
            width = 5,
            height = 1,
            confidence = floatArrayOf(0f, 0.2f, 0.5f, 0.8f, 1f)
        )

        val alpha = mask.toSoftAlpha(threshold = 0.5f, transitionWidth = 0.2f)

        assertEquals(0, alpha[0].toInt() and 0xFF)
        assertEquals(0, alpha[1].toInt() and 0xFF)
        assertEquals(127, alpha[2].toInt() and 0xFF)
        assertEquals(255, alpha[3].toInt() and 0xFF)
        assertEquals(255, alpha[4].toInt() and 0xFF)
    }

    @Test
    fun softAlphaClampsThresholdAtRangeBoundaries() {
        val mask = PersonMask(2, 1, floatArrayOf(0f, 1f))

        assertEquals(0, mask.toSoftAlpha(0f, 0.18f)[0].toInt() and 0xFF)
        assertEquals(255, mask.toSoftAlpha(1f, 0.18f)[1].toInt() and 0xFF)
    }
}
