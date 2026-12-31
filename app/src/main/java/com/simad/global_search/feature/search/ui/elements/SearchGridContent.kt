package com.simad.global_search.feature.search.ui.elements

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.simad.global_search.feature.search.model.ResultChoice
import com.simad.global_search.feature.search.model.SearchResultSelection
import com.simad.global_search.feature.search.presentation.EventAccent
import com.simad.global_search.feature.search.presentation.SearchConversionCard
import com.simad.global_search.feature.search.presentation.SearchConversionStatus
import com.simad.global_search.feature.search.presentation.SearchResultCard
import com.simad.global_search.feature.search.presentation.SearchRowCard
import com.simad.global_search.feature.search.ui.layout.SearchElementShape
import com.simad.global_search.feature.search.ui.layout.SearchGridItem
import com.simad.global_search.feature.search.ui.layout.toComposeShape
import com.simad.global_search.feature.search.ui.presentation.calculationProblemText
import com.simad.global_search.feature.search.ui.presentation.calendarTimeLabel
import com.simad.global_search.feature.search.ui.presentation.label
import com.simad.global_search.presentation.ServiceArtwork
import com.simad.global_search.ui.components.SearchServiceIcon
import com.simad.global_search.ui.components.TileSearchElement
import com.simad.global_search.ui.components.animatedGroupedRowShape

@Composable
internal fun SearchGridContent(
    entry: SearchGridItem,
    selected: Boolean,
    actions: SearchResultActions,
    onQueryReplacement: (String) -> Unit,
    draftContent: @Composable (SearchGridItem.Draft, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    calculationResultEnabled: Boolean = true,
    resultQuery: String? = null,
) {
    val result = entry as? SearchGridItem.Result
    val calculation = result?.item?.card as? SearchResultCard.Calculation
    val problem = (entry as? SearchGridItem.Problem)?.value
    if (calculation != null || problem != null) {
        CalculationSearchElement(
            answer = calculation?.answer,
            resultNumber = result?.takeIf { it.rowCount > 1 }?.let { it.row + 1 },
            problem = problem?.let { calculationProblemText(it) },
            shape = animatedGroupedRowShape(shape = (result?.shape ?: SearchElementShape.Single).toComposeShape()),
            selected = selected,
            modifier = modifier,
            onClick = result?.takeIf { calculationResultEnabled }?.let { { actions.execute(SearchResultSelection(it.item.result)) } },
        )
        return
    }
    when (entry) {
        is SearchGridItem.Draft -> {
            draftContent(entry, modifier)
        }

        is SearchGridItem.CalendarEvent -> {
            when (entry.item.card) {
                is SearchResultCard.Calendar -> CalendarSearchElement(
                    title = entry.item.result.title,
                    resultQuery = resultQuery,
                    date = entry.item.card.details
                        .startDate(),
                    timeLabel = calendarTimeLabel(entry.item.card.details, entry.item.card.calendarName),
                    shape = entry.shape,
                    statusLabel = entry.item.card.indicator
                        ?.status
                        ?.label(),
                    calendarColor = entry.item.card.calendarColor
                        ?.let { Color(it or 0xff000000.toInt()) },
                    eventAccent = entry.item.card.indicator
                        ?.accent ?: EventAccent.DEFAULT,
                    progress = entry.item.card.indicator
                        ?.progress,
                    selected = selected,
                    onClick = { actions.execute(SearchResultSelection(entry.item.result)) },
                    modifier = modifier,
                )

                is SearchRowCard -> SearchRowResult(
                    resultId = entry.item.result.id,
                    card = entry.item.card,
                    resultQuery = resultQuery,
                    variant = SearchElementVariant.Row,
                    shape = entry.shape,
                    selected = selected,
                    onAction = { actions.execute(SearchResultSelection(entry.item.result, it)) },
                    modifier = modifier,
                )

                else -> Unit
            }
        }

        is SearchGridItem.Result -> {
            val onAction: (ResultChoice) -> Unit = { actions.execute(SearchResultSelection(entry.item.result, it)) }
            when (entry.item.card) {
                is SearchResultCard.App -> SearchAppTile(entry.item.result, entry.item.card, selected, actions, resultQuery)

                is SearchResultCard.Web -> SearchWebTile(entry.item.result, entry.item.card, selected, actions, resultQuery)

                SearchResultCard.GenericTile -> TileSearchElement(
                    title = entry.item.result.title,
                    titleCrossfadeKey = resultQuery,
                    selected = selected,
                    icon = { size -> SearchServiceIcon(artwork = ServiceArtwork(), size = size) },
                    onClick = { actions.execute(SearchResultSelection(entry.item.result)) },
                )

                is SearchRowCard -> SearchRowResult(
                    resultId = entry.item.result.id,
                    card = entry.item.card,
                    resultQuery = resultQuery,
                    variant = if (entry.columns == 1) SearchElementVariant.Row else SearchElementVariant.Grid,
                    neighbor = entry.neighbor,
                    shape = entry.shape,
                    selected = selected,
                    onAction = onAction,
                    modifier = modifier,
                )

                is SearchConversionCard -> SearchConversionResult(
                    card = entry.item.card,
                    selected = selected,
                    onAction = onAction,
                    onConversion = { actions.convert(entry.item.result, it)?.let(onQueryReplacement) },
                )

                is SearchConversionStatus -> ConversionStatusSearchElement(
                    status = entry.item.card,
                    selected = selected,
                    onClick = if (entry.item.card.canOpenRateSource) ({ actions.execute(SearchResultSelection(entry.item.result)) }) else null,
                    modifier = modifier,
                )

                is SearchResultCard.Calculation, is SearchResultCard.Calendar -> Unit
            }
        }

        else -> {}
    }
}
