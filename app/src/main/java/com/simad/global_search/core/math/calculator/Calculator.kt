package com.simad.global_search.core.math.calculator

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.*

enum class CalculationProblem {
    MISSING_OPERAND,
    DIVISION_BY_ZERO,
    NON_LINEAR,
    NO_REAL_ROOTS,
    INCONSISTENT,
    UNDERDETERMINED,
    INVALID,
}

internal class CalculationFailure(val problem: CalculationProblem) : IllegalArgumentException()

internal fun fromRealPower(
    base: MathNumber,
    exponent: MathNumber,
): PolynomialExpression {
    require(base.sign >= 0)
    return real(base.decimal().toDouble().pow(exponent.decimal().toDouble()))
}

private fun real(value: Double): PolynomialExpression {
    require(value.isFinite())
    return PolynomialExpression(
        MathNumber.fromDecimal(
            BigDecimal.valueOf(value).round(MathContext.DECIMAL64),
            exact = false,
        ),
    )
}

object Calculator {
    data class Evaluation(
        val value: String,
        val interpretation: String,
        val fraction: String? = null,
        internal val isScalar: Boolean = false,
    )

    data class Assessment(
        val results: List<Evaluation>,
        val problem: CalculationProblem? = null,
    )

    fun evaluate(input: String): String? = evaluateAll(input).firstOrNull()?.value

    fun evaluateAll(
        input: String,
    ): List<Evaluation> = assess(input = input).results

    fun assess(
        input: String,
        includePlainNumbers: Boolean = false,
    ): Assessment = assess(input, includePlainNumbers, MathNumber::display)

    private fun assess(
        input: String,
        includePlainNumbers: Boolean,
        renderScalar: (MathNumber) -> String,
    ): Assessment {
        if (input.isBlank()) return Assessment(emptyList())
        if (!includePlainNumbers && input.none { it.isDigit() || it in "+-*/%^()!√=π" } &&
            !MathInput.hasNamedOperation(input.lowercase())
        ) {
            return Assessment(emptyList())
        }
        val variants = MathInput.variants(input)
        var issue: CalculationProblem? = null
        val results = variants
            .mapNotNull { variant ->
                val text = variant.expression
                if (!includePlainNumbers && text.none { it in "+-*/x%^()!√=" } &&
                    !MathInput.hasNamedOperation(text)
                ) {
                    return@mapNotNull null
                }
                try {
                    calculate(text, renderScalar).copy(interpretation = variant.interpretation)
                } catch (failure: CalculationFailure) {
                    issue = issue ?: failure.problem
                    null
                } catch (_: IllegalArgumentException) {
                    issue = issue ?: CalculationProblem.INVALID
                    null
                } catch (_: ArithmeticException) {
                    issue = issue ?: CalculationProblem.INVALID
                    null
                }
            }.distinctBy { it.value to it.fraction }
            .take(4)
        val problem = if (results.isEmpty()) issue ?: CalculationProblem.INVALID else null
        return Assessment(results, problem)
    }

    fun numbers(input: String): List<Evaluation> = if ('=' in input) {
        emptyList()
    } else {
        assess(input = input, includePlainNumbers = true, renderScalar = MathNumber::conversionDisplay).results.filter { it.isScalar }
    }

