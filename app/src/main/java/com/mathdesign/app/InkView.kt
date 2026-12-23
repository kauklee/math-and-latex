package com.mathdesign.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import android.widget.Toast

class InkView(context: Context) : View(context) {
    private val strokes = mutableListOf<MutableList<FloatArray>>()
    private var active: MutableList<FloatArray>? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xff087f75.toInt()
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 3f * resources.displayMetrics.density
    }
    var onChanged: (() -> Unit)? = null
    fun clearInk() { strokes.clear(); active = null; invalidate(); onChanged?.invoke() }
    fun undoStroke() { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex); invalidate(); onChanged?.invoke() }
    fun copyStrokes(): List<List<FloatArray>> = strokes.map { stroke -> stroke.map { it.copyOf() } }
    fun snapshot(): FloatArray {
        val values = mutableListOf<Float>()
        strokes.forEach { stroke -> stroke.forEach { p -> p.forEach { values.add(it) } }; values.add(Float.NaN) }
        return values.toFloatArray()
    }
    fun restore(values: FloatArray) {
        strokes.clear()
        var stroke = mutableListOf<FloatArray>()
        var i = 0
        while (i < values.size) {
            if (values[i].isNaN()) {
                if (stroke.isNotEmpty()) strokes.add(stroke)
                stroke = mutableListOf()
                i++
            } else if (i + 1 < values.size) {
                stroke.add(floatArrayOf(values[i], values[i+1])); i += 2
            } else break
        }
        if (stroke.isNotEmpty()) strokes.add(stroke)
        invalidate(); onChanged?.invoke()
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                if (strokes.size >= SeshatRecognizer.MAX_STROKES) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    Toast.makeText(context, "Limit reached. Recognize or clear the ink first.", Toast.LENGTH_SHORT).show()
                    return true
                }
                active = mutableListOf(floatArrayOf(event.x, event.y))
                strokes.add(active!!)
            }
            MotionEvent.ACTION_MOVE -> {
                val stroke = active ?: return true
                for (i in 0 until event.historySize) {
                    if (stroke.size < 300) stroke.add(floatArrayOf(event.getHistoricalX(i), event.getHistoricalY(i)))
                }
                if (stroke.size < 300) stroke.add(floatArrayOf(event.x, event.y))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (event.actionMasked == MotionEvent.ACTION_UP) active?.add(floatArrayOf(event.x, event.y))
                else if (active != null && strokes.lastOrNull() === active) strokes.removeAt(strokes.lastIndex)
                active = null
                parent?.requestDisallowInterceptTouchEvent(false)
                onChanged?.invoke()
            }
        }
        invalidate()
        return true
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        strokes.forEach { stroke ->
            if (stroke.isNotEmpty()) {
                if (stroke.size == 1) canvas.drawPoint(stroke[0][0], stroke[0][1], paint)
                else {
                    val path = Path()
                    path.moveTo(stroke[0][0], stroke[0][1])
                    for (i in 1 until stroke.size) path.lineTo(stroke[i][0], stroke[i][1])
                    canvas.drawPath(path, paint)
                }
            }
        }
    }
}
