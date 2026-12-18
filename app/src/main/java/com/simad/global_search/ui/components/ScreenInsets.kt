package com.simad.global_search.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun screenBottomPadding(): Dp = WindowInsets.navigationBars
    .exclude(WindowInsets.ime)
    .asPaddingValues()
    .calculateBottomPadding() + AppDimensions.BottomSpacing

@Composable
internal fun Modifier.inputBottomInsets(minimumImeHeight: Int = 0): Modifier = windowInsetsPadding(
    WindowInsets.navigationBars
        .union(WindowInsets.displayCutout)
        .union(WindowInsets.ime)
        .union(WindowInsets(bottom = minimumImeHeight))
        .only(WindowInsetsSides.Bottom)
        .add(WindowInsets(bottom = AppDimensions.BottomSpacing)),
)
