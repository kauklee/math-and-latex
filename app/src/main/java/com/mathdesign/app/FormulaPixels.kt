package com.mathdesign.app

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Image preparation for the RapidLaTeX OCR models. All coordinates are local pixels. */
internal class FormulaPixels(val width: Int, val height: Int, val data: IntArray) {
    private fun resize(w: Int, h: Int): FormulaPixels {
        if (w == width && h == height) return this
        val result = IntArray(w * h)
        for (y in 0 until h) {
            val sy = ((y + .5) * height / h - .5).coerceIn(0.0, height - 1.0)
            val y0 = floor(sy).toInt()
            val y1 = min(y0 + 1, height - 1)
            val fy = sy - y0
            for (x in 0 until w) {
                val sx = ((x + .5) * width / w - .5).coerceIn(0.0, width - 1.0)
                val x0 = floor(sx).toInt()
                val x1 = min(x0 + 1, width - 1)
                val fx = sx - x0
                val top = data[y0 * width + x0] * (1 - fx) + data[y0 * width + x1] * fx
                val bottom = data[y1 * width + x0] * (1 - fx) + data[y1 * width + x1] * fx
                result[y * w + x] = (top * (1 - fy) + bottom * fy).roundToInt().coerceIn(0, 255)
            }
        }
        return FormulaPixels(w, h, result)
    }

    private fun padTo(w: Int, h: Int): FormulaPixels {
        if (w == width && h == height) return this
        val result = IntArray(w * h) { 255 }
        for (y in 0 until height) data.copyInto(result, y * w, y * width, (y + 1) * width)
        return FormulaPixels(w, h, result)
    }

    private fun inkBox(): FormulaPixels {
        val low = data.minOrNull() ?: 0
        val high = data.maxOrNull() ?: 0
        require(high > low) { "No equation is visible in the crop." }
        val normalized = IntArray(data.size) { (data[it] - low) * 255 / (high - low) }
        val invert = normalized.average() <= 128
        var left = width; var top = height; var right = -1; var bottom = -1
        for (y in 0 until height) for (x in 0 until width) {
            val i = y * width + x
            if (invert) normalized[i] = 255 - normalized[i]
            if (normalized[i] < 128) {
                left = min(left, x); right = max(right, x)
                top = min(top, y); bottom = max(bottom, y)
            }
        }
        require(right >= left && bottom >= top) { "No equation is visible in the crop." }
        val w = right - left + 1; val h = bottom - top + 1
        val paddedW = ((w + 31) / 32) * 32
        val paddedH = ((h + 31) / 32) * 32
        val result = IntArray(paddedW * paddedH) { 255 }
        for (y in 0 until h) normalized.copyInto(result, y * paddedW,
            (top + y) * width + left, (top + y) * width + right + 1)
        return FormulaPixels(paddedW, paddedH, result)
    }

    private fun fit(): FormulaPixels {
        val scale = max(width / 672.0, height / 192.0)
        val resized = if (scale > 1) resize((width / scale).toInt().coerceAtLeast(1),
            (height / scale).toInt().coerceAtLeast(1)) else this
        return resized.padTo(max(32, resized.width), max(32, resized.height))
    }

    fun normalized(): FloatArray = FloatArray(data.size) { (data[it] / 255f - .7931f) / .1738f }

    companion object {
        fun fromArgb(width: Int, height: Int, colors: IntArray): FormulaPixels {
            require(width > 0 && height > 0 && colors.size == width * height)
            return FormulaPixels(width, height, IntArray(colors.size) { i ->
                val c = colors[i]
                val alpha = (c ushr 24 and 255) / 255.0
                val gray = .299 * (c ushr 16 and 255) + .587 * (c ushr 8 and 255) + .114 * (c and 255)
                (gray * alpha + 255 * (1 - alpha)).roundToInt().coerceIn(0, 255)
            })
        }

        fun prepare(image: FormulaPixels, chooseBucket: (FormulaPixels) -> Int): FormulaPixels {
            val input = image.inkBox().fit()
            var w = input.width
            var h = input.height
            var ratio = 1.0
            var prepared = input
            repeat(10) {
                h = (h * ratio).toInt().coerceIn(1, 2048)
                prepared = input.resize(w, h).fit().inkBox()
                val target = (chooseBucket(prepared) + 1) * 32
                require(target in 32..672) { "Invalid image size prediction." }
                if (target == prepared.width) return prepared
                w = target
                ratio = target.toDouble() / prepared.width
            }
            return prepared
        }
    }
}
