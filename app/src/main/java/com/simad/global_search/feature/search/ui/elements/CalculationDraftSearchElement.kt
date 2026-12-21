package com.simad.global_search.feature.search.ui.elements

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simad.global_search.R
import com.simad.global_search.feature.search.presentation.CalculationAnswerDisplay
import com.simad.global_search.feature.search.ui.animations.expressionConnection
import com.simad.global_search.feature.search.ui.animations.rememberExpressionReveal
import com.simad.global_search.feature.search.ui.input.searchKeyboardOptions
import com.simad.global_search.feature.search.ui.layout.CalculatorFontFamily
import com.simad.global_search.ui.components.SearchStyledTextField
import com.simad.global_search.ui.theme.AppDimensions
import kotlin.math.floor
import kotlin.math.roundToInt

internal data class DraftAnswer(
    val display: CalculationAnswerDisplay,
    val onClick: (() -> Unit)?,
)

internal data class DraftResponse(
    val answers: List<DraftAnswer>,
    val problem: String?,
)

@Composable
internal fun CalculationDraftSearchElement(
    input: TextFieldValue,
    response: DraftResponse?,
    requestFocus: Boolean,
    numericKeyboard: Boolean,
    number: Int = 1,
    modifier: Modifier = Modifier,
    onFocus: () -> Unit,
    onInput: (TextFieldValue) -> Unit,
    onRemove: () -> Unit,
) {
    var previousResponse by remember { mutableStateOf<DraftResponse?>(null) }
    SideEffect { if (response != null) previousResponse = response }
    val visibleResponse = response ?: previousResponse
    val focus = remember { FocusRequester() }
    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            focus.requestFocus()
        }
    }
    val expressionLabel = stringResource(R.string.calculation_expression)
    BoxWithConstraints(
        modifier = modifier,
    ) {
        val textStyle = rememberExpressionStyle(expression = input.text, fieldWidth = maxWidth)
        val outer = AppDimensions.GroupOuterCorner
        val reveal = rememberExpressionReveal(hasAnswer = response != null)
        val connection = expressionConnection(reveal = reveal)
        Column(modifier = Modifier.clip(RoundedCornerShape(outer))) {
            SearchStyledTextField(
                value = input,
                onValueChange = onInput,
                focusRequester = focus,
                onFocused = onFocus,
                placeholder = expressionLabel,
                closeDescription = stringResource(R.string.remove_calculation, number),
                onClose = onRemove,
                keyboardOptions = searchKeyboardOptions(numeric = numericKeyboard),
                modifier = Modifier.semantics { contentDescription = expressionLabel },
                animatedHeightAlignment = Alignment.TopCenter,
                shape = expressionCorners(top = outer, bottom = connection.fieldBottomCorner),
                maxLines = Int.MAX_VALUE,
                textStyle = textStyle,
            )
            if (reveal > 0f && visibleResponse != null) {
                Spacer(modifier = Modifier.height(connection.gap))
                CalculationResponseSurface(
                    shape = RoundedCornerShape(
                        topStart = connection.answerTopCorner,
                        topEnd = connection.answerTopCorner,
                    ),
                    response = CalculationResponse(answers = visibleResponse.answers.map { it.display }, problem = visibleResponse.problem),
                    alignment = Alignment.TopCenter,
                    draftNumber = number,
                    separation = connection.separation,
                    contentModifier = Modifier.layout { measurable, constraints ->
                        val answerBlock = measurable.measure(constraints)
                        layout(answerBlock.width, (answerBlock.height * connection.answerHeight).roundToInt()) {
                            answerBlock.placeRelative(x = 0, y = 0)
                        }
                    },
                    onCopy = { index -> response?.answers?.getOrNull(index)?.onClick },
                )
            }
        }
    }
}

private fun expressionCorners(
    top: Dp,
    bottom: Dp,
) = RoundedCornerShape(
    topStart = top,
    topEnd = top,
    bottomStart = bottom,
    bottomEnd = bottom,
)

private val ExpressionMinimumFontSize = 13.sp
private val ExpressionHorizontalInset = 72.dp

@Composable
internal fun rememberExpressionStyle(
    expression: String,
    fieldWidth: Dp,
): TextStyle {
    val defaultStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = CalculatorFontFamily)
    val measurer = rememberTextMeasurer()
    val width = with(LocalDensity.current) {
        (fieldWidth - ExpressionHorizontalInset).roundToPx().coerceAtLeast(1)
    }
    return remember(expression, defaultStyle, measurer, width) {
        if (expression.isEmpty()) {
            defaultStyle
        } else {
            val unwrapped = measurer.measure(
                text = expression,
                style = defaultStyle,
                softWrap = false,
            )
            val fontSize = if (unwrapped.size.width <= width) {
                defaultStyle.fontSize
            } else {
                floor(defaultStyle.fontSize.value * width / unwrapped.size.width)
                    .coerceIn(ExpressionMinimumFontSize.value, defaultStyle.fontSize.value)
                    .sp
            }
            defaultStyle.copy(
                fontSize = fontSize,
            )
        }
    }
}
