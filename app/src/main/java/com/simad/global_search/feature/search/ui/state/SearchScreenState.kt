package com.simad.global_search.feature.search.ui.state

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.TextRange
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.ui.layout.SearchGridItem

@Stable
internal class SearchScreenState(
    val queryField: TextFieldState,
    val viewport: SearchViewportState,
)

@Composable
internal fun rememberSearchScreenState(
    initialSelection: TextRange,
    query: String,
    source: SearchSource?,
    editorQuery: () -> String = { query },
): SearchScreenState {
    val selectionSaver = Saver<TextFieldState, IntArray>(
        save = { intArrayOf(it.selection.start, it.selection.end) },
        restore = { TextFieldState(editorQuery(), TextRange(start = it[0], end = it[1])) },
    )
    val queryField = rememberSaveable(saver = selectionSaver) { TextFieldState(editorQuery(), initialSelection) }
    val viewport = rememberSearchViewportState(query = query, source = source)
    return remember(queryField, viewport) {
        SearchScreenState(queryField = queryField, viewport = viewport)
    }
}

private class SearchGridGeneration {
    var last = 0
}

@Composable
internal fun rememberSearchGridGeneration(items: List<SearchGridItem>): Int {
    val history = remember { SearchGridGeneration() }
    val generation = remember(items) { history.last + 1 }
    SideEffect { history.last = generation }
    return generation
}
