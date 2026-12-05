package com.simad.global_search.core.math.calculator

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext

internal data class MathNumber private constructor(
    private val numerator: BigInteger,
    private val denominator: BigInteger,
    val exact: Boolean,
) : Comparable<MathNumber> {
    val sign: Int get() = numerator.signum()

    fun decimal(): BigDecimal = BigDecimal(numerator).divide(BigDecimal(denominator), MathContext.DECIMAL64)

    fun display(): String {
        val value = if (denominator == BigInteger.ONE && exact) {
            BigDecimal(numerator)
        } else {
            decimal()
        }
        return value.stripTrailingZeros().toPlainString().also { require(it.length <= 128) }
    }

    fun conversionDisplay(): String {
        val top = BigDecimal(numerator)
        val bottom = BigDecimal(denominator)
        val value = try {
            top.divide(bottom)
        } catch (_: ArithmeticException) {
            top.divide(bottom, MathContext.DECIMAL128)
        }
        return value.stripTrailingZeros().toPlainString().also { require(it.length <= 128) }
    }

    fun fraction(): String? = if (exact && denominator != BigInteger.ONE) "$numerator/$denominator" else null

    fun integer(): Int {
        if (denominator != BigInteger.ONE || numerator.bitLength() >= Int.SIZE_BITS) {
            throw ArithmeticException()
        }
        return numerator.toInt()
    }

    override fun compareTo(other: MathNumber): Int = (numerator * other.denominator).compareTo(other.numerator * denominator)

    operator fun unaryMinus() = create(-numerator, denominator, exact)

    operator fun plus(other: MathNumber) = create(
        numerator * other.denominator + other.numerator * denominator,
        denominator * other.denominator,
        exact && other.exact,
    )

    operator fun minus(other: MathNumber) = this + -other

    operator fun times(other: MathNumber) = create(
        numerator * other.numerator,
        denominator * other.denominator,
        exact && other.exact,
    )

    operator fun div(other: MathNumber): MathNumber {
        if (other.sign == 0) throw CalculationFailure(CalculationProblem.DIVISION_BY_ZERO)
        return create(
            numerator * other.denominator,
            denominator * other.numerator,
            exact && other.exact,
        )
    }

    fun remainder(other: MathNumber): MathNumber {
        val quotient = this / other
        val whole =
            create(quotient.numerator / quotient.denominator, BigInteger.ONE, quotient.exact)
        return this - other * whole
    }

    fun exactRoot(degree: Int): MathNumber? {
        if (!exact || (sign < 0 && degree % 2 == 0)) return null
        val top = perfectRoot(numerator.abs(), degree) ?: return null
        val bottom = perfectRoot(denominator, degree) ?: return null
        return create(if (sign < 0) -top else top, bottom, exact = true)
    }

    private fun perfectRoot(
        value: BigInteger,
        degree: Int,
    ): BigInteger? {
        if (value.signum() == 0) return value
        val multiplier = BigInteger.valueOf((degree - 1).toLong())
        val divisor = BigInteger.valueOf(degree.toLong())
        var root = BigInteger.ONE.shiftLeft((value.bitLength() + degree - 1) / degree)
        while (true) {
            val next = (multiplier * root + value / root.pow(degree - 1)) / divisor
            if (next >= root) return root.takeIf { it.pow(degree) == value }
            root = next
        }
    }

    fun power(exponent: Int): MathNumber {
        require(exponent in -100..100)
        if (exponent < 0 && sign == 0) {
            throw CalculationFailure(CalculationProblem.DIVISION_BY_ZERO)
        }
        val magnitude = kotlin.math.abs(exponent)
        require(maxOf(numerator.abs().bitLength(), denominator.bitLength()) * magnitude <= 4096)
        return if (exponent < 0) {
            create(denominator.pow(magnitude), numerator.pow(magnitude), exact)
        } else {
            create(numerator.pow(magnitude), denominator.pow(magnitude), exact)
        }
    }

    companion object {
        val ZERO = fromInt(0)
        val ONE = fromInt(1)

        fun fromInt(value: Int): MathNumber = fromDecimal(value.toBigDecimal())

        fun fromDecimal(
            value: BigDecimal,
            exact: Boolean = true,
        ): MathNumber {
            require(value.precision() <= 128 && value.scale() in -128..128)
            val scale = value.scale()
            return if (scale < 0) {
                create(value.unscaledValue() * BigInteger.TEN.pow(-scale), BigInteger.ONE, exact)
            } else {
                create(value.unscaledValue(), BigInteger.TEN.pow(scale), exact)
            }
        }

        private fun create(
            numerator: BigInteger,
            denominator: BigInteger,
            exact: Boolean,
        ): MathNumber {
            require(denominator.signum() != 0)
            val divisor = numerator.gcd(denominator)
            val sign = if (denominator.signum() < 0) divisor.negate() else divisor
            val top = numerator / sign
            val bottom = denominator / sign
            require(top.bitLength() <= 1024 && bottom.bitLength() <= 1024)
            return MathNumber(top, bottom, exact)
        }
    }
}
