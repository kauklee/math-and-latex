package com.mathdesign.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.ClipData
import android.content.Intent
import android.content.ActivityNotFoundException
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.MediaStore
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val bg = 0xfff4f3ee.toInt()
    private val paper = 0xfffffefa.toInt()
    private val ink = 0xff172d36.toInt()
    private val muted = 0xff52666b.toInt()
    private val teal = 0xff087f75.toInt()
    private val border = 0xffd6ddd7.toInt()
    private var expression: Expr = LatexParser("\\frac{x^{2}+1}{x-1}").parse()
    private val history = ArrayDeque<Expr>()
    private var penMode = false
    private var photoMode = false
    private lateinit var root: LinearLayout
    private lateinit var latexPanel: LinearLayout
    private lateinit var penPanel: LinearLayout
    private lateinit var latexTab: TextView
    private lateinit var penTab: TextView
    private lateinit var photoTab: TextView
    private lateinit var photoPanel: LinearLayout
    private lateinit var photoView: PhotoCropView
    private lateinit var photoConvert: TextView
    private var photoFile: File? = null
    private var pendingCapture: Uri? = null
    private var photoRevision = 0
    private var photoBusy = false
    private lateinit var latexInput: EditText
    private lateinit var inkView: InkView
    private lateinit var recognizeButton: TextView
    private lateinit var canvasView: ExpressionView
    private lateinit var selectionLabel: TextView
    private lateinit var editButton: TextView
    private lateinit var deleteButton: TextView
    private lateinit var parentButton: TextView
    private lateinit var undoButton: TextView
    private lateinit var result: TextView
    private lateinit var status: TextView
    private val worker = Executors.newSingleThreadExecutor()
    private val inkWorker = Executors.newSingleThreadExecutor()
    private val photoWorker = Executors.newSingleThreadExecutor()
    private var inkRevision = 0
    private var recognizing = false
    private var revision = 0

    private fun dp(n: Int) = (n * resources.displayMetrics.density).roundToInt()
    private fun shape(color: Int, radius: Int = 16, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(color); cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private fun label(s: String, size: Int, color: Int = ink, bold: Boolean = false) =
        TextView(this).apply {
            text = s; textSize = size.toFloat(); setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
    private fun LinearLayout.addFull(v: View, height: Int = -2, top: Int = 0) {
        addView(v, LinearLayout.LayoutParams(-1, if (height < 0) height else dp(height)).apply { topMargin = dp(top) })
    }
    private fun LinearLayout.addWeight(v: View, height: Int = 42, gap: Int = 0) {
        addView(v, LinearLayout.LayoutParams(0, dp(height), 1f).apply { marginStart = dp(gap) })
    }
    private fun button(s: String, primary: Boolean = false, action: () -> Unit): TextView =
        label(s, 14, if (primary) paper else teal, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), 0, dp(8), 0)
            background = shape(if (primary) teal else paper, 12, if (primary) null else border)
            isClickable = true; isFocusable = true
            setOnClickListener { action() }
        }
    private fun card() = column().apply {
        background = shape(paper, 22, border)
        setPadding(dp(18), dp(18), dp(18), dp(18))
    }
    private fun eyebrow(s: String) = label(s, 11, teal, true).apply { letterSpacing = .12f }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString("expression")?.let {
            expression = runCatching { LatexParser(it).parse() }.getOrDefault(expression)
        }
        root = column().apply {
            setBackgroundColor(bg)
            setPadding(dp(20), dp(12), dp(20), dp(24))
        }
        root.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            v.setPadding(dp(20) + insets.systemWindowInsetLeft, dp(12) + insets.systemWindowInsetTop,
                dp(20) + insets.systemWindowInsetRight, dp(24) + insets.systemWindowInsetBottom)
            insets
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(root); isVerticalScrollBarEnabled = false }
        setContentView(scroll)
        buildHeader()
        buildInput()
        buildCanvas()
        setMode(savedInstanceState?.getBoolean("pen") ?: false, savedInstanceState?.getBoolean("photo") ?: false)
        savedInstanceState?.getString("draft")?.let { latexInput.setText(it) }
        savedInstanceState?.getFloatArray("ink")?.let { inkView.restore(it) }
        pendingCapture = savedInstanceState?.getString("capture")?.let(Uri::parse)
        val crop = savedInstanceState?.getFloatArray("crop")
        savedInstanceState?.getString("photoFile")?.let { name ->
            val restored = PhotoImages.restore(this, name)
            if (restored != null) {
                photoFile = restored.first
                photoView.bitmap = restored.second
                if (crop != null && crop.size == 4) photoView.setCrop(RectF(crop[0], crop[1], crop[2], crop[3]))
                updatePhotoButton()
            }
        }
        updateSelection()
    }

    private fun buildHeader() {
        val header = row()
        val mark = object : View(this) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: Canvas) {
                p.color = teal
                c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), dp(15).toFloat(), dp(15).toFloat(), p)
                p.color = paper
                p.typeface = Typeface.create("serif", Typeface.ITALIC)
                p.textSize = dp(31).toFloat()
                c.drawText("ƒ", dp(11).toFloat(), dp(35).toFloat(), p)
                c.drawCircle(dp(35).toFloat(), dp(13).toFloat(), dp(2).toFloat(), p)
            }
        }
        header.addView(mark, dp(48), dp(48))
        val title = column().apply {
            addFull(label("MathDesign", 25, ink, true))
            addFull(label("Expression workspace", 13, muted))
        }
        header.addView(title, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(12) })
        root.addFull(header)
        root.addFull(label("Create an expression", 28, ink, true), top = 22)
        root.addFull(label("Type, write, or photograph an equation.", 15, muted), top = 4)
    }

    private fun buildInput() {
        val panel = card()
        panel.addFull(eyebrow("01  INPUT"))
        val tabs = row().apply { background = shape(bg, 14); setPadding(dp(4), dp(4), dp(4), dp(4)) }
        latexTab = button("LaTeX") { setMode(false) }
        penTab = button("Pen input") { setMode(true) }
        photoTab = button("Photo") { setMode(false, true) }
        tabs.addWeight(latexTab, 40); tabs.addWeight(penTab, 40, 4); tabs.addWeight(photoTab, 40, 4)
        panel.addFull(tabs, top = 12)
        latexPanel = column()
        latexPanel.addFull(label("LaTeX expression", 14, ink, true), top = 14)
        latexInput = EditText(this).apply {
            typeface = Typeface.MONOSPACE; textSize = 15f; setTextColor(ink)
            background = shape(bg, 12, border)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            minLines = 2; maxLines = 4
            gravity = Gravity.TOP or Gravity.START
            hint = "e.g. \\frac{x^2+1}{x-1}"
            setText(expression.toLatex()); setSelection(length())
        }
        latexPanel.addFull(latexInput, top = 7)
        val examples = row()
        listOf("Fraction" to "\\frac{x^2+1}{x-1}", "Power" to "x^{3}+2x", "Root" to "\\sqrt{x+4}").forEachIndexed { i, pair ->
            examples.addWeight(button(pair.first) { latexInput.setText(pair.second); latexInput.setSelection(latexInput.length()) }, 34, if (i == 0) 0 else 6)
        }
        latexPanel.addFull(examples, top = 8)
        latexPanel.addFull(button("Update canvas", true) {
            try {
                val parsed = LatexParser(latexInput.text.toString()).parse()
                require(parsed.items.isNotEmpty()) { "Enter an expression first" }
                commit(parsed)
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(latexInput.windowToken, 0)
                latexInput.clearFocus()
            } catch (e: IllegalArgumentException) { latexInput.error = e.message ?: "Invalid LaTeX" }
        }, 44, 12)
        panel.addFull(latexPanel)

        penPanel = column()
        penPanel.addFull(label("Write the whole equation with your pen. Seshat converts it to LaTeX for review.", 14, muted), top = 14)
        inkView = InkView(this).apply {
            background = shape(bg, 12, border)
            contentDescription = "Handwriting area"
        }
        penPanel.addFull(inkView, 290, 8)
        val inkActions = row()
        inkActions.addWeight(button("Undo stroke") { inkView.undoStroke() }, 40)
        inkActions.addWeight(button("Clear") { inkView.clearInk() }, 40, 6)
        penPanel.addFull(inkActions, top = 8)
        recognizeButton = button("Recognize equation", true) { recognizeInk() }
        penPanel.addFull(recognizeButton, 44, 8)
        inkView.onChanged = { inkRevision++; updateInkButton() }
        updateInkButton()
        panel.addFull(penPanel)
        photoPanel = column()
        photoPanel.addFull(label("Take or choose a photo of one equation. Drag over the image to crop it. Recognition runs on this device.", 14, muted), top = 14)
        val sources = row()
        sources.addWeight(button("Take photo") { takePhoto() }, 42)
        sources.addWeight(button("Choose photo") { choosePhoto() }, 42, 6)
        photoPanel.addFull(sources, top = 8)
        photoView = PhotoCropView(this).apply {
            background = shape(bg, 12, border)
            contentDescription = "Photo preview and crop selection"
        }
        photoPanel.addFull(photoView, 240, 8)
        val photoActions = row()
        photoActions.addWeight(button("Reset crop") { photoView.resetCrop() }, 38)
        photoPanel.addFull(photoActions, top = 8)
        photoConvert = button("Convert photo to LaTeX", true) { recognizePhoto() }
        photoPanel.addFull(photoConvert, 44, 8)
        updatePhotoButton()
        panel.addFull(photoPanel)
        root.addFull(panel, top = 18)
    }

    private fun buildCanvas() {
        val panel = card()
        val heading = row()
        val headingText = column().apply {
            addFull(eyebrow("02  CANVAS"))
            addFull(label("Expression canvas", 21, ink, true), top = 3)
        }
        heading.addView(headingText, LinearLayout.LayoutParams(0, -2, 1f))
        undoButton = button("Undo") { undoEdit() }
        heading.addView(undoButton, dp(68), dp(36))
        panel.addFull(heading)
        val board = GridBoard(this).apply { background = shape(0xfff5f8f3.toInt(), 16, border) }
        canvasView = ExpressionView(this)
        board.addView(canvasView, -1, -1)
        canvasView.onSelect = { updateSelection() }
        panel.addFull(board, 174, 12)
        panel.addFull(label("Tap a symbol or a fraction bar to select a component.", 13, muted), top = 8)
        selectionLabel = label("No component selected", 14, ink, true)
        panel.addFull(selectionLabel, top = 14)
        val tools = row()
        editButton = button("Edit") { editSelection() }
        deleteButton = button("Delete") { deleteSelection() }
        parentButton = button("Parent") {
            val path = canvasView.selected
            if (path != null && path.isNotEmpty()) { canvasView.selected = path.dropLast(1); updateSelection() }
        }
        tools.addWeight(editButton); tools.addWeight(deleteButton, 42, 6); tools.addWeight(parentButton, 42, 6)
        panel.addFull(tools, top = 7)
        panel.addFull(label("Insert or wrap selection", 14, ink, true), top = 14)
        val inserts = row()
        inserts.addWeight(button("Fraction") { wrap("fraction") })
        inserts.addWeight(button("Power") { wrap("power") }, 42, 6)
        inserts.addWeight(button("Root") { wrap("root") }, 42, 6)
        panel.addFull(inserts, top = 7)
        panel.addFull(button("Evaluate with Symja", true) { evaluate() }, 44, 14)
        panel.addFull(button("Identify pattern with Symja") { identifyPattern() }, 42, 6)
        status = label("", 13, muted)
        result = label("", 16, ink).apply { setTextIsSelectable(true) }
        panel.addFull(status, top = 8)
        panel.addFull(result, top = 3)
        canvasView.expression = expression
        root.addFull(panel, top = 16)
    }

    private inner class GridBoard(context: Context) : android.widget.FrameLayout(context) {
        private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xffdfe9df.toInt(); strokeWidth = 1f }
        override fun dispatchDraw(canvas: Canvas) {
            canvas.save()
            val clip = android.graphics.Path().apply {
                addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), dp(16).toFloat(), dp(16).toFloat(), android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clip)
            val step = dp(20).coerceAtLeast(1)
            for (x in step until width step step) canvas.drawLine(x.toFloat(), 0f, x.toFloat(), height.toFloat(), grid)
            for (y in step until height step step) canvas.drawLine(0f, y.toFloat(), width.toFloat(), y.toFloat(), grid)
            super.dispatchDraw(canvas)
            canvas.restore()
        }
    }

    private fun setMode(pen: Boolean, photo: Boolean = false) {
        penMode = pen && !photo
        photoMode = photo
        latexPanel.visibility = if (!penMode && !photo) View.VISIBLE else View.GONE
        penPanel.visibility = if (penMode) View.VISIBLE else View.GONE
        photoPanel.visibility = if (photo) View.VISIBLE else View.GONE
        listOf(latexTab to (!penMode && !photo), penTab to penMode, photoTab to photo).forEach { (tab, active) ->
            tab.background = shape(if (active) teal else paper, 10, if (active) null else border)
            tab.setTextColor(if (active) paper else teal)
            tab.isSelected = active
        }
    }

    private fun takePhoto() {
        if (photoBusy) return
        val uri = CaptureProvider.create(this)
        pendingCapture = uri
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, uri)
            clipData = ClipData.newRawUri("Equation photo", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        try {
            startActivityForResult(intent, 201)
        } catch (_: ActivityNotFoundException) {
            CaptureProvider.file(this, uri).delete()
            pendingCapture = null
            Toast.makeText(this, "No camera app is available.", Toast.LENGTH_LONG).show()
        }
    }

    private fun choosePhoto() {
        if (photoBusy) return
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        try { startActivityForResult(intent, 202) }
        catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No photo picker is available.", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Uses the platform activity result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 201) {
            val uri = pendingCapture ?: return
            pendingCapture = null
            if (resultCode == RESULT_OK) loadPhoto(uri, true)
            else {
                revokeUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                CaptureProvider.file(this, uri).delete()
            }
        } else if (requestCode == 202 && resultCode == RESULT_OK) {
            data?.data?.let { loadPhoto(it, false) }
        }
    }

    private fun loadPhoto(uri: Uri, capture: Boolean) {
        val current = ++photoRevision
        photoBusy = true
        updatePhotoButton()
        photoWorker.execute {
            val loaded = runCatching {
                val bitmap = PhotoImages.load(applicationContext, uri)
                PhotoImages.save(applicationContext, bitmap) to bitmap
            }
            if (capture) {
                revokeUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                CaptureProvider.file(applicationContext, uri).delete()
            }
            runOnUiThread {
                if (isFinishing || isDestroyed || current != photoRevision) {
                    loaded.getOrNull()?.first?.delete()
                    return@runOnUiThread
                }
                photoBusy = false
                loaded.fold(onSuccess = { (file, bitmap) ->
                    photoFile?.delete()
                    photoFile = file
                    photoView.bitmap = bitmap
                }, onFailure = {
                    Toast.makeText(this, "Unable to open photo: ${it.message}", Toast.LENGTH_LONG).show()
                })
                updatePhotoButton()
            }
        }
    }

    private fun updatePhotoButton() {
        photoConvert.isEnabled = !photoBusy && photoView.bitmap != null
        photoConvert.alpha = if (photoConvert.isEnabled) 1f else .5f
        photoConvert.text = if (photoBusy) "Processing…" else "Convert photo to LaTeX"
    }

    private fun recognizePhoto() {
        val bitmap = photoView.bitmap ?: return
        if (photoBusy) return
        val crop = photoView.crop()
        val current = ++photoRevision
        photoBusy = true
        updatePhotoButton()
        photoWorker.execute {
            val answer = runCatching {
                FormulaOcr.recognize(applicationContext, PhotoImages.crop(bitmap, crop))
            }
            runOnUiThread {
                if (isFinishing || isDestroyed || current != photoRevision) return@runOnUiThread
                photoBusy = false
                updatePhotoButton()
                if (!photoMode) return@runOnUiThread
                answer.fold(onSuccess = { reviewEquation(it, fromPhoto = true) }, onFailure = {
                    AlertDialog.Builder(this).setTitle("Photo conversion failed")
                        .setMessage(it.message ?: "Check the crop and try again.")
                        .setPositiveButton("OK", null).show()
                })
            }
        }
    }

    private fun commit(next: Expr): Boolean {
        try {
            LatexParser(next.toLatex()).parse()
        } catch (e: IllegalArgumentException) {
            Toast.makeText(this, e.message ?: "Expression is too complex", Toast.LENGTH_LONG).show()
            return false
        }
        history.addLast(expression)
        if (history.size > 50) history.removeFirst()
        showExpression(next)
        return true
    }
    private fun showExpression(next: Expr) {
        expression = next; revision++
        canvasView.expression = next
        latexInput.setText(next.toLatex()); latexInput.setSelection(latexInput.length())
        status.text = ""; result.text = ""
        updateSelection()
    }
    private fun undoEdit() {
        if (history.isNotEmpty()) showExpression(history.removeLast())
    }
    private fun updateSelection() {
        val path = canvasView.selected
        selectionLabel.text = if (path == null) "No component selected" else {
            val name = when (expression.at(path)) {
                is Expr.Symbol -> "Symbol"
                is Expr.Fraction -> "Fraction"
                is Expr.Power -> "Power"
                is Expr.Root -> "Root"
                is Expr.Row -> "Group"
            }
            name + " selected"
        }
        editButton.isEnabled = path != null
        deleteButton.isEnabled = path != null
        parentButton.isEnabled = path != null && path.isNotEmpty()
        undoButton.isEnabled = history.isNotEmpty()
        listOf(editButton, deleteButton, parentButton, undoButton).forEach { it.alpha = if (it.isEnabled) 1f else .45f }
    }

    private fun editSelection() {
        val path = canvasView.selected ?: return
        val field = EditText(this).apply {
            setText(expression.at(path).toLatex()); typeface = Typeface.MONOSPACE
            setSelection(length())
        }
        val dialog = AlertDialog.Builder(this).setTitle("Edit component")
            .setView(field).setNegativeButton("Cancel", null).setPositiveButton("Apply", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                try {
                    val parsed = LatexParser(field.text.toString()).parse()
                    if (commit(expression.replaceAt(path, if (parsed.items.size == 1) parsed.items[0] else parsed))) dialog.dismiss()
                } catch (e: IllegalArgumentException) { field.error = e.message }
            }
        }
        dialog.show()
    }

    private fun deleteSelection() {
        val path = canvasView.selected ?: return
        val next = if (path.isEmpty()) Expr.Row(emptyList()) else {
            val parentPath = path.dropLast(1)
            val parent = expression.at(parentPath)
            if (parent is Expr.Row) expression.replaceAt(parentPath, Expr.Row(parent.items.filterIndexed { i, _ -> i != path.last() }))
            else expression.replaceAt(path, Expr.Row(emptyList()))
        }
        commit(next)
    }
    private fun append(node: Expr) {
        val items = (expression as? Expr.Row)?.items ?: listOf(expression)
        commit(Expr.Row(items + node))
    }
    private fun wrap(kind: String) {
        val path = canvasView.selected
        val base = if (path != null) expression.at(path) else Expr.Symbol("x")
        val wrapped = when (kind) {
            "fraction" -> Expr.Fraction(base, Expr.Symbol("2"))
            "power" -> Expr.Power(base, Expr.Symbol("2"))
            else -> Expr.Root(base)
        }
        if (path != null) commit(expression.replaceAt(path, wrapped)) else append(wrapped)
    }
    private fun updateInkButton() {
        val enabled = !recognizing && inkView.snapshot().isNotEmpty()
        recognizeButton.isEnabled = enabled
        recognizeButton.alpha = if (enabled) 1f else .5f
        recognizeButton.text = if (recognizing) "Recognizing…" else "Recognize equation"
    }

    private fun recognizeInk() {
        if (recognizing) return
        val strokes = inkView.copyStrokes()
        if (strokes.isEmpty()) return
        val current = inkRevision
        recognizing = true
        updateInkButton()
        inkWorker.execute {
            val answer = runCatching { SeshatRecognizer.recognize(applicationContext, strokes) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                recognizing = false
                updateInkButton()
                if (current != inkRevision || !penMode) return@runOnUiThread
                val latex = answer.getOrElse {
                    val message = it.message ?: "Seshat could not recognize this equation."
                    AlertDialog.Builder(this).setTitle("Seshat recognition unavailable")
                        .setMessage(message).setPositiveButton("OK", null).show()
                    return@runOnUiThread
                }
                if (latex.isNotBlank()) reviewEquation(latex)
            }
        }
    }

    private fun reviewEquation(latex: String, fromPhoto: Boolean = false) {
        val contents = column().apply { setPadding(dp(22), dp(8), dp(22), 0) }
        contents.addFull(label("Check the preview and correct the LaTeX if needed.", 14, muted))
        val preview = ExpressionView(this).apply { background = shape(bg, 12, border) }
        contents.addFull(preview, 112, 8)
        val field = EditText(this).apply {
            setText(latex); typeface = Typeface.MONOSPACE
            minLines = 2; maxLines = 4
            gravity = Gravity.TOP or Gravity.START
        }
        contents.addFull(field, top = 4)
        val pattern = label("Analyzing pattern…", 14, muted)
        contents.addFull(pattern, top = 8)
        val handler = android.os.Handler(mainLooper)
        var version = 0
        fun schedulePattern() {
            val current = ++version
            pattern.text = "Analyzing pattern…"
            handler.postDelayed({
                if (current == version && field.isAttachedToWindow && !worker.isShutdown) {
                    val parsed = runCatching { LatexParser(field.text.toString()).parse() }.getOrNull()
                    if (parsed == null || parsed.items.isEmpty()) pattern.text = "Pattern unavailable"
                    else worker.execute {
                        val name = patternName(parsed)
                        runOnUiThread {
                            if (current == version && field.isAttachedToWindow) pattern.text = name
                        }
                    }
                }
            }, 500)
        }
        fun refreshPreview() {
            val parsed = runCatching { LatexParser(field.text.toString()).parse() }
            if (parsed.isSuccess) {
                preview.expression = parsed.getOrThrow()
                field.error = null
            } else {
                preview.expression = Expr.Row(emptyList())
                field.error = parsed.exceptionOrNull()?.message
            }
        }
        refreshPreview()
        field.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                refreshPreview()
                schedulePattern()
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        val builder = AlertDialog.Builder(this).setTitle("Review equation").setView(contents)
            .setNegativeButton("Cancel", null).setPositiveButton("Replace canvas", null)
        if (fromPhoto) builder.setNeutralButton("LaTeX editor") { _, _ ->
            setMode(false)
            latexInput.setText(field.text.toString())
            latexInput.setSelection(latexInput.length())
        }
        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                try {
                    val parsed = LatexParser(field.text.toString()).parse()
                    require(parsed.items.isNotEmpty()) { "Enter an expression" }
                    if (commit(parsed)) {
                        if (fromPhoto) {
                            photoFile?.delete()
                            photoFile = null
                            photoView.bitmap = null
                            updatePhotoButton()
                            setMode(false)
                        } else inkView.clearInk()
                        dialog.dismiss()
                    }
                } catch (e: IllegalArgumentException) { field.error = e.message }
            }
        }
        dialog.show()
        schedulePattern()
    }

    private fun patternName(expr: Expr): String = try {
        SymjaSyntax.identify(expr)
    } catch (e: Exception) {
        "Pattern unavailable: " + (e.message ?: "invalid expression")
    } catch (e: LinkageError) {
        "Symja could not load on this device."
    }

    private fun identifyPattern() {
        val current = revision
        val input = expression
        status.text = "Analyzing pattern…"; result.text = ""
        worker.execute {
            val name = patternName(input)
            runOnUiThread {
                if (!isFinishing && !isDestroyed && revision == current) {
                    status.text = "Symja pattern"; result.text = name
                }
            }
        }
    }

    private fun evaluate() {
        val syntax = try {
            require(expression.toLatex().length <= 160) { "Expression is too long to evaluate" }
            SymjaSyntax.convert(expression)
        } catch (e: IllegalArgumentException) {
            status.text = e.message; result.text = ""; return
        }
        val current = revision
        status.text = "Evaluating…"; result.text = ""
        worker.execute {
            val answer = try { SymjaEngine.evaluate(syntax) } catch (e: Exception) {
                "Unable to evaluate: " + (e.message ?: "invalid expression")
            } catch (e: LinkageError) { "Symja could not load on this device." }
            runOnUiThread {
                if (!isFinishing && !isDestroyed && revision == current) {
                    status.text = "Symja result"; result.text = answer
                }
            }
        }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("expression", expression.toLatex())
        outState.putString("draft", latexInput.text.toString())
        outState.putBoolean("pen", penMode)
        outState.putBoolean("photo", photoMode)
        outState.putFloatArray("ink", inkView.snapshot())
        outState.putString("capture", pendingCapture?.toString())
        outState.putString("photoFile", photoFile?.name)
        val crop = photoView.crop()
        outState.putFloatArray("crop", floatArrayOf(crop.left, crop.top, crop.right, crop.bottom))
    }
    override fun onDestroy() {
        worker.shutdownNow(); inkWorker.shutdownNow(); photoWorker.shutdownNow()
        super.onDestroy()
    }
}
