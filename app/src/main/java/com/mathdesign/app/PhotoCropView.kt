package com.mathdesign.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/** Drag across the image to select a new rectangular crop. Coordinates are normalized. */
class PhotoCropView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val imageBounds = RectF()
    private val selected = RectF(0f, 0f, 1f, 1f)
    private var startX = 0f
    private var startY = 0f
    private var dragging = false
    var bitmap: Bitmap? = null
        set(value) { field = value; selected.set(0f, 0f, 1f, 1f); invalidate() }

    fun crop(): RectF = RectF(selected)
    fun setCrop(rect: RectF) {
        if (rect.left >= 0 && rect.top >= 0 && rect.right <= 1 && rect.bottom <= 1 &&
            rect.width() > .02f && rect.height() > .02f) selected.set(rect)
        invalidate()
    }
    fun resetCrop() { selected.set(0f, 0f, 1f, 1f); invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val image = bitmap ?: return
        val scale = minOf(width.toFloat() / image.width, height.toFloat() / image.height)
        val w = image.width * scale
        val h = image.height * scale
        imageBounds.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        paint.color = Color.WHITE
        paint.style = Paint.Style.FILL
        canvas.drawBitmap(image, null, imageBounds, paint)
        val box = RectF(imageBounds.left + selected.left * w, imageBounds.top + selected.top * h,
            imageBounds.left + selected.right * w, imageBounds.top + selected.bottom * h)
        paint.color = 0x88000000.toInt()
        canvas.drawRect(imageBounds.left, imageBounds.top, imageBounds.right, box.top, paint)
        canvas.drawRect(imageBounds.left, box.bottom, imageBounds.right, imageBounds.bottom, paint)
        canvas.drawRect(imageBounds.left, box.top, box.left, box.bottom, paint)
        canvas.drawRect(box.right, box.top, imageBounds.right, box.bottom, paint)
        paint.color = 0xff087f75.toInt()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f * resources.displayMetrics.density
        canvas.drawRect(box, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (bitmap == null || imageBounds.isEmpty) return false
        fun x() = ((event.x - imageBounds.left) / imageBounds.width()).coerceIn(0f, 1f)
        fun y() = ((event.y - imageBounds.top) / imageBounds.height()).coerceIn(0f, 1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!imageBounds.contains(event.x, event.y)) return false
                startX = x(); startY = y(); dragging = true
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                if (!dragging) return false
                val rect = RectF(minOf(startX, x()), minOf(startY, y()), maxOf(startX, x()), maxOf(startY, y()))
                if (rect.width() > .02f && rect.height() > .02f) selected.set(rect)
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    dragging = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    performClick()
                }
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }
}
