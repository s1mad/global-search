package com.simad.global_search.feature.search.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.feature.search.ui.animations.SearchSectionMotion
import com.simad.global_search.feature.search.ui.animations.searchSectionMotion
import com.simad.global_search.feature.search.ui.elements.SearchEmptyNotice
import com.simad.global_search.feature.search.ui.gestures.PullForSettings
import com.simad.global_search.feature.search.ui.input.SearchImeDismissal
import com.simad.global_search.feature.search.ui.layout.ResultRowSpacing
import com.simad.global_search.feature.search.ui.layout.SearchCollapseViewport
import com.simad.global_search.feature.search.ui.layout.SearchGridItem
import com.simad.global_search.feature.search.ui.layout.SearchItemMeasurements
import com.simad.global_search.feature.search.ui.layout.SearchSectionLayout
import com.simad.global_search.feature.search.ui.layout.geometry
import com.simad.global_search.feature.search.ui.layout.key
import com.simad.global_search.feature.search.ui.layout.searchReachPadding
import com.simad.global_search.feature.search.ui.state.SearchViewportState
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.IconTileLabelLineHeight
import com.simad.global_search.ui.components.extendBottomViewport
import com.simad.global_search.ui.components.iconTileHeight
import com.simad.global_search.ui.components.iconTileSize
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.LocalIconSize
import com.simad.global_search.ui.theme.animateLayoutSize
import com.simad.global_search.ui.theme.animationsEnabled

@Composable
internal fun SearchResultsGrid(
    viewport: SearchViewportState,
    sections: List<SearchSectionLayout>,
    entries: List<SearchGridItem>,
    motion: SearchSectionMotion,
    active: Boolean,
    keyboardDismissal: SearchImeDismissal,
    fieldOverlap: Int,
    measurementIdentity: String,
    @StringRes status: Int?,
    @StringRes emptyMessage: Int?,
    onOpenSettings: () -> Unit,
    onConfigureAccess: (SearchSource) -> Unit,
    onAddDraft: () -> Unit,
    onExpandSection: (SearchSource) -> Unit,
    onCollapseSection: (SearchSource) -> Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (SearchGridItem, Modifier) -> Unit,
) {
    val animated = animationsEnabled(AnimationType.SEARCH_RESULTS)
    val bottomTile = sections.firstOrNull()?.usesTiles == true
    val density = LocalDensity.current
    val manualScroll = remember(viewport) {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) viewport.cancelAutoScroll()
                return Offset.Zero
            }
        }
    }
    PullForSettings(
        grid = viewport.grid,
        enabled = active,
        keyboardDismissal = keyboardDismissal,
        onDragStart = viewport::cancelAutoScroll,
        resultLabelInset = if (bottomTile) with(density) { IconTileLabelLineHeight.toDp() } else 0.dp,
        onOpenSettings = onOpenSettings,
    ) { gesture, indicator ->
        val overlap = if (indicator == null) fieldOverlap else 0
        BoxWithConstraints(modifier = modifier.then(gesture).nestedScroll(manualScroll)) {
            val overlapPadding = with(density) { overlap.toDp() }
            val tileWidth = (maxWidth - AppDimensions.SearchSideInset * 2 - AppDimensions.IconTileGap * (AppGrid.COLUMNS - 1)) / AppGrid.COLUMNS
            val tileHeight = density.iconTileHeight(iconSize = iconTileSize(width = tileWidth, preferredSize = LocalIconSize.current.dp))
            val measurements = remember(measurementIdentity, constraints.maxWidth, density) { SearchItemMeasurements() }
            SideEffect { measurements.retain(entries) }
            val collapseViewport = SearchCollapseViewport(
                height = constraints.maxHeight,
                density = density,
                tileHeight = with(density) { tileHeight.roundToPx() },
                measurements = measurements,
            )
            val renderedSections = sections.map { section ->
                val source = section.header.source
                section.content(
                    onConfigureAccess = { onConfigureAccess(source) },
                    onAddDraft = onAddDraft,
                    onExpand = {
                        viewport.cancelCollapse()
                        onExpandSection(source)
                    },
                    onCollapse = {
                        viewport.collapse(
                            source = source,
                            viewport = collapseViewport,
                            sections = sections,
                            entries = entries,
                            placement = motion.placement,
                            activeMotion = motion.motion,
                            animated = animated,
                        ) { onCollapseSection(source) }
                    },
                )
            }
            val reachPadding = searchReachPadding(
                viewportHeight = maxHeight,
                overlap = overlapPadding,
                enabled = sections.any { it.section.hasMore || it.section.expanded },
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(AppGrid.COLUMNS),
                state = viewport.grid,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppDimensions.SearchSideInset)
                    .extendBottomViewport(overlap)
                    .clipToBounds(),
                reverseLayout = true,
                contentPadding = reachPadding,
                horizontalArrangement = Arrangement.spacedBy(ResultRowSpacing),
                verticalArrangement = Arrangement.spacedBy(ResultRowSpacing, Alignment.Bottom),
            ) {
                item(key = SearchGridItem.Bottom.key(), span = { GridItemSpan(maxLineSpan) }) {
                    if (indicator != null) indicator() else Spacer(modifier = Modifier.height(0.dp))
                }
                renderedSections.forEach { section -> SearchElementsSection(section, motion, measurements, content) }
                if (status != null) {
                    val entry = SearchGridItem.Status
                    val key = entry.key()
                    item(key = key, span = { GridItemSpan(maxLineSpan) }) {
                        val spacing = with(measurements) { Modifier.measureSearchItem(entry, key, entry.geometry()) }
                        SearchResultStatus(
                            text = stringResource(status),
                            modifier = Modifier.searchSectionMotion(motion, this, entry).then(spacing),
                        )
                    }
                }
            }
            if (emptyMessage != null) {
                SearchEmptyNotice(message = emptyMessage, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
private fun SearchResultStatus(
    text: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.background)
            .fillMaxWidth()
            .animateLayoutSize(alignment = Alignment.BottomCenter, type = AnimationType.SEARCH_RESULTS),
    ) {
        AnimatedText(text = text, modifier = Modifier.padding(AppDimensions.SearchResultGap), style = MaterialTheme.typography.bodySmall)
    }
}
