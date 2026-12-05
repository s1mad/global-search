package com.simad.global_search.core.math.calculator

internal data class PolynomialExpression(
    val constant: MathNumber,
    val terms: Map<List<String>, MathNumber> = emptyMap(),
    val percent: Boolean = false,
) {
    val scalar: MathNumber
        get() {
            if (terms.isNotEmpty()) throw CalculationFailure(CalculationProblem.NON_LINEAR)
            return constant
        }

    val isQuadratic: Boolean get() = terms.keys.any { it.size == 2 }

    fun coefficient(vararg names: String): MathNumber = terms[names.toList()] ?: MathNumber.ZERO

    operator fun plus(other: PolynomialExpression): PolynomialExpression {
        val sum = (terms.keys + other.terms.keys).associateWith { name ->
            (terms[name] ?: MathNumber.ZERO) + (other.terms[name] ?: MathNumber.ZERO)
        }
        return PolynomialExpression(constant + other.constant, sum.filterValues { it.sign != 0 })
    }

    operator fun minus(other: PolynomialExpression) = this + -other

    operator fun unaryMinus() = scaledBy(-MathNumber.ONE).copy(percent = percent)

    operator fun times(other: PolynomialExpression): PolynomialExpression {
        if (terms.isEmpty()) return other.scaledBy(constant)
        if (other.terms.isEmpty()) return scaledBy(other.constant)
        val result = linkedMapOf<List<String>, MathNumber>()
        terms.forEach { (left, lhs) ->
            other.terms.forEach { (right, rhs) ->
                val names = (left + right).sorted()
                if (names.size > 2) throw CalculationFailure(CalculationProblem.NON_LINEAR)
                result[names] = (result[names] ?: MathNumber.ZERO) + lhs * rhs
            }
        }
        return PolynomialExpression(constant * other.constant, result) +
            scaledBy(other.constant).copy(constant = MathNumber.ZERO) +
            other.scaledBy(constant).copy(constant = MathNumber.ZERO)
    }

    operator fun div(other: PolynomialExpression) = scaledBy(MathNumber.ONE / other.scalar)

    private fun scaledBy(factor: MathNumber) = PolynomialExpression(
        constant = constant * factor,
        terms = terms.mapValues { it.value * factor }.filterValues { it.sign != 0 },
    )

    fun remainder(other: PolynomialExpression) = PolynomialExpression(scalar.remainder(other.scalar))

    fun power(other: PolynomialExpression): PolynomialExpression {
        val exponent = other.scalar
        val integer = try {
            exponent.integer()
        } catch (_: ArithmeticException) {
            return fromRealPower(scalar, exponent)
        }
        return when {
            integer == 0 -> PolynomialExpression(MathNumber.ONE)
            integer == 1 -> this
            integer == 2 && terms.isNotEmpty() -> this * this
            else -> PolynomialExpression(scalar.power(integer))
        }
    }

    fun render(
        fractions: Boolean,
        constantFirst: Boolean = false,
    ): String {
        val ordered = terms.entries.sortedWith(
            compareByDescending<Map.Entry<List<String>, MathNumber>> { it.key.size }
                .thenBy { it.key.joinToString("*") },
        )
        val parts = ordered.map { (names, value) ->
            val term = if (names.size == 2 && names[0] == names[1]) "${names[0]}^2" else names.joinToString("*")
            value to term
        }
        val number = (constant to "").takeIf { constant.sign != 0 || parts.isEmpty() }
        val items = if (constantFirst) listOfNotNull(number) + parts else parts + listOfNotNull(number)
        return buildString {
            items.forEach { (value, term) ->
                if (isNotEmpty()) {
                    append(if (value.sign < 0) " - " else " + ")
                } else if (value.sign < 0) {
                    append('-')
                }
                val magnitude = if (value.sign < 0) -value else value
                if (term.isEmpty() || magnitude.compareTo(MathNumber.ONE) != 0) {
                    val text = if (fractions) magnitude.fraction() ?: magnitude.display() else magnitude.display()
                    append(text)
                    if (term.isNotEmpty() && '/' in text) append('*')
                }
                append(term)
            }
        }
    }
}
