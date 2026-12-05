package com.simad.global_search.feature.settings.ui.components

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import com.simad.global_search.R
import com.simad.global_search.ui.components.SearchStyledTextField

@Composable
internal fun SettingsTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    label: String? = null,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onFocused: () -> Unit = {},
    clearDescription: String = stringResource(R.string.settings_clear_field),
    onClear: (() -> Unit)? = if (value.text.isEmpty()) null else ({ onValueChange(TextFieldValue()) }),
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    errorMessage: String? = null,
) {
    SearchStyledTextField(
        value = value,
        onValueChange = onValueChange,
        focusRequester = focusRequester,
        onFocused = onFocused,
        placeholder = placeholder,
        closeDescription = clearDescription,
        onClose = onClear,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        label = label,
        errorMessage = errorMessage,
        modifier = modifier,
        maxLines = 1,
        singleLine = true,
    )
}
