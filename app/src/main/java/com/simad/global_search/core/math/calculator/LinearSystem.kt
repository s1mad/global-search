package com.simad.global_search.core.math.calculator

internal fun solveLinearSystem(
    variables: List<String>,
    equations: List<PolynomialExpression>,
): Map<String, PolynomialExpression?> {
    require(variables.isNotEmpty() && variables.size <= 8)
    val width = variables.size
    val rows = equations
        .map { equation ->
            (variables.map { equation.coefficient(it) } + -equation.constant)
                .toMutableList()
        }.toMutableList()
    val pivots = mutableMapOf<Int, Int>()
    for (column in variables.indices) {
        val pivot = (pivots.size until rows.size).firstOrNull { rows[it][column].sign != 0 }
            ?: continue
        val target = pivots.size
        val current = rows[pivot]
        rows[pivot] = rows[target]
        rows[target] = current
        val coefficient = current[column]
        for (index in column..width) {
            current[index] = current[index] / coefficient
        }
        rows.forEachIndexed { index, row ->
            if (index != target && row[column].sign != 0) {
                val factor = row[column]
                for (entry in column..width) {
                    row[entry] = row[entry] - factor * current[entry]
                }
            }
        }
        pivots[column] = target
    }
    if (rows.any { row -> row.take(width).all { it.sign == 0 } && row.last().sign != 0 }) {
        throw CalculationFailure(CalculationProblem.INCONSISTENT)
    }
    if (pivots.isEmpty()) throw CalculationFailure(CalculationProblem.UNDERDETERMINED)
    val free = variables.indices.filterNot { it in pivots }
    val solved = pivots
        .map { (column, index) ->
            val row = rows[index]
            val terms = free
                .associate {
                    listOf(
                        variables[it],
                    ) to -row[it]
                }.filterValues { it.sign != 0 }
            variables[column] to PolynomialExpression(constant = row.last(), terms = terms)
        }.toMap()
    return variables.associateWith { name ->
        solved[name] ?: solved.entries.firstNotNullOfOrNull { (variable, expression) ->
            val coefficient = expression.coefficient(name)
            if (coefficient.sign == 0) {
                null
            } else {
                val left = PolynomialExpression(constant = MathNumber.ZERO, terms = mapOf(listOf(variable) to MathNumber.ONE))
                val remaining = expression.copy(terms = expression.terms - setOf(listOf(name)))
                (left - remaining) / PolynomialExpression(constant = coefficient)
            }
        }
    }
}
