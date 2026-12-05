package com.simad.global_search.feature.search.ui.input

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType

internal fun searchKeyboardOptions(numeric: Boolean) = KeyboardOptions(
    imeAction = ImeAction.None,
    keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text,
)
