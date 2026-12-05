package com.simad.global_search.core.settings

internal object AppGrid {
    const val COLUMNS = 4
    const val DEFAULT_ROWS = 2
    const val MIN_ROWS = 1
    const val MAX_ROWS = 5
    const val MAX_RESULTS = COLUMNS * MAX_ROWS

    fun rows(value: Int): Int = value.coerceIn(MIN_ROWS, MAX_ROWS)

    fun resultLimit(rows: Int): Int = rows(rows) * COLUMNS
}
