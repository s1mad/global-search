package com.simad.global_search.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em

private val CompactLineHeight = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both,
    mode = LineHeightStyle.Mode.PerLine,
)

internal fun TextStyle.withCompactLineSpacing(compact: Boolean): TextStyle = if (compact) copy(lineHeight = 1.em, lineHeightStyle = CompactLineHeight) else this
