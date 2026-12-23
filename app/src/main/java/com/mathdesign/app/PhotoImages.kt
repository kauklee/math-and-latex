package com.mathdesign.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.RectF
import android.net.Uri
import java.io.File
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

object PhotoImages {
    private const val MAX_SIDE = 2048

    fun load(context: Context, uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val size = info.size
            val ratio = max(size.width, size.height).toFloat() / MAX_SIDE
            if (ratio > 1f) decoder.setTargetSize(
                (size.width / ratio).roundToInt().coerceAtLeast(1),
                (size.height / ratio).roundToInt().coerceAtLeast(1)
            )
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }

    fun save(context: Context, bitmap: Bitmap): File {
        val file = File(context.cacheDir, "photo-${UUID.randomUUID()}.png")
        try {
            file.outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Unable to save photo preview" }
            }
            return file
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }

    fun restore(context: Context, name: String): Pair<File, Bitmap>? {
        if (!name.matches(Regex("photo-[0-9a-f-]{36}\\.png"))) return null
        val file = File(context.cacheDir, name)
        val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return null
        return file to bitmap
    }

    fun crop(bitmap: Bitmap, crop: RectF): Bitmap {
        val left = floor(crop.left * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
        val top = floor(crop.top * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
        val right = ceil(crop.right * bitmap.width).toInt().coerceIn(left + 1, bitmap.width)
        val bottom = ceil(crop.bottom * bitmap.height).toInt().coerceIn(top + 1, bitmap.height)
        return Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
    }
}
