package com.simad.global_search.core.settings

internal object ResultExpansion {
    const val DEFAULT = 5
    const val LIST_PREVIEW = 4

    val options = listOf(DEFAULT, 10, 15, 20)

    fun normalize(value: Int): Int = value.coerceAtMost(options.last()).takeIf { it in options } ?: DEFAULT

    fun batch(
        rows: Int,
        columns: Int,
    ): Int = rows * columns
}
