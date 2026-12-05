package com.simad.global_search.feature.search.ui.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.TextRange
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.ui.layout.SearchGridItem

@Stable
internal class SearchScreenState(
    val selection: MutableState<TextRange>,
    val viewport: SearchViewportState,
)

@Composable
internal fun rememberSearchScreenState(
    initialSelection: TextRange,
    query: String,
    source: SearchSource?,
): SearchScreenState {
    val selection = rememberSaveable(stateSaver = SelectionSaver) { mutableStateOf(initialSelection) }
    val viewport = rememberSearchViewportState(query = query, source = source)
    return remember(selection, viewport) {
        SearchScreenState(selection = selection, viewport = viewport)
    }
}

private val SelectionSaver = Saver<TextRange, IntArray>(
    save = { intArrayOf(it.start, it.end) },
    restore = { TextRange(start = it[0], end = it[1]) },
)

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
