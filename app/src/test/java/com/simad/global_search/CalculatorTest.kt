package com.simad.global_search

import com.simad.global_search.core.math.calculator.CalculationProblem
import com.simad.global_search.core.math.calculator.Calculator
import com.simad.global_search.core.math.calculator.MathInput
import com.simad.global_search.core.math.calculator.formatCalculationValue
import com.simad.global_search.core.math.calculator.scientificCalculationValue
import org.junit.Assert.*
import org.junit.Test

class CalculatorTest {
    @Test
    fun distinguishesCalculatorInputAndActionableProblems() {
        assertTrue(MathInput.looksLikeCalculation("2**"))
        assertTrue(MathInput.looksLikeCalculation("a+b=10; a-b=2"))
        assertFalse(MathInput.looksLikeCalculation("Telegram 2"))
        assertFalse(MathInput.looksLikeCalculation("8-800-555-35-35"))
        assertFalse(MathInput.looksLikeCalculation("100"))
        assertEquals(CalculationProblem.DIVISION_BY_ZERO, Calculator.assess("12/0").problem)
        assertEquals(CalculationProblem.MISSING_OPERAND, Calculator.assess("12/").problem)
        assertEquals(CalculationProblem.INCONSISTENT, Calculator.assess("a+b=2; a+b=3").problem)
        assertEquals(CalculationProblem.UNDERDETERMINED, Calculator.assess("x=x").problem)
        assertEquals(CalculationProblem.NON_LINEAR, Calculator.assess("x*y=2; x+y=3").problem)
    }

    @Test
    fun simplifiesPolynomialsAndSolvesQuadraticEquations() {
        assertEquals("5x", Calculator.evaluate("2x + 3x"))
        assertEquals("x^2 + 2x + 1", Calculator.evaluate("(x + 1)**2"))
        assertEquals("x = -3; x = 3", Calculator.evaluate("x**2 = 9"))
        assertEquals("a = -3; a = 2", Calculator.evaluate("(a+3)(a-2)=0"))
        assertEquals("x = -2", Calculator.evaluate("(x+2)**2=0"))
        assertEquals("x = -1/2; x = 1/2", Calculator.evaluateAll("4x**2=1").single().fraction)
        assertEquals(CalculationProblem.NO_REAL_ROOTS, Calculator.assess("x**2+1=0").problem)
        assertEquals(CalculationProblem.NON_LINEAR, Calculator.assess("x**3=1").problem)
    }

    @Test
    fun expressesEveryVariableInParametricSystems() {
        assertEquals("x = 3 - y; y = 3 - x", Calculator.evaluate("x+y=3"))
        assertEquals("a = 2; b = 3 - c; c = 3 - b", Calculator.evaluate("a+b+c=5; a=2"))
        assertEquals("x = 6 - 2y; y = 3 - 1/2*x", Calculator.evaluateAll("x+2y=6").single().fraction)
        val unconstrained = Calculator.evaluateAll("x+y-y=1").single()
        assertEquals("x = 1; y ∈ ℝ", unconstrained.value)
    }

    @Test
    fun formatsLongScalarValuesInScientificNotation() {
        assertEquals("≈ 6.05006E+99", scientificCalculationValue(requireNotNull(Calculator.evaluate("99**50"))))
        assertEquals("-1E+17", scientificCalculationValue("-100000000000000000"))
        assertEquals("1E-18", scientificCalculationValue("0.000000000000000001"))
        assertEquals("≈ 1E+18", scientificCalculationValue("999999999999999999"))
        assertNull(scientificCalculationValue("12.5"))
        assertNull(scientificCalculationValue("0.3333333333333333"))
        assertNull(scientificCalculationValue("x = 100000000000000000"))
    }

    @Test
    fun returnsExactFractionsWithDecimals() {
        val third = Calculator.evaluateAll("1/3").single()
        assertEquals("0.3333333333333333", third.value)
        assertEquals("1/3", third.fraction)
        assertEquals("3/5", Calculator.evaluateAll(",1 + .5").single().fraction)
        assertEquals("5/6", Calculator.evaluateAll("1/3 + 1/2").single().fraction)
        assertEquals("1/2", Calculator.evaluateAll("sqrt(1/4)").single().fraction)
        assertEquals("-1/2", Calculator.evaluateAll("cbrt(-1/8)").single().fraction)
        val root = Calculator.evaluateAll("sqrt(2)").single()
        assertNull(root.fraction)
        assertEquals("1/5", Calculator.evaluateAll("20% of 1").single().fraction)
    }