    private fun calculate(
        input: String,
        renderScalar: (MathNumber) -> String,
    ): Evaluation {
        if ('=' !in input) {
            val expression = Parser(
                input,
                allowVariables = MathInput.looksLikeSymbolicExpression(input),
                pConstant = true,
            ).parse()
            if (expression.terms.isNotEmpty()) {
                val decimal = expression.render(fractions = false)
                val fraction = expression.render(fractions = true).takeIf {
                    it != decimal &&
                        it.length <= 512
                }
                return Evaluation(value = decimal, interpretation = "", fraction = fraction)
            }
            val value = expression.scalar
            val decimal = renderScalar(value)
            val fraction = value.fraction()?.takeIf { it.length <= 128 }
            return Evaluation(
                value = decimal,
                interpretation = "",
                fraction = fraction,
                isScalar = true,
            )
        }
        val equations = MathInput.equations(input)
        require(equations.size <= 8)
        val variables = linkedSetOf<String>()
        val rows = equations.map { equation ->
            val sides = equation.split('=')
            require(sides.size == 2)
            val left = Parser(sides[0], allowVariables = true)
            val right = Parser(sides[1], allowVariables = true)
            val difference = left.parse() - right.parse()
            variables += left.variables
            variables += right.variables
            difference
        }
        if (rows.any { it.isQuadratic }) {
            if (rows.size != 1 ||
                variables.size != 1
            ) {
                throw CalculationFailure(CalculationProblem.NON_LINEAR)
            }
            val name = variables.single()
            val roots = quadraticRoots(name, rows.single())

            fun renderRoots(useFractions: Boolean) = roots.joinToString("; ") { root ->
                "$name = ${if (useFractions) {
                    root.fraction() ?: root.display()
                } else {
                    root
                        .display()
                }}"
            }
            val decimal = renderRoots(useFractions = false)
            val fraction = renderRoots(useFractions = true).takeIf {
                it != decimal &&
                    it.length <= 512
            }
            return Evaluation(value = decimal, interpretation = "", fraction = fraction)
        }
        val solution = solveLinearSystem(variables.toList(), rows)

        fun render(useFractions: Boolean) = solution.entries.joinToString("; ") { (name, value) ->
            if (value == null) {
                "$name ∈ ℝ"
            } else {
                "$name = ${value.render(fractions = useFractions, constantFirst = true)}"
            }
        }
        val decimal = render(useFractions = false)
        val fraction = render(useFractions = true).takeIf { it != decimal && it.length <= 512 }
        return Evaluation(
            value = decimal,
            interpretation = "",
            fraction = fraction,
        )
    }

    private fun quadraticRoots(
        name: String,
        equation: PolynomialExpression,
    ): List<MathNumber> {
        val a = equation.coefficient(name, name)
        val b = equation.coefficient(name)
        val c = equation.constant
        val two = MathNumber.fromInt(2)
        val discriminant = b * b - MathNumber.fromInt(4) * a * c
        if (discriminant.sign < 0) throw CalculationFailure(CalculationProblem.NO_REAL_ROOTS)
        if (discriminant.sign == 0) return listOf(-b / (two * a))
        val squareRoot = discriminant.exactRoot(degree = 2)
            ?: real(sqrt(discriminant.decimal().toDouble())).scalar
        val signedRoot = if (b.sign < 0) -squareRoot else squareRoot
        val q = (-b - signedRoot) / two
        return listOf(q / a, c / q).sorted()
    }

    private class Parser(
        val input: String,
        val allowVariables: Boolean,
        val pConstant: Boolean = false,
    ) {
        var offset = 0
        var operations = 0
        var depth = 0
        val variables = linkedSetOf<String>()

        fun parse(): PolynomialExpression {
            val value = sum()
            whitespace()
            require(offset == input.length)
            return value
        }

        fun sum(): PolynomialExpression {
            var result = product()
            while (true) {
                result = when {
                    consume(
                        '+',
                    ) -> product().let { result + if (it.percent) result * it else it }

                    consume(
                        '-',
                    ) -> product().let { result - if (it.percent) result * it else it }

                    else -> return result
                }
            }
        }

        fun product(): PolynomialExpression {
            var result = unary()
            while (true) {
                result = when {
                    consume('*') -> result * unary()
                    consume('/') -> result / unary()
                    consumeWord("mod") -> result.remainder(unary())
                    implicitProduct() -> result * unary()
                    else -> return result
                }
            }
        }

        fun implicitProduct(): Boolean {
            whitespace()
            if (offset >= input.length ||
                (input[offset] != '(' && !input[offset].isLetter() && input[offset] != '√')
            ) {
                return false
            }
            require(++operations <= 128)
            return true
        }

        fun unary(): PolynomialExpression {
            require(++depth <= 32)
            val result = when {
                consume('+') -> unary()
                consume('-') -> -unary()
                else -> power()
            }
            depth--
            return result
        }

        fun power(): PolynomialExpression {
            var base = primary()
            while (true) {
                base = when {
                    consume('!') -> {
                        val n = base.scalar.integer()
                        require(n in 0..100)
                        PolynomialExpression(
                            (1..n).fold(MathNumber.ONE) { value, i ->
                                value * MathNumber.fromInt(i)
                            },
                        )
                    }

                    consume('%') -> {
                        whitespace()
                        if (offset < input.length &&
                            (input[offset].isDigit() || input[offset] == '(')
                        ) {
                            return base.remainder(unary())
                        }
                        PolynomialExpression(base.scalar / MathNumber.fromInt(100), percent = true)
                    }

                    else -> {
                        break
                    }
                }
            }
            return if (consume('^')) base.power(unary()) else base
        }

        fun primary(): PolynomialExpression {
            if (consume('(')) {
                val value = sum()
                require(consume(')'))
                return value
            }
            if (consume('√')) {
                val value = primary().scalar
                require(value.sign >= 0)
                return value.exactRoot(degree = 2)?.let { PolynomialExpression(it) }
                    ?: real(sqrt(value.decimal().toDouble()))
            }
            whitespace()
            if (offset == input.length) throw CalculationFailure(CalculationProblem.MISSING_OPERAND)
            if (input[offset].isLetter()) {
                val start = offset
                while (offset < input.length &&
                    (input[offset].isLetterOrDigit() || input[offset] == '_')
                ) {
                    offset++
                }
                val name = input.substring(start, offset)
                if (name == "pi" || name == "π" || (name == "p" && pConstant)) return real(PI)
                if (name == "e") return real(E)
                val atFunction = MathInput.isFunction(name) && consume('(')
                if (!atFunction) {
                    require(allowVariables && name.length <= 24)
                    variables += name
                    require(variables.size <= 8)
                    return PolynomialExpression(
                        MathNumber.ZERO,
                        mapOf(listOf(name) to MathNumber.ONE),
                    )
                }
                val values = mutableListOf(sum().scalar)
                while (consume(';')) values += sum().scalar
                require(consume(')'))
                if (name == "min") return PolynomialExpression(values.min())
                if (name == "max") return PolynomialExpression(values.max())
                require(values.size == 1)
                val value = values.single()
                val number = value.decimal().toDouble()
                return when (name) {
                    "abs" -> {
                        PolynomialExpression(if (value.sign < 0) -value else value)
                    }

                    "sqrt" -> {
                        require(number >= 0)
                        value.exactRoot(degree = 2)?.let { PolynomialExpression(it) }
                            ?: real(sqrt(number))
                    }

                    "cbrt" -> {
                        value.exactRoot(degree = 3)?.let { PolynomialExpression(it) }
                            ?: real(Math.cbrt(number))
                    }

                    "sin",
                    "cos",
                    "tan",
                    -> {
                        if (name == "tan") require(abs(cos(number)) > 1e-14)
                        val result = when (name) {
                            "sin" -> sin(number)
                            "cos" -> cos(number)
                            else -> tan(number)
                        }
                        PolynomialExpression(
                            MathNumber.fromDecimal(
                                BigDecimal
                                    .valueOf(
                                        if (abs(result) < 1e-14) {
                                            0.0
                                        } else {
                                            result
                                        },
                                    ).round(MathContext(12)),
                                exact = false,
                            ),
                        )
                    }

                    "ln" -> {
                        require(number > 0)
                        real(ln(number))
                    }

                    "log",
                    "log10",
                    -> {
                        require(number > 0)
                        real(log10(number))
                    }

                    "exp" -> {
                        real(exp(number))
                    }

                    "rad" -> {
                        real(Math.toRadians(number))
                    }

                    "floor" -> {
                        real(floor(number))
                    }

                    "ceil" -> {
                        real(ceil(number))
                    }

                    "round" -> {
                        PolynomialExpression(
                            MathNumber.fromDecimal(
                                value.decimal().setScale(
                                    0,
                                    java.math.RoundingMode.HALF_UP,
                                ),
                            ),
                        )
                    }

                    else -> {
                        throw IllegalArgumentException()
                    }
                }
            }
            val start = offset
            while (offset < input.length &&
                (input[offset].isDigit() || input[offset] == '.')
            ) {
                offset++
            }
            if (
                offset < input.length &&
                input[offset] == 'e' &&
                offset + 1 < input.length &&
                (input[offset + 1].isDigit() || input[offset + 1] in "+-")
            ) {
                offset++
                if (offset < input.length && input[offset] in "+-") offset++
                val exponent = offset
                while (offset < input.length && input[offset].isDigit()) offset++
                require(offset > exponent)
            }
            require(offset > start && offset - start <= 32)
            return PolynomialExpression(
                MathNumber.fromDecimal(input.substring(start, offset).toBigDecimal()),
            )
        }

        fun whitespace() {
            while (offset < input.length && input[offset].isWhitespace()) offset++
        }

        fun consumeWord(word: String): Boolean {
            whitespace()
            if (!input.startsWith(
                    word,
                    offset,
                )
            ) {
                return false
            }
            offset += word.length
            require(++operations <= 128)
            return true
        }

        fun consume(character: Char): Boolean {
            whitespace()
            if (offset >= input.length || input[offset] != character) return false
            require(++operations <= 128)
            offset++
            return true
        }
    }
}
