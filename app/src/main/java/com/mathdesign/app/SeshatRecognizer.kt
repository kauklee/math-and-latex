package com.mathdesign.app

import android.content.Context
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** Local Seshat recognition. Call off the UI thread. */
object SeshatRecognizer {
    const val MAX_STROKES = 48
    init { System.loadLibrary("mathdesign_seshat") }

    private external fun recognizeFiles(configPath: String, inputPath: String): String

    @Synchronized
    fun recognize(context: Context, strokes: List<List<FloatArray>>): String {
        require(strokes.isNotEmpty()) { "Write an equation first." }
        require(strokes.size <= MAX_STROKES) { "This app supports up to $MAX_STROKES strokes per request." }
        val root = File(context.filesDir, "seshat-model-v1")
        val marker = File(root, ".ready")
        if (!marker.exists()) {
            fun copyAsset(asset: String, target: File) {
                val children = context.assets.list(asset).orEmpty()
                if (children.isNotEmpty()) {
                    target.mkdirs()
                    children.forEach { copyAsset("$asset/$it", File(target, it)) }
                } else {
                    target.parentFile?.mkdirs()
                    context.assets.open(asset).use { input -> target.outputStream().use { input.copyTo(it) } }
                }
            }
            copyAsset("seshat/Config", File(root, "Config"))
            marker.writeText("1")
        }
        // Upstream config paths are relative to its working directory. Use absolute paths on Android.
        val config = File(root, "CONFIG")
        config.writeText(File(root, "Config/CONFIG").readText().replace("Config/", "${root.absolutePath}/Config/"))
        require(strokes.all { stroke -> stroke.all { it.size >= 2 && it[0].isFinite() && it[1].isFinite() } }) {
            "Invalid ink coordinates."
        }
        val points = strokes.flatten()
        require(points.isNotEmpty()) { "No valid ink points." }
        val minX = points.minOf { it[0] }; val minY = points.minOf { it[1] }
        val span = max(points.maxOf { it[0] } - minX, points.maxOf { it[1] } - minY)
        require(span > 1f) { "Write a larger equation." }
        val scale = 1000f / span
        val input = File.createTempFile("ink-", ".scgink", context.cacheDir)
        try {
            input.bufferedWriter().use { out ->
                val valid = strokes.filter { it.isNotEmpty() }
                out.appendLine("SCG_INK"); out.appendLine(valid.size.toString())
                for (stroke in valid) {
                    val coordinates = stroke.map {
                        Pair(((it[0]-minX)*scale).roundToInt(), ((it[1]-minY)*scale).roundToInt())
                    }.distinctConsecutive()
                    out.appendLine(coordinates.size.toString())
                    coordinates.forEach { (x, y) -> out.appendLine("$x $y") }
                }
            }
            val latex = recognizeFiles(config.absolutePath, input.absolutePath).trim()
            require(latex.isNotEmpty()) { "No mathematical expression was found. Try rewriting the ink." }
            return latex
        } finally { input.delete() }
    }

    private fun List<Pair<Int, Int>>.distinctConsecutive(): List<Pair<Int, Int>> =
        filterIndexed { index, point -> index == 0 || point != this[index - 1] }
}
