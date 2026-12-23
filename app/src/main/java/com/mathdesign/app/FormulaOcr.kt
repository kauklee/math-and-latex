package com.mathdesign.app

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** Bundled models are mapped directly from uncompressed APK assets. */
object FormulaOcr {
    private var model: FormulaModel? = null

    private fun load(context: Context): FormulaModel {
        val assets = context.assets
        val names = listOf("image_resizer.onnx", "encoder.onnx", "decoder.onnx")
        val buffers = names.map { name ->
            assets.openFd("formula_ocr/$name").use { descriptor ->
                descriptor.createInputStream().use { stream ->
                    stream.channel.map(FileChannel.MapMode.READ_ONLY, descriptor.startOffset, descriptor.length)
                }
            }
        }
        val json = assets.open("formula_ocr/tokenizer.json").bufferedReader().use { JSONObject(it.readText()) }
        val vocab = json.getJSONObject("model").getJSONObject("vocab")
        val tokens = MutableList(vocab.length()) { "" }
        val keys = vocab.keys()
        while (keys.hasNext()) {
            val token = keys.next()
            val index = vocab.getInt(token)
            require(index in tokens.indices) { "Invalid bundled vocabulary." }
            tokens[index] = token
        }
        return FormulaModel(buffers, tokens)
    }

    @Synchronized
    fun recognize(context: Context, bitmap: Bitmap): String {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val image = FormulaPixels.fromArgb(bitmap.width, bitmap.height, pixels)
        val engine = model ?: load(context.applicationContext).also { model = it }
        return engine.recognize(image)
    }
}
