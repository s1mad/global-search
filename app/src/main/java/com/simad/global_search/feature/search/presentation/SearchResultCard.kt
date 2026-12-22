package com.simad.global_search.feature.search.presentation

import android.content.ComponentName
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.CalendarColorSource
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.data.calendar.CalendarResultDetails
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.selection
import com.simad.global_search.presentation.ServiceArtwork
import com.simad.global_search.presentation.ServiceIcon
import com.simad.global_search.presentation.presentService

internal data class SearchResultItem(
    val result: SearchResult,
    val card: SearchResultCard,
) {
    val action get() = result.selection()
}

internal sealed interface SearchResultCard {
    data class App(
        val component: ComponentName,
        val aliases: AppEntry,
    ) : SearchResultCard

    data object GenericTile : SearchResultCard

    data class Web(
        val title: String,
        val localizedTitles: Map<String, String>,
        val icon: ServiceIcon,
        val browserUrl: String?,
    ) : SearchResultCard {
        fun titleFor(language: String): String = localizedTitles[language] ?: title
    }

    data class Calendar(
        val details: CalendarResultDetails,
        val calendarName: String?,
        val calendarColor: Int?,
        val indicator: CalendarIndicator?,
    ) : SearchResultCard

    data class Calculation(val answer: CalculationAnswerDisplay) : SearchResultCard
}

internal fun SearchUiState.presentResult(
    result: SearchResult,
    calendarIndicator: CalendarIndicator? = null,
    showFilePath: Boolean = false,
): SearchResultItem {
    val copied = copiedResult?.takeIf { it.id == result.id }
    val card = when (result.source) {
        SearchSource.APPS -> (result.action as? ResultAction.LaunchApp)?.component?.let { component ->
            SearchResultCard.App(
                component = component,
                aliases = device.appsByComponent[component] ?: AppEntry(component, result.title, emptyMap()),
            )
        } ?: SearchResultCard.GenericTile

        SearchSource.WEB -> webCard(result)

        SearchSource.CALENDAR -> result.calendar?.let { event ->
            val calendar = preferences.calendarDisplay
            SearchResultCard.Calendar(
                details = event,
                calendarName = event.calendarName.takeIf { calendar.showCalendarName && it.isNotBlank() },
                calendarColor = event.color.takeIf { calendar.colorSource == CalendarColorSource.ANDROID_CALENDAR && it != 0 },
                indicator = calendarIndicator,
            )
        } ?: result.commandCard()

        SearchSource.CALCULATOR, SearchSource.CONVERTER -> result.conversionCard(preferences.suggestedCurrencies, copied)
            ?: SearchResultCard.Calculation(result.answerDisplay(copied))

        SearchSource.FILES -> result.fileCard(copied != null, showFilePath) ?: result.commandCard()

        SearchSource.CONTACTS -> result.contactCard(copied != null)

        SearchSource.SMS -> result.smsCard()

        SearchSource.ACTIONS, SearchSource.SETTINGS -> result.commandCard()
    }
    val displayedResult = if (card is SearchResultCard.Web && result.webService?.destination is SearchServiceDestination.App) {
        result.copy(title = card.title)
    } else {
        result
    }
    return SearchResultItem(displayedResult, card)
}

private fun SearchUiState.webCard(result: SearchResult): SearchResultCard.Web {
    val service = result.webService?.let { presentService(it, websiteIcons, device.apps) }
    return SearchResultCard.Web(
        title = service?.title ?: result.title,
        localizedTitles = service?.localizedTitles.orEmpty(),
        icon = service?.icon ?: ServiceIcon(ServiceArtwork(), null),
        browserUrl = (result.action as? ResultAction.OpenUrl)?.url,
    )
}
