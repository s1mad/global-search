package com.simad.global_search.feature.search.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.feature.search.ui.animations.LocalSearchTileReplacement
import com.simad.global_search.feature.search.ui.animations.SearchMotionLayer
import com.simad.global_search.feature.search.ui.animations.SearchSectionMotion
import com.simad.global_search.feature.search.ui.animations.searchSectionMotion
import com.simad.global_search.feature.search.ui.layout.ResultHeaderHeight
import com.simad.global_search.feature.search.ui.layout.ResultRowSpacing
import com.simad.global_search.feature.search.ui.layout.SearchGridItem
import com.simad.global_search.feature.search.ui.layout.SearchItemMeasurements
import com.simad.global_search.feature.search.ui.layout.geometry
import com.simad.global_search.feature.search.ui.layout.key
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions

internal data class SearchSectionActionSpec(
    val label: String,
    val description: String,
    val enabled: Boolean = true,
    val pending: Boolean = false,
    val onLongClickLabel: String? = null,
    val onLongClick: (() -> Unit)? = null,
    val onClick: () -> Unit,
)

@Composable
internal fun SearchSectionHeader(
    title: String,
    subtitle: String?,
    action: SearchSectionActionSpec?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ResultHeaderHeight)
            .padding(start = AppDimensions.CardInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            AnimatedText(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                AnimatedText(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (action != null) SearchSectionAction(action)
    }
}

internal data class SearchElementsSectionContent(
    val title: String,
    val subtitle: String?,
    val usesTiles: Boolean,
    val entries: List<SearchGridItem>,
    val appEdgeId: String?,
    val columnSuggestion: (@Composable () -> Unit)?,
    val headerAction: SearchSectionActionSpec?,
    val footerAction: SearchSectionActionSpec?,
)

@Suppress("ktlint:standard:function-naming")
internal fun LazyGridScope.SearchElementsSection(
    section: SearchElementsSectionContent,
    motion: SearchSectionMotion,
    measurements: SearchItemMeasurements,
    onResultHover: ((String) -> Unit)?,
    content: @Composable (SearchGridItem, Modifier) -> Unit,
) {
    items(
        items = section.entries,
        key = { it.key() },
        contentType = { it.contentType() },
        span = { GridItemSpan(it.geometry().span) },
    ) { entry ->
        val geometry = entry.geometry()
        val spacing = with(measurements) { Modifier.measureSearchItem(entry, entry.key(), geometry) }
            .resultHover(entry.result?.id, onResultHover)
        when (entry) {
            is SearchGridItem.EmptyCells -> {
                Spacer(modifier = Modifier.height(0.dp))
            }

            is SearchGridItem.CalendarEvent -> {
                content(entry, Modifier.searchSectionMotion(motion, this, entry, priority = 1f / (entry.order + 2)).then(spacing))
            }

            is SearchGridItem.Result, is SearchGridItem.Problem -> {
                val result = entry as? SearchGridItem.Result
                val tile = section.usesTiles
                val app = tile && result?.value?.source == SearchSource.APPS
                val modifier = Modifier
                    .searchSectionMotion(
                        sectionMotion = motion,
                        scope = this,
                        entry = entry,
                        priority = if (tile && result?.value?.id == motion.selectedId) 1f else 0f,
                        layer = if (app) SearchMotionLayer.APP_TILE else SearchMotionLayer.RESULT,
                        appEdge = result != null && result.value.id == section.appEdgeId,
                    ).then(spacing)
                val cell = if (tile && result != null) modifier.searchTileInset(result.column) else modifier
                Box(modifier = cell) {
                    if (tile) {
                        CompositionLocalProvider(LocalSearchTileReplacement provides { motion.pulseTileReplacement(entry.key()) }) {
                            content(entry, Modifier)
                        }
                    } else {
                        content(entry, Modifier)
                    }
                }
            }

            is SearchGridItem.Header -> {
                Column(
                    modifier = Modifier
                        .searchSectionMotion(
                            sectionMotion = motion,
                            scope = this,
                            entry = entry,
                            priority = 2f,
                            layer = if (entry.source == SearchSource.APPS) SearchMotionLayer.APPS_HEADER else SearchMotionLayer.RESULT,
                        ).then(spacing),
                ) {
                    SearchSectionHeader(section.title, section.subtitle, section.headerAction)
                }
            }

            SearchGridItem.ColumnSuggestion -> {
                Box(modifier = Modifier.searchSectionMotion(motion, this, entry).then(spacing)) {
                    section.columnSuggestion?.invoke()
                }
            }

            is SearchGridItem.EndCollapse -> {
                Box(
                    modifier = Modifier
                        .searchSectionMotion(motion, this, entry)
                        .then(spacing)
                        .background(MaterialTheme.colorScheme.background)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    section.footerAction?.let { SearchSectionAction(it) }
                }
            }

            else -> {
                content(entry, Modifier.searchSectionMotion(motion, this, entry).then(spacing))
            }
        }
    }
}

private fun Modifier.resultHover(
    id: String?,
    onHover: ((String) -> Unit)?,
): Modifier {
    if (id == null || onHover == null) return this
    return pointerInput(id, onHover) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type != PointerEventType.Enter && event.type != PointerEventType.Move) continue
                if (event.changes.any { it.type == PointerType.Mouse && !it.pressed && (event.type == PointerEventType.Enter || it.position != it.previousPosition) }) {
                    onHover(id)
                }
            }
        }
    }
}

@Composable
private fun SearchSectionAction(
    action: SearchSectionActionSpec,
) {
    val colors = MaterialTheme.colorScheme
    val color = if (action.enabled || action.pending) colors.primary else colors.onSurface.copy(alpha = 0.38f)
    Box(
        modifier = Modifier
            .height(ResultHeaderHeight)
            .widthIn(min = AppDimensions.SectionActionWidth)
            .clip(CircleShape)
            .combinedClickable(
                enabled = action.enabled,
                role = Role.Button,
                onLongClickLabel = action.onLongClickLabel,
                onLongClick = action.onLongClick,
                onClick = action.onClick,
            ).semantics { contentDescription = action.description }
            .padding(horizontal = AppDimensions.CardInset),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedText(
            text = action.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = color,
        )
    }
}

internal fun Modifier.searchTileInset(column: Int): Modifier {
    val step = (AppDimensions.IconTileGap - ResultRowSpacing) / AppGrid.COLUMNS
    return padding(start = step * column, end = step * (AppGrid.COLUMNS - 1 - column))
}

private fun SearchGridItem.contentType(): Any? = when (this) {
    is SearchGridItem.Result -> value.source
    is SearchGridItem.Problem -> SearchSource.CALCULATOR
    is SearchGridItem.CalendarEvent -> "agenda_event"
    is SearchGridItem.Header -> "header"
    is SearchGridItem.Draft -> "calculationDraft"
    else -> null
}
