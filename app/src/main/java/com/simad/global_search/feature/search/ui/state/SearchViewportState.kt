package com.simad.global_search.feature.search.ui.state

import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.ui.animations.SearchPlacementLayout
import com.simad.global_search.feature.search.ui.animations.SearchPlacementMotion
import com.simad.global_search.feature.search.ui.animations.captureSearchPlacement
import com.simad.global_search.feature.search.ui.layout.SearchCollapseTarget
import com.simad.global_search.feature.search.ui.layout.SearchCollapseViewport
import com.simad.global_search.feature.search.ui.layout.SearchGridItem
import com.simad.global_search.feature.search.ui.layout.SearchSectionLayout
import com.simad.global_search.feature.search.ui.layout.captureCollapseTarget
import com.simad.global_search.feature.search.ui.layout.key
import com.simad.global_search.ui.theme.animationsEnabled
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

internal sealed interface SearchScrollRequest {
    val query: String

    data class Reset(override val query: String) : SearchScrollRequest

    data class Reveal(
        override val query: String,
        val key: Any,
    ) : SearchScrollRequest

    data class Selection(
        override val query: String,
        val id: String,
        val onlyIfHidden: Boolean = false,
    ) : SearchScrollRequest
}

internal data class PendingSearchCollapse(
    val source: SearchSource,
    val motion: SearchPlacementMotion?,
    val target: (List<SearchGridItem>) -> SearchCollapseTarget?,
)

internal fun retainedSelection(
    id: String,
    previous: List<SearchResult>,
    current: List<SearchResult>,
): String? {
    if (current.isEmpty()) return id.takeIf { previous.isEmpty() }
    if (current.any { it.id == id }) return id
    val position = previous.indexOfFirst { it.id == id }
    if (position < 0) return null
    val available = current.mapTo(hashSetOf()) { it.id }
    for (index in position - 1 downTo 0) {
        if (previous[index].id in available) return previous[index].id
    }
    for (index in position + 1 until previous.size) {
        if (previous[index].id in available) return previous[index].id
    }
    return null
}

