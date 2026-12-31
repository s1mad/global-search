package com.simad.global_search.feature.search.ui.input

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.components.SearchStyledTextField

@Composable
internal fun SearchField(
    state: TextFieldState,
    inputTransformation: InputTransformation,
    onClearQuery: () -> Unit,
    onKeyboardAction: () -> Unit,
    focusRequester: FocusRequester,
    numericKeyboard: Boolean,
    multiline: Boolean,
    onFocused: () -> Unit,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    onUndoClear: (() -> Unit)? = null,
) {
    val clear = onClearQuery.takeIf { state.text.isNotEmpty() }
    val action = clear ?: onUndoClear
    SearchStyledTextField(
        textStyle = if (multiline && state.text.isNotEmpty()) {
            MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace)
        } else {
            MaterialTheme.typography.bodyLarge
        },
        state = state,
        inputTransformation = inputTransformation,
        focusRequester = focusRequester,
        onFocused = onFocused,
        placeholder = stringResource(R.string.search_hint),
        hasTrailingIcon = action != null,
        trailingIcon = { buttonModifier ->
            QueryActionButton(
                undo = clear == null && onUndoClear != null,
                onClick = action,
                modifier = buttonModifier,
            )
        },
        interactionSource = interactionSource,
        modifier = modifier,
        leadingIcon = { inset ->
            Box(
                modifier = Modifier.padding(start = inset).size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppSymbol(
                    painter = painterResource(R.drawable.symbol_search),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        keyboardOptions = searchKeyboardOptions(numeric = numericKeyboard).copy(imeAction = ImeAction.Search),
        onKeyboardAction = onKeyboardAction,
        iconAlignment = if (multiline) Alignment.Bottom else Alignment.CenterVertically,
        animatedHeightAlignment = Alignment.BottomCenter,
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = if (multiline) 3 else 1),
        horizontalScroll = !multiline,
    )
}
