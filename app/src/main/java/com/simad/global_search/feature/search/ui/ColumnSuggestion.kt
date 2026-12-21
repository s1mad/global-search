package com.simad.global_search.feature.search.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.presentation.SearchResultItem
import com.simad.global_search.feature.search.presentation.SearchRowCard
import com.simad.global_search.feature.search.ui.elements.MinimumSubtitleSize
import com.simad.global_search.feature.search.ui.elements.localized
import com.simad.global_search.feature.search.ui.layout.ResultRowSpacing
import com.simad.global_search.feature.search.ui.layout.resultRowHeight
import com.simad.global_search.ui.components.AdviceAction
import com.simad.global_search.ui.components.AdviceCard
import com.simad.global_search.ui.theme.AppDimensions

internal class ColumnSuggestionActions(
    val open: (SearchSource) -> Unit,
    val dismiss: () -> Unit,
)

@Composable
internal fun needsSingleColumn(
    items: List<SearchResultItem>,
    width: Int,
): Boolean {
    val measurer = rememberTextMeasurer()
    val typography = MaterialTheme.typography
    val density = LocalDensity.current
    val inset = with(density) { AppDimensions.CardInset.roundToPx() }
    val reserved = with(density) { AppDimensions.BadgeSize.roundToPx() } + inset * 3
    val height = with(density) { resultRowHeight().roundToPx() }
    val gridWidth = (width - with(density) { ResultRowSpacing.roundToPx() }) / 2 - reserved
    if (gridWidth <= 0) return false
    val rowWidth = width - reserved

    fun improves(
        text: String,
        gridStyle: TextStyle,
        rowStyle: TextStyle,
        lines: Int,
        caption: String? = null,
    ): Boolean {
        val grid = measurer.measure(
            text = text,
            style = gridStyle,
            overflow = TextOverflow.Ellipsis,
            maxLines = lines,
            constraints = Constraints(maxWidth = gridWidth, maxHeight = height),
        )
        if (!grid.isLineEllipsized(grid.lineCount - 1)) return false
        val visible = grid.getLineEnd(grid.lineCount - 1, visibleEnd = true)
        val captionWidth = caption?.let {
            measurer.measure(it, style = typography.labelSmall, maxLines = 1).size.width + inset
        } ?: 0
        if (rowWidth - captionWidth <= gridWidth) return false
        val row = measurer.measure(
            text = text,
            style = rowStyle,
            overflow = TextOverflow.Ellipsis,
            maxLines = if (caption == null) lines else 1,
            constraints = Constraints(maxWidth = rowWidth - captionWidth, maxHeight = height),
        )
        val expanded = row.getLineEnd(row.lineCount - 1, visibleEnd = true)
        return expanded > visible
    }

    return items.any { item ->
        val card = item.card as? SearchRowCard ?: return@any false
        improves(
            text = card.title.localized(),
            gridStyle = typography.bodyMedium,
            rowStyle = typography.bodyLarge,
            lines = if (card.subtitle == null) 2 else 1,
            caption = card.caption?.localized(),
        ) || (
            card.subtitle != null &&
                improves(
                    text = card.subtitle.localized(),
                    gridStyle = if (card.shrinkSubtitleToFit) typography.bodySmall.copy(fontSize = MinimumSubtitleSize) else typography.bodySmall,
                    rowStyle = if (card.shrinkSubtitleToFit) typography.bodyMedium.copy(fontSize = MinimumSubtitleSize) else typography.bodyMedium,
                    lines = 1,
                )
        )
    }
}

@Composable
internal fun ColumnSuggestionCard(
    source: SearchSource,
    actions: ColumnSuggestionActions,
) {
    AdviceCard(
        text = stringResource(R.string.column_suggestion_text),
        primary = AdviceAction(stringResource(R.string.column_suggestion_settings)) { actions.open(source) },
        secondary = AdviceAction(stringResource(R.string.column_suggestion_dismiss), actions.dismiss),
    )
}
