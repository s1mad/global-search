package com.simad.global_search.feature.search.ui.input

import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.feature.search.ui.layout.CalculatorFontFamily
import com.simad.global_search.ui.components.SearchStyledTextField
import com.simad.global_search.ui.theme.MotionCrossfade
import com.simad.global_search.ui.theme.animationsEnabled

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SearchField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSubmit: () -> Unit,
    focusRequester: FocusRequester,
    searching: Boolean,
    numericKeyboard: Boolean,
    multiline: Boolean,
    onFocused: () -> Unit,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
) {
    val searchingLabel = stringResource(R.string.search_in_progress)
    val bodyStyle = MaterialTheme.typography.bodyLarge
    SearchStyledTextField(
        textStyle = if (multiline && value.text.isNotEmpty()) bodyStyle.copy(fontFamily = CalculatorFontFamily) else bodyStyle,
        value = value,
        onValueChange = onValueChange,
        focusRequester = focusRequester,
        onFocused = onFocused,
        placeholder = stringResource(R.string.search_hint),
        closeDescription = stringResource(R.string.clear_query),
        onClose = if (value.text.isNotEmpty()) {
            { onValueChange(TextFieldValue()) }
        } else {
            null
        },
        interactionSource = interactionSource,
        modifier = modifier,
        leadingIcon = { inset ->
            Box(
                modifier = Modifier.padding(start = inset).size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                MotionCrossfade(AnimationType.PANELS, targetState = searching, animationSpec = tween(durationMillis = 120), label = "searchIndicator") { loading ->
                    if (loading && animationsEnabled(AnimationType.PANELS)) {
                        ContainedLoadingIndicator(
                            modifier = Modifier.size(24.dp).semantics { contentDescription = searchingLabel },
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.symbol_search),
                            contentDescription = searchingLabel.takeIf { loading },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        keyboardOptions = searchKeyboardOptions(numeric = numericKeyboard).let { options ->
            if (multiline) options else options.copy(imeAction = ImeAction.Search)
        },
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        iconAlignment = Alignment.Bottom,
        animatedHeightAlignment = Alignment.BottomCenter,
        maxLines = if (multiline) 3 else 1,
        singleLine = !multiline,
    )
}
