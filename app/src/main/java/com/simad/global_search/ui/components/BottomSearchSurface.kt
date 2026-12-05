package com.simad.global_search.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset

internal fun Modifier.bottomHalfBackground(color: Color): Modifier = drawBehind {
    val half = size.height / 2f
    drawRect(
        color = color,
        topLeft = Offset(x = 0f, y = half),
        size = Size(width = size.width, height = half),
    )
}

internal fun Modifier.extendBottomViewport(overlap: Int): Modifier = layout { measurable, constraints ->
    val viewport = measurable.measure(constraints.offset(vertical = overlap))
    layout(viewport.width, viewport.height - overlap) {
        viewport.placeRelative(x = 0, y = 0)
    }
}