    @Test
    fun usesOrdinaryIdentifiersAndKeepsNumericInputsForConverters() {
        assertFalse(MathInput.looksLikeCalculation("ans"))
        assertNull(Calculator.evaluate("ans * 3"))
        assertEquals("ans = 3", Calculator.evaluate("2ans=6"))
        assertEquals("1/3", Calculator.numbers("1/3").single().fraction)
        assertTrue(Calculator.numbers("2x").isEmpty())
        assertTrue(Calculator.numbers("x=1").isEmpty())
    }

    @Test
    fun solvesNamedVariablesAndLinearSystems() {
        assertEquals("price = 2.5", Calculator.evaluate("2price = 5"))
        assertEquals("x2 = 4", Calculator.evaluate("x2=4"))
        assertEquals("расход = 6", Calculator.evaluate("расход/2 = 3"))
        assertEquals("a = 6; b = 4", Calculator.evaluate("a+b=10; a-b=2"))
        assertEquals("a = 6; b = 4", Calculator.evaluate("a+b=10\na-b=2"))
        assertEquals("a = 2; b = 3; c = 1", Calculator.evaluate("a + b + c = 6; b - c = 2; a = 2"))
        assertEquals("a = 2; b = 3", Calculator.evaluate("a + b = max(1;5); b = 3; 2a = 4"))
        val rational = Calculator.evaluateAll("a + b = 1; 2a = b").single()
        assertEquals("a = 1/3; b = 2/3", rational.fraction)
        assertNull(Calculator.evaluate("a + b = 2; 2a + 2b = 5"))
    }

    @Test
    fun acceptsTypingAndProgrammingOperators() {
        assertEquals("24", Calculator.evaluate("4*2**2+8"))
        assertEquals("512", Calculator.evaluate("2**3**2"))
        assertEquals("-4", Calculator.evaluate("-2**2"))
        assertEquals("0.25", Calculator.evaluate("2**-2"))
        assertEquals("9", Calculator.evaluate("(1 + 2)**2"))
        assertEquals("x = 2", Calculator.evaluate("3*x + 2**2 = 10"))
        assertEquals("16", Calculator.evaluate("2^4"))
        assertNull(Calculator.evaluate("2***3"))
        assertNull(Calculator.evaluate("2* *3"))
    }

    @Test
    fun basicArithmeticAndPrecedence() {
        assertEquals(
            "4",
            Calculator.evaluate("2+2"),
        )
        assertEquals(
            "555",
            Calculator.evaluate("15*37"),
        )
        assertEquals(
            "171.4285714285714",
            Calculator.evaluate("1200/7"),
        )
        assertEquals(
            "14",
            Calculator.evaluate("2+3*4"),
        )
        assertEquals(
            "20",
            Calculator.evaluate("(2+3)*4"),
        )
        assertEquals(
            "0.3",
            Calculator.evaluate("0.1+0.2"),
        )
        assertEquals(
            "3",
            Calculator.evaluate("1,5 × 2"),
        )
    }

    @Test
    fun multiplicationWithLatinAndCyrillicX() {
        listOf(
            "12 x 3",
            "12X3",
            "12х3",
            "12Х3",
        ).forEach {
            assertEquals(
                it,
                "36",
                Calculator.evaluate(it),
            )
        }
        assertEquals(
            "20",
            Calculator.evaluate("(2+3)x4"),
        )
        assertNull(Calculator.evaluate("x3"))
        assertNull(Calculator.evaluate("3x"))
    }

    @Test
    fun linearEquationsSupportBothSidesAndParentheses() {
        assertEquals(
            "x = 4",
            Calculator.evaluate("2x + 3 = 11"),
        )
        assertEquals(
            "x = 4",
            Calculator.evaluate("3(x - 2) = x + 2"),
        )
        assertEquals(
            "x = -3",
            Calculator.evaluate("х/2 + 1 = -0,5"),
        )
        assertEquals(
            "x = 0",
            Calculator.evaluate("-x = 0"),
        )
        assertEquals(
            "x = 2",
            Calculator.evaluate("x^1 = 2"),
        )
    }

    @Test
    fun nonlinearAmbiguousAndInvalidEquationsAreRejected() {
        listOf(
            "1/x=2",
            "x%2=1",
            "x=x",
            "x=x+1",
            "x=2=3",
            "x=",
            "=x",
            "x^999=2",
        ).forEach {
            assertNull(
                it,
                Calculator.evaluate(it),
            )
        }
    }

