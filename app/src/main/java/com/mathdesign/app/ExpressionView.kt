package com.mathdesign.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

class ExpressionView(context: Context) : View(context) {
    var expression: Expr = Expr.Row(emptyList())
        set(value) { field = value; selected = null; invalidate(); contentDescription = "Expression: ${value.toLatex()}" }
    var selected: List<Int>? = null
        set(value) { field = value; invalidate() }
    var onSelect: ((List<Int>) -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private data class Box(val width: Float, val above: Float, val below: Float,
        val path: List<Int>, val text: String? = null, val size: Float = 0f,
        val children: List<Placed> = emptyList(), val lines: List<FloatArray> = emptyList())
    private data class Placed(val box: Box, val x: Float, val y: Float)
    private data class Hit(val rect: RectF, val path: List<Int>)
    private val hits = mutableListOf<Hit>()
    private var scaleFactor = 1f
    private var originX = 0f
    private var baseline = 0f
    private val density get() = resources.displayMetrics.density

    private fun layout(node: Expr, size: Float, path: List<Int>): Box {
        fun child(n: Expr, i: Int, s: Float = size) = layout(n, s, path + i)
        fun placed(b: Box, x: Float, y: Float) = Placed(b, x, y)
        return when (node) {
            is Expr.Symbol -> {
                paint.typeface = if (node.display.length == 1 && node.display[0].isLetter())
                    Typeface.create("serif", Typeface.ITALIC) else Typeface.create("serif", Typeface.NORMAL)
                paint.textSize = size
                Box(paint.measureText(node.display) + size * .08f, size * .86f, size * .27f,
                    path, node.display, size)
            }
            is Expr.Row -> {
                if (node.items.isEmpty()) return Box(size * .75f, size * .86f, size * .27f,
                    path, "□", size)
                val parts = node.items.mapIndexed { i, n -> child(n, i) }
                var x = 0f
                val children = parts.map { b -> placed(b, x, 0f).also { x += b.width } }
                Box(x, parts.maxOfOrNull { it.above } ?: size * .8f,
                    parts.maxOfOrNull { it.below } ?: size * .2f, path, children = children)
            }
            is Expr.Fraction -> {
                val a = child(node.top, 0, size * .82f)
                val b = child(node.bottom, 1, size * .82f)
                val w = max(a.width, b.width) + size * .4f
                val lineY = -size * .23f
                val gap = size * .15f
                val ay = lineY - gap - a.below
                val by = lineY + gap + b.above
                Box(w, -ay + a.above, by + b.below, path,
                    children = listOf(placed(a, (w-a.width)/2, ay), placed(b, (w-b.width)/2, by)),
                    lines = listOf(floatArrayOf(0f, lineY, w, lineY)))
            }
            is Expr.Power -> {
                val a = child(node.base, 0)
                val b = child(node.exponent, 1, size * .65f)
                val y = -size * .56f
                Box(a.width + b.width, max(a.above, -y + b.above), max(a.below, y + b.below),
                    path, children = listOf(placed(a, 0f, 0f), placed(b, a.width, y)))
            }
            is Expr.Root -> {
                val b = child(node.body, 0)
                val left = size * .72f
                val top = -b.above - size * .08f
                val w = left + b.width + size * .1f
                Box(w, -top, b.below, path, children = listOf(placed(b, left, 0f)),
                    lines = listOf(floatArrayOf(0f, -size*.2f, size*.18f, -size*.3f),
                        floatArrayOf(size*.18f, -size*.3f, size*.36f, b.below*.6f),
                        floatArrayOf(size*.36f, b.below*.6f, left, top),
                        floatArrayOf(left, top, w, top)))
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        hits.clear()
        if (expression is Expr.Row && (expression as Expr.Row).items.isEmpty()) {
            paint.color = 0xff52666b.toInt()
            paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            paint.textSize = 14f * density
            val text = "Add an expression to begin"
            canvas.drawText(text, (width - paint.measureText(text)) / 2, height / 2f, paint)
            return
        }
        val box = layout(expression, 36f * density, emptyList())
        val available = (width - 32f * density).coerceAtLeast(1f)
        scaleFactor = min(1f, min(available / box.width.coerceAtLeast(1f),
            (height - 24f * density).coerceAtLeast(1f) / (box.above + box.below)))
        originX = (width - box.width * scaleFactor) / 2
        baseline = (height - (box.above + box.below) * scaleFactor) / 2 + box.above * scaleFactor
        canvas.save()
        canvas.translate(originX, baseline)
        canvas.scale(scaleFactor, scaleFactor)
        fun draw(b: Box, x: Float, y: Float) {
            val rect = RectF(x, y - b.above, x + b.width, y + b.below)
            hits.add(Hit(rect, b.path))
            if (selected == b.path) {
                paint.color = 0x3320A99B
                canvas.drawRoundRect(rect, 5f * density, 5f * density, paint)
                paint.color = 0xff087f75.toInt()
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.3f * density
                canvas.drawRoundRect(rect, 5f * density, 5f * density, paint)
                paint.style = Paint.Style.FILL
            }
            paint.color = 0xff172d36.toInt()
            if (b.text != null) {
                paint.typeface = if (b.text.length == 1 && b.text[0].isLetter())
                    Typeface.create("serif", Typeface.ITALIC) else Typeface.create("serif", Typeface.NORMAL)
                paint.textSize = b.size
                canvas.drawText(b.text, x, y, paint)
            }
            paint.strokeWidth = 1.8f * density
            b.lines.forEach { canvas.drawLine(x+it[0], y+it[1], x+it[2], y+it[3], paint) }
            b.children.forEach { draw(it.box, x+it.x, y+it.y) }
        }
        draw(box, 0f, 0f)
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val x = (event.x - originX) / scaleFactor
            val y = (event.y - baseline) / scaleFactor
            val hit = hits.asReversed().firstOrNull { it.rect.contains(x, y) }
            if (hit != null) { selected = hit.path; onSelect?.invoke(hit.path); performClick() }
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }
}
