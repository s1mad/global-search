package com.simad.global_search.feature.search.model

import com.simad.global_search.core.math.calculator.Calculator
import com.simad.global_search.core.math.calculator.MathInput
import com.simad.global_search.core.math.conversion.UnitConverter

internal object SearchMathAnalyzer {
    data class Arithmetic(
        val recognized: Boolean,
        val assessment: Calculator.Assessment,
    )

    fun arithmetic(
        expression: String,
        includePlainNumbers: Boolean,
    ): Arithmetic = Arithmetic(
        recognized = MathInput.looksLikeCalculation(expression),
        assessment = Calculator.assess(input = expression, includePlainNumbers = includePlainNumbers),
    )

    fun units(expression: String): List<UnitConverter.Conversion> = UnitConverter.convertAll(expression)
}
