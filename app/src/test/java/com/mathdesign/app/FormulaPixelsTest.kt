package com.mathdesign.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormulaPixelsTest {
    @Test fun cropsAndPadsToModelDimensions() {
        val colors = IntArray(100 * 50) { 0xffffffff.toInt() }
        for (y in 15 until 30) for (x in 20 until 70) colors[y * 100 + x] = 0xff000000.toInt()
        val image = FormulaPixels.fromArgb(100, 50, colors)
        val result = FormulaPixels.prepare(image) { it.width / 32 - 1 }
        assertEquals(0, result.width % 32)
        assertEquals(0, result.height % 32)
        assertTrue(result.width in 32..672 && result.height in 32..192)
        assertTrue(result.normalized().all { it.isFinite() })
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBlankImages() {
        val image = FormulaPixels.fromArgb(32, 32, IntArray(1024) { 0xffffffff.toInt() })
        FormulaPixels.prepare(image) { 0 }
    }

    @Test fun compositesTransparentPixelsOnWhite() {
        val image = FormulaPixels.fromArgb(2, 1, intArrayOf(0x00000000, 0xff000000.toInt()))
        assertEquals(255, image.data[0])
        assertEquals(0, image.data[1])
    }
}
