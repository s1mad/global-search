package com.simad.global_search.feature.search.presentation

import androidx.annotation.StringRes
import com.simad.global_search.R
import com.simad.global_search.core.math.calculator.CalculationProblem
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.core.settings.ResultColumns
import com.simad.global_search.core.settings.ResultExpansion
import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchProviderPhase
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultOrigin

internal data class SearchSections(
    val sections: List<SearchSection>,
    val showLoading: Boolean,
    @get:StringRes val emptyMessage: Int?,
) {
    companion object {
        val Empty = SearchSections(
            sections = emptyList(),
            showLoading = true,
            emptyMessage = null,
        )
    }
}

internal data class SearchSection(
    val source: SearchSource,
    val items: List<SearchResultItem>,
    val columns: Int,
    val groupCalendarByDate: Boolean,
    val drafts: List<SearchDraft>,
    val calculationProblem: CalculationProblem?,
    val issue: IndexIssue?,
    val action: SearchSectionAction?,
    val expanded: Boolean,
    val hasMore: Boolean,
    val collapseAtEnd: Boolean,
    val origin: SearchResultOrigin? = null,
    val expansionCount: Int = 0,
    val pending: Boolean = false,
    val canSuggestSingleColumn: Boolean = false,
)

internal sealed interface SearchSectionAction {
    data class Access(val action: SearchAccessAction) : SearchSectionAction

    data object AddDraft : SearchSectionAction

    data class More(
        val enabled: Boolean,
        val canCollapse: Boolean,
    ) : SearchSectionAction

    data class Collapse(val enabled: Boolean) : SearchSectionAction
}

