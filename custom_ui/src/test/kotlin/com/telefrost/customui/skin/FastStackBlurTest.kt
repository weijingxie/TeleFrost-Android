package com.telefrost.customui.skin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FastStackBlurTest {

    @Test
    fun uniformColorBuffer_remainsUnchangedAfterBlur() {
        val w = 32
        val h = 32
        val solidColor = 0xFF4A90E2.toInt()
        val pixels = IntArray(w * h) { solidColor }

        FastStackBlur.blurPixelsInPlace(pixels, w, h, radius = 6)

        for (px in pixels) {
            assertEquals(solidColor, px)
        }
    }

    @Test
    fun highContrastSplitBuffer_smoothsBoundaryAndPreservesOpaqueAlpha() {
        val w = 40
        val h = 20
        val pixels = IntArray(w * h) { index ->
            val x = index % w
            if (x < w / 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }

        FastStackBlur.blurPixelsInPlace(pixels, w, h, radius = 5)

        val midRow = 10 * w
        val leftEdgeRed = (pixels[midRow + 0] shr 16) and 0xFF
        val boundaryRed = (pixels[midRow + (w / 2)] shr 16) and 0xFF
        val rightEdgeRed = (pixels[midRow + (w - 1)] shr 16) and 0xFF

        assertTrue("Expected smooth transition across boundary, got L=$leftEdgeRed M=$boundaryRed R=$rightEdgeRed",
            leftEdgeRed < boundaryRed && boundaryRed < rightEdgeRed
        )
        assertEquals(0xFF, (pixels[midRow + (w / 2)] ushr 24) and 0xFF)
    }

    @Test
    fun degenerateInputs_doNotThrow() {
        FastStackBlur.blurPixelsInPlace(IntArray(1) { 0xFFFFFFFF.toInt() }, 1, 1, 4)
        FastStackBlur.blurPixelsInPlace(IntArray(16), 4, 4, 0)
        FastStackBlur.blurPixelsInPlace(IntArray(2), 4, 4, 3)
    }
}
