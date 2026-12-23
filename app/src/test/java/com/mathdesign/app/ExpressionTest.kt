package com.mathdesign.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class ExpressionTest {
    @Test fun acceptsCommonExportFormatting() {
        val parsed = LatexParser("\\displaystyle \\left(\\dfrac{x}{2}\\right)\\,\\leq \\operatorname{sin}(x)").parse()
        assertEquals("(\\frac{x}{2})\\le \\sin (x)", parsed.toLatex())
    }
    @Test fun structuredLatexRoundTrips() {
        val first = LatexParser("\\frac{x^{2}+1}{\\sqrt{x-1}}").parse()
        assertTrue(first.items.single() is Expr.Fraction)
        val canonical = first.toLatex()
        assertEquals(canonical, LatexParser(canonical).parse().toLatex())
    }

    @Test fun editNestedComponent() {
        val expression = LatexParser("\\frac{x}{2}").parse()
        val edited = expression.replaceAt(listOf(0, 1, 0), Expr.Symbol("3"))
        assertEquals("\\frac{x}{3}", edited.toLatex())
    }

    @Test fun invalidInputIsReported() {
        assertThrows(IllegalArgumentException::class.java) { LatexParser("\\frac{x}").parse() }
        assertThrows(IllegalArgumentException::class.java) { LatexParser("x^{2").parse() }
        assertThrows(IllegalArgumentException::class.java) { LatexParser("\\unknown{x}").parse() }
    }

    @Test fun convertsImplicitMultiplicationAndStructures() {
        assertEquals("2*x+1", SymjaSyntax.convert(LatexParser("2x+1").parse()))
        assertEquals("Sqrt(x+1)", SymjaSyntax.convert(LatexParser("\\sqrt{x+1}").parse()))
        assertEquals("(x+1)*z", SymjaSyntax.convert(LatexParser("{x+1}z").parse()))
    }
}
