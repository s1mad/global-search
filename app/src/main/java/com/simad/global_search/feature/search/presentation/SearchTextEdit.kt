package com.simad.global_search.feature.search.presentation

import com.simad.global_search.core.search.MAX_SEARCH_QUERY_LENGTH

internal class SearchTextEdit(
    val text: String,
    private val offsets: IntArray? = null,
) {
    fun offset(index: Int): Int = offsets?.get(index.coerceIn(0, offsets.lastIndex)) ?: index.coerceIn(0, text.length)
}

internal fun normalizeCalculation(text: String): SearchTextEdit {
    val source = text.take(MAX_SEARCH_QUERY_LENGTH)
    val offsets = IntArray(source.length + 1)
    val normalized = buildString {
        var lineHasContent = false
        source.forEachIndexed { index, character ->
            when {
                character == '\r' || character == '\n' -> {
                    if (lineHasContent) append('\n')
                    lineHasContent = false
                }

                lineHasContent || !character.isWhitespace() -> {
                    append(character)
                    lineHasContent = true
                }
            }
            offsets[index + 1] = length
        }
    }
    return SearchTextEdit(normalized, offsets)
}
