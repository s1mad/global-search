package com.simad.global_search.feature.search.ui.input

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.onSizeChanged
import com.simad.global_search.ui.components.bottomHalfBackground
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.rememberLayoutVisibility

@Composable
internal fun SearchInputBar(
    query: TextFieldState,
    inputTransformation: InputTransformation,
    focusRequester: FocusRequester,
    onClearQuery: () -> Unit,
    onUndoClear: (() -> Unit)?,
    onKeyboardAction: () -> Unit,
    calculatorMode: Boolean,
    showCalculatorControls: Boolean,
    numericKeyboard: Boolean,
    onMathKeyboardToggle: () -> Unit,
    onInsertMath: (String, Int) -> Unit,
    onFocus: () -> Unit,
    onHeightChanged: (Int) -> Unit,
    fieldInteractions: MutableInteractionSource,
    fieldModifier: Modifier = Modifier,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = AppDimensions.SearchSideInset)) {
        AnimatedVisibility(
            visibleState = rememberLayoutVisibility(visible = showCalculatorControls),
            enter = expandVertically(
                expandFrom = Alignment.Bottom,
                animationSpec = AppMotion.spatial(),
            ) + fadeIn(tween(160)),
            exit = shrinkVertically(
                shrinkTowards = Alignment.Bottom,
                animationSpec = AppMotion.spatial(),
            ) + fadeOut(tween(120)),
        ) {
            MathKeyboard(
                numeric = numericKeyboard,
                onToggle = onMathKeyboardToggle,
                onInsert = onInsertMath,
            )
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { onHeightChanged(it.height) }
            .bottomHalfBackground(MaterialTheme.colorScheme.background),
    ) {
        SearchField(
            state = query,
            inputTransformation = inputTransformation,
            onClearQuery = onClearQuery,
            onUndoClear = onUndoClear,
            onKeyboardAction = onKeyboardAction,
            focusRequester = focusRequester,
            numericKeyboard = showCalculatorControls && numericKeyboard,
            multiline = calculatorMode,
            onFocused = onFocus,
            interactionSource = fieldInteractions,
            modifier = Modifier.padding(horizontal = AppDimensions.SearchSideInset).then(fieldModifier),
        )
    }
}