@Stable
internal class SearchViewportState(
    val grid: LazyGridState,
    private val query: String,
    selectedState: MutableState<String?>,
    collapseState: MutableState<PendingSearchCollapse?>,
    scrollState: MutableState<SearchScrollRequest?>,
) {
    var selectedId by selectedState
        private set
    private var previousResults = emptyList<SearchResult>()
    private var pendingCollapse by collapseState
    val collapseMotion: SearchPlacementMotion? get() = pendingCollapse?.motion
    private var scrollRequest by scrollState

    fun resetPosition(nextQuery: String) {
        pendingCollapse = null
        scrollRequest = SearchScrollRequest
            .Reset(nextQuery)
            .takeIf { grid.firstVisibleItemIndex != 0 || grid.firstVisibleItemScrollOffset != 0 }
    }

    private fun selectedIndex(
        results: List<SearchResult>,
        id: String? = selectedId,
    ): Int = when {
        id != null -> results.indexOfFirst { it.id == id }
        query.isBlank() -> -1
        else -> 0
    }

    @Composable
    fun rememberSelectedResult(results: List<SearchResult>): SearchResult? {
        val id = selectedId
        val next = if (id == null || results === previousResults) id else retainedSelection(id, previousResults, results)
        SideEffect {
            previousResults = results
            if (next != id && selectedId == id) {
                selectedId = next
                if (scrollRequest is SearchScrollRequest.Selection) scrollRequest = null
                if (next != null && pendingCollapse == null && scrollRequest == null) {
                    scrollRequest = SearchScrollRequest.Selection(query, next, onlyIfHidden = true)
                }
            }
        }
        return results.getOrNull(selectedIndex(results, next))
    }

    fun selectedResult(results: List<SearchResult>): SearchResult? = results.getOrNull(selectedIndex(results))

    fun moveSelection(
        results: List<SearchResult>,
        up: Boolean,
    ): Boolean {
        if (results.isEmpty()) return false
        val index = selectedIndex(results)
        val next = when {
            index < 0 -> if (up) 0 else results.lastIndex
            up -> (index + 1).coerceAtMost(results.lastIndex)
            else -> (index - 1).coerceAtLeast(0)
        }
        if (next == index) return false
        val id = results[next].id
        selectedId = id
        scrollRequest = SearchScrollRequest.Selection(query, id)
        return true
    }

    fun hoverResult(id: String) {
        selectedId = id
        if (scrollRequest is SearchScrollRequest.Selection) scrollRequest = null
    }

    fun collapse(
        source: SearchSource,
        viewport: SearchCollapseViewport,
        sections: List<SearchSectionLayout>,
        entries: List<SearchGridItem>,
        placement: SearchPlacementLayout,
        activeMotion: SearchPlacementMotion?,
        animated: Boolean = true,
        onCollapse: () -> Boolean,
    ) {
        val target = grid.captureCollapseTarget(sections, entries, viewport, source)
        val motion = if (animated) {
            grid.captureSearchPlacement(
                oldPlacement = placement,
                newPlacement = placement,
                previousMotion = activeMotion,
                collapsingSource = source,
            )
        } else {
            null
        }
        if (!onCollapse()) return
        scrollRequest = null
        pendingCollapse = PendingSearchCollapse(source, motion, target)
    }

    fun cancelCollapse() {
        pendingCollapse = null
    }

    fun cancelAutoScroll() {
        scrollRequest = null
        pendingCollapse = null
    }

    fun scrollToKey(key: Any) {
        scrollRequest = SearchScrollRequest.Reveal(query, key)
    }

    fun cancelReveal(key: Any) {
        if ((scrollRequest as? SearchScrollRequest.Reveal)?.key == key) scrollRequest = null
    }

    @Composable
    fun FollowLayout(
        entries: List<SearchGridItem>,
        expanded: Set<SearchSource> = emptySet(),
    ) {
        val latestEntries by rememberUpdatedState(entries)
        val displayedExpansion by rememberUpdatedState(expanded)
        val dragged by grid.interactionSource.collectIsDraggedAsState()
        val animated = animationsEnabled(AnimationType.SEARCH_RESULTS)
        LaunchedEffect(this, animated) {
            snapshotFlow {
                when {
                    dragged -> ScrollWork.Cancel
                    pendingCollapse != null -> ScrollWork.Collapse(requireNotNull(pendingCollapse))
                    else -> scrollRequest?.takeIf { it.query == query }?.let(ScrollWork::Move)
                }
            }.collectLatest { work ->
                when (work) {
                    ScrollWork.Cancel -> {
                        cancelAutoScroll()
                    }

                    is ScrollWork.Collapse -> {
                        val collapse = work.collapse
                        snapshotFlow { collapse.source !in displayedExpansion }.first { it }
                        val motion = collapse.motion
                        if (dragged) return@collectLatest
                        collapse.target(latestEntries)?.let { target ->
                            val index = latestEntries.indexOfFirst { it.key() == target.key }
                            if (index >= 0) grid.scrollToItem(index, target.offset)
                        }
                        if (animated) motion?.run(grid)
                        if (pendingCollapse === collapse) pendingCollapse = null
                    }

                    is ScrollWork.Move -> {
                        val request = work.request
                        when (request) {
                            is SearchScrollRequest.Reset -> {
                                if (grid.firstVisibleItemIndex != 0 || grid.firstVisibleItemScrollOffset != 0) grid.requestScrollToItem(0)
                            }

                            is SearchScrollRequest.Reveal -> {
                                snapshotFlow { latestEntries.indexOfFirst { it.key() == request.key } }.first { it >= 0 }
                                withFrameNanos {}
                                val index = latestEntries.indexOfFirst { it.key() == request.key }
                                if (index >= 0 && grid.layoutInfo.visibleItemsInfo.none { it.key == request.key }) grid.scrollToItem(index)
                            }

                            is SearchScrollRequest.Selection -> {
                                val index = latestEntries.indexOfFirst { it.result?.id == request.id }
                                if (index >= 0 && (!request.onlyIfHidden || grid.layoutInfo.visibleItemsInfo.none { it.index == index })) {
                                    if (animated) grid.animateScrollToItem(index) else grid.scrollToItem(index)
                                }
                            }
                        }
                        if (scrollRequest === request) scrollRequest = null
                    }

                    null -> {
                        Unit
                    }
                }
            }
        }
    }

    private sealed interface ScrollWork {
        data object Cancel : ScrollWork

        data class Collapse(val collapse: PendingSearchCollapse) : ScrollWork

        data class Move(val request: SearchScrollRequest) : ScrollWork
    }
}

@Composable
internal fun rememberSearchViewportState(
    query: String,
    source: SearchSource?,
): SearchViewportState {
    val grid = rememberLazyGridState()
    val selected = rememberSaveable(query, source) { mutableStateOf<String?>(null) }
    val collapse = remember(query, source) { mutableStateOf<PendingSearchCollapse?>(null) }
    val scroll = remember { mutableStateOf<SearchScrollRequest?>(null) }
    return remember(query, grid, selected, collapse, scroll) {
        SearchViewportState(grid, query, selected, collapse, scroll)
    }
}
