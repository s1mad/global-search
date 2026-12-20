package com.simad.global_search.feature.search.ui.input

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.feature.search.ui.layout.CalculatorFontFamily
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.gridShape
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.rememberLayoutVisibility

private val commonOperators = listOf("+", "−", "*", "/", "%")
private const val MATH_KEYS_PER_ROW = 7
private val additionalRows = listOf(
    listOf("(", ")", "**", "√", "π", "=", "!"),
    listOf("x", "y", "z", "ln", "sin", "cos", "tan"),
)

@Composable
internal fun MathKeyboard(
    numeric: Boolean,
    onToggle: () -> Unit,
    onInsert: (String, Int) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val mainRow = if (expanded) additionalRows.size else 0
    val rowCount = mainRow + 1
    Column(
        modifier = Modifier.padding(bottom = AppDimensions.SearchResultGap),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.MathKeyGap),
    ) {
        AnimatedVisibility(
            visibleState = rememberLayoutVisibility(visible = expanded),
            enter = expandVertically(
                expandFrom = Alignment.Bottom,
                animationSpec = AppMotion.spatial(),
            ),
            exit = shrinkVertically(
                shrinkTowards = Alignment.Bottom,
                animationSpec = AppMotion.spatial(),
            ),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.MathKeyGap)) {
                additionalRows.forEachIndexed { rowIndex, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppDimensions.MathKeyGap),
                    ) {
                        row.forEachIndexed { index, operator ->
                            MathOperatorKey(
                                operator = operator,
                                modifier = Modifier.weight(1f),
                                restingShape = mathKeyShape(row = rowIndex, rows = additionalRows.size + 1, column = index),
                                onInsert = onInsert,
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.MathKeyGap),
        ) {
            val numericLabel = stringResource(R.string.math_numeric_keyboard)
            MathKey(
                selected = numeric,
                shape = mathKeyShape(row = mainRow, rows = rowCount, column = 0),
                onClick = onToggle,
                modifier = Modifier.weight(1f).semantics { contentDescription = numericLabel },
            ) {
                MathKeyLabel(text = if (numeric) "ABC" else "123")
            }
            commonOperators.forEachIndexed { index, operator ->
                MathOperatorKey(
                    operator = operator,
                    modifier = Modifier.weight(1f),
                    restingShape = mathKeyShape(row = mainRow, rows = rowCount, column = index + 1),
                    onInsert = onInsert,
                )
            }
            MathKey(
                selected = expanded,
                shape = mathKeyShape(row = mainRow, rows = rowCount, column = MATH_KEYS_PER_ROW - 1),
                onClick = { expanded = !expanded },
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    painter = painterResource(R.drawable.symbol_more_horiz),
                    contentDescription = stringResource(if (expanded) R.string.math_hide_operators else R.string.more_math_operators),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun MathOperatorKey(
    operator: String,
    modifier: Modifier,
    restingShape: RoundedCornerShape,
    onInsert: (String, Int) -> Unit,
) {
    val description = when (operator) {
        "+" -> stringResource(R.string.math_plus)
        "−" -> stringResource(R.string.math_minus)
        "*" -> stringResource(R.string.math_multiply)
        "/" -> stringResource(R.string.math_divide)
        "%" -> stringResource(R.string.math_percent)
        "(" -> stringResource(R.string.math_parentheses)
        ")" -> stringResource(R.string.math_close_parenthesis)
        "**" -> stringResource(R.string.math_power)
        "√" -> stringResource(R.string.math_root)
        "π" -> stringResource(R.string.math_pi)
        "=" -> stringResource(R.string.math_equals)
        "!" -> stringResource(R.string.math_factorial)
        "ln" -> stringResource(R.string.math_log)
        "sin" -> stringResource(R.string.math_sine)
        "cos" -> stringResource(R.string.math_cosine)
        "tan" -> stringResource(R.string.math_tangent)
        else -> null
    }
    MathKey(
        shape = restingShape,
        onClick = {
            when (operator) {
                "(" -> onInsert("()", 1)
                "√" -> onInsert("sqrt()", 1)
                "ln", "sin", "cos", "tan" -> onInsert("$operator()", 1)
                else -> onInsert(operator, 0)
            }
        },
        modifier = if (description == null) modifier else modifier.semantics { contentDescription = description },
    ) {
        MathKeyLabel(text = operator.displayOperator())
    }
}

@Composable
private fun MathKeyLabel(text: String) {
    AnimatedText(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontFamily = CalculatorFontFamily),
        maxLines = 1,
    )
}

private fun mathKeyShape(
    row: Int,
    rows: Int,
    column: Int,
) = gridShape(
    row = row,
    rows = rows,
    column = column,
    cells = MATH_KEYS_PER_ROW,
)

private fun String.displayOperator(): String = when (this) {
    "*" -> "×"
    "**" -> "^"
    "/" -> "÷"
    else -> this
}
