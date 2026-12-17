package com.simad.global_search.feature.search.providers.calendar

import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.core.search.SearchRanker
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.calendar.CalendarRepository
import com.simad.global_search.data.calendar.CalendarTimes
import com.simad.global_search.data.calendar.IndexedEvent
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchProviderUpdate
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

class CalendarSearchProvider
    @Inject
    constructor(
        private val repository: CalendarRepository,
    ) : SearchProvider {
        override val source = SearchSource.CALENDAR

        override fun search(request: SearchRequest): Flow<List<SearchResult>> = updates(request).map { it.results }

        @OptIn(ExperimentalCoroutinesApi::class)
        override fun updates(request: SearchRequest): Flow<SearchProviderUpdate> {
            if (request.query.isBlank()) return upcoming(request)
            val dates = repository.clock
                .map { now ->
                    val zone = ZoneId.systemDefault()
                    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
                    CalendarDateQuery.parse(input = request.query, today = today, fuzzy = request.options.fuzzy) to zone
                }.distinctUntilChanged()
            return dates.flatMapLatest { (query, zone) ->
                if (query == null) {
                    upcoming(request)
                } else {
                    repository.index
                        .mapLatest { index ->
                            if (!index.ready) return@mapLatest null
                            val matchingDays = if (query.dayFragment != null || query.exactDay != null) query.dates().toSet() else null
                            val events = repository.eventsBetween(index, first = query.start, last = query.end, zone = zone) { event ->
                                matchingDays?.contains(event.startDate(zone)) ?: true
                            } ?: return@mapLatest null
                            val results = rank(events = events.events, text = query.text, request = request, chronological = true)
                            SearchProviderUpdate(results, indexGeneration = index.generation, indexIssue = events.issue)
                        }.filterNotNull()
                }
            }
        }

        private fun upcoming(request: SearchRequest): Flow<SearchProviderUpdate> = combine(repository.index, repository.clock) { index, now ->
            val options = index.options?.takeIf { index.ready } ?: return@combine null
            val start = options.agendaStart(now)
            val zone = ZoneId.systemDefault()
            val results = rank(
                events = index.upcoming.events.filter {
                    CalendarTimes.overlaps(
                        event = it.details,
                        start = start,
                        end = Long.MAX_VALUE,
                        zone = zone,
                        includeEndAtStart = options.pastMinutes > 0,
                    )
                },
                text = request.query,
                request = request,
            )
            SearchProviderUpdate(results, indexGeneration = index.generation, indexIssue = index.upcoming.issue)
        }.filterNotNull()

        private fun rank(
            events: List<IndexedEvent>,
            text: String,
            request: SearchRequest,
            chronological: Boolean = false,
        ): List<SearchResult> {
            val terms = CalendarEventTerms.variants(text).map { if (it == request.query) request.term else SearchNormalizer.normalize(it) }
            val byDate = compareBy<SearchResult> { it.calendar?.startDate() }
                .thenByDescending { it.calendar?.allDay }
                .thenBy { it.calendar?.start }
            val byScore = compareByDescending<SearchResult> { it.score }
            val order = if (chronological) byDate.then(byScore) else byScore.then(byDate)
            return events
                .mapNotNull { event ->
                    val score = if (text.isBlank()) {
                        1
                    } else {
                        terms.maxOf { term -> SearchRanker.score(document = event.document, query = term, options = request.options) }
                    }
                    if (score == 0) return@mapNotNull null
                    SearchResult(
                        id = event.id,
                        title = event.title,
                        subtitle = event.details.calendarName,
                        source = source,
                        score = score,
                        action = ResultAction.OpenCalendarEvent(id = event.eventId, start = event.details.start, end = event.details.end),
                        details = SearchResultDetails.Calendar(event = event.details),
                    )
                }.sortedWith(order)
        }
    }