    @Test
    fun unaryAndExponentAreMathematical() {
        assertEquals(
            "-4",
            Calculator.evaluate("-2^2"),
        )
        assertEquals(
            "0.25",
            Calculator.evaluate("2^-2"),
        )
        assertEquals(
            "512",
            Calculator.evaluate("2^3^2"),
        )
    }

    @Test
    fun scientificFunctionsPercentagesAndNaturalOperators() {
        assertEquals(
            "3",
            Calculator.evaluate("sqrt(9)"),
        )
        assertEquals(
            "3",
            Calculator.evaluate("корень из 9"),
        )
        assertEquals(
            "1024",
            Calculator.evaluate("2 power 10"),
        )
        assertEquals(
            "12",
            Calculator.evaluate("3 умножить на 4"),
        )
        assertEquals(
            "220",
            Calculator.evaluate("200+10%"),
        )
        assertEquals(
            "180",
            Calculator.evaluate("200-10%"),
        )
        assertEquals(
            "100",
            Calculator.evaluate("50% of 200"),
        )
        assertEquals(
            "1",
            Calculator.evaluate("10 % 3"),
        )
        assertEquals(
            "120",
            Calculator.evaluate("5!"),
        )
        assertEquals(
            "2000",
            Calculator.evaluate("1e3*2"),
        )
        assertEquals(
            "10",
            Calculator.evaluate("2(3+2)"),
        )
        assertEquals(
            "4",
            Calculator.evaluate("16^0.5"),
        )
        assertEquals(
            "0",
            Calculator.evaluate("sin(pi)"),
        )
        assertEquals(
            0.5,
            Calculator.evaluate("sin(30°)")!!.toDouble(),
            1e-12,
        )
        assertEquals(
            "1",
            Calculator.evaluate("ln(e)"),
        )
        assertEquals(
            "3",
            Calculator.evaluate("log10(1000)"),
        )
        assertEquals(
            "2",
            Calculator.evaluate("min(5;2)"),
        )
        assertEquals(
            "5",
            Calculator.evaluate("max(5;2)"),
        )
        assertEquals(
            "3",
            Calculator.evaluate("abs(-3)"),
        )
    }

    @Test
    fun numberFormatsAreGroupedOrExplicitlyAmbiguous() {
        listOf("100 000", "100_000", "10 00 00", "100\u00a0000", "100\u202f000").forEach { grouped ->
            val query = "$grouped / 2"
            assertTrue(MathInput.looksLikeCalculation(query))
            assertEquals("50000", Calculator.evaluate(query))
        }
        assertEquals("50 000", formatCalculationValue("50000"))
        assertEquals("x1_000 = -1 234 567.123456", formatCalculationValue("x1_000 = -1234567.123456"))
        assertEquals("x1_000 = 2", Calculator.evaluate("2*x1_000=4"))
        assertEquals(
            "1002",
            Calculator.evaluate("1 000 + 2"),
        )
        assertEquals(
            "1235.5",
            Calculator.evaluate("1,234.5+1"),
        )
        assertEquals(
            "1235.5",
            Calculator.evaluate("1.234,5+1"),
        )
        assertEquals(
            setOf(
                "2.234",
                "1235",
            ),
            Calculator.evaluateAll("1,234+1").map { it.value }.toSet(),
        )
        assertTrue(Calculator.evaluateAll("1,234+1").all { it.interpretation.isNotBlank() })
    }

    @Test
    fun functionsRespectDomainsAndLimits() {
        listOf(
            "sqrt(-1)",
            "log(0)",
            "tan(90°)",
            "(-2)^0.5",
            "171!",
            "exp(1000)",
            "unknown(2)",
            "sin(x)=1",
        ).forEach {
            assertNull(
                it,
                Calculator.evaluate(it),
            )
        }
    }

    @Test
    fun invalidAndUnboundedExpressionsAreRejected() {
        listOf(
            "1/0",
            "alert(1)",
            "2+",
            "(2+3",
            "2 3",
            "2^999999",
            "(".repeat(100) + "1" + ")".repeat(100),
        ).forEach {
            assertNull(
                it,
                Calculator.evaluate(it),
            )
        }
        assertNull(Calculator.evaluate("12345"))
        assertNull(Calculator.evaluate("1+".repeat(1000)))
    }
}
