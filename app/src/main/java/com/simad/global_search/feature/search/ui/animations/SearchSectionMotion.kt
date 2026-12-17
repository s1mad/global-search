package com.simad.global_search.feature.search.ui.animations

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.ui.layout.SearchGridItem
import com.simad.global_search.feature.search.ui.layout.key
import com.simad.global_search.ui.theme.LocalLayoutReflow
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

internal data class SearchSectionMotion(
    val grid: LazyGridState,
    val placement: SearchPlacementLayout,
    val motion: SearchPlacementMotion?,
    val enabled: Boolean,
    val generation: Int,
    val selectedId: String?,
    val visibility: SearchVisibilityFrame,
    val upperEdgeKeys: State<Set<Any>>,
    val revealSpace: State<SearchRevealSpace>?,
    private val positioned: State<Boolean>,
) {
    fun canMove(): Boolean = positioned.value

    fun pulseTileReplacement(key: Any) {
        if (enabled && motion?.returnsOnCollapse(key) != true) visibility.state.pulseTileReplacement(key)
    }
}

@Composable
internal fun Modifier.searchSectionMotion(
    sectionMotion: SearchSectionMotion,
    scope: LazyGridItemScope,
    entry: SearchGridItem,
    priority: Float = 0f,
    layer: SearchMotionLayer = SearchMotionLayer.RESULT,
    appEdge: Boolean = false,
): Modifier = with(sectionMotion) {
    val key = entry.key()
    val card = key in sectionMotion.placement.cards
    val pinned = if (card && enabled) keepUpperEdgeItem(key in upperEdgeKeys.value || motion?.keepsUpperEdgeItem(key) == true) else false
    val placementModifier = when {
        motion == null || !enabled -> Modifier

        pinned -> Modifier.placeUpperEdgeItem(grid, key, motion, ::canMove)

        else -> Modifier.graphicsLayer {
            val offset = motion.place(key, grid.layoutInfo, positioned = canMove())
            translationX = offset.x.toFloat()
            translationY = offset.y.toFloat()
        }
    }
    val display = this@searchSectionMotion
        .searchResultMotion(
            scope = scope,
            generation = generation,
            enabled = enabled,
            priority = priority,
            motionLayer = layer,
            resumesExit = visibility.resumesExit(key),
            appEdge = appEdge,
            fadeOut = (entry as? SearchGridItem.Result)?.value?.source != SearchSource.SMS,
        ).then(placementModifier)
    if (enabled && (card || entry is SearchGridItem.Header)) {
        display.revealSearchItem(
            key = key,
            grid = grid,
            visibility = visibility,
            motion = motion,
            appEdge = appEdge,
            tile = key in sectionMotion.placement.tiles,
            revealSpace = revealSpace,
        )
    } else {
        display
    }
}

@Composable
private fun keepUpperEdgeItem(retain: Boolean): Boolean {
    val container = LocalPinnableContainer.current ?: return false
    DisposableEffect(container, retain) {
        val handle = if (retain) container.pin() else null
        onDispose { handle?.release() }
    }
    return retain
}

private fun Modifier.placeUpperEdgeItem(
    grid: LazyGridState,
    key: Any,
    motion: SearchPlacementMotion,
    canMove: () -> Boolean,
): Modifier = layout { measurable, constraints ->
    val item = measurable.measure(constraints)
    layout(item.width, item.height) {
        val layout = grid.layoutInfo
        val position = coordinates?.positionInParent()
        val slot = position?.let {
            IntRect(
                IntOffset(it.x.roundToInt(), layout.viewportEndOffset - it.y.roundToInt() - item.height),
                IntSize(item.width, item.height),
            )
        }
        val offset = motion.place(key, layout, positioned = canMove(), pinnedSlot = slot)
        item.placeWithLayer(offset.x, offset.y)
    }
}

@Composable
internal fun rememberSearchSectionMotion(
    grid: LazyGridState,
    collapse: SearchPlacementMotion?,
    placement: SearchPlacementLayout,
    appResultQuery: String?,
    enabled: Boolean,
    generation: Int,
    selectedId: String?,
): SearchSectionMotion {
    SideEffect { collapse?.updateDestination(placement) }
    val resizing = keyboardIsResizingResults()
    val visibility = rememberSearchItemVisibility(grid, placement, enabled)
    val move = rememberSearchPlacement(grid, placement, appResultQuery, enabled = enabled && !resizing, collapse = collapse, visibility = visibility.state)
    val upperEdgeKeys = remember(grid) {
        derivedStateOf {
            val layout = grid.layoutInfo
            layout.visibleItemsInfo
                .filter { it.offset.y < layout.viewportEndOffset && it.offset.y + it.size.height > layout.viewportEndOffset }
                .mapTo(mutableSetOf()) { it.key }
        }
    }
    val motion = collapse ?: move
    val layoutReflow = LocalLayoutReflow.current
    val positioned = remember(grid, motion, collapse, enabled, resizing, layoutReflow) {
        derivedStateOf {
            motion != null && enabled && !resizing && (collapse != null || (!grid.isScrollInProgress && layoutReflow?.isRunning != true))
        }
    }
    val revealSpace = remember(grid, motion, positioned, visibility.state) {
        motion?.let { derivedStateOf { it.revealSpace(grid.layoutInfo, positioned.value, visibility.state::paints) } }
    }
    return SearchSectionMotion(
        grid = grid,
        placement = placement,
        motion = motion,
        enabled = enabled,
        generation = generation,
        selectedId = selectedId,
        visibility = visibility,
        upperEdgeKeys = upperEdgeKeys,
        revealSpace = revealSpace,
        positioned = positioned,
    )
}

private class SearchPlacementHistory {
    var layout: SearchPlacementLayout? = null
    var motion: SearchPlacementMotion? = null
    var appResultQuery: String? = null
}

@Composable
private fun rememberSearchPlacement(
    grid: LazyGridState,
    layout: SearchPlacementLayout,
    appResultQuery: String?,
    enabled: Boolean,
    collapse: SearchPlacementMotion?,
    visibility: SearchItemVisibility,
): SearchPlacementMotion? {
    val history = remember(grid) { SearchPlacementHistory() }
    val motion = remember(layout, enabled, collapse) {
        Snapshot.withoutReadObservation {
            val old = history.layout
            if (enabled && collapse == null && old != null && old != layout && !grid.isScrollInProgress) {
                grid.captureSearchPlacement(
                    old,
                    layout,
                    previousMotion = history.motion,
                    appQueryChanged = history.appResultQuery != null && appResultQuery != null && history.appResultQuery != appResultQuery,
                    stillPainted = visibility::paints,
                )
            } else {
                null
            }
        }
    }
    SideEffect {
        history.layout = layout
        history.motion = collapse ?: motion
        history.appResultQuery = appResultQuery
    }
    LaunchedEffect(motion) {
        motion?.run(grid, visibility::paints)
    }
    LaunchedEffect(grid, motion) {
        if (motion != null) {
            snapshotFlow { grid.isScrollInProgress }.first { it }
            motion.finish()
        }
    }
    return motion
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun keyboardIsResizingResults(): Boolean {
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val start = WindowInsets.imeAnimationSource
    val end = WindowInsets.imeAnimationTarget
    val resizing by remember(density, ime, start, end) {
        derivedStateOf {
            val current = ime.getBottom(density)
            current != start.getBottom(density) || current != end.getBottom(density)
        }
    }
    return resizing
}
