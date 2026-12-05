package com.simad.global_search.ui.components

import androidx.compose.ui.unit.LayoutDirection

internal fun rankStartsAtLayoutStart(
    leftHanded: Boolean,
    direction: LayoutDirection,
): Boolean = leftHanded == (direction == LayoutDirection.Ltr)

internal fun <T : Any> List<T>.handedGridRow(
    columns: Int,
    rankStartsAtStart: Boolean,
): List<T?> = List(columns) { column ->
    getOrNull(if (rankStartsAtStart) column else columns - 1 - column)
}
