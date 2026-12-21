package com.simad.global_search.feature.search.ui.elements

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.simad.global_search.feature.search.model.ResultChoice
import com.simad.global_search.feature.search.model.selection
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
            onClick = result?.takeIf { calculationResultEnabled }?.let { { actions.execute(it.item.action) } },
        )
        return
    }
    when (entry) {
        is SearchGridItem.Draft -> {
            draftContent(entry, modifier)
        }

        is SearchGridItem.CalendarEvent -> {
            val item = entry.item
            when (val card = item.card) {
                is SearchResultCard.Calendar -> CalendarSearchElement(
                    title = entry.value.title,
                    resultQuery = resultQuery,
                    date = card.details.startDate(),
                    timeLabel = calendarTimeLabel(card.details, card.calendarName),
                    shape = entry.shape,
                    statusLabel = card.indicator?.status?.label(),
                    calendarColor = card.calendarColor?.let { Color(it or 0xff000000.toInt()) },
                    eventAccent = card.indicator?.accent ?: EventAccent.DEFAULT,
                    progress = card.indicator?.progress,
                    selected = selected,
                    onClick = { actions.execute(item.action) },
                    modifier = modifier,
                )

                is SearchRowCard -> SearchRowResult(
                    resultId = entry.value.id,
                    card = card,
                    resultQuery = resultQuery,
                    variant = SearchElementVariant.Row,
                    shape = entry.shape,
                    selected = selected,
                    onAction = { actions.execute(entry.value.selection(it)) },
                    modifier = modifier,
                )

                else -> Unit
            }
        }

        is SearchGridItem.Result -> {
            val item = entry.item
            val onAction: (ResultChoice) -> Unit = { actions.execute(entry.value.selection(it)) }
            when (val card = item.card) {
                is SearchResultCard.App -> SearchAppTile(entry.value, card, selected, actions, resultQuery)

                is SearchResultCard.Web -> SearchWebTile(entry.value, card, selected, actions, resultQuery)

                SearchResultCard.GenericTile -> TileSearchElement(
                    title = entry.value.title,
                    titleCrossfadeKey = resultQuery,
                    selected = selected,
                    icon = { size -> SearchServiceIcon(artwork = ServiceArtwork(), size = size) },
                    onClick = { actions.execute(item.action) },
                )

                is SearchRowCard -> SearchRowResult(
                    resultId = entry.value.id,
                    card = card,
                    resultQuery = resultQuery,
                    variant = if (entry.columns == 1) SearchElementVariant.Row else SearchElementVariant.Grid,
                    neighbor = entry.neighbor,
                    shape = entry.shape,
                    selected = selected,
                    onAction = onAction,
                    modifier = modifier,
                )

                is SearchConversionCard -> SearchConversionResult(
                    card = card,
                    selected = selected,
                    onAction = onAction,
                    onConversion = { actions.convert(entry.value, it)?.let(onQueryReplacement) },
                )

                is SearchConversionStatus -> ConversionStatusSearchElement(
                    status = card,
                    selected = selected,
                    onClick = if (card.canOpenRateSource) ({ actions.execute(item.action) }) else null,
                    modifier = modifier,
                )

                is SearchResultCard.Calculation, is SearchResultCard.Calendar -> Unit
            }
        }

        else -> {
            Unit
        }
    }
}
