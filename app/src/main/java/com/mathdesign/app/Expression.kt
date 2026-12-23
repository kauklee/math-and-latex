package com.mathdesign.app

sealed interface Expr {
    data class Row(val items: List<Expr>) : Expr
    data class Symbol(val latex: String, val display: String = latex) : Expr
    data class Fraction(val top: Expr, val bottom: Expr) : Expr
    data class Power(val base: Expr, val exponent: Expr) : Expr
    data class Root(val body: Expr) : Expr
}

fun Expr.children(): List<Expr> = when (this) {
    is Expr.Row -> items
    is Expr.Symbol -> emptyList()
    is Expr.Fraction -> listOf(top, bottom)
    is Expr.Power -> listOf(base, exponent)
    is Expr.Root -> listOf(body)
}

fun Expr.withChildren(children: List<Expr>): Expr = when (this) {
    is Expr.Row -> copy(items = children)
    is Expr.Symbol -> this
    is Expr.Fraction -> copy(top = children[0], bottom = children[1])
    is Expr.Power -> copy(base = children[0], exponent = children[1])
    is Expr.Root -> copy(body = children[0])
}

fun Expr.replaceAt(path: List<Int>, replacement: Expr): Expr {
    if (path.isEmpty()) return replacement
    val parts = children().toMutableList()
    val index = path.first()
    parts[index] = parts[index].replaceAt(path.drop(1), replacement)
    return withChildren(parts)
}

fun Expr.at(path: List<Int>): Expr = path.fold(this) { node, index -> node.children()[index] }

fun Expr.toLatex(): String = when (this) {
    is Expr.Row -> items.joinToString("") {
        if (it is Expr.Row) "{" + it.toLatex() + "}" else it.toLatex()
    }
    is Expr.Symbol -> if (latex.startsWith("\\") && latex.drop(1).all { it.isLetter() }) "$latex " else latex
    is Expr.Fraction -> "\\frac{${top.toLatex()}}{${bottom.toLatex()}}"
    is Expr.Power -> "{${base.toLatex()}}^{${exponent.toLatex()}}"
    is Expr.Root -> "\\sqrt{${body.toLatex()}}"
}

/** Small, deliberately explicit LaTeX grammar for editable math. */
class LatexParser(private val source: String) {
    private var pos = 0
    private val symbols = mapOf(
        "times" to "×", "cdot" to "·", "div" to "÷", "le" to "≤", "ge" to "≥",
        "neq" to "≠", "pi" to "π", "theta" to "θ", "alpha" to "α", "beta" to "β",
        "infty" to "∞", "sin" to "sin", "cos" to "cos", "tan" to "tan", "log" to "log",
        "ln" to "ln", "delta" to "δ", "lambda" to "λ", "mu" to "μ", "sigma" to "σ",
        "omega" to "ω", "partial" to "∂", "sum" to "∑", "int" to "∫", "pm" to "±"
    )

    fun parse(): Expr.Row {
        require(source.length <= 1000) { "Expression is too long" }
        val result = row(false, 0)
        require(pos == source.length) { "Unexpected closing brace at ${pos + 1}" }
        return result
    }

    private fun spaces() { while (pos < source.length && source[pos].isWhitespace()) pos++ }

    private fun row(group: Boolean, depth: Int): Expr.Row {
        require(depth < 32) { "Expression is nested too deeply" }
        val items = mutableListOf<Expr>()
        while (true) {
            spaces()
            if (pos >= source.length || source[pos] == '}') break
            if (source[pos] == '\\' && pos + 1 < source.length && source[pos + 1] in ",;! ") {
                pos += 2
                continue
            }
            val style = listOf("\\displaystyle", "\\textstyle").firstOrNull {
                source.startsWith(it, pos) && (pos + it.length == source.length || !source[pos + it.length].isLetter())
            }
            if (style != null) { pos += style.length; continue }
            if (source[pos] == '^') {
                require(items.isNotEmpty()) { "A power needs a base" }
                pos++
                val base = items.removeAt(items.lastIndex)
                items.add(Expr.Power(base, argument(depth + 1)))
            } else {
                items.add(atom(depth + 1))
            }
        }
        if (group) {
            require(pos < source.length && source[pos] == '}') { "Missing closing brace" }
            pos++
        }
        return Expr.Row(items)
    }

    private fun argument(depth: Int): Expr {
        spaces()
        require(pos < source.length && source[pos] != '}') { "Missing argument" }
        return atom(depth)
    }

    private fun atom(depth: Int): Expr {
        require(depth < 32) { "Expression is nested too deeply" }
        val c = source[pos++]
        if (c == '{') return row(true, depth + 1)
        if (c == '\\') {
            if (pos < source.length && source[pos] in "{}|") {
                val escaped = source[pos++].toString()
                return Expr.Symbol("\\" + escaped, escaped)
            }
            val start = pos
            while (pos < source.length && source[pos].isLetter()) pos++
            val name = source.substring(start, pos)
            return when (name) {
                "frac", "dfrac", "tfrac" -> Expr.Fraction(argument(depth + 1), argument(depth + 1))
                "sqrt" -> Expr.Root(argument(depth + 1))
                "left", "right" -> argument(depth + 1)
                "mathrm", "mathit", "mathbf" -> argument(depth + 1)
                "operatorname" -> {
                    val operator = argument(depth + 1).toLatex()
                    require(operator in setOf("sin", "cos", "tan", "log", "ln")) { "Unsupported operator: $operator" }
                    Expr.Symbol("\\" + operator, operator)
                }
                else -> {
                    val canonical = when (name) { "leq" -> "le"; "geq" -> "ge"; "ne" -> "neq"; else -> name }
                    val display = symbols[canonical] ?: throw IllegalArgumentException("Unsupported command: \\$name")
                    Expr.Symbol("\\$canonical", display)
                }
            }
        }
        require(c != '}' && c != '^' && c != '_') { "Unexpected '$c' at $pos" }
        require(c.isLetterOrDigit() || c in "+-=*/().,[]!<>|") { "Unsupported character '$c'" }
        return Expr.Symbol(c.toString(), if (c == '*') "×" else if (c == '-') "−" else c.toString())
    }

}
