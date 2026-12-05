package com.simad.global_search.core.settings

internal object ResultExpansion {
    const val DEFAULT = 10
    const val LIST_PREVIEW = 4

    val options = listOf(DEFAULT, 20, 30)

    fun normalize(value: Int): Int = value.takeIf { it in options } ?: DEFAULT

    fun batch(
        limit: Int,
        columns: Int,
    ): Int = (limit / columns).coerceAtLeast(1) * columns
}
