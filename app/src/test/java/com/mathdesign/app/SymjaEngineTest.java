package com.mathdesign.app;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SymjaEngineTest {
    @Test public void evaluatesArithmetic() {
        assertEquals("5", SymjaEngine.evaluate("2+3"));
    }
    @Test public void identifiesEquationPatterns() {
        assertTrue(SymjaEngine.identify("2*x+1", "5").startsWith("Linear equation"));
        assertTrue(SymjaEngine.identify("x^2+3*x+2", "0").startsWith("Quadratic equation"));
        assertTrue(SymjaEngine.identify("x^3", "2").startsWith("Cubic equation"));
        assertTrue(SymjaEngine.identify("x+y", "0").startsWith("Multivariable polynomial equation"));
        assertTrue(SymjaEngine.identify("Sin(x)", "0").startsWith("Non-polynomial equation"));
        assertTrue(SymjaEngine.identify("2", "2").startsWith("Constant equation"));
    }
}
