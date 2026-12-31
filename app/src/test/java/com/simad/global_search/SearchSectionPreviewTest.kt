package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.core.settings.ResultColumns
import com.simad.global_search.core.settings.ResultExpansion
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.calendar.CalendarResultDetails
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchInput
import com.simad.global_search.feature.search.model.SearchProviderPhase
import com.simad.global_search.feature.search.model.SearchProviderSnapshot
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import com.simad.global_search.feature.search.model.SearchState
import com.simad.global_search.feature.search.presentation.SearchAccessAction
import com.simad.global_search.feature.search.presentation.SearchUiState
import com.simad.global_search.feature.search.presentation.searchSections
import com.simad.global_search.feature.search.ui.layout.SearchElementShape
import com.simad.global_search.feature.search.ui.layout.SearchGridItem
import com.simad.global_search.feature.search.ui.layout.geometry
import com.simad.global_search.feature.search.ui.layout.gridItems
import com.simad.global_search.feature.search.ui.layout.sectionLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchSectionPreviewTest {
    @Test
    fun columnSuggestionIsASeparateFullWidthItemBelowTheSectionWithoutChangingKeyboardOrder() {
        val files = results(SearchSource.FILES, 3)
        val sms = results(SearchSource.SMS, 2)
        val layout = layout(mapOf(SearchSource.FILES to files, SearchSource.SMS to sms))
        for (start in listOf(true, false)) {
            val sections = layout.sectionLayouts(start, suggestion = SearchSource.FILES)
            val fileSection = sections.single { it.section.source == SearchSource.FILES }
            assertEquals(files, fileSection.keyboardResults)
            assertEquals(SearchGridItem.ColumnSuggestion, fileSection.visualItems.first())
            assertEquals(
                AppGrid.COLUMNS,
                fileSection.visualItems
                    .first()
                    .geometry()
                    .span,
            )
            assertEquals(1, sections.gridItems().count { it == SearchGridItem.ColumnSuggestion })
            assertEquals(layout.sectionLayouts(start).gridItems(), sections.gridItems().filterNot { it == SearchGridItem.ColumnSuggestion })
        }
    }

    @Test
    fun mirroringAPartialRowKeepsTheKeyboardOrder() {
        val apps = results(SearchSource.APPS, 6)
        val layout = layout(sections = mapOf(SearchSource.APPS to apps))
        val start = layout.sectionLayouts(rankStartsAtStart = true).single()
        val end = layout.sectionLayouts(rankStartsAtStart = false).single()

        assertEquals(apps, start.keyboardResults)
        assertEquals(apps, end.keyboardResults)
        assertEquals(apps, start.visualItems.mapNotNull { it.result })
        assertEquals(apps.take(4).reversed() + apps.takeLast(2).reversed(), end.visualItems.mapNotNull { it.result })
        val startRow = start.visualItems.filterIsInstance<SearchGridItem.Result>().takeLast(2)
        val endRow = end.visualItems.filterIsInstance<SearchGridItem.Result>().takeLast(2)
        assertEquals(listOf(0, 1), startRow.map { it.column })
        assertEquals(listOf(2, 3), endRow.map { it.column })
        assertEquals(
            2,
            start.visualItems
                .filterIsInstance<SearchGridItem.EmptyCells>()
                .single()
                .gridSpan,
        )
        assertEquals(
            2,
            end.visualItems
                .filterIsInstance<SearchGridItem.EmptyCells>()
                .single()
                .gridSpan,
        )
    }

    @Test
    fun smsSharesFileRowGeometryInEitherColumnMode() {
        val messages = results(SearchSource.SMS, 3)
        val files = results(SearchSource.FILES, 3)
        for (columns in ResultColumns.range) {
            val content = layout(
                sections = mapOf(SearchSource.SMS to messages, SearchSource.FILES to files),
                columns = ResultColumns(files = columns, sms = columns),
            )
            for (rankStartsAtStart in listOf(false, true)) {
                val sections = content.sectionLayouts(rankStartsAtStart).associateBy { it.section.source }
                val sms = sections.getValue(SearchSource.SMS)
                val file = sections.getValue(SearchSource.FILES)
                val smsRows = sms.visualItems.filterIsInstance<SearchGridItem.Result>()
                assertEquals(messages, sms.keyboardResults)
                assertEquals(files, file.keyboardResults)
                assertEquals(if (columns == 1) 3 else 2, smsRows.map { it.row }.distinct().size)
                assertEquals(
                    file.visualItems.filterIsInstance<SearchGridItem.Result>().map(SearchGridItem::geometry),
                    smsRows.map(SearchGridItem::geometry),
                )
                assertEquals(file.header.geometry().bottom, sms.header.geometry().bottom)
            }
        }
    }

    @Test
    fun groupedCalendarKeepsItsVisualOrderForKeyboardSelection() {
        val (first, sameDay, nextDay) = results(SearchSource.CALENDAR, 3).mapIndexed { index, result ->
            val start = (index / 2 + 1) * 86_400_000L
            result.copy(
                details = SearchResultDetails.Calendar(
                    CalendarResultDetails(start, start + 86_400_000L, allDay = true, calendarName = "Calendar", account = "", color = 0, location = ""),
                ),
            )
        }
        val layout = layout(sections = mapOf(SearchSource.CALENDAR to listOf(nextDay, first, sameDay)))
        val section = layout.sectionLayouts(rankStartsAtStart = false).single()
        val cards = section.visualItems.filterIsInstance<SearchGridItem.CalendarEvent>()

        assertEquals(listOf(first, sameDay, nextDay), section.keyboardResults)
        assertEquals(section.keyboardResults, cards.map { it.item.result })
        assertEquals(listOf(SearchElementShape.BottomEdge, SearchElementShape.TopEdge, SearchElementShape.Single), cards.map { it.shape })
        assertEquals(listOf(false, false, true), cards.map { it.separateDay })
    }

    @Test
    fun aSectionWithOnlyAnAccessActionAppearsNextToTheSearchField() {
        for (source in listOf(SearchSource.CALENDAR, SearchSource.CONTACTS, SearchSource.FILES)) {
            val layout = layout(sections = emptyMap(), filter = source, granted = false)
            val sections = layout.sectionLayouts(rankStartsAtStart = true)
            val bottom = sections.first()

            assertEquals(source, bottom.header.source)
            assertEquals(SearchAccessAction.Configure, bottom.header.accessAction)
            assertEquals(listOf(bottom.header), bottom.visualItems)
            assertTrue(bottom.keyboardResults.isEmpty())
        }
    }

    @Test
    fun previewsUseWholeRowsAndShowMoreOnlyWhenThereAreAdditionalMatches() {
        val preview = items(
            sections = mapOf(
                SearchSource.APPS to results(SearchSource.APPS, 9),
                SearchSource.CALENDAR to results(SearchSource.CALENDAR, 7),
                SearchSource.FILES to results(SearchSource.FILES, 4),
            ),
        )
        val counts = preview.mapNotNull { it.result }.groupingBy { it.source }.eachCount()
        assertEquals(mapOf(SearchSource.APPS to 8, SearchSource.CALENDAR to 4, SearchSource.FILES to 4), counts)
        val more = preview
            .filterIsInstance<SearchGridItem.Header>()
            .filter { it.hasMore }
            .map { it.source }
            .toSet()
        assertEquals(setOf(SearchSource.APPS, SearchSource.CALENDAR), more)
    }

    @Test
    fun sourceViewUsesTheFullResultList() {
        val entries = results(source = SearchSource.APPS, count = 13)
        val full = items(sections = mapOf(SearchSource.APPS to entries), filter = SearchSource.APPS)
        assertEquals(entries, full.mapNotNull { it.result })
        assertFalse(full.filterIsInstance<SearchGridItem.Header>().any { it.hasMore })
    }

    @Test
    fun expandingASectionAddsUpToTheLimitAndKeepsTheOtherPreviews() {
        val files = results(source = SearchSource.FILES, count = 39)
        val apps = results(source = SearchSource.APPS, count = 14)
        val sections = mapOf(SearchSource.FILES to files, SearchSource.APPS to apps)

        for (limit in listOf(10, 20, 30)) {
            val list = items(sections = sections, expandedResults = mapOf(SearchSource.FILES to limit))
            val displayed = list.mapNotNull { it.result }.groupBy { it.source }
            assertEquals(files.take(4 + limit), displayed[SearchSource.FILES])
            assertEquals(apps.take(8), displayed[SearchSource.APPS])
            assertEquals(listOf(SearchSource.FILES), list.filterIsInstance<SearchGridItem.Header>().filter { it.expanded }.map { it.source })
            assertTrue(list.filterIsInstance<SearchGridItem.Header>().first { it.source == SearchSource.FILES }.hasMore)
            assertTrue(list.filterIsInstance<SearchGridItem.EndCollapse>().isEmpty())
        }
        val exhausted = items(sections = sections, expandedResults = mapOf(SearchSource.FILES to 40))
        assertEquals(files, exhausted.mapNotNull { it.result }.filter { it.source == SearchSource.FILES })
        assertFalse(exhausted.filterIsInstance<SearchGridItem.Header>().first { it.source == SearchSource.FILES }.hasMore)
        assertEquals(SearchSource.FILES, exhausted.filterIsInstance<SearchGridItem.EndCollapse>().single().source)
    }

    @Test
    fun expandingAppsAllowsAPartialRowAndOffersMoreUntilExhausted() {
        for ((available, displayed) in listOf(27 to 27, 29 to 28)) {
            val apps = results(source = SearchSource.APPS, count = available)
            val sections = mapOf(SearchSource.APPS to apps)
            val expanded = items(sections = sections, expandedResults = mapOf(SearchSource.APPS to ResultExpansion.batch(rows = ResultExpansion.DEFAULT, columns = AppGrid.COLUMNS)))
            assertEquals(apps.take(displayed), expanded.mapNotNull { it.result })
            val header = expanded.filterIsInstance<SearchGridItem.Header>().single()
            assertTrue(header.expanded)
            assertEquals(available > displayed, header.hasMore)
            val collapsed = items(sections = sections)
            assertEquals(apps.take(8), collapsed.mapNotNull { it.result })
        }
    }

    @Test
    fun sectionsExpandAndCollapseIndependently() {
        val sections = mapOf(
            SearchSource.APPS to results(SearchSource.APPS, 23),
            SearchSource.FILES to results(SearchSource.FILES, 35),
            SearchSource.CALENDAR to results(SearchSource.CALENDAR, 9),
        )
        val expanded = mapOf(SearchSource.APPS to 8, SearchSource.FILES to 20, SearchSource.CALENDAR to 10)
        val all = items(sections = sections, expandedResults = expanded)
        assertEquals(
            expanded.keys,
            all
                .filterIsInstance<SearchGridItem.Header>()
                .filter { it.expanded }
                .map { it.source }
                .toSet(),
        )
        assertEquals(mapOf(SearchSource.APPS to 16, SearchSource.FILES to 24, SearchSource.CALENDAR to 9), all.mapNotNull { it.result }.groupingBy { it.source }.eachCount())

        val afterCollapse = items(sections = sections, expandedResults = expanded - SearchSource.CALENDAR)
        assertEquals(mapOf(SearchSource.APPS to 16, SearchSource.FILES to 24, SearchSource.CALENDAR to 4), afterCollapse.mapNotNull { it.result }.groupingBy { it.source }.eachCount())
        assertEquals(
            setOf(SearchSource.APPS, SearchSource.FILES),
            afterCollapse
                .filterIsInstance<SearchGridItem.Header>()
                .filter { it.expanded }
                .map { it.source }
                .toSet(),
        )
    }

    @Test
    fun previewsWebAndCustomGridsInWholeRows() {
        val services = results(source = SearchSource.WEB, count = 25)
        val contacts = results(source = SearchSource.CONTACTS, count = 10)
        val sections = mapOf(SearchSource.WEB to services, SearchSource.CONTACTS to contacts)
        val columns = ResultColumns(contacts = 2)
        val preview = items(sections = sections, columns = columns).filterIsInstance<SearchGridItem.Result>()
        assertEquals(
            listOf(2, 2),
            preview
                .filter { it.item.result.source == SearchSource.CONTACTS }
                .groupingBy { it.row }
                .eachCount()
                .values
                .toList(),
        )
        assertEquals(services.take(4), preview.filter { it.item.result.source == SearchSource.WEB }.map { it.item.result })

        val batch = ResultExpansion.batch(rows = ResultExpansion.DEFAULT, columns = columns.forSource(SearchSource.WEB))
        val expanded = items(sections = sections, columns = columns, expandedResults = mapOf(SearchSource.WEB to batch))
        assertEquals(services.take(24), expanded.mapNotNull { it.result }.filter { it.source == SearchSource.WEB })
        assertTrue(expanded.filterIsInstance<SearchGridItem.Header>().single { it.source == SearchSource.WEB }.hasMore)
    }

    @Test
    fun previewRowsKeepTheServiceOrderAndExpandIndependently() {
        val services = results(source = SearchSource.WEB, count = 24).reversed()
        val sections = mapOf(SearchSource.WEB to services)
        for (rows in 1..5) {
            val layout = layout(sections, webRows = rows)
            val web = layout.sections.single()
            assertEquals(4, web.columns)
            assertEquals(services.take(rows * 4), web.items.map { it.result })
            assertTrue(web.hasMore)
        }
        val expanded = layout(sections, webRows = 5, expandedResults = mapOf(SearchSource.WEB to 8)).sections.single()
        assertEquals(services, expanded.items.map { it.result })
        assertTrue(expanded.expanded)
        assertFalse(expanded.hasMore)
    }

    @Test
    fun prioritizesAvailableCalculationsWithoutReorderingOtherSources() {
        val apps = results(SearchSource.APPS, 2)
        val settings = results(SearchSource.SETTINGS, 1)
        val calculation = results(SearchSource.CALCULATOR, 1)
        val conversion = results(SearchSource.CONVERTER, 1)
        val sections = mapOf(
            SearchSource.APPS to apps,
            SearchSource.SETTINGS to settings,
            SearchSource.CALCULATOR to calculation,
            SearchSource.CONVERTER to conversion,
        )
        assertEquals(calculation + conversion + apps + settings, items(sections = sections).mapNotNull { it.result })
        assertEquals(
            calculation + conversion + apps + settings,
            items(
                sections = sections,
                order = listOf(SearchSource.CONVERTER, SearchSource.APPS, SearchSource.SETTINGS, SearchSource.CALCULATOR),
            ).mapNotNull { it.result },
        )
        val unavailable = conversion.map { it.copy(action = ResultAction.OpenUrl("https://example.com/rates")) }
        assertEquals(
            apps + settings + unavailable,
            items(sections = sections + (SearchSource.CALCULATOR to emptyList()) + (SearchSource.CONVERTER to unavailable)).mapNotNull { it.result },
        )
        assertEquals(apps + settings + calculation + conversion, items(sections = sections, prioritizeCalculations = false).mapNotNull { it.result })
        assertEquals(apps + settings, items(sections = sections - setOf(SearchSource.CALCULATOR, SearchSource.CONVERTER)).mapNotNull { it.result })
    }

    private fun items(
        sections: Map<SearchSource, List<SearchResult>>,
        filter: SearchSource? = null,
        expandedResults: Map<SearchSource, Int> = emptyMap(),
        columns: ResultColumns = ResultColumns(),
        prioritizeCalculations: Boolean = true,
        order: List<SearchSource> = SearchSource.entries.toList(),
    ) = layout(sections, filter, expandedResults, columns, prioritizeCalculations, order).let { layout ->
        layout.sectionLayouts(rankStartsAtStart = true).gridItems()
    }

    private fun layout(
        sections: Map<SearchSource, List<SearchResult>>,
        filter: SearchSource? = null,
        expandedResults: Map<SearchSource, Int> = emptyMap(),
        columns: ResultColumns = ResultColumns(),
        prioritizeCalculations: Boolean = true,
        order: List<SearchSource> = SearchSource.entries.toList(),
        granted: Boolean = true,
        webRows: Int = 1,
    ) = SearchUiState(
        input = SearchInput(text = "query"),
        preferences = SearchPreferences(appRows = 2, webRows = webRows, resultColumns = columns, prioritizeCalculations = prioritizeCalculations, order = order, folders = listOf("folder")),
        device = DeviceData(permissions = DevicePermissions(calendar = granted, contacts = granted, readableFolders = setOf("folder").takeIf { granted }.orEmpty(), sms = granted)),
        results = SearchState(
            query = "query",
            sourceFilter = filter,
            providers = sections.mapValues { (_, results) -> SearchProviderSnapshot(SearchProviderPhase.Ready, results) },
        ),
        resultsCurrent = true,
    ).searchSections(
        workspaceVisible = false,
        recognizedMath = false,
        expandedResults = expandedResults,
    )

    private fun results(
        source: SearchSource,
        count: Int,
    ) = List(count) { index ->
        val id = "${source.name}:$index"
        SearchResult(id = id, title = id, subtitle = "", source = source, score = 1, action = ResultAction.Copy(id))
    }
}