internal fun SearchUiState.searchSections(
    workspaceVisible: Boolean,
    recognizedMath: Boolean,
    previousNoticeSources: Set<SearchSource> = emptySet(),
    previousCalculations: List<SearchResultItem> = emptyList(),
    expandedResults: Map<SearchSource, Int> = emptyMap(),
): SearchSections {
    val ready = displayReady || appsReadyForInitialDisplay
    val sources = sources.mapNotNull { (source, snapshot) -> snapshot.visible?.let { source to it } }.toMap().let { results ->
        if (calculation.awaitingAnswer && calculation.problem == null && results[SearchSource.CALCULATOR].isNullOrEmpty() &&
            previousCalculations.isNotEmpty()
        ) {
            results + (SearchSource.CALCULATOR to previousCalculations.map { it.result })
        } else {
            results
        }
    }
    val calendarOrigin = this.sources[SearchSource.CALENDAR]?.origin
    val retainedAgenda = calendarOrigin != null && SearchSource.CALENDAR in sources &&
        results.providers[SearchSource.CALENDAR]?.phase == SearchProviderPhase.Pending
    val agendaAnchorReady = retainedAgenda || results.sourceFilter == SearchSource.CALENDAR ||
        SearchSource.APPS !in preferences.enabled || SearchSource.APPS in sources || hasCurrentResults(SearchSource.APPS)
    val calendarQuery = calendarOrigin?.query ?: results.query
    val calendarFilter = if (calendarQuery.isBlank() && input.parsed.query.isNotBlank() && calendarOrigin != null) {
        calendarOrigin.sourceFilter
    } else {
        results.sourceFilter
    }
    val showAgenda = (preferences.calendarWidgetEnabled || calendarFilter == SearchSource.CALENDAR) &&
        ready && agendaAnchorReady && calendarQuery.isBlank() && SearchSource.CALENDAR in preferences.enabled &&
        (calendarFilter == null || calendarFilter == SearchSource.CALENDAR) && device.permissions.calendar
    val hideCalendarOnHome = results.sourceFilter == null && input.parsed.query.isBlank() && !preferences.calendarWidgetEnabled
    val visible = if (hideCalendarOnHome || (calendarQuery.isBlank() && !showAgenda)) sources - SearchSource.CALENDAR else sources
    val limits = if (results.sourceFilter == null) {
        buildMap {
            put(SearchSource.APPS, AppGrid.resultLimit(rows = preferences.appRows))
            put(SearchSource.WEB, AppGrid.resultLimit(rows = preferences.webRows))
            ResultColumns.editableSources.forEach { source ->
                put(source, ResultExpansion.LIST_PREVIEW)
            }
        }
    } else {
        emptyMap()
    }
    val timeline = CalendarTimeline(
        results = visible[SearchSource.CALENDAR].orEmpty(),
        now = device.calendarTime,
        showAgenda = showAgenda,
        display = preferences.calendarDisplay,
    )
    val calendarPreview = timeline.preview(limit = if (showAgenda) preferences.upcomingCount else ResultExpansion.LIST_PREVIEW)
    val hasMore = mutableSetOf<SearchSource>()
    val expanded = mutableSetOf<SearchSource>()
    val sections = visible.mapValues { (source, items) ->
        val preview = if (source == SearchSource.CALENDAR && calendarFilter == null) calendarPreview else limits[source]?.let(items::take)
        val candidates = if (source == SearchSource.CALENDAR) timeline.ordered else items
        if (preview == null || preview.size >= candidates.size) return@mapValues preview ?: candidates

        val extraResultCount = expandedResults.getOrDefault(source, 0)
        val displayed = if (extraResultCount > 0) {
            expanded += source
            if (source == SearchSource.CALENDAR) {
                expandCalendar(candidates = candidates, preview = preview, extraResultCount = extraResultCount)
            } else {
                candidates.take(preview.size + extraResultCount)
            }
        } else {
            preview
        }
        if (displayed.size < candidates.size) hasMore += source
        displayed
    }
    val pending = this.sources.values.any { it.phase == SearchProviderPhase.Pending }
    val hasVisibleResults = sections.values.any { it.isNotEmpty() }
    val web = this.sources[SearchSource.WEB]
    val deferNewAccess = results.sourceFilter == null && input.parsed.query.isNotBlank() && web?.phase == SearchProviderPhase.Pending && web.visible == null &&
        preferences.searchServices.isNotEmpty()
    val hasSourceNotice = this.sources.keys.any(::hasSourceNotice)
    val showLoading = (pending && !hasVisibleResults) || !resultsCurrent
    val emptyMessage = when {
        input.text.isBlank() || hasVisibleResults || workspaceVisible || hasSourceNotice -> null
        showLoading -> R.string.search_in_progress.takeIf { input.parsed.query.isNotBlank() }
        ready -> R.string.search_no_matches
        else -> null
    }
    val calendarIndicators = timeline.indicators(visible = sections[SearchSource.CALENDAR].orEmpty())
    val groupCalendarByDate = !showAgenda || calendarFilter == SearchSource.CALENDAR || SearchSource.CALENDAR in expanded
    val order = if (preferences.prioritizeCalculations && results.query.isNotBlank()) {
        val hasConversion = sections[SearchSource.CONVERTER].orEmpty().any { it.action is ResultAction.Copy }
        preferences.order.sortedBy { source ->
            when {
                source == SearchSource.CALCULATOR && (!sections[source].isNullOrEmpty() || (workspaceVisible && recognizedMath && !hasConversion)) -> 0
                source == SearchSource.CONVERTER && hasConversion -> 1
                else -> 2
            }
        }
    } else {
        preferences.order
    }
    val displaySections = order.mapNotNull { source ->
        val items = sections[source].orEmpty()
        val workspace = source == SearchSource.CALCULATOR && workspaceVisible
        val access = this.sources[source]?.accessAction
        val accessOnly = access != null && this.sources[source]?.issue == null
        if (deferNewAccess && accessOnly && items.isEmpty() && source !in previousNoticeSources) return@mapNotNull null
        if (!hasSourceNotice(source) && items.isEmpty() && !workspace) return@mapNotNull null
        val duplicateNames = if (source == SearchSource.FILES) items.groupingBy { it.title }.eachCount() else emptyMap()
        val columns = preferences.resultColumns.forSource(source)
        val indicators = if (source == SearchSource.CALENDAR) calendarIndicators else emptyMap()
        val isExpanded = source in expanded
        val more = source in hasMore
        val enabled = hasCurrentResults(source)
        SearchSection(
            source = source,
            items = items.map { result ->
                presentResult(result, indicators[result.id], showFilePath = duplicateNames.getOrDefault(result.title, 0) > 1)
            },
            columns = columns,
            groupCalendarByDate = source == SearchSource.CALENDAR && groupCalendarByDate,
            drafts = if (workspace) calculation.drafts.drafts else emptyList(),
            calculationProblem = calculation.problem.takeIf { workspace },
            issue = this.sources[source]?.issue,
            action = when {
                access != null -> SearchSectionAction.Access(access)
                workspace -> SearchSectionAction.AddDraft.takeIf { calculation.drafts.canAdd }
                more -> SearchSectionAction.More(enabled = enabled, canCollapse = isExpanded)
                isExpanded -> SearchSectionAction.Collapse(enabled)
                else -> null
            },
            expanded = isExpanded,
            hasMore = more,
            collapseAtEnd = isExpanded && !more && items.size > MAX_ROWS_BEFORE_END_COLLAPSE * columns,
            origin = this.sources[source]?.origin,
            expansionCount = if (isExpanded) expandedResults.getOrDefault(source, 0) else 0,
            canSuggestSingleColumn = enabled && preferences.canSuggestSingleColumn(source),
            pending = this.sources[source]?.phase == SearchProviderPhase.Pending,
        )
    }
    return SearchSections(
        sections = displaySections.sortedBy { it.action is SearchSectionAction.Access },
        showLoading = showLoading,
        emptyMessage = emptyMessage,
    )
}

private fun SearchUiState.hasSourceNotice(source: SearchSource): Boolean {
    val snapshot = sources[source] ?: return false
    val showIssue = input.text.isNotBlank() || source == SearchSource.APPS ||
        (source == SearchSource.CALENDAR && preferences.calendarWidgetEnabled)
    return snapshot.accessAction != null || (showIssue && snapshot.issue != null)
}

private const val MAX_ROWS_BEFORE_END_COLLAPSE = 8

private fun expandCalendar(
    candidates: List<SearchResult>,
    preview: List<SearchResult>,
    extraResultCount: Int,
): List<SearchResult> {
    val ids = preview.mapTo(mutableSetOf()) { it.id }
    candidates
        .asSequence()
        .filter { it.id !in ids }
        .take(extraResultCount)
        .forEach { ids.add(it.id) }
    return candidates.filter { it.id in ids }
}
