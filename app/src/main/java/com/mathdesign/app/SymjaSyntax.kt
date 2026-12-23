package com.mathdesign.app

/** Converts the supported visual grammar to explicit Symja multiplication. */
object SymjaSyntax {
    /** Split only at a top-level equality, preserving nested math structures. */
    fun identify(node: Expr): String {
        require(node.toLatex().length <= 160) { "Expression is too long to identify" }
        val items = (node as? Expr.Row)?.items ?: listOf(node)
        val equals = items.indices.filter { (items[it] as? Expr.Symbol)?.latex == "=" }
        require(equals.size <= 1) { "Use one equality per equation" }
        if (equals.isEmpty()) return SymjaEngine.identify(convert(node), null)
        val index = equals[0]
        require(index > 0 && index < items.lastIndex) { "Both sides of the equation are required" }
        val left = convert(Expr.Row(items.take(index)))
        val right = convert(Expr.Row(items.drop(index + 1)))
        return SymjaEngine.identify(left, right)
    }

    fun convert(node: Expr): String = when (node) {
        is Expr.Symbol -> symbol(node)
        is Expr.Fraction -> "((" + convert(node.top) + ")/(" + convert(node.bottom) + "))"
        is Expr.Power -> "((" + convert(node.base) + ")^(" + convert(node.exponent) + "))"
        is Expr.Root -> "Sqrt(" + convert(node.body) + ")"
        is Expr.Row -> row(node)
    }

    private fun symbol(s: Expr.Symbol): String = when (s.latex) {
        "\\times", "\\cdot", "*" -> "*"
        "\\div", "/" -> "/"
        "\\pi" -> "Pi"
        "\\theta" -> "theta"
        "\\alpha" -> "alpha"
        "\\beta" -> "beta"
        "\\le" -> "<="
        "\\ge" -> ">="
        "\\neq" -> "!="
        "\\sin" -> "Sin"
        "\\cos" -> "Cos"
        "\\tan" -> "Tan"
        "\\log" -> "Log"
        "\\ln" -> "Log"
        else -> {
            require(s.latex.length == 1 && (s.latex[0].isLetterOrDigit() ||
                s.latex[0] in "+-=().,!<>")) { "This symbol cannot be evaluated" }
            if (s.latex == "=") "==" else s.latex
        }
    }

    private fun row(row: Expr.Row): String {
        require(row.items.isNotEmpty()) { "Empty expression" }
        val out = StringBuilder()
        var endOperand = false
        var previousNumber = false
        var function = false
        for (item in row.items) {
            val value = if (item is Expr.Row) "(" + convert(item) + ")" else convert(item)
            val number = item is Expr.Symbol && (item.latex[0].isDigit() || item.latex == ".")
            val isFunction = item is Expr.Symbol && item.latex in setOf("\\sin", "\\cos", "\\tan", "\\log", "\\ln")
            val op = item is Expr.Symbol && value in setOf("+", "-", "*", "/", "==", "<", ">", "<=", ">=", "!=", ",")
            val close = value == ")" && item is Expr.Symbol
            val factorial = value == "!" && item is Expr.Symbol
            val open = value == "(" && item is Expr.Symbol
            if (endOperand && !op && !close && !factorial && !(number && previousNumber)) out.append('*')
            if (function && !open) throw IllegalArgumentException("Use parentheses after a function")
            out.append(value)
            endOperand = !op && !open && !isFunction
            previousNumber = number
            function = isFunction
        }
        require(!function) { "Missing function argument" }
        return out.toString()
    }
}
