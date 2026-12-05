package com.simad.global_search.feature.search.ui.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.core.math.calculator.CalculationProblem

@Composable
internal fun calculationProblemText(problem: CalculationProblem): String = stringResource(
    when (problem) {
        CalculationProblem.MISSING_OPERAND -> R.string.calculation_missing_operand
        CalculationProblem.DIVISION_BY_ZERO -> R.string.calculation_division_by_zero
        CalculationProblem.NON_LINEAR -> R.string.calculation_non_linear
        CalculationProblem.NO_REAL_ROOTS -> R.string.calculation_no_real_roots
        CalculationProblem.INCONSISTENT -> R.string.calculation_inconsistent
        CalculationProblem.UNDERDETERMINED -> R.string.calculation_underdetermined
        CalculationProblem.INVALID -> R.string.calculation_invalid
    },
)
