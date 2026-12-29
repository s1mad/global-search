package com.simad.global_search

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.ResultColumns
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.data.calendar.CalendarResultDetails
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.data.device.SourceStatus
import com.simad.global_search.feature.search.engine.SearchSession
import com.simad.global_search.feature.search.engine.SearchUpdate
import com.simad.global_search.feature.search.engine.searchConfiguration
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.ResultChoice
import com.simad.global_search.feature.search.model.SearchInput
import com.simad.global_search.feature.search.model.SearchProviderPhase
import com.simad.global_search.feature.search.model.SearchProviderSnapshot
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import com.simad.global_search.feature.search.model.SearchResultOrigin
import com.simad.global_search.feature.search.model.SearchResultSelection
import com.simad.global_search.feature.search.model.SearchState
import com.simad.global_search.feature.search.presentation.SearchEvent
import com.simad.global_search.feature.search.presentation.SearchExpansion
import com.simad.global_search.feature.search.presentation.SearchMessage
import com.simad.global_search.feature.search.presentation.SearchTextEdit
import com.simad.global_search.feature.search.presentation.SearchUiState
import com.simad.global_search.feature.search.presentation.collapseSection
import com.simad.global_search.feature.search.presentation.expandSection
import com.simad.global_search.feature.search.presentation.normalizeCalculation
import com.simad.global_search.feature.search.ui.ColumnSuggestionActions
import com.simad.global_search.feature.search.ui.SearchScreen
import com.simad.global_search.feature.search.ui.elements.SearchEmptyNotice
import com.simad.global_search.feature.search.ui.elements.SearchResultActions
import com.simad.global_search.feature.search.ui.input.SearchInputActions
import com.simad.global_search.feature.search.ui.layout.SearchCollapseTarget
import com.simad.global_search.feature.search.ui.layout.SearchCollapseViewport
import com.simad.global_search.feature.search.ui.layout.SearchElementHeight
import com.simad.global_search.feature.search.ui.layout.SearchGridItem
import com.simad.global_search.feature.search.ui.layout.SearchItemMeasurements
import com.simad.global_search.feature.search.ui.layout.captureCollapseTarget
import com.simad.global_search.feature.search.ui.layout.gridItems
import com.simad.global_search.feature.search.ui.layout.key
import com.simad.global_search.feature.search.ui.layout.sectionLayouts
import com.simad.global_search.feature.search.ui.state.SearchViewportState
import com.simad.global_search.feature.search.ui.state.rememberSearchScreenState
import com.simad.global_search.feature.search.ui.state.rememberSearchViewportState
import com.simad.global_search.platform.AppIcons
import com.simad.global_search.platform.SearchBrowser
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.searchPalette
import com.simad.global_search.ui.theme.searchResultColor
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalTestApi::class)
class SearchResultsGridMotionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun launchErrorStaysAboveTheFieldWhenResultsOverflow() {
        val apps = List(21) { app(it + 1) }
        var message by mutableStateOf<SearchMessage?>(null)
        showSearch(
            results = mutableStateOf(apps),
            viewportHeight = 260.dp,
            message = { message },
            onExecute = { message = SearchMessage.LAUNCH_FAILED },
        )
        val field = bounds(hasSetTextAction())
        val error = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.error_open_result)
        compose.onNodeWithText(apps.first().title).performClick()
        val text = compose
            .onNodeWithText(error)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val notice = compose
            .onNode(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val grid = bounds(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val expectedTop = grid.top + with(compose.density) { AppDimensions.CardInset.roundToPx() }
        val positions = "grid=$grid, expectedTop=$expectedTop, notice=$notice, text=$text, field=$field"
        assertEquals(positions, expectedTop, notice.top, 1f)
        assertTrue(positions, text.top >= notice.top && text.bottom <= notice.bottom && notice.bottom <= field.top)
        assertEquals(field, bounds(hasSetTextAction()))
        compose.onNodeWithText(apps.first().title).assertIsDisplayed().assertIsSelected()
        compose.mainClock.advanceTimeBy(6000)
        compose.onNodeWithText(error).assertDoesNotExist()
        compose.runOnIdle { message = null }
        assertEquals(field, bounds(hasSetTextAction()))
    }

    @Test
    fun dismissingTheTopNoticeKeepsTheQueryAndSelection() {
        var message by mutableStateOf<SearchMessage?>(SearchMessage.NO_BROWSER)
        val result = app(1)
        showSearch(
            results = mutableStateOf(listOf(result)),
            message = { message },
            onMessageDismissed = { message = null },
            layoutDirection = { LayoutDirection.Rtl },
            leftHanded = { true },
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val error = context.getString(R.string.error_no_browser)
        compose.onNodeWithText(error).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.close_help)).assertIsDisplayed().performClick()
        compose.onNodeWithText(error).assertDoesNotExist()
        compose.onNode(hasSetTextAction() and hasText("apps")).assertIsDisplayed()
        compose.onNodeWithText(result.title).assertIsSelected()
        compose.runOnIdle { assertNull(message) }
    }

    @Test
    fun repeatedFailuresRestartTheTimeoutAndLeavingSearchClearsTheNotice() {
        var visible by mutableStateOf(true)
        var sequence by mutableStateOf(1L)
        var message by mutableStateOf<SearchMessage?>(SearchMessage.NO_BROWSER)
        showSearch(
            results = mutableStateOf(listOf(app(1))),
            message = { message },
            messageSequence = { sequence },
            onMessageDismissed = { if (sequence == it) message = null },
            visible = { visible },
        )
        val error = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.error_no_browser)
        val field = bounds(hasSetTextAction())
        compose.onNodeWithText(error).assertIsDisplayed()
        compose.mainClock.advanceTimeBy(3000)
        compose.runOnIdle { sequence++ }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2000)
        compose.onNodeWithText(error).assertIsDisplayed()
        assertEquals(field, bounds(hasSetTextAction()))
        compose.runOnIdle { visible = false }
        compose.runOnIdle {
            assertNull(message)
            visible = true
        }
        compose.onNodeWithText(error).assertDoesNotExist()
    }

    @Test
    fun aSlowSearchReplacesTheEmptyNoticeInPlaceAndAQuickAnswerCancelsTheIndicator() {
        val message = mutableStateOf<Int?>(R.string.search_no_matches)
        compose.setContent { SearchEmptyNotice(message.value) }
        val empty = compose.onNodeWithText("Nothing found")
        val progress = compose.onNodeWithText("Searching")
        val center = empty.fetchSemanticsNode().boundsInRoot.center
        compose.mainClock.autoAdvance = false
        message.value = R.string.search_in_progress
        compose.mainClock.advanceTimeBy(64)
        empty.assertDoesNotExist()
        progress.assertDoesNotExist()
        message.value = R.string.search_no_matches
        compose.mainClock.advanceTimeBy(160)
        progress.assertDoesNotExist()
        assertEquals(center, empty.fetchSemanticsNode().boundsInRoot.center)

        message.value = R.string.search_in_progress
        compose.mainClock.advanceTimeBy(420)
        empty.assertDoesNotExist()
        progress.assertIsDisplayed()
        val searching = progress.fetchSemanticsNode().boundsInRoot.center
        assertEquals(center.x, searching.x, 1f)
        assertEquals(center.y, searching.y, 1f)
        message.value = R.string.search_no_matches
        compose.mainClock.advanceTimeBy(64)
        progress.assertDoesNotExist()
        assertEquals(center, empty.fetchSemanticsNode().boundsInRoot.center)
        message.value = null
        compose.mainClock.advanceTimeBy(300)
        empty.assertDoesNotExist()
        progress.assertDoesNotExist()
    }

    @Test
    fun moreStaysAvailableUntilTheLastAppIsVisible() {
        val apps = List(29) { app(it + 1) }
        showSearch(results = mutableStateOf(apps))
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val more = hasContentDescription("More results in Apps")
        val collapse = hasContentDescription("Collapse results in Apps")

        grid.performScrollToNode(more)
        compose.onNode(more).performClick()
        grid.performScrollToNode(hasText(apps[27].title))
        compose.onNodeWithText(apps[27].title).assertIsDisplayed()
        compose.onNodeWithText(apps[28].title).assertDoesNotExist()
        grid.performScrollToNode(more)
        compose.onNode(more).performTouchInput { longClick() }
        val expandablePreview = more and !SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        grid.performScrollToNode(expandablePreview)
        compose.onNode(expandablePreview).assertIsDisplayed()
        compose.onNode(more).performClick()
        grid.performScrollToNode(more)
        compose.onNode(more).performClick()
        grid.performScrollToNode(hasText(apps.last().title))
        compose.onNodeWithText(apps.last().title).assertIsDisplayed()
        grid.performScrollToNode(collapse)
        compose.onNode(collapse).assertIsDisplayed()
        compose.onNode(collapse).performClick()
        grid.performScrollToNode(more)
        compose.onNode(more).assertIsDisplayed()
        compose.onNodeWithText(apps.last().title).assertDoesNotExist()
    }

    @Test
    fun calendarCollapseRetainsTheViewportWhenAppsAreVisible() {
        val apps = List(4) { app(it + 1) }
        val events = List(4) { event(it + 1) }
        showSearch(mutableStateOf(apps + events), query = "", withCalendar = true, upcomingCount = 2)
        val more = hasContentDescription("More results in Calendar")
        val collapse = hasContentDescription("Collapse results in Calendar")
        compose.onNode(more).performClick()
        compose.onNodeWithText(apps.first().title).assertIsDisplayed()
        val before = bounds(apps.first())
        compose.onNode(collapse).performClick()
        assertEquals(before, bounds(apps.first()))
        compose.onNodeWithText(events.first().title).assertIsDisplayed()
        compose.onNodeWithText(events.last().title).assertDoesNotExist()
    }

    @Test
    fun collapseUsesAClippedCardFromTheConfiguredPreviousSectionWhenItsHeadingIsOffscreen() {
        val calendar = event(1)
        val preceding = result(SearchSource.SETTINGS, "Previous section")
        val unrelated = result(SearchSource.ACTIONS, "Other section")
        val sections = SearchUiState(
            input = SearchInput("query"),
            results = SearchState(
                query = "query",
                providers = listOf(calendar, preceding, unrelated).associate { it.source to SearchProviderSnapshot(SearchProviderPhase.Ready, listOf(it)) },
            ),
            device = DeviceData(permissions = DevicePermissions(calendar = true)),
            preferences = SearchPreferences(order = listOf(SearchSource.ACTIONS, SearchSource.SETTINGS, SearchSource.CALENDAR)),
            resultsCurrent = true,
        ).prepareSections().sections.sectionLayouts(rankStartsAtStart = true)
        val entries = sections.gridItems()
        val precedingIndex = entries.indexOfFirst { it.result == preceding }
        var target: (() -> SearchCollapseTarget?)? = null
        compose.setContent {
            val state = rememberLazyGridState(initialFirstVisibleItemIndex = precedingIndex, initialFirstVisibleItemScrollOffset = 12)
            val density = LocalDensity.current
            val viewport = SearchCollapseViewport(
                height = with(density) { 80.dp.roundToPx() },
                density = density,
                tileHeight = 0,
                measurements = SearchItemMeasurements(),
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(1),
                reverseLayout = true,
                state = state,
                modifier = Modifier.height(80.dp),
            ) {
                items(entries, key = { it.key() }) { Box(Modifier.height(120.dp)) }
            }
            SideEffect {
                target = {
                    val visible = state.layoutInfo.visibleItemsInfo.single()
                    assertEquals(preceding.id, visible.key)
                    assertTrue(visible.offset.y < 0)
                    state.captureCollapseTarget(sections, entries, viewport, SearchSource.CALENDAR)(entries)
                }
            }
        }
        compose.runOnIdle { assertEquals(SearchCollapseTarget(preceding.id, 12), target?.invoke()) }
    }

    @Test
    fun collapseMovesAnotherSectionTogetherWhileCalendarRowsRegroup() {
        val days = listOf(event(1), event(25), event(26))
        val settings = listOf(result(SearchSource.SETTINGS, "Wi-Fi"), result(SearchSource.SETTINGS, "Display"))
        showSearch(
            results = mutableStateOf(days + settings),
            query = "",
            withCalendar = true,
            upcomingCount = 2,
            viewportHeight = 640.dp,
            sourceOrder = { listOf(SearchSource.CALENDAR, SearchSource.SETTINGS) },
        )
        compose.onNodeWithContentDescription("More results in Calendar").performClick()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val heading = compose.onNode(hasText(context.getString(SearchSource.SETTINGS.title)) and !hasClickAction())

        fun positions() = listOf(
            heading
                .fetchSemanticsNode()
                .boundsInRoot.center.y,
        ) + settings.map { bounds(it).center.y }

        fun dayGap() = bounds(days[0]).top - bounds(days[1]).bottom
        val start = positions()
        val startGap = dayGap()

        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithContentDescription("Collapse results in Calendar").performClick()
            compose.mainClock.advanceTimeBy(80)
            val moving = positions().zip(start) { current, old -> current - old }
            val movingGap = dayGap()
            assertTrue(moving.first() > 0f)
            moving.forEach { assertEquals(moving.first(), it, 1f) }

            compose.mainClock.advanceTimeBy(500)
            val end = positions().zip(start) { current, old -> current - old }
            assertTrue(end.first() > moving.first())
            end.forEach { assertEquals(end.first(), it, 1f) }
            assertTrue(dayGap() < startGap)
            assertTrue(movingGap in dayGap()..startGap)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun manualDragInterruptsCollapseWithoutReopeningTheSection() {
        val events = List(25) { event(it + 1) }
        val settings = List(4) { result(SearchSource.SETTINGS, "Setting ${it + 1}") }
        lateinit var viewport: SearchViewportState
        showSearch(
            results = mutableStateOf(events + settings),
            query = "",
            withCalendar = true,
            upcomingCount = 2,
            viewportHeight = 340.dp,
            sourceOrder = { listOf(SearchSource.CALENDAR, SearchSource.SETTINGS) },
            onViewport = { viewport = it },
        )
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val more = hasContentDescription("More results in Calendar")
        val collapse = hasContentDescription("Collapse results in Calendar")
        repeat(5) {
            grid.performScrollToNode(more)
            compose.onNode(more).performSemanticsAction(SemanticsActions.OnClick)
        }
        grid.performScrollToNode(collapse)

        compose.mainClock.autoAdvance = false
        try {
            compose.onNode(collapse).performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.advanceTimeBy(48)
            compose.runOnIdle { assertTrue(viewport.collapseMotion != null) }
            grid.performTouchInput { swipeDown(durationMillis = 80) }
            compose.mainClock.advanceTimeBy(48)
            compose.runOnIdle { assertTrue(viewport.collapseMotion == null) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        grid.performScrollToNode(more)
        compose.onNode(more).assertIsDisplayed()
        compose.onNode(collapse).assertDoesNotExist()
    }

    @Test
    fun expandedSectionsKeepTheSearchGapSeparateFromTheSectionGap() {
        val apps = List(12) { app(it + 1) }
        val events = List(4) { event(it + 1) }
        showSearch(
            results = mutableStateOf(apps + events),
            query = "",
            withCalendar = true,
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
            upcomingCount = 2,
        )
        val field = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        val appsHeader = compose.onNodeWithContentDescription("More results in Apps").fetchSemanticsNode().boundsInRoot
        val density = InstrumentationRegistry
            .getInstrumentation()
            .targetContext.resources.displayMetrics.density

        assertEquals(8f * density, field.top - bounds(apps.first()).bottom, 2f)
        assertEquals(12f * density, appsHeader.top - bounds(events.first()).bottom, 2f)

        val calendarMore = compose.onNodeWithContentDescription("More results in Calendar")
        assertEquals(12f * density, bounds(events[1]).top - calendarMore.fetchSemanticsNode().boundsInRoot.bottom, 1f)
        calendarMore.performClick()

        assertEquals(appsHeader, compose.onNodeWithContentDescription("More results in Apps").fetchSemanticsNode().boundsInRoot)
        assertEquals(12f * density, appsHeader.top - bounds(events.first()).bottom, 2f)
    }

    @Test
    fun calendarCollapseReturnsRemainingEventsToTheSearchFieldAfterDeepScroll() {
        val apps = List(4) { app(it + 1) }
        val events = List(20) { event(it + 1) }
        showSearch(mutableStateOf(apps + events), query = "", withCalendar = true, upcomingCount = 2, viewportHeight = 340.dp)
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val more = hasContentDescription("More results in Calendar")
        val collapse = hasContentDescription("Collapse results in Calendar")
        repeat(4) {
            grid.performScrollToNode(more)
            compose.onNode(more).performClick()
        }
        grid.performScrollToNode(collapse)
        assertTrue(!compose.onNodeWithText(apps.first().title).isDisplayed())
        compose.onNode(collapse).performClick()
        compose.onNodeWithText(events.first().title).assertIsDisplayed()
        compose.onNodeWithText(events[1].title).assertIsDisplayed()
        compose.onNodeWithText(events.last().title).assertDoesNotExist()
        val fieldTop = compose
            .onNode(hasSetTextAction())
            .fetchSemanticsNode()
            .boundsInRoot.top
        val density = InstrumentationRegistry
            .getInstrumentation()
            .targetContext.resources.displayMetrics.density
        assertEquals(8f * density, fieldTop - bounds(events.first()).bottom, 2f)
    }

    @Test
    fun selectionDuringCalendarCollapseExecutesTheLatestCommand() {
        val apps = List(4) { app(it + 1) }
        val events = List(20) { event(it + 1) }
        lateinit var viewport: SearchViewportState
        showSearch(
            results = mutableStateOf(apps + events),
            query = "events",
            withCalendar = true,
            viewportHeight = 340.dp,
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
            onViewport = { viewport = it },
        )
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val more = hasContentDescription("More results in Calendar")
        val collapse = hasContentDescription("Collapse results in Calendar")
        repeat(4) {
            grid.performScrollToNode(more)
            compose.onNode(more).performClick()
        }
        grid.performScrollToNode(collapse)
        assertTrue(!compose.onNodeWithText(apps.first().title).isDisplayed())

        compose.mainClock.autoAdvance = false
        try {
            compose.onNode(collapse).performClick()
            compose.runOnUiThread {
                viewport.moveSelection(apps, up = true)
                viewport.moveSelection(apps, up = true)
            }
            compose.mainClock.advanceTimeBy(900)
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            val visibleKeys = compose.runOnIdle {
                assertEquals(apps[2].id, viewport.selectedId)
                viewport.grid.layoutInfo.visibleItemsInfo
                    .map { it.key to it.offset.y }
            }
            assertTrue("Selected app is outside the viewport. Visible items are $visibleKeys", compose.onNodeWithText(apps[2].title).isDisplayed())
            compose.onNodeWithText(apps[2].title).assertIsSelected()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun collapsingADeepCalendarReturnsToAppsWhenAllSectionsFit() {
        val apps = List(8) { app(it + 1) }
        val events = List(20) { event(it + 1) }
        showSearch(mutableStateOf(apps + events), query = "", withCalendar = true, upcomingCount = 2, viewportHeight = 760.dp)
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val more = hasContentDescription("More results in Calendar")
        val collapse = hasContentDescription("Collapse results in Calendar")
        repeat(4) {
            grid.performScrollToNode(more)
            compose.onNode(more).performClick()
        }
        grid.performScrollToNode(collapse)
        assertTrue(!compose.onNodeWithText(apps.first().title).isDisplayed())

        compose.mainClock.autoAdvance = false
        compose.onNode(collapse).performClick()
        compose.mainClock.advanceTimeBy(224)
        val returned = bounds(apps.first())
        grid.performScrollToIndex(0)
        compose.mainClock.advanceTimeBy(224)
        assertEquals(returned, bounds(apps.first()))
        compose.onNodeWithText(apps.last().title).assertIsDisplayed()
        compose.onNodeWithText(events.first().title).assertIsDisplayed()
        compose.onNodeWithText(events.last().title).assertDoesNotExist()
        InstrumentationRegistry.getInstrumentation().captureReleaseScreen("calendar-collapse-at-bottom")
    }

    @Test
    fun cardsUseConfiguredColumnsWithMoreRoomForContactAndFileText() {
        val contacts = listOf(
            result(SearchSource.CONTACTS, "Anna Petrova").copy(subtitle = "+1 415 555 0112", action = ResultAction.Dial(listOf("+14155550112"))),
            result(SearchSource.CONTACTS, "Mather").copy(subtitle = "+1 415 555 0113", action = ResultAction.Dial(listOf("+14155550113"))),
        )
        val files = listOf(
            result(SearchSource.FILES, "Travel documents.pdf").copy(action = ResultAction.OpenDocument("content://fixture/tickets", "application/pdf")),
            result(SearchSource.FILES, "Mountain trail.jpg").copy(action = ResultAction.OpenDocument("content://fixture/trail", "image/jpeg")),
            result(SearchSource.FILES, "Budget notes.txt").copy(action = ResultAction.OpenDocument("content://fixture/budget", "text/plain")),
        )
        val settings = listOf("Wi-Fi", "Bluetooth", "Display").map { title ->
            result(SearchSource.SETTINGS, title).copy(action = ResultAction.OpenSystemScreen("android.settings.SETTINGS"))
        }
        val commands = listOf(
            result(SearchSource.ACTIONS, "Set a 10-minute timer").copy(action = ResultAction.SetTimer(seconds = 600)),
            result(SearchSource.ACTIONS, "Open on map").copy(subtitle = "City library", action = ResultAction.ShowPlace(query = "City library")),
            result(SearchSource.ACTIONS, "Call Anna").copy(subtitle = "+1 415 555 0112", action = ResultAction.Dial(listOf("+14155550112"))),
        )
        val calendar = event(1).copy(title = "Morning planning")
        val fixtures = mutableStateOf(contacts + files + settings + commands + calendar)
        val columns = mutableStateOf(ResultColumns(contacts = 2, files = 2, settings = 2, actions = 2))
        showSearch(
            results = fixtures,
            query = "travel",
            withCalendar = true,
            resultColumns = { columns.value },
        )
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val instrument = InstrumentationRegistry.getInstrumentation()

        val calendarHeight = bounds(calendar).height
        grid.performScrollToNode(hasText(files.last().title))
        assertEquals(calendarHeight, bounds(files.first()).height, 1f)
        assertEquals(bounds(contacts[0]).center.y, bounds(contacts[1]).center.y, 1f)
        assertEquals(bounds(files[0]).center.y, bounds(files[1]).center.y, 1f)
        val seam = 2f * instrument.targetContext.resources.displayMetrics.density
        val filePair = files.take(2).map(::bounds).sortedBy { it.left }
        assertEquals(seam, filePair[1].left - filePair[0].right, 1f)
        assertEquals(seam, filePair[0].top - bounds(files.last()).bottom, 1f)
        instrument.captureReleaseScreen("result-cards-two-columns")

        compose.runOnIdle { fixtures.value = settings + commands + calendar }
        grid.performScrollToNode(hasText(commands.first().title))
        assertEquals(bounds(settings[0]).center.y, bounds(settings[1]).center.y, 1f)
        assertEquals(bounds(commands[0]).center.y, bounds(commands[1]).center.y, 1f)
        assertTrue(bounds(commands[2]).center.y < bounds(commands[1]).center.y)
        instrument.captureReleaseScreen("command-cards-two-columns")

        compose.runOnIdle {
            columns.value = ResultColumns(contacts = 1, files = 1)
            fixtures.value = contacts + files.take(2) + calendar
        }
        grid.performScrollToNode(hasText(contacts.first().title))
        assertTrue(bounds(contacts[0]).center.y > bounds(contacts[1]).center.y)
        assertEquals(bounds(contacts.first()).width, bounds(calendar).width, 1f)
        instrument.captureReleaseScreen("result-cards-one-column")
    }

    @Test
    fun fileMenuCopiesTheDocumentUriInBothLayouts() {
        val document = result(SearchSource.FILES, "Travel documents.pdf").copy(
            action = ResultAction.OpenDocument(uri = "content://fixture/tickets", mime = "application/pdf"),
        )
        val columns = mutableStateOf(2)
        val actions = mutableListOf<ResultChoice>()
        showSearch(
            results = mutableStateOf(listOf(document)),
            query = "travel",
            resultColumns = { ResultColumns(files = columns.value) },
            onChoice = { actions += it.choice },
        )

        for (count in listOf(2, 1)) {
            compose.runOnIdle { columns.value = count }
            compose.onNode(hasText(document.title) and hasClickAction()).performTouchInput { longClick() }
            compose.onNodeWithText("Copy document URI").performClick()
            compose.waitUntil(5000) { compose.onAllNodes(hasText("Copy document URI")).fetchSemanticsNodes().isEmpty() }
        }
        compose.runOnIdle {
            assertEquals(List<ResultChoice>(2) { ResultChoice.CopyFileLocation }, actions)
        }
    }

    @Test
    fun aVisibleFileKeepsItsTapAndMenuWhileTheNextQueryLoads() {
        val file = result(SearchSource.FILES, "Previous result.txt").copy(
            action = ResultAction.OpenDocument(uri = "content://fixture/previous", mime = "text/plain"),
        )
        val ready = mutableStateOf(true)
        val selections = mutableListOf<SearchResultSelection>()
        showSearch(
            results = mutableStateOf(listOf(file)),
            current = { ready.value },
            currentQuery = { if (ready.value) "previous" else "next" },
            displayedQuery = { "previous" },
            pendingSources = { if (ready.value) emptySet() else setOf(SearchSource.FILES) },
            onChoice = { selections += it },
        )

        val card = compose.onNode(hasText(file.title) and hasClickAction())
        card.assertIsDisplayed()
        compose.runOnIdle { ready.value = false }
        card.assertIsDisplayed().performTouchInput { click() }
        card.performTouchInput { longClick() }
        compose.onNodeWithText("Copy document URI").performClick()
        compose.runOnIdle {
            assertEquals(
                listOf(SearchResultSelection(file), SearchResultSelection(file, ResultChoice.CopyFileLocation)),
                selections,
            )
        }
    }

    @Test
    fun aGroupedSettingKeepsAllFourBadgeCornersRounded() {
        val settings = listOf("Wi-Fi", "Bluetooth", "Display").map { title ->
            result(SearchSource.SETTINGS, title).copy(action = ResultAction.OpenSystemScreen("android.settings.SETTINGS"))
        }
        showSearch(results = mutableStateOf(settings), query = "settings", resultContainer = Color.White)

        val card = bounds(settings[1])
        val inset = with(compose.density) { 12.dp.roundToPx() }
        val cornerProbe = with(compose.density) { 3.dp.roundToPx() }
        val left = card.left.toInt() + inset
        val top = card.top.toInt() + inset
        val bottom = card.bottom.toInt() - inset
        val right = left + bottom - top
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        assertEquals(lightColorScheme().primaryContainer.toArgb(), pixels[left + 1, (top + bottom) / 2].toArgb())
        assertEquals("Top start", Color.White.toArgb(), pixels[left + cornerProbe, top + cornerProbe].toArgb())
        assertEquals("Top end", Color.White.toArgb(), pixels[right - 1 - cornerProbe, top + cornerProbe].toArgb())
        assertEquals("Bottom start", Color.White.toArgb(), pixels[left + cornerProbe, bottom - 1 - cornerProbe].toArgb())
        assertEquals("Bottom end", Color.White.toArgb(), pixels[right - 1 - cornerProbe, bottom - 1 - cornerProbe].toArgb())
        InstrumentationRegistry.getInstrumentation().captureReleaseScreen("rounded-settings-results")
    }

    @Test
    fun aLongContactNameIsEllipsizedWithoutGrowingTheCardOrClippingTheNumber() {
        val contact = result(SearchSource.CONTACTS, "Anna Maria Petrova Sokolova")
            .copy(action = ResultAction.Dial(numbers = listOf("+79991234567")))
        val shortContact = result(SearchSource.CONTACTS, "Anna Lee")
            .copy(action = ResultAction.Dial(numbers = listOf("+79991234568")))
        showSearch(results = mutableStateOf(listOf(contact, shortContact)), query = "anna")

        fun layoutOf(value: String): TextLayoutResult {
            val layouts = mutableListOf<TextLayoutResult>()
            compose
                .onNodeWithText(value, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single()
        }

        val title = layoutOf(contact.title)
        assertEquals(1, title.lineCount)
        assertTrue(title.isLineEllipsized(0))
        val number = layoutOf("+7 999 123-45-67")
        assertEquals(1, number.lineCount)
        assertTrue(!number.isLineEllipsized(0))

        val card = bounds(contact)
        assertEquals(bounds(shortContact).height, card.height, 1f)
        val badge = requireNotNull(compose.onNodeWithText("AM", useUnmergedTree = true).fetchSemanticsNode().parent).boundsInRoot
        val inset = badge.left - card.left
        assertTrue(inset > 0f)
        assertEquals(badge.width, badge.height, 1f)
        assertEquals(inset, badge.top - card.top, 1f)
        assertEquals(inset, card.bottom - badge.bottom, 1f)
        InstrumentationRegistry.getInstrumentation().captureReleaseScreen("compact-contacts")
    }

    @Test
    fun internetStartsWithTwoRowsAndExpandsOtherServicesInWholeRows() {
        val services = webServices()
        val leftHanded = mutableStateOf(false)
        val direction = mutableStateOf(LayoutDirection.Ltr)
        showSearch(
            results = mutableStateOf(services),
            query = "travel",
            leftHanded = { leftHanded.value },
            layoutDirection = { direction.value },
        )
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val more = hasContentDescription("More results in Web")
        val instrument = InstrumentationRegistry.getInstrumentation()
        compose.onNodeWithText(services[7].title).assertIsDisplayed()
        compose.onNodeWithText(services[8].title).assertDoesNotExist()
        instrument.captureReleaseScreen("internet-preview")

        compose.onNode(more).performClick()
        grid.performScrollToNode(hasText(services[15].title))
        compose.onNodeWithText(services[15].title).assertIsDisplayed()
        instrument.captureReleaseScreen("internet-expanded")

        for (layoutDirection in LayoutDirection.entries) {
            for (left in listOf(true, false)) {
                compose.runOnIdle {
                    direction.value = layoutDirection
                    leftHanded.value = left
                }
                val lastRow = services.subList(12, 16).map { bounds(it) }
                lastRow.zipWithNext().forEach { (first, second) ->
                    assertEquals(first.center.y, second.center.y, 1f)
                    assertTrue(if (left) first.right <= second.left else second.right <= first.left)
                }
            }
        }
    }

    @Test
    fun internetCanStartWithOneConfiguredRowAndExpandByWholeRows() {
        val services = webServices()
        showSearch(results = mutableStateOf(services), query = "travel", webRows = 1)
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val more = hasContentDescription("More results in Web")
        compose.onNodeWithText(services[3].title).assertIsDisplayed()
        compose.onNodeWithText(services[4].title).assertDoesNotExist()

        compose.onNode(more).performClick()
        grid.performScrollToNode(hasText(services.last().title))
        compose.onNodeWithText(services.last().title).assertIsDisplayed()
        grid.performScrollToNode(hasContentDescription("Collapse results in Web"))
    }

    private fun webServices() = SearchServiceCatalog.services.map { service ->
        result(SearchSource.WEB, service.title).copy(
            action = ResultAction.OpenUrl("https://example.com/search?q=travel"),
            details = SearchResultDetails.Service(service),
        )
    }

    @Test
    fun moreKeepsTheSameAppearanceWhileItsSourceIsPending() {
        val settings = List(7) { result(SearchSource.SETTINGS, "Setting ${it + 1}") }
        val query = mutableStateOf("settings")
        val pending = mutableStateOf(false)
        showSearch(
            results = mutableStateOf(settings),
            query = query.value,
            currentQuery = { query.value },
            pendingSources = { if (pending.value) setOf(SearchSource.SETTINGS) else emptySet() },
            primaryColor = Color.Red,
        )
        val more = compose.onNodeWithContentDescription("More results in Settings")
        val before = more.captureToImage().toPixelMap()
        compose.runOnIdle {
            query.value = "setting"
            pending.value = true
        }
        more.assertIsNotEnabled()
        val during = more.captureToImage().toPixelMap()
        assertEquals(before.width, during.width)
        assertEquals(before.height, during.height)
        assertTrue((0 until before.width).all { x -> (0 until before.height).all { y -> before[x, y] == during[x, y] } })
    }

    @Test
    fun moreInTwoColumnSettingsAddsAFullRowAndKeepsThePreviewAnchored() {
        val settings = List(6) { result(SearchSource.SETTINGS, "Setting ${it + 1}") }
        val preview = settings.take(4)
        val incoming = settings.drop(4)
        showSearch(
            results = mutableStateOf(settings),
            query = "setting",
            viewportHeight = 660.dp,
            resultColumns = { ResultColumns(settings = 2) },
            leftHanded = { true },
        )
        val retained = preview.map(::bounds)
        val more = compose.onNodeWithContentDescription("More results in Settings")
        more.performClick()
        val expanded = incoming.map(::bounds)
        assertEquals(retained, preview.map(::bounds))
        assertEquals(expanded[0].center.y, expanded[1].center.y, 1f)
        assertTrue(expanded[0].right <= expanded[1].left)
        assertTrue(expanded[0].bottom <= retained[2].top)
        assertEquals(retained[0].width, expanded[0].width, 1f)
        InstrumentationRegistry.getInstrumentation().captureReleaseScreen("settings-expanded-two-columns")
    }

    @Test
    fun typingFromHomeRevealsAllWebIconsWithTheSameScaleMotion() {
        val services = SearchServiceCatalog.services.take(4).map { service ->
            result(SearchSource.WEB, service.title).copy(
                action = ResultAction.OpenUrl("https://example.com/search?q=%D1%87%D0%BF"),
                details = SearchResultDetails.Service(service),
            )
        }
        val results = mutableStateOf(emptyList<SearchResult>())
        val query = mutableStateOf("")
        showSearch(
            results,
            query = "",
            currentQuery = { query.value },
            backgroundColor = Color.Black,
            onEvent = { event ->
                if (event is SearchEvent.QueryChanged) {
                    query.value = event.query
                    results.value = services
                }
            },
        )
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNode(hasSetTextAction()).performTextReplacement("чп")
            compose.mainClock.advanceTimeBy(32)
            val widthsByFrame = List(25) {
                compose.mainClock.advanceTimeByFrame()
                webArtworkWidths(services)
            }
            val full = widthsByFrame.last()
            assertTrue("All web icons must be visible when settled: $widthsByFrame", full.all { it > 0 })
            assertTrue(
                "All web icons must become visible in the same frame: $widthsByFrame",
                widthsByFrame.all { widths -> widths.all { it == 0 } || widths.all { it > 0 } },
            )
            assertTrue(
                "All web icons must be visible at less than their settled width in an intermediate frame: $widthsByFrame",
                widthsByFrame.any { widths -> widths.zip(full).all { (current, settled) -> current in 1 until settled } },
            )
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun aPreviouslyOffscreenWebRowRevealsItsArtworkWithTheTileSpring() {
        val commands = List(4) { result(SearchSource.ACTIONS, "Command ${it + 1}") }
        val services = SearchServiceCatalog.services.take(4).map { service ->
            result(SearchSource.WEB, service.title).copy(
                action = ResultAction.OpenUrl("https://example.com/search"),
                details = SearchResultDetails.Service(service),
            )
        }
        val results = mutableStateOf(commands + services)
        showSearch(
            results,
            query = "search",
            viewportHeight = 270.dp,
            sourceOrder = { listOf(SearchSource.ACTIONS, SearchSource.WEB) },
            resultContainer = Color.Black,
            backgroundColor = Color.Black,
        )
        assertTrue(!compose.onNodeWithText(services.first().title).isDisplayed())
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = services }
            compose.mainClock.advanceTimeBy(32)
            val frames = List(28) {
                compose.mainClock.advanceTimeByFrame()
                webArtworkWidths(services)
            }
            val full = frames.last()
            assertTrue(full.all { it > 0 })
            assertTrue(
                "The retained web artwork must spring into the viewport: $frames",
                frames.any { widths ->
                    widths.zip(full).all { (current, settled) -> current in 1 until settled }
                },
            )
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun webArtworkWidths(services: List<SearchResult>): List<Int> {
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        return services.map { service ->
            val tile = bounds(service)
            val label = compose
                .onNodeWithText(service.title, useUnmergedTree = true)
                .fetchSemanticsNode()
                .boundsInRoot
            val columns = tile.left.toInt().coerceAtLeast(0) until tile.right.toInt().coerceAtMost(pixels.width)
            val rows = tile.top.toInt().coerceAtLeast(0) until minOf(tile.bottom, label.top).toInt().coerceAtMost(pixels.height)
            columns.count { x ->
                rows.any { y ->
                    val pixel = pixels[x, y]
                    maxOf(pixel.red, pixel.green, pixel.blue) > 1f / 255f
                }
            }
        }
    }

    @Test
    fun anAppBackedWebTileShowsTheSameFullSizeArtworkAsTheAppTile() {
        val app = appWithArtwork(114) { x, _ ->
            when (x) {
                in 10..15 -> Color.Transparent
                in 0..23 -> Color.Red
                else -> Color.Blue
            }
        }
        val service = webServiceForApp(app)
        showSearch(mutableStateOf(listOf(app, service)), backgroundColor = Color.Green, installedApps = listOf(app.asInstalledApp()))

        val appRow = appArtworkRow(bounds(appTile(app.title)))
        val icon = appRow.slice(appRow.paintedArtworkColumns())
        assertTrue(icon.size > 10)
        assertTrue(icon.any { it.toArgb() == Color.Red.toArgb() })
        assertTrue(icon.any { it.toArgb() == Color.Blue.toArgb() })
        assertTrue("The transparent part of the launcher icon should expose the viewport", icon.any { it.toArgb() == Color.Green.toArgb() })
        assertEquals(appRow.map { it.toArgb() }, appArtworkRow(bounds(appServiceTile(app.title))).map { it.toArgb() })
    }

    @Test
    fun anAppBackedWebTileBlendsTheAppArtworkWhileTheNewServiceIsTappable() {
        val firstApp = appWithArtwork(112, Color.Red)
        val secondApp = appWithArtwork(113, Color.Blue)
        val initial = webServiceForApp(firstApp)
        val next = webServiceForApp(secondApp)
        val results = mutableStateOf(listOf(initial))
        val opened = mutableListOf<SearchResult>()
        showSearch(
            results,
            backgroundColor = Color.Green,
            onExecute = { opened.add(it) },
            installedApps = listOf(firstApp.asInstalledApp(), secondApp.asInstalledApp()),
        )
        val slot = bounds(appServiceTile(firstApp.title))

        fun artworkFrame(): Pair<Int, Color> {
            val row = appArtworkRow(slot)
            return row.count { it.green < 0.99f || it.red > 0.01f } to row[row.size / 2]
        }

        val (fullWidth, initialCenter) = artworkFrame()
        assertTrue(fullWidth > 10)
        assertTrue(initialCenter.red > initialCenter.blue + 0.6f)
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = listOf(next) }
            var tapped = false
            val frames = List(25) {
                compose.mainClock.advanceTimeByFrame()
                artworkFrame().also { (width, _) ->
                    if (!tapped && width in 1 until fullWidth - 2) {
                        compose.onNode(appServiceTile(secondApp.title)).performClick()
                        tapped = true
                    }
                }
            }
            val (settledWidth, settledCenter) = frames.last()
            assertEquals(fullWidth, settledWidth)
            assertTrue(settledCenter.blue > settledCenter.red + 0.6f)
            assertTrue("The artwork must remain visible during replacement: $frames", frames.all { (width, _) -> width > fullWidth / 2 })
            assertTrue(
                "The old and new artwork should blend while the tile contracts: $frames",
                frames.any { (width, color) ->
                    width in 1 until fullWidth - 2 && color.red > 0.1f && color.blue > 0.1f &&
                        maxOf(color.red, color.blue) > color.green + 0.15f
                },
            )
            assertTrue("The current service should be tappable during the spring", tapped)
            compose.runOnIdle { assertEquals(listOf(next.copy(title = secondApp.title)), opened) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun anUncachedWebDestinationReplacesThePreviousArtworkAndAction() {
        val firstApp = appWithArtwork(115, Color.Red)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = checkNotNull(
            context.packageManager.resolveActivity(Intent(Settings.ACTION_SETTINGS), PackageManager.MATCH_DEFAULT_ONLY),
        ).activityInfo
        val component = ComponentName(settings.packageName, settings.name)
        val secondApp = app(116).copy(action = ResultAction.LaunchApp(component))
        val initial = webServiceForApp(firstApp)
        val next = webServiceForApp(secondApp).copy(id = initial.id)
        val results = mutableStateOf(listOf(initial))
        val opened = mutableListOf<SearchResult>()
        AppIcons.invalidate(component.packageName)
        showSearch(
            results,
            backgroundColor = Color.Green,
            onExecute = { opened.add(it) },
            installedApps = listOf(firstApp.asInstalledApp(), secondApp.asInstalledApp()),
        )

        assertTrue(appArtworkRow(bounds(appServiceTile(firstApp.title))).any { it.red > it.blue + 0.6f })
        assertNull(AppIcons.cached(component))

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = listOf(next) }
            compose.mainClock.advanceTimeBy(32)
            compose.onNode(appServiceTile(secondApp.title)).performClick()
            compose.runOnIdle { assertEquals(listOf(next.copy(title = secondApp.title)), opened) }
        } finally {
            compose.mainClock.autoAdvance = true
        }

        compose.waitUntil(timeoutMillis = 5_000) { AppIcons.cached(component) != null }
        compose.runOnIdle { results.value = listOf(secondApp, next) }
        val appArtwork = appArtworkRow(bounds(appTile(secondApp.title))).map { it.toArgb() }
        compose.waitUntil(timeoutMillis = 5_000) {
            appArtworkRow(bounds(appServiceTile(secondApp.title))).map { it.toArgb() } == appArtwork
        }
    }

    private fun appTile(title: String): SemanticsMatcher = hasText(title) and hasClickAction() and
        SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun appServiceTile(title: String): SemanticsMatcher = hasText(title) and hasClickAction() and
        !SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun SearchResult.asInstalledApp() = AppEntry((action as ResultAction.LaunchApp).component, title, emptyMap())

    private fun webServiceForApp(app: SearchResult): SearchResult {
        val component = (app.action as ResultAction.LaunchApp).component
        val service = SearchService(
            id = "app-service:${app.id}",
            title = "Service for ${app.title}",
            destination = SearchServiceDestination.App(component.flattenToString()),
        )
        return result(SearchSource.WEB, service.title).copy(
            action = ResultAction.CopyAndOpenApp(component, "fixture"),
            details = SearchResultDetails.Service(service),
        )
    }

    @Test
    fun manualDragCancelsRevealThatIsWaitingForItsKey() {
        val addTarget = mutableStateOf(false)
        val target = SearchGridItem.Draft(80)
        val targetKey = target.key()
        lateinit var viewport: SearchViewportState
        compose.setContent {
            val state = rememberSearchViewportState(query = "", source = null)
            SideEffect { viewport = state }
            val entries = List(40) { SearchGridItem.Draft(it) }.let { if (addTarget.value) it + target else it }
            LazyVerticalGrid(columns = GridCells.Fixed(1), state = state.grid, modifier = Modifier.height(320.dp)) {
                items(entries, key = { it.key() }) { draft ->
                    Text("Draft ${draft.id}", modifier = Modifier.height(64.dp))
                }
            }
            state.FollowLayout(entries)
        }
        compose.runOnIdle { viewport.scrollToKey(targetKey) }
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        grid.performTouchInput { swipeUp(durationMillis = 550) }
        compose.runOnIdle { addTarget.value = true }
        compose.onNodeWithText("Draft 80").assertDoesNotExist()
        compose.runOnIdle { viewport.scrollToKey(targetKey) }
        compose.onNodeWithText("Draft 80").assertIsDisplayed()
    }

    @Test
    @SdkSuppress(minSdkVersion = 30)
    fun swipingDownFromScrolledResultsDismissesTheKeyboard() {
        val apps = List(60) { app(it + 1) }
        val keyboardSettled = AtomicBoolean(false)
        val opened = mutableListOf<SearchResult>()
        lateinit var viewport: SearchViewportState
        showSearch(
            results = mutableStateOf(apps),
            currentSource = { SearchSource.APPS },
            active = true,
            onViewport = { viewport = it },
            onImeSettled = keyboardSettled::set,
            onExecute = { opened += it },
        )
        compose.waitUntil(5_000) { keyboardSettled.get() }
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val field = compose.onNode(hasSetTextAction())
        val initialBottom = field.fetchSemanticsNode().boundsInRoot.bottom
        compose.onNode(hasText(apps.first().title) and hasClickAction()).performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf(apps.first()), opened) }

        grid.performScrollToIndex(28)
        val scrolledIndex = compose.runOnIdle { viewport.grid.firstVisibleItemIndex }
        grid.performTouchInput { swipeUp(startY = height * 0.6f, endY = height * 0.3f, durationMillis = 300) }
        compose.runOnIdle {
            assertTrue(viewport.grid.firstVisibleItemIndex < scrolledIndex)
            assertTrue(viewport.grid.canScrollBackward)
            assertTrue(keyboardSettled.get())
        }
        assertEquals(initialBottom, field.fetchSemanticsNode().boundsInRoot.bottom, 2f)

        grid.performTouchInput { swipeDown(startY = height * 0.2f, endY = height * 0.8f, durationMillis = 450) }
        val density = InstrumentationRegistry
            .getInstrumentation()
            .targetContext.resources.displayMetrics.density
        compose.waitUntil(5_000) { field.fetchSemanticsNode().boundsInRoot.bottom > initialBottom + 140 * density }
        compose.runOnIdle { assertEquals(listOf(apps.first()), opened) }
    }

    @Test
    fun homeNeedsAnExplicitSelectionBeforeSubmitting() {
        val apps = listOf(app(1), app(2))
        val opened = mutableListOf<SearchResult>()
        showSearch(mutableStateOf(apps), query = "", active = true, onExecute = { opened += it })
        val field = compose.onNode(hasSetTextAction())
        val first = compose.onNodeWithText(apps.first().title)
        val second = compose.onNodeWithText(apps.last().title)
        first.assertIsNotSelected()
        field.performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle { assertTrue(opened.isEmpty()) }

        field.performKeyInput { pressKey(Key.DirectionUp) }
        first.assertIsSelected()
        field.performKeyInput {
            pressKey(Key.Tab)
            pressKey(Key.Enter)
        }
        second.assertIsSelected()
        field.performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        first.assertIsSelected()
        field.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle { assertEquals(listOf(apps.last(), apps.first()), opened) }
    }

    @Test
    fun horizontalHomeNavigationFollowsThePhysicalEdgeInBothLayoutDirections() {
        val apps = listOf(app(1), app(2))
        var leftHanded by mutableStateOf(false)
        var direction by mutableStateOf(LayoutDirection.Ltr)
        showSearch(mutableStateOf(apps), query = "", active = true, leftHanded = { leftHanded }, layoutDirection = { direction })
        val field = compose.onNode(hasSetTextAction())
        field.performKeyInput { pressKey(Key.Tab) }
        for (layout in LayoutDirection.entries) {
            for (left in listOf(false, true)) {
                compose.runOnIdle {
                    leftHanded = left
                    direction = layout
                }
                field.performKeyInput { pressKey(if (left) Key.DirectionRight else Key.DirectionLeft) }
                compose.onNodeWithText(apps.last().title).assertIsSelected()
                field.performKeyInput { pressKey(if (left) Key.DirectionLeft else Key.DirectionRight) }
                compose.onNodeWithText(apps.first().title).assertIsSelected()
            }
        }
    }

    @Test
    fun mouseAndKeyboardShareTheResultWithoutTakingFocusFromTheField() {
        val apps = listOf(app(1), app(2), app(3))
        val opened = mutableListOf<SearchResult>()
        showSearch(mutableStateOf(apps), active = true, onExecute = { opened += it })
        val field = compose.onNode(hasSetTextAction())
        val first = compose.onNodeWithText(apps.first().title)
        val last = compose.onNodeWithText(apps.last().title)
        first.assertIsSelected()
        field.performKeyInput { pressKey(Key.DirectionLeft) }
        first.assertIsSelected()
        assertEquals(TextRange(3), field.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange])
        field.performKeyInput { pressKey(Key.Tab) }
        compose.onNodeWithText(apps[1].title).assertIsSelected()
        last.performMouseInput {
            enter(center)
            moveTo(center + Offset(2f, 0f))
        }
        last.assertIsSelected()
        field.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        field.performKeyInput { pressKey(Key.DirectionDown) }
        field.performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        first.assertIsSelected()
        last.assertIsNotSelected()
        field.performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle { assertEquals(listOf(apps.last(), apps.first()), opened) }
    }

    @Test
    fun settingsShortcutsWorkWithTheSettingsSourceHiddenAndPreserveInput() {
        var opened = 0
        val query = "clock"
        showSearch(
            results = mutableStateOf(emptyList()),
            active = true,
            query = query,
            settingsHidden = true,
            onOpenSettings = { opened++ },
        )
        val field = compose.onNode(hasSetTextAction()).assertIsFocused()
        field.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Comma) } }
        compose.runOnIdle { assertEquals(1, opened) }
        field.performKeyInput { withKeyDown(Key.MetaLeft) { pressKey(Key.Comma) } }
        compose.runOnIdle { assertEquals(2, opened) }
        assertEquals(query, field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        field.performKeyInput { pressKey(Key.Comma) }
        compose.runOnIdle { assertEquals(2, opened) }
        assertEquals("$query,", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test
    fun tabLeavesTheLastResultAndEnterActivatesTheFocusedColumnAction() {
        val setting = result(SearchSource.SETTINGS, "A setting whose long title cannot fit in a narrow column")
        val opened = mutableListOf<SearchResult>()
        val configured = mutableListOf<SearchSource>()
        showSearch(
            results = mutableStateOf(listOf(setting)),
            active = true,
            onExecute = { opened += it },
            columnActions = ColumnSuggestionActions(open = { configured += it }, dismiss = {}),
        )
        val field = compose.onNode(hasSetTextAction())
        val configure = compose.onNodeWithText("Column settings")
        configure.assertIsDisplayed()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        field.assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        field.assertIsNotFocused()
        for (step in 1..6) {
            if (configure.fetchSemanticsNode().config[SemanticsProperties.Focused]) break
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        }
        configure.assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
        compose.runOnIdle {
            assertEquals(listOf(SearchSource.SETTINGS), configured)
            assertTrue(opened.isEmpty())
        }
    }

    @Test
    fun automaticSelectionFollowsTheFirstFileAtTheChosenEdgeUntilTheUserMovesIt() {
        val first = fixtureFile("March.txt")
        val second = fixtureFile("April.txt")
        val results = mutableStateOf(listOf(first, second))
        var leftHanded by mutableStateOf(false)
        var direction by mutableStateOf(LayoutDirection.Ltr)
        val opened = mutableListOf<SearchResult>()
        showSearch(
            results = results,
            query = "txt",
            resultColumns = { ResultColumns(files = 2) },
            active = true,
            leftHanded = { leftHanded },
            layoutDirection = { direction },
            onExecute = { opened += it },
        )
        val field = compose.onNode(hasSetTextAction())
        val march = compose.onNode(hasText(first.title) and hasClickAction())
        val april = compose.onNode(hasText(second.title) and hasClickAction())
        for (layout in LayoutDirection.entries) {
            for (left in listOf(false, true)) {
                compose.runOnIdle {
                    leftHanded = left
                    direction = layout
                    results.value = listOf(first, second)
                }
                march.assertIsSelected()
                april.assertIsNotSelected()
                val edge = bounds(first).center.x
                assertEquals(left, edge < bounds(second).center.x)
                compose.runOnIdle { results.value = listOf(second) }
                april.assertIsSelected()
                assertEquals(edge, bounds(second).center.x, 1f)
                field.performKeyInput { pressKey(Key.Enter) }
                compose.runOnIdle {
                    assertEquals(listOf(second), opened)
                    opened.clear()
                }
            }
        }
        compose.runOnIdle { results.value = listOf(first, second) }
        march.assertIsSelected()
        field.performKeyInput { pressKey(Key.Tab) }
        april.assertIsSelected()
        compose.runOnIdle { results.value = listOf(first) }
        march.assertIsSelected()
        field.performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle { assertEquals(listOf(first), opened) }
    }

    @Test
    fun keyboardSelectionSurvivesAResultInsertedAheadOfIt() {
        val first = app(1)
        val selected = app(2)
        val results = mutableStateOf(listOf(first, selected))
        val opened = mutableListOf<SearchResult>()
        showSearch(results, active = true, onExecute = { opened.add(it) })
        val field = compose.onNode(hasSetTextAction())
        field.performKeyInput { pressKey(Key.DirectionUp) }

        compose.runOnIdle { results.value = listOf(app(3), first, selected) }
        field.performKeyInput { pressKey(Key.Enter) }

        compose.runOnIdle { assertEquals(listOf(selected.id), opened.map { it.id }) }
    }

    @Test
    fun missingKeyboardSelectionReturnsToThePreviousResultUntilTheQueryChanges() {
        val first = app(1)
        val results = mutableStateOf(listOf(first, app(2)))
        val query = mutableStateOf("App")
        val opened = mutableListOf<SearchResult>()
        showSearch(
            results = results,
            query = query.value,
            currentQuery = { query.value },
            onEvent = { if (it is SearchEvent.QueryChanged) query.value = it.query },
            active = true,
            onExecute = { opened += it },
        )
        val field = compose.onNode(hasSetTextAction())
        field.performKeyInput { pressKey(Key.DirectionUp) }
        val inserted = app(3)
        compose.runOnIdle { results.value = listOf(inserted, first) }
        compose.onNodeWithText(first.title).assertIsSelected()
        field.performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle { results.value = listOf(inserted, app(2), first) }
        field.performImeAction()
        compose.runOnIdle { assertEquals(listOf(first, first), opened) }

        field.performTextInput(" 3")
        compose.onNode(hasText(inserted.title) and !hasSetTextAction()).assertIsSelected()
        field.performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle { assertEquals(listOf(first, first, inserted), opened) }
    }

    @Test
    fun missingFirstSelectionUsesTheNextSurvivorAndClearsOnEmptyHome() {
        val first = app(1)
        val second = app(2)
        val third = app(3)
        val results = mutableStateOf(listOf(first, second, third))
        val opened = mutableListOf<SearchResult>()
        showSearch(results, query = "", active = true, onExecute = { opened += it })
        val field = compose.onNode(hasSetTextAction())
        field.performKeyInput { pressKey(Key.Tab) }
        compose.onNodeWithText(first.title).assertIsSelected()
        compose.runOnIdle { results.value = listOf(third, second) }
        compose.onNodeWithText(second.title).assertIsSelected()
        field.performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle { results.value = emptyList() }
        field.performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle { results.value = listOf(second, third) }
        compose.onNodeWithText(second.title).assertIsNotSelected()
        field.performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle { assertEquals(listOf(second), opened) }
    }

    @Test
    fun anOffscreenAppAppearsAtItsNewCellWithoutFlyingAcrossTheViewport() {
        val apps = List(28) { app(it + 1) }
        val incoming = apps[24]
        val results = mutableStateOf(apps)
        showSearch(results, viewportHeight = 360.dp, currentSource = { SearchSource.APPS })
        val destination = bounds(apps.first()).center
        assertTrue(!compose.onNode(hasText(incoming.title) and hasClickAction()).isDisplayed())

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { results.value = listOf(incoming) }
        compose.mainClock.advanceTimeBy(80)
        val arrived = bounds(incoming).center
        assertEquals(destination.x, arrived.x, 1f)
        assertEquals(destination.y, arrived.y, 1f)
    }

    @Test
    fun anArrivingCalendarStaysAboveTheMovingAppAndBothAcceptTheRightTap() {
        val apps = List(8) { app(it + 1) }
        val moving = apps[4]
        val calendar = event(1)
        val results = mutableStateOf(apps)
        val opened = mutableListOf<SearchResult>()
        showSearch(results, withCalendar = true, onExecute = { opened.add(it) })
        val start = bounds(moving).top
        val calendarCard = compose.onNode(hasText(calendar.title) and hasClickAction())

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = listOf(moving, calendar) }
            var lastAppTop = start
            var calendarStart: Float? = null
            var lastCalendarTop: Float? = null
            var tappedMovingApp = false
            repeat(28) { frame ->
                compose.mainClock.advanceTimeByFrame()
                val appRect = bounds(moving)
                val calendarRect = bounds(calendar)
                assertTrue("Frame $frame: Calendar and Apps crossed", calendarRect.bottom <= appRect.top)
                assertTrue("Frame $frame: the app reversed or overshot its slot", appRect.top >= lastAppTop)
                if (calendarStart == null) calendarStart = calendarRect.top
                assertTrue("Frame $frame: Calendar reversed or overshot its slot", calendarRect.top >= (lastCalendarTop ?: calendarRect.top))
                if (!tappedMovingApp && appRect.top > lastAppTop) {
                    compose.onRoot().performTouchInput { click(appRect.center) }
                    compose.runOnIdle { assertEquals(listOf(moving), opened) }
                    tappedMovingApp = true
                }
                lastAppTop = appRect.top
                lastCalendarTop = calendarRect.top
            }
            assertTrue("The app should move and receive a tap during reflow", tappedMovingApp)
            assertTrue("Calendar should also move as the app grid shrinks", requireNotNull(lastCalendarTop) > requireNotNull(calendarStart))
            calendarCard.assertIsDisplayed()
            compose.onRoot().performTouchInput { click(bounds(calendar).center) }
            compose.runOnIdle { assertEquals(listOf(moving, calendar), opened) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun anAppAnimatesAcrossARowAndAColumn() = verifyAppMovement(LayoutDirection.Ltr, leftHanded = false)

    @Test
    fun anAppAnimatesAcrossARowAndAColumnAndCanBeTappedInRtl() = verifyAppMovement(LayoutDirection.Rtl, leftHanded = true)

    private fun verifyAppMovement(
        direction: LayoutDirection,
        leftHanded: Boolean,
    ) {
        val initial = List(12) { app(it + 1) }
        val results = mutableStateOf(initial)
        val moved = initial[8]
        val opened = mutableListOf<SearchResult>()
        showSearch(
            results,
            currentSource = { SearchSource.APPS },
            onExecute = { opened.add(it) },
            leftHanded = { leftHanded },
            layoutDirection = { direction },
        )
        val start = bounds(moved)
        val target = bounds(initial[5])
        assertTrue(start.center.x != target.center.x && start.center.y < target.center.y)

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread {
                results.value = initial.toMutableList().apply { add(5, removeAt(8)) }
            }
            compose.mainClock.advanceTimeBy(80)
            val first = bounds(moved)
            compose.onRoot().performTouchInput { click(first.center) }
            compose.runOnIdle { assertEquals(listOf(moved), opened) }
            compose.mainClock.advanceTimeBy(64)
            val second = bounds(moved)
            compose.mainClock.advanceTimeBy(700)
            val end = bounds(moved)

            val horizontalPositions = listOf(start, first, second, target).map { it.center.x }
            val movesBetweenColumns = if (start.center.x < target.center.x) {
                horizontalPositions.zipWithNext().all { (before, after) -> after > before }
            } else {
                horizontalPositions.zipWithNext().all { (before, after) -> after < before }
            }
            assertTrue(
                "Card should pass through both axes: $start → $first → $second → $target",
                movesBetweenColumns && start.center.y < first.center.y && first.center.y < second.center.y && second.center.y < target.center.y,
            )
            assertEquals(start.width, first.width, 1f)
            assertEquals(start.height, first.height, 1f)
            assertEquals(target.center.x, end.center.x, 1f)
            assertEquals(target.center.y, end.center.y, 1f)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun aReplacementIsNeverCutOffAtTheCellEdge() {
        val initial = app(1)
        val next = app(2)
        val results = mutableStateOf(listOf(initial))
        showSearch(results)
        val settled = bounds(initial)

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { results.value = listOf(next) }
        compose.mainClock.advanceTimeBy(48)
        val incoming = bounds(next)

        assertEquals(settled.width, incoming.width, 1f)
        assertEquals(settled.height, incoming.height, 1f)
        assertEquals(settled.center.x, incoming.center.x, 1f)
    }

    @Test
    fun aStationaryReplacementSpringsWithOneContinuousArtworkBlend() {
        val initial = appWithArtwork(101, Color.Red)
        val next = appWithArtwork(102, Color.Blue)
        val results = mutableStateOf(listOf(initial))
        val opened = mutableListOf<SearchResult>()
        showSearch(results, onExecute = { opened += it })
        val tile = bounds(initial)
        val full = appArtworkRow(tile).paintedArtworkColumns()
        assertTrue(full.count() > 10)

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = listOf(next) }
            var tapped = false
            val frames = List(18) { frame ->
                compose.mainClock.advanceTimeByFrame()
                assertEquals(tile, bounds(next))
                val row = appArtworkRow(tile)
                val artwork = row.paintedArtworkColumns()
                assertTrue("Frame $frame lost the artwork", artwork.count() > 10)
                assertEquals("Frame $frame shifted the artwork center", (full.first + full.last) / 2f, (artwork.first + artwork.last) / 2f, 1f)
                val center = row[(artwork.first + artwork.last) / 2]
                for (x in artwork.drop(2).dropLast(2)) {
                    val pixel = row[x]
                    assertTrue("Frame $frame has a gap or exposed rim at x=$x: $pixel", pixel.green < 0.08f && pixel.red + pixel.blue > 0.94f)
                    assertEquals("Frame $frame has different artwork weights across the tile", center.blue, pixel.blue, 0.08f)
                }
                if (!tapped && artwork.count() <= full.count() - 3) {
                    compose.onRoot().performTouchInput { click(tile.center) }
                    tapped = true
                }
                artwork.count() to center.blue
            }
            assertTrue("The contracting replacement should remain tappable", tapped)
            val minimum = frames.minOf { it.first }
            assertTrue("The artwork should contract by several pixels during the blend: $frames", minimum <= full.count() - 3)
            assertTrue("The spring should draw intermediate sizes: $frames", frames.any { it.first in (minimum + 1) until full.count() })
            assertTrue("The backgrounds should pass through a mixed color: $frames", frames.any { it.second in 0.05f..0.95f })
            assertTrue("The blue background should take over monotonically: $frames", frames.zipWithNext().all { (before, after) -> after.second >= before.second - 0.02f })
            assertEquals(full.count().toFloat(), frames.last().first.toFloat(), 1f)
            assertTrue(frames.last().second > 0.99f)
            compose.runOnIdle { assertEquals(listOf(next), opened) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun typingReplacesEightAppTilesWithAnimatedArtwork() {
        val initial = List(8) { appWithArtwork(200 + it, Color.Red) }
        val next = List(8) { appWithArtwork(210 + it, Color.Blue) }
        val keyboardSettled = AtomicBoolean(false)
        val query = mutableStateOf("a")
        val results = mutableStateOf(initial)
        showSearch(
            results = results,
            currentQuery = { query.value },
            query = "a",
            active = true,
            onImeSettled = keyboardSettled::set,
            onEvent = { event ->
                if (event is SearchEvent.QueryChanged) {
                    query.value = event.query
                    results.value = next
                }
            },
        )
        compose.waitUntil(5_000) { keyboardSettled.get() }
        val tiles = initial.map(::bounds)
        compose.mainClock.autoAdvance = false
        try {
            compose.onNode(hasSetTextAction()).performTextReplacement("ab")
            val frames = List(18) {
                compose.mainClock.advanceTimeByFrame()
                val pixels = compose.onRoot().captureToImage().toPixelMap()
                tiles.map { tile -> appArtworkRow(tile, pixels).let { it[it.size / 2].blue } }
            }
            assertEquals(tiles, next.map(::bounds))
            assertTrue("All eight tiles should blend in the same frame: $frames", frames.any { frame -> frame.all { it in 0.05f..0.95f } })
            assertTrue("All eight tiles should reach their new artwork: $frames", frames.last().all { it > 0.99f })
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun typingReordersConflictingAppTilesInTheirCellsAndCanInterruptTheBlend() {
        val first = appWithArtwork(221, Color.Red)
        val second = appWithArtwork(222, Color.Blue)
        val initial = listOf(first) + List(4) { app(223 + it) } + second + List(2) { app(227 + it) }
        val reordered = initial.toMutableList().apply {
            this[0] = second
            this[5] = first
        }
        val query = mutableStateOf("п")
        val results = mutableStateOf(initial)
        val opened = mutableListOf<SearchResult>()
        showSearch(results, currentQuery = { query.value }, onExecute = { opened += it })
        val slots = initial.map(::bounds)

        fun artwork(): List<Color> {
            val pixels = compose.onRoot().captureToImage().toPixelMap()
            return listOf(slots[0], slots[5]).map { slot -> appArtworkRow(slot, pixels).let { it[it.size / 2] } }
        }

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread {
                query.value = "пп"
                results.value = reordered
            }
            var blending = false
            for (frame in 0 until 10) {
                compose.mainClock.advanceTimeByFrame()
                assertEquals(slots, reordered.map(::bounds))
                if (artwork().all { it.red in 0.1f..0.9f && it.blue in 0.1f..0.9f }) {
                    compose.onNode(hasText(second.title) and hasClickAction()).performClick()
                    blending = true
                    break
                }
            }
            assertTrue("Both occupied slots should blend in the same frame", blending)
            compose.runOnIdle { assertEquals(listOf(second), opened) }
            compose.runOnUiThread {
                query.value = "п"
                results.value = initial
            }
            repeat(12) {
                compose.mainClock.advanceTimeByFrame()
                assertEquals(slots, initial.map(::bounds))
            }
            compose.mainClock.advanceTimeBy(500)
            assertEquals(listOf(Color.Red, Color.Blue), artwork())
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun aReplacementWithoutCachedArtworkTransitionsToThePlaceholder() {
        val initial = appWithArtwork(120, Color.Red)
        val next = app(121)
        val component = (next.action as ResultAction.LaunchApp).component
        assertEquals(null, AppIcons.cached(component))
        val results = mutableStateOf(listOf(initial))
        val opened = mutableListOf<SearchResult>()
        showSearch(results, resultContainer = Color.Blue, onExecute = { opened += it })
        val tile = bounds(initial)

        fun iconCenter(): Color = appArtworkRow(tile).let { it[it.size / 2] }

        assertEquals(Color.Red, iconCenter())
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = listOf(next) }
            val frames = List(18) {
                compose.mainClock.advanceTimeByFrame()
                iconCenter()
            }
            compose.onNode(hasText(next.title) and hasClickAction()).assertIsDisplayed().performClick()
            assertTrue("The old artwork should blend into the placeholder: $frames", frames.any { it.red in 0.05f..0.95f && it.blue in 0.05f..0.95f })
            assertEquals(Color.Blue, frames.last())
            compose.runOnIdle { assertEquals(listOf(next), opened) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun aReplacementChangesArtworkThroughItsBackgroundsNearTheSpringTurn() {
        val initial = appWithArtwork(110) { x, y ->
            if (x in 12..35 && y in 12..35) Color.White else Color.Blue
        }
        val next = appWithArtwork(111) { x, y ->
            if (kotlin.math.abs(x - 23.5f) + kotlin.math.abs(y - 23.5f) <= 17f) Color.Red else Color.White
        }
        val results = mutableStateOf(listOf(initial))
        showSearch(results, backgroundColor = Color.Green)
        val tile = bounds(initial)

        data class ArtworkDetails(
            val body: Color,
            val square: Color,
            val diamond: Color,
        ) {
            val squareContrast get() = square.green - body.green
            val diamondContrast get() = body.green - diamond.green
        }

        fun paintedWidth(row: List<Color>): Int {
            val blue = row.indices.filter { row[it].blue > 0.55f }
            assertTrue("The icon should keep a painted surface", blue.size > 10)
            return blue.last() - blue.first() + 1
        }

        val fullWidth = paintedWidth(appArtworkRow(tile))

        fun artworkFrame(): Pair<Int, ArtworkDetails> {
            val pixels = compose.onRoot().captureToImage().toPixelMap()
            val width = paintedWidth(appArtworkRow(tile, pixels))
            val centerY = tile.center.y + (tile.top + fullWidth / 2f - tile.center.y) * width / fullWidth

            fun at(
                x: Float,
                y: Float,
            ) = pixels[(tile.center.x + width * x).toInt(), (centerY + width * y).toInt()]
            return width to ArtworkDetails(body = at(0.43f, 0f), square = at(-0.21f, -0.21f), diamond = at(0.30f, 0f))
        }

        fun advanceArtworkFrame(): Pair<Int, ArtworkDetails> {
            compose.mainClock.advanceTimeByFrame()
            return artworkFrame()
        }

        val square = ArtworkDetails(body = Color.Blue, square = Color.White, diamond = Color.Blue)
        val diamond = ArtworkDetails(body = Color.White, square = Color.White, diamond = Color.Red)
        assertEquals(square, artworkFrame().second)

        fun assertOneDesignAtATime(frames: List<ArtworkDetails>) {
            frames.forEachIndexed { index, frame ->
                assertTrue("Frame $index shows both the square and the diamond: $frame", minOf(frame.squareContrast, frame.diamondContrast) <= 0.10f)
            }
        }

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = listOf(next) }
            val frames = List(18) { advanceArtworkFrame() }
            assertOneDesignAtATime(frames.map { it.second })
            val turn = frames.indices.minBy { frames[it].first }
            assertTrue("The icon should contract before returning to size: $frames", frames[turn].first <= fullWidth - 3 && turn in 1 until frames.lastIndex)
            assertTrue("The white background should dominate at the spring's turn: $frames", frames[turn].second.body.green > 0.55f)
            val firstDiamond = frames.indexOfFirst { it.second.diamondContrast > 0.07f }
            assertTrue("The diamond should begin to appear within a frame of the spring's turn: $frames", firstDiamond in (turn - 1)..(turn + 1))
            assertTrue("The square should fade into its blue background before the diamond appears: $frames", frames.take(firstDiamond).any { it.second.body.green < 0.45f && it.second.squareContrast < 0.35f })
            val appearing = frames[firstDiamond].second
            assertTrue("The diamond should emerge from the white background: $appearing", appearing.body.green > 0.55f && appearing.diamondContrast in 0.07f..0.8f)
            val recoveryContrast = frames.drop(turn + 1).takeWhile { it.first < fullWidth }.map { it.second.diamondContrast }
            val lowContrast = recoveryContrast.indexOfFirst { it in 0.10f..0.35f }
            assertTrue(
                "The diamond should gain contrast gradually as the spring returns: $recoveryContrast",
                lowContrast >= 0 && recoveryContrast.drop(lowContrast + 1).any { it in 0.40f..0.70f },
            )
            compose.mainClock.advanceTimeBy(400)
            assertEquals(diamond, artworkFrame().second)

            compose.runOnUiThread { results.value = listOf(initial) }
            val uninterrupted = List(12) { advanceArtworkFrame().second }
            val interruption = uninterrupted.indexOfFirst { it.squareContrast in 0.20f..0.85f && it.body.green < 0.45f }
            assertTrue("The square should emerge gradually before the interruption: $uninterrupted", interruption in 0 until uninterrupted.lastIndex)
            assertEquals(square, artworkFrame().second)

            compose.runOnUiThread { results.value = listOf(next) }
            compose.mainClock.advanceTimeBy(400)
            assertEquals(diamond, artworkFrame().second)
            compose.runOnUiThread { results.value = listOf(initial) }
            repeat(interruption) { advanceArtworkFrame() }
            assertEquals(uninterrupted[interruption], advanceArtworkFrame().second)
            compose.runOnUiThread { results.value = listOf(next) }
            val expected = uninterrupted[interruption + 1]
            val reversed = advanceArtworkFrame().second
            assertEquals("The background should continue from its painted color", expected.body.green, reversed.body.green, 0.05f)
            assertEquals("The square should continue from its painted color", expected.square.green, reversed.square.green, 0.05f)
            assertEquals("The diamond should continue from its painted color", expected.diamond.green, reversed.diamond.green, 0.05f)
            val returning = List(12) { advanceArtworkFrame().second }
            assertTrue(
                "The square should start fading after retargeting: $returning",
                returning.take(3).any { it.squareContrast < reversed.squareContrast - 0.10f },
            )
            assertOneDesignAtATime(listOf(reversed) + returning)
            compose.mainClock.advanceTimeBy(400)
            assertEquals(diamond, artworkFrame().second)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun theFourthAppFadesAtTheEdgeWithoutMovingTheOtherThree() = verifyFourthAppFade(LayoutDirection.Ltr, leftHanded = false)

    @Test
    fun theFourthAppFadesAtTheEdgeInRtl() = verifyFourthAppFade(LayoutDirection.Rtl, leftHanded = true)

    private fun verifyFourthAppFade(
        direction: LayoutDirection,
        leftHanded: Boolean,
    ) {
        val apps = List(4) { app(it + 1) }
        val results = mutableStateOf(apps)
        showSearch(results, resultContainer = Color.Red, layoutDirection = { direction }, leftHanded = { leftHanded })
        val retained = apps.take(3)
        val positions = retained.map(::bounds)
        val edge = bounds(apps.last())
        val full = redStrength(edge)
        assertTrue(full > 0.9f)

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = retained }
            val strengths = List(14) {
                compose.mainClock.advanceTimeByFrame()
                assertEquals(positions, retained.map(::bounds))
                compose.onNode(hasText(apps.last().title) and hasClickAction()).assertDoesNotExist()
                redStrength(edge)
            }
            assertTrue("The fourth tile should remain mostly visible near the start: $strengths", strengths[2] > 0.75f)
            assertTrue("The fourth tile should still be visibly fading midway: $strengths", strengths[6] in 0.25f..0.75f)
            assertTrue("The fade should progress toward the cleared cell: $strengths", strengths.zipWithNext().all { (before, after) -> after <= before + 0.02f })
            assertTrue("The edge cell should clear: $strengths", strengths.last() < 0.05f)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun aReplacedAppDiscardsItsOpenMenuAndUsesTheCurrentAppActions() {
        val initial = appWithArtwork(108, Color.Red)
        val next = appWithArtwork(109, Color.Blue)
        val results = mutableStateOf(listOf(initial))
        val shownInfo = mutableListOf<ComponentName>()
        showSearch(results, onAppInfo = { shownInfo += it })
        val appInfo = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.app_info)
        compose.onNode(hasText(initial.title) and hasClickAction()).performTouchInput { longClick() }
        compose.onNodeWithText(appInfo).assertIsDisplayed()

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = listOf(next) }
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithText(appInfo).assertDoesNotExist()
            compose.onNode(hasText(initial.title) and hasClickAction()).assertDoesNotExist()
            compose.onNode(hasText(next.title) and hasClickAction()).assertIsSelected().performSemanticsAction(SemanticsActions.OnLongClick) { it() }
            compose.mainClock.advanceTimeBy(300)
            compose.onNodeWithText(appInfo).performClick()
            compose.runOnIdle { assertEquals(listOf((next.action as ResultAction.LaunchApp).component), shownInfo) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun aReplacementSharesTheScaleOfTheEnteringTile() {
        val retained = listOf(appWithArtwork(107, Color.Red), app(2))
        val entering = appWithArtwork(105, Color.Red)
        val replacement = appWithArtwork(106, Color.Blue)
        val results = mutableStateOf(retained)
        showSearch(results)
        val fullWidth = appArtworkRow(bounds(retained.first())).count { it.red > it.blue + 0.1f }

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = retained + entering }
            compose.mainClock.advanceTimeByFrame()
            val slot = bounds(entering)
            var entered = false
            for (frame in 0..10) {
                val row = appArtworkRow(slot)
                val width = row.count { it.red > it.blue + 0.1f }
                if (width in 10 until fullWidth - 1) {
                    entered = true
                    break
                }
                compose.mainClock.advanceTimeByFrame()
            }
            assertTrue("The entering icon should already be painted", entered)
            compose.runOnUiThread { results.value = retained + replacement }
            var blended = false
            repeat(12) { frame ->
                compose.mainClock.advanceTimeByFrame()
                val row = appArtworkRow(slot)
                val center = row[row.size / 2]
                if (center.green < 0.3f && center.red - center.green > 0.1f && center.blue - center.green > 0.1f) {
                    blended = true
                    val artwork = row.filter { maxOf(it.red, it.blue) > it.green + 0.1f && it.green < 0.3f }
                    val centerBlue = (center.blue - center.green) / (center.red + center.blue - center.green * 2f)
                    assertTrue("The shared artwork should cover the cell", artwork.size > 10)
                    for (pixel in artwork.drop(2).dropLast(2)) {
                        val blue = (pixel.blue - pixel.green) / (pixel.red + pixel.blue - pixel.green * 2f)
                        assertEquals("Frame $frame has an exposed rim", centerBlue, blue, 0.12f)
                    }
                }
            }
            assertTrue("The two icons should blend while revealing", blended)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun appArtworkRow(
        tile: Rect,
        pixels: PixelMap = compose.onRoot().captureToImage().toPixelMap(),
    ): List<Color> {
        val y = (tile.top + tile.height * 0.32f).toInt()
        return (tile.left.toInt() until tile.right.toInt()).map { x -> pixels[x, y] }
    }

    private fun List<Color>.paintedArtworkColumns(): IntRange {
        val painted = indices.filter { maxOf(this[it].red, this[it].blue) > this[it].green + 0.1f }
        return (painted.firstOrNull() ?: 0)..(painted.lastOrNull() ?: -1)
    }

    private fun appWithArtwork(
        number: Int,
        color: Color,
    ): SearchResult = appWithArtwork(number) { _, _ -> color }

    private fun appWithArtwork(
        number: Int,
        pixel: (x: Int, y: Int) -> Color,
    ): SearchResult = app(number).also { result ->
        val component = (result.action as ResultAction.LaunchApp).component
        val size = 48
        val colors = IntArray(size * size) { pixel(it % size, it / size).toArgb() }
        val bitmap = Bitmap.createBitmap(colors, size, size, Bitmap.Config.ARGB_8888)
        AppIcons.restore(component, bitmap, AppIcons.generation.value)
    }

    @Test
    fun aSecondResultUpdateContinuesFromTheMovingTilePosition() {
        val initial = List(12) { app(it + 1) }
        val moving = initial[8]
        val results = mutableStateOf(initial)
        showSearch(results, currentSource = { SearchSource.APPS })
        val firstDestination = bounds(initial[5]).center
        val finalDestination = bounds(initial[2]).center

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread {
            results.value = initial.toMutableList().apply { add(5, removeAt(8)) }
        }
        compose.mainClock.advanceTimeBy(80)
        val beforeUpdate = bounds(moving).center
        compose.runOnUiThread {
            results.value = initial.toMutableList().apply { add(2, removeAt(8)) }
        }
        compose.mainClock.advanceTimeByFrame()
        val afterUpdate = bounds(moving).center
        assertTrue(
            "Tile jumped from $beforeUpdate to $afterUpdate",
            (afterUpdate - beforeUpdate).getDistance() <
                (firstDestination - beforeUpdate).getDistance(),
        )
        compose.mainClock.advanceTimeBy(700)
        val end = bounds(moving).center
        assertEquals(finalDestination.x, end.x, 1f)
        assertEquals(finalDestination.y, end.y, 1f)
    }

    @Test
    fun internetUsesItsConfiguredPositionAndDefaultsToLast() {
        val local = result(SearchSource.SETTINGS, "Wi-Fi")
        val web = result(SearchSource.WEB, "DuckDuckGo").copy(id = "web:DUCKDUCKGO")
        val order = mutableStateOf(SearchPreferences().order)
        showSearch(mutableStateOf(listOf(local, web)), sourceOrder = { order.value })
        assertTrue(bounds(web).center.y < bounds(local).center.y)

        compose.runOnUiThread {
            order.value = listOf(SearchSource.WEB) + order.value.filterNot { it == SearchSource.WEB }
        }
        assertTrue(bounds(web).center.y > bounds(local).center.y)
    }

    @Test
    fun existingSettingsAndWebBlocksMoveWhenTheAppsSectionShrinks() {
        val apps = List(8) { app(it + 1) }
        val settings = result(SearchSource.SETTINGS, "Wi-Fi")
        val web = result(SearchSource.WEB, "DuckDuckGo").copy(id = "web:DUCKDUCKGO")
        val results = mutableStateOf(apps + settings + web)
        showSearch(results)
        val sections = listOf(settings, web)
        val start = sections.map { bounds(it).center.y }
        val removedRowHeight = bounds(apps.first()).center.y - bounds(apps[4]).center.y

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = apps.take(4) + settings + web }
            val frames = listOf(start) + List(32) {
                compose.mainClock.advanceTimeByFrame()
                sections.map { bounds(it).center.y }
            }
            frames.forEach { frame -> assertEquals(start[1] - start[0], frame[1] - frame[0], 1f) }
            sections.indices.forEach { index ->
                val positions = frames.map { it[index] }
                val target = start[index] + removedRowHeight
                assertEquals(target, positions.last(), 1f)
                assertTrue("${sections[index].title} reversed direction: $positions", positions.zipWithNext().all { (before, after) -> after >= before })
                assertTrue(
                    "${sections[index].title} must move through intermediate positions: $positions",
                    positions.filter { it > start[index] && it < target }.distinct().size > 1,
                )
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun anArrivingSettingsSectionStaysAboveTheMovingCalendarInAQuery() {
        val apps = List(8) { app(it + 1) }
        val calendar = event(1).let { result ->
            result.copy(details = SearchResultDetails.Calendar(requireNotNull(result.calendar).copy(color = 0xff0000)))
        }
        val settings = result(SearchSource.SETTINGS, "Wi-Fi")
        val query = mutableStateOf("e")
        val fixtures = mutableStateOf(apps + calendar)
        showSearch(
            results = fixtures,
            query = query.value,
            currentQuery = { query.value },
            withCalendar = true,
            viewportHeight = 640.dp,
            resultContainer = Color(0.45f, 0.45f, 0.45f),
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR, SearchSource.SETTINGS) },
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val calendarHeading = compose.onNode(hasText(context.getString(SearchSource.CALENDAR.title)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        val start = bounds(calendar)
        val accent = redStrength(start)
        assertTrue(accent > 0.03f)
        val arriving = compose.onNode(hasText(settings.title) and hasClickAction())
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread {
                query.value = "ev"
                fixtures.value = apps.take(2) + calendar + settings
            }
            var compared = false
            repeat(28) { frame ->
                compose.mainClock.advanceTimeByFrame()
                val card = bounds(calendar)
                val accentInCard = redStrength(card)
                if (kotlin.math.abs(accent - accentInCard) > 0.015f) {
                    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
                    assertEquals(
                        "Frame $frame: calendar $start -> $card, red at initial position ${redStrength(start)}, red in root ${redStrength(root)}",
                        accent,
                        accentInCard,
                        0.015f,
                    )
                }
                if (arriving.isDisplayed() && calendarHeading.isDisplayed()) {
                    val heading = calendarHeading.fetchSemanticsNode().boundsInRoot
                    assertTrue("Frame $frame: the new settings row crossed the Calendar heading", bounds(settings).bottom <= heading.top)
                    assertTrue("Frame $frame: the new settings row crossed the Calendar card", bounds(settings).bottom <= card.top)
                    compared = true
                }
            }
            assertTrue("Neighboring sections should be compared while visible", compared)
            assertTrue("The retained event should move as the app grid shrinks", bounds(calendar).top > start.top)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun settingsHeadingAndRowsMoveTogetherWhenOtherSectionsReturn() {
        val settings = listOf(result(SearchSource.SETTINGS, "Wi-Fi"), result(SearchSource.SETTINGS, "Display"))
        val results = mutableStateOf(settings)
        val source = mutableStateOf<SearchSource?>(SearchSource.SETTINGS)
        showSearch(
            results = results,
            withCalendar = true,
            currentSource = { source.value },
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val heading = compose.onNode(hasText(context.getString(SearchSource.SETTINGS.title)) and !hasClickAction())

        fun positions() = listOf(
            heading
                .fetchSemanticsNode()
                .boundsInRoot.center.y,
        ) +
            settings.map { bounds(it).center.y }

        val start = positions()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { source.value = null }
        compose.mainClock.advanceTimeBy(64)
        assertEquals(start, positions())

        compose.runOnUiThread {
            results.value = List(4) { app(it + 1) } + event(1) + settings
        }
        compose.mainClock.advanceTimeBy(112)
        val moving = positions().zip(start) { current, original -> original - current }
        assertTrue(moving.first() > 1f)
        moving.forEach { assertEquals(moving.first(), it, 1f) }
        compose.mainClock.advanceTimeBy(700)
        assertTrue(start.first() - positions().first() > moving.first())
    }

    @Test
    fun staticAppAndHeadingMoveTogetherWhileOtherAppsSwapAndTheCalendarGrows() {
        val apps = List(4) { app(it + 1) }
        val events = List(3) { event(it + 1) }
        val fixtures = mutableStateOf(apps + events.take(1))
        showSearch(
            results = fixtures,
            withCalendar = true,
            viewportHeight = 600.dp,
            sourceOrder = { listOf(SearchSource.CALENDAR, SearchSource.APPS) },
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val title = compose.onNode(hasText(context.getString(SearchSource.APPS.title)) and !hasClickAction())

        fun headingY() = title
            .fetchSemanticsNode()
            .boundsInRoot.center.y
        val headingStart = headingY()
        val leftStart = bounds(apps[0]).center
        val rightStart = bounds(apps[1]).center
        val steadyStart = bounds(apps[2]).center

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { fixtures.value = listOf(apps[1], apps[0], apps[2], apps[3]) + events }
            compose.mainClock.advanceTimeBy(80)
            assertTrue(headingY() < headingStart)
            assertEquals(headingY() - headingStart, bounds(apps[2]).center.y - steadyStart.y, 1f)
            val movingLeft = bounds(apps[0]).center.x
            val movingRight = bounds(apps[1]).center.x
            val between = minOf(leftStart.x, rightStart.x)..maxOf(leftStart.x, rightStart.x)
            assertTrue(movingLeft in between && movingLeft != leftStart.x && movingLeft != rightStart.x)
            assertTrue(movingRight in between && movingRight != leftStart.x && movingRight != rightStart.x)

            compose.mainClock.advanceTimeBy(700)
            assertEquals(rightStart.x, bounds(apps[0]).center.x, 1f)
            assertEquals(leftStart.x, bounds(apps[1]).center.x, 1f)
            assertEquals(steadyStart.x, bounds(apps[2]).center.x, 1f)
            assertEquals(headingY() - headingStart, bounds(apps[2]).center.y - steadyStart.y, 1f)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun aCalculationThatArrivesAfterAppsIsPlacedNextToTheInput() {
        val apps = List(8) { app(it + 1) }
        val answer = result(SearchSource.CALCULATOR, "29")
        val fixtures = mutableStateOf(apps)
        showSearch(
            results = fixtures,
            query = "25 + 4",
            extraSources = setOf(SearchSource.CALCULATOR),
            viewportHeight = 480.dp,
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CONVERTER, SearchSource.CALCULATOR) },
        )
        compose.onNode(hasText(apps.first().title) and hasClickAction()).assertIsDisplayed()
        compose.runOnIdle { fixtures.value = apps + answer }
        val answerCard = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected) and hasAnyDescendant(hasText(answer.title)))
        answerCard.assertIsDisplayed()
        assertTrue(answerCard.fetchSemanticsNode().boundsInRoot.top > bounds(apps.first()).bottom)
    }

    @Test
    fun typingAndSelectionStayCurrentWhileSearchResultsAreFrozen() {
        val input = MutableStateFlow(SearchInput("App"))
        val result = app(1)
        val opened = mutableListOf<SearchResult>()
        showSearch(
            results = mutableStateOf(listOf(result)),
            query = input.value.text,
            editorInput = input,
            active = true,
            onExecute = { opened += it },
        )
        val field = compose.onNode(hasSetTextAction()).assertIsFocused()
        field.performImeAction()
        field.performSemanticsAction(SemanticsActions.SetText) { replace ->
            assertTrue(replace(AnnotatedString("Apple")))
            assertEquals("Apple", input.value.text)
            assertTrue(replace(AnnotatedString("App")))
            assertEquals("App", input.value.text)
        }
        field.performTextInput("l")
        field.performTextInput("e")
        field.performTextInputSelection(TextRange(1, 4))
        field.performTextInput("rt")
        field.performImeAction()
        field.performKeyInput { pressKey(Key.Enter) }
        val editor = field.fetchSemanticsNode().config
        assertEquals("Arte", editor[SemanticsProperties.EditableText].text)
        assertEquals(TextRange(3), editor[SemanticsProperties.TextSelectionRange])
        compose.onNode(hasText(result.title) and hasClickAction()).assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(result), opened) }
    }

    @Test
    fun hardwareUndoAndRedoUpdateTheSearchQuery() {
        val input = MutableStateFlow(SearchInput("App"))
        val result = app(1)
        val opened = mutableListOf<SearchResult>()
        showSearch(
            results = mutableStateOf(listOf(result)),
            query = input.value.text,
            editorInput = input,
            active = true,
            onExecute = { opened += it },
        )
        val field = compose.onNode(hasSetTextAction()).assertIsFocused()
        field.performTextInput("le")
        field.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Z) } }
        assertEquals("App", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        compose.runOnIdle { assertEquals("App", input.value.text) }
        field.performImeAction()
        field.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Y) } }
        assertEquals("Apple", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        field.performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle {
            assertEquals("Apple", input.value.text)
            assertEquals(listOf(result), opened)
        }
        field.performSemanticsAction(SemanticsActions.SetText) { replace ->
            input.value = SearchInput("Camera")
            assertTrue(replace(AnnotatedString("Apples")))
            assertEquals("Camera", input.value.text)
        }
        assertEquals("Camera", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test
    fun hardwareUndoInTheSameBatchAsTypingRestoresTheSearchQuery() {
        val input = MutableStateFlow(SearchInput("App"))
        val queries = mutableListOf<String>()
        showSearch(
            results = mutableStateOf(listOf(app(1))),
            query = input.value.text,
            editorInput = input,
            active = true,
            onEvent = { if (it is SearchEvent.QueryChanged) queries += it.query },
        )
        val field = compose.onNode(hasSetTextAction()).assertIsFocused()
        compose.mainClock.autoAdvance = false
        try {
            field.performKeyInput {
                pressKey(Key.L)
                pressKey(Key.E)
                withKeyDown(Key.CtrlLeft) { pressKey(Key.Z) }
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        assertEquals("App", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        compose.runOnIdle {
            assertEquals(listOf("Appl", "Apple", "App"), queries)
            assertEquals("App", input.value.text)
        }
    }

    @Test
    fun typingPastThePiResultKeepsTheSameKeyboardAction() {
        val query = mutableStateOf("")
        val answer = result(SearchSource.CALCULATOR, "3.141592653589793")
        val results = mutableStateOf(emptyList<SearchResult>())
        showSearch(
            results = results,
            query = "",
            currentQuery = { query.value },
            extraSources = setOf(SearchSource.CALCULATOR),
            onEvent = { event ->
                if (event is SearchEvent.QueryChanged) {
                    query.value = event.query
                    results.value = if (event.query == "p") listOf(answer) else emptyList()
                }
            },
        )
        val field = compose.onNode(hasSetTextAction()).performClick()
        assertEquals(ImeAction.Search, field.fetchSemanticsNode().config[SemanticsProperties.ImeAction])
        field.performTextInput("p")
        compose.onNodeWithText(answer.title).assertIsDisplayed()
        assertEquals(ImeAction.Search, field.fetchSemanticsNode().config[SemanticsProperties.ImeAction])
        field.assertIsFocused().performTextInput("l")
        compose.runOnIdle { assertEquals("pl", query.value) }
        compose.onNodeWithText(answer.title).assertDoesNotExist()
        field.assertIsFocused()
        assertEquals(ImeAction.Search, field.fetchSemanticsNode().config[SemanticsProperties.ImeAction])
    }

    @Test
    fun selectionAndTextEditsDoNotChangeTheKeyboardAction() {
        val query = mutableStateOf("Chrome")
        val selected = app(1)
        val results = mutableStateOf(listOf(selected))
        val actions = mutableListOf<SearchResult>()
        showSearch(
            results = results,
            query = query.value,
            active = true,
            currentQuery = { query.value },
            extraSources = setOf(SearchSource.CALCULATOR),
            onEvent = { event ->
                if (event is SearchEvent.QueryChanged) query.value = event.query
            },
            onExecute = { actions += it },
        )
        val field = compose.onNode(hasSetTextAction()).performClick()
        field.performTextInputSelection(TextRange(0, 5))
        field.performImeAction()
        field.performKeyInput { pressKey(Key.Enter) }
        compose.runOnIdle {
            assertEquals(listOf(selected, selected), actions)
            assertEquals("Chrome", query.value)
        }

        field.performTextInputSelection(TextRange(0, 1))
        field.performTextInput("\n")
        compose.runOnIdle {
            assertEquals(listOf(selected, selected), actions)
            assertEquals(" hrome", query.value)
        }

        field.performTextReplacement("x+y=3;x-y=1")
        field.performTextInputSelection(TextRange(5, 6))
        field.performImeAction()
        compose.runOnIdle { assertEquals("x+y=3\nx-y=1", query.value) }
        assertEquals(TextRange(6), field.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange])
        field.performTextInputSelection(TextRange("x+y=3\nx-y=1".length))
        field.performKeyInput { pressKey(Key.Enter) }
        field.performTextInput("z=5")
        compose.runOnIdle {
            assertEquals(listOf(selected, selected), actions)
            assertEquals("x+y=3\nx-y=1\nz=5", query.value)
        }
    }

    @Test
    fun enterHighlightIsVisibleAcrossLightDarkAndWallpaperPalettes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        fun contrast(
            first: Color,
            second: Color,
        ): Float {
            val brighter = maxOf(first.luminance(), second.luminance())
            val darker = minOf(first.luminance(), second.luminance())
            return (brighter + 0.05f) / (darker + 0.05f)
        }

        ThemePalette.entries.forEach { palette ->
            listOf(false, true).forEach { dark ->
                val colors = searchPalette(context = context, palette = palette, dark = dark)
                val selection = colors.searchResultColor(selected = true)
                assertTrue("$palette dark=$dark selection contrast", contrast(selection, colors.searchResultColor()) >= 1.25f)
                assertTrue("$palette dark=$dark text contrast", contrast(selection, colors.onPrimaryContainer) >= 4.5f)
            }
        }
    }

    @Test
    fun theEnterTargetUsesPrimaryContainerAtTheSameHeight() {
        val first = result(SearchSource.SETTINGS, "Wi-Fi")
        val second = result(SearchSource.SETTINGS, "Display")
        showSearch(results = mutableStateOf(listOf(first, second)), resultContainer = Color.White)
        compose.onNode(hasText(first.title) and hasClickAction()).assertIsSelected()

        val chosen = bounds(first)
        val other = bounds(second)
        assertEquals(other.height, chosen.height, 1f)
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        val interior = with(compose.density) { 16.dp.roundToPx() }
        val fill = pixels[chosen.right.toInt() - interior, chosen.center.y.toInt()].toArgb()
        assertEquals(lightColorScheme().primaryContainer.toArgb(), fill)
        assertEquals(fill, pixels[chosen.right.toInt() - 1, chosen.center.y.toInt()].toArgb())
        assertEquals(Color.White.toArgb(), pixels[other.right.toInt() - interior, other.center.y.toInt()].toArgb())
        InstrumentationRegistry.getInstrumentation().captureReleaseScreen("enter-target")
    }

    @Test
    fun theAppsTitleMovesInStepWithATileWhenTheGridExpands() {
        val apps = List(8) { app(it + 1) }
        val retained = apps[4]
        val results = mutableStateOf(listOf(retained))
        showSearch(results)
        val headingText = InstrumentationRegistry.getInstrumentation().targetContext.getString(
            R.string.apps,
        )
        val heading = compose.onNodeWithText(headingText)
        val titleStart = heading
            .fetchSemanticsNode()
            .boundsInRoot.center.y
        val tileStart = bounds(retained).center.y

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { results.value = apps }
        compose.mainClock.advanceTimeBy(112)
        val titleMid = heading
            .fetchSemanticsNode()
            .boundsInRoot.center.y
        val tileMid = bounds(retained).center.y
        compose.mainClock.advanceTimeBy(700)
        val titleEnd = heading
            .fetchSemanticsNode()
            .boundsInRoot.center.y
        val tileEnd = bounds(retained).center.y
        val titleProgress = (titleStart - titleMid) / (titleStart - titleEnd)
        val tileProgress = (tileStart - tileMid) / (tileStart - tileEnd)

        assertTrue(
            "Both items should be moving through the grid",
            titleProgress in 0.1f..0.9f && tileProgress in 0.1f..0.9f,
        )
        assertEquals(
            "Header and tile should advance at the same rate",
            tileProgress,
            titleProgress,
            0.025f,
        )
    }

    @Test
    fun aFourthAgendaEventWaitsForItsSlotToClear() {
        verifyAgendaInsertion(index = 3)
    }

    @Test
    fun expandingTheCalendarSeparatesDatesWhileKeepingTheNearestEventAnchored() {
        val first = event(1)
        val second = event(2)
        val nextDay = event(30)
        val app = app(1)
        showSearch(
            results = mutableStateOf(listOf(app, first, second, nextDay, event(54))),
            query = "",
            withCalendar = true,
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
            upcomingCount = 3,
        )

        fun gap(
            upper: SearchResult,
            lower: SearchResult,
        ) = bounds(lower).top - bounds(upper).bottom

        val anchor = bounds(first)
        val appAnchor = bounds(app)
        val sameDay = gap(second, first)
        val before = gap(nextDay, second)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val more = compose.onNodeWithContentDescription(
            context.getString(R.string.more_results_in_source, context.getString(R.string.settings_calendar)),
        )
        compose.mainClock.autoAdvance = false
        more.performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(112)
        val during = gap(nextDay, second)
        compose.mainClock.advanceTimeBy(600)
        val after = gap(nextDay, second)
        assertTrue("Date boundary should animate: $before, $during, $after", before < during && during < after)
        assertEquals(sameDay, gap(second, first), 1f)
        assertEquals(anchor, bounds(first))
        assertEquals(appAnchor, bounds(app))
        InstrumentationRegistry.getInstrumentation().captureReleaseScreen("calendar-expanded-days")
        val collapse = compose.onNodeWithContentDescription(
            context.getString(R.string.fewer_results_in_source, context.getString(R.string.settings_calendar)),
        )
        collapse.performClick()
        compose.mainClock.advanceTimeBy(600)
        assertEquals(before, gap(nextDay, second), 1f)
        assertEquals(appAnchor, bounds(app))
    }

    @Test
    fun moreRevealsCalendarEventsTogether() = verifyCalendarMoreRevealsTogether(query = "", previewSize = 2)

    @Test
    fun moreRevealsCalendarQueryEventsTogether() = verifyCalendarMoreRevealsTogether(query = "event", previewSize = 4)

    private fun verifyCalendarMoreRevealsTogether(
        query: String,
        previewSize: Int,
    ) {
        val preview = List(previewSize) { event(it + 1) }
        val incoming = listOf(event(previewSize + 1), event(previewSize + 3), event(30)).map { result ->
            result.copy(details = SearchResultDetails.Calendar(requireNotNull(result.calendar).copy(color = 0xff0000)))
        }
        showSearch(
            results = mutableStateOf(preview + incoming),
            query = query,
            withCalendar = true,
            upcomingCount = preview.size,
            viewportHeight = 720.dp,
        )
        val anchor = bounds(preview.first())
        val heading = compose.onNodeWithText("Calendar")
        val start = heading
            .fetchSemanticsNode()
            .boundsInRoot.center.y
        val headingPositions = mutableListOf<Float>()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithContentDescription("More results in Calendar").performClick()
            compose.mainClock.advanceTimeByFrame()
            val frames = List(32) {
                compose.mainClock.advanceTimeByFrame()
                val pixels = compose.onRoot().captureToImage().toPixelMap()
                assertEquals(anchor, bounds(preview.first()))
                headingPositions.add(
                    heading
                        .fetchSemanticsNode()
                        .boundsInRoot.center.y,
                )
                incoming.map { event -> redStrength(bounds(event), pixels) }
            }
            val settled = frames.last()
            assertTrue("The expanded events should all paint: $settled", settled.all { it > 0.4f })
            assertTrue(
                "The expanded events should start fading in together: $frames",
                frames.all { strengths -> strengths.all { it < 0.12f } || strengths.all { it >= 0.12f } },
            )
            assertTrue(
                "Every expanded event should paint at partial opacity: $frames",
                frames.any { strengths -> strengths.zip(settled).all { (current, full) -> current > 0.12f && current < full * 0.85f } },
            )
            val stop = headingPositions.last()
            assertTrue(
                "The events should start appearing before their heading settles: $headingPositions, $frames",
                headingPositions.zip(frames).any { (y, strengths) -> y > stop + 2f && y < start - 2f && strengths.all { it >= 0.12f } },
            )
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun expandingAndCollapsingOneSectionLeavesTheOtherOpen() {
        val apps = List(12) { app(it + 1) }
        val calendar = List(5) { event(it + 1) }
        showSearch(
            results = mutableStateOf(apps + calendar),
            query = "",
            withCalendar = true,
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
            upcomingCount = 2,
        )
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val moreApps = hasContentDescription("More results in Apps")
        val moreCalendar = hasContentDescription("More results in Calendar")
        val collapseCalendar = hasContentDescription("Collapse results in Calendar")
        val collapseApps = hasContentDescription("Collapse results in Apps")

        grid.performScrollToNode(moreApps)
        compose.onNode(moreApps).performClick()
        grid.performScrollToNode(moreCalendar)
        compose.onNode(moreCalendar).performClick()
        grid.performScrollToNode(collapseApps)
        compose.onNode(collapseApps).assertIsDisplayed()
        grid.performScrollToNode(collapseCalendar)
        compose.onNode(collapseCalendar).performClick()
        grid.performScrollToNode(collapseApps)
        compose.onNode(collapseApps).assertIsDisplayed()
    }

    @Test
    fun typingKeepsTheExpandedAgendaIntactUntilCalendarResultsArrive() {
        val app = app(1)
        val events = listOf(event(1), event(2), event(30), event(54))
        val match = event(9)
        val results = mutableStateOf(listOf(app) + events)
        val input = mutableStateOf("")
        val displayedQuery = mutableStateOf("")
        val calendarPending = mutableStateOf(false)
        val imeSettled = AtomicBoolean(false)
        showSearch(
            results = results,
            query = "",
            withCalendar = true,
            retainPending = true,
            current = { input.value == displayedQuery.value },
            currentQuery = { input.value },
            displayedQuery = { displayedQuery.value },
            pendingSources = { if (calendarPending.value) setOf(SearchSource.CALENDAR) else emptySet() },
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
            upcomingCount = 2,
            active = true,
            onImeSettled = { imeSettled.set(it) },
            onEvent = { event -> if (event is SearchEvent.QueryChanged) input.value = event.query },
        )
        compose.waitUntil(5_000) { imeSettled.get() }
        compose.onNodeWithContentDescription("More results in Calendar").performSemanticsAction(SemanticsActions.OnClick)

        fun agendaGeometry() = events.map(::bounds).let { rows ->
            rows.map { row -> row.height to (row.top - rows.first().top) }
        }
        val before = agendaGeometry()

        compose.onNode(hasSetTextAction()).performTextReplacement(match.title)
        compose.runOnIdle { assertEquals(match.title, input.value) }
        assertEquals(before, agendaGeometry())
        compose.runOnIdle {
            displayedQuery.value = match.title
            calendarPending.value = true
            results.value = listOf(app)
        }
        assertEquals(before, agendaGeometry())

        compose.runOnIdle {
            calendarPending.value = false
            results.value = listOf(app, match)
        }
        compose.onNode(hasText(match.title) and !hasSetTextAction()).assertIsDisplayed()
        events.forEach { compose.onNodeWithText(it.title).assertDoesNotExist() }
    }

    @Test
    fun aPendingQueryDoesNotSplitTheMovingCalendarHeadingFromItsCards() {
        val apps = List(8) { app(it + 1) }
        val events = listOf(event(1), event(2))
        val current = mutableStateOf(true)
        val results = mutableStateOf(apps + events)
        showSearch(
            results = results,
            query = "",
            withCalendar = true,
            current = { current.value },
            retainPending = true,
            viewportHeight = 620.dp,
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val heading = compose.onNode(hasText(context.getString(SearchSource.CALENDAR.title)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

        fun positions() = listOf(
            heading
                .fetchSemanticsNode()
                .boundsInRoot.center.y,
        ) + events.map { bounds(it).center.y }
        val start = positions()

        fun assertMovesTogether(
            before: List<Float>,
            after: List<Float>,
        ) {
            val headingStep = after.first() - before.first()
            after.zip(before).forEach { (next, previous) ->
                assertEquals(headingStep, next - previous, 1f)
            }
        }

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = apps.take(4) + events }
            val moving = (0 until 24).firstNotNullOfOrNull {
                compose.mainClock.advanceTimeByFrame()
                positions().also { assertMovesTogether(start, it) }.takeIf { it.first() > start.first() }
            }
            checkNotNull(moving) { "Calendar must start moving once the departing app row clears" }
            compose.runOnUiThread { current.value = false }
            compose.mainClock.advanceTimeByFrame()
            val continued = positions()
            assertTrue(continued.first() > moving.first())
            assertMovesTogether(moving, continued)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun changingTheCalendarFilterMovesTheAgendaWithoutOpeningGaps() {
        val events = listOf(event(1), event(2))
        val all = listOf(app(1)) + events
        val results = mutableStateOf(all)
        val source = mutableStateOf<SearchSource?>(null)
        val pending = mutableStateOf(false)
        showSearch(
            results = results,
            query = "",
            withCalendar = true,
            currentSource = { source.value },
            pendingSources = { if (pending.value) setOf(SearchSource.CALENDAR) else emptySet() },
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val heading = compose.onNode(hasText(context.getString(R.string.settings_calendar)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

        fun gaps(): Pair<Float, Float> {
            val upper = bounds(events.last())
            val lower = bounds(events.first())
            return upper.top - heading.fetchSemanticsNode().boundsInRoot.bottom to lower.top - upper.bottom
        }
        val initialGaps = gaps()
        val initialTop = bounds(events.first()).top
        assertTrue(initialGaps.first > initialGaps.second && initialGaps.second > 0f)

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread {
            source.value = SearchSource.CALENDAR
            pending.value = true
            results.value = events
        }
        compose.mainClock.advanceTimeBy(96)
        val movingTop = bounds(events.first()).top
        assertEquals(initialGaps.first, gaps().first, 1f)
        assertEquals(initialGaps.second, gaps().second, 1f)
        compose.runOnUiThread { pending.value = false }
        compose.mainClock.advanceTimeBy(700)
        val filteredTop = bounds(events.first()).top
        assertTrue("Calendar rows should move with the widget: $initialTop, $movingTop, $filteredTop", initialTop < movingTop && movingTop < filteredTop)

        compose.runOnUiThread {
            source.value = null
            pending.value = true
            results.value = all
        }
        compose.mainClock.advanceTimeBy(96)
        assertEquals(initialGaps.first, gaps().first, 1f)
        assertEquals(initialGaps.second, gaps().second, 1f)
        compose.runOnUiThread { pending.value = false }
        compose.mainClock.advanceTimeBy(700)
        assertEquals(initialTop, bounds(events.first()).top, 1f)
    }

    @Test
    fun agendaCardsKeepTheirFullHeightWhileFadingBetweenCalendarAndAll() {
        val events = List(4) { event(it + 1) }
        val source = mutableStateOf<SearchSource?>(SearchSource.CALENDAR)
        val results = mutableStateOf(events)
        showSearch(
            results = results,
            query = "",
            withCalendar = true,
            currentSource = { source.value },
            resultContainer = Color.Red,
        )
        val rows = events.map(::bounds)
        val inset = with(compose.density) { 3.dp.toPx() }

        fun assertFullCards(phase: String) {
            val pixels = compose.onRoot().captureToImage().toPixelMap()
            rows.forEachIndexed { index, row ->
                val x = (row.left + row.width * 0.78f).toInt()
                val center = pixels[x, row.center.y.toInt()]
                val bottom = pixels[x, (row.bottom - inset).toInt()]
                assertTrue("$phase should still show event ${index + 1}", center.red > center.green + 0.10f)
                assertTrue("$phase clipped event ${index + 1}", bottom.red > bottom.green + 0.10f)
            }
        }

        assertFullCards("Settled widget")
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread {
            source.value = null
            results.value = emptyList()
        }
        compose.mainClock.advanceTimeBy(48)
        assertFullCards("Calendar to All")
        compose.mainClock.advanceTimeBy(160)
        events.forEach { compose.onNodeWithText(it.title).assertDoesNotExist() }

        compose.runOnUiThread {
            source.value = SearchSource.CALENDAR
            results.value = events
        }
        compose.mainClock.advanceTimeBy(64)
        assertFullCards("All to Calendar")
        compose.mainClock.advanceTimeBy(160)
        assertEquals(rows, events.map(::bounds))
    }

    @Test
    fun returningToAllWaitsForTheAppRowsBeforeRevealingTheCalendar() {
        val apps = List(8) { app(it + 1) }
        val events = listOf(event(1), event(2))
        val source = mutableStateOf<SearchSource?>(SearchSource.APPS)
        val results = mutableStateOf(apps)
        val pending = mutableStateOf(false)
        showSearch(
            results = results,
            query = "",
            withCalendar = true,
            currentSource = { source.value },
            current = { !pending.value },
            pendingSources = { if (pending.value) setOf(SearchSource.APPS) else emptySet() },
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val heading = compose.onNode(hasText(context.getString(R.string.settings_calendar)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread {
            source.value = null
            pending.value = true
            results.value = events
        }
        compose.mainClock.advanceTimeBy(80)
        heading.assertDoesNotExist()
        events.forEach { compose.onNodeWithText(it.title).assertDoesNotExist() }
        compose.runOnUiThread {
            results.value = apps + events
            pending.value = false
        }
        compose.mainClock.advanceTimeBy(80)
        heading.assertIsDisplayed()
        val arriving = events.map(::bounds)
        compose.mainClock.advanceTimeBy(500)
        assertEquals(arriving, events.map(::bounds))
    }

    @Test
    fun anInsertedFileWaitsForTheMovingFileInItsRow() {
        val app = app(1)
        val earlier = fixtureFile("A")
        val moving = fixtureFile("B")
        val added = fixtureFile("M".repeat(36))
        val results = mutableStateOf(listOf(app, earlier, moving))
        val opened = mutableListOf<SearchResult>()
        showSearch(
            results = results,
            query = "file",
            resultColumns = { ResultColumns(files = 1) },
            resultContainer = Color(0.45f, 0.45f, 0.45f),
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.FILES) },
            onExecute = { opened.add(it) },
        )
        val start = bounds(moving)
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = listOf(app, earlier, added, moving) }
            compose.mainClock.advanceTimeBy(96)
            assertTrue("The retained file should be moving away", bounds(moving).top < start.top)
            val overlap = bounds(moving).intersect(bounds(added))
            assertTrue("The retained file should still cover the destination", overlap.height > 0f)
            assertTrue("The new file must remain transparent while the old row is occupied", !paintsLongFileTitle(added))
            compose.onRoot().performTouchInput { click(overlap.center) }
            compose.runOnIdle { assertEquals(listOf(moving), opened) }

            compose.mainClock.advanceTimeBy(600)
            assertTrue("The new file should paint when its slot is clear", paintsLongFileTitle(added))
            compose.onRoot().performTouchInput { click(bounds(added).center) }
            compose.runOnIdle { assertEquals(listOf(moving, added), opened) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun replacingAFileInTheSameCellCanCrossfadeImmediately() {
        val app = app(1)
        val previous = fixtureFile("A")
        val replacement = fixtureFile("M".repeat(36))
        val results = mutableStateOf(listOf(app, previous))
        showSearch(
            results = results,
            query = "file",
            resultColumns = { ResultColumns(files = 1) },
            resultContainer = Color(0.45f, 0.45f, 0.45f),
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.FILES) },
        )
        val slot = bounds(previous)
        val emptyTail = longFileTitleLuminance(previous)
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = listOf(app, replacement) }
            val shades = List(18) {
                compose.mainClock.advanceTimeByFrame()
                longFileTitleLuminance(replacement)
            }
            assertEquals(slot, bounds(replacement))
            val full = shades.last()
            val change = emptyTail - full
            assertTrue("The new glyphs should differ visibly from the old row: $emptyTail, $shades", change > 0.06f)
            val earlyFade = shades.take(4).map { (emptyTail - it) / change }
            assertTrue("The new glyphs should already fade in during the old row's exit: $earlyFade", earlyFade.any { it in 0.025f..0.90f })
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun aReusedFileRowOpensTheCurrentFileAndItsMenu() {
        val previous = fixtureFile("Previous file")
        val replacement = fixtureFile("Current file")
        val input = mutableStateOf("previous")
        val displayed = mutableStateOf(input.value)
        val results = mutableStateOf(listOf(previous))
        val choices = mutableListOf<SearchResultSelection>()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val copyLocation = compose.onNodeWithText(context.getString(R.string.copy_document_uri))
        showSearch(
            results = results,
            query = input.value,
            currentQuery = { input.value },
            displayedQuery = { displayed.value },
            resultColumns = { ResultColumns(files = 1) },
            sourceOrder = { listOf(SearchSource.FILES) },
            onChoice = { choices.add(it) },
        )
        val slot = bounds(previous)
        compose.onRoot().performTouchInput { longClick(slot.center) }
        copyLocation.assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { input.value = "current" }
            repeat(3) { compose.mainClock.advanceTimeByFrame() }
            copyLocation.assertIsDisplayed()
            compose.runOnUiThread {
                displayed.value = input.value
                results.value = listOf(replacement)
            }
            repeat(2) { compose.mainClock.advanceTimeByFrame() }
            copyLocation.assertDoesNotExist()
            assertEquals(slot, bounds(replacement))
            compose.onRoot().performTouchInput { click(slot.center) }
            compose.runOnIdle { assertEquals(listOf(replacement), choices.map { it.result }) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onRoot().performTouchInput { longClick(slot.center) }
        copyLocation.assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(listOf(replacement, replacement), choices.map { it.result })
            assertEquals(ResultChoice.CopyFileLocation, choices.last().choice)
        }
    }

    private fun fixtureFile(title: String) = result(SearchSource.FILES, title).copy(
        action = ResultAction.OpenDocument(uri = "content://fixture/$title", mime = "text/plain"),
    )

    private fun paintsLongFileTitle(result: SearchResult): Boolean = longFileTitleLuminance(result) < 0.12f

    private fun longFileTitleLuminance(result: SearchResult): Float {
        val pixels = compose.onNode(hasText(result.title) and hasClickAction()).captureToImage().toPixelMap()
        var darkest = 1f
        for (y in 0 until pixels.height) {
            for (x in (pixels.width * 0.60f).toInt() until (pixels.width * 0.90f).toInt()) {
                darkest = minOf(darkest, pixels[x, y].luminance())
            }
        }
        return darkest
    }

    @Test
    fun anAgendaEventInsertedBetweenRowsWaitsForItsSlotToClear() {
        verifyAgendaInsertion(index = 1)
    }

    @Test
    fun anEarlierNewEventSettlesBelowTheSurvivingEventsWhenTheGridShrinks() {
        val apps = List(8) { app(it + 1) }
        val incoming = event(1).let { it.copy(details = SearchResultDetails.Calendar(event = requireNotNull(it.calendar).copy(color = 0xff0000))) }
        val retained = (2..4).map(::event)
        val moving = retained.first()
        val results = mutableStateOf(apps + retained)
        showSearch(results, query = "", withCalendar = true)
        val start = bounds(moving).center.y

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = apps.take(4) + incoming + retained }
            val positions = listOf(start) + List(32) { frame ->
                compose.mainClock.advanceTimeByFrame()
                val entered = bounds(incoming)
                if (retained.any { bounds(it).overlaps(entered) }) {
                    assertTrue("Frame $frame: new event painted over a retained row", !showsRedAccent(incoming))
                }
                bounds(moving).center.y
            }
            val settled = bounds(moving)
            assertTrue("The retained event must pass through intermediate positions: $positions", positions.any { it > start && it < settled.center.y })
            assertTrue(bounds(incoming).top > settled.bottom)
            assertTrue(showsRedAccent(incoming))
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun verifyAgendaInsertion(index: Int) {
        val events = List(4) { event(it + 1) }
        val added = events[index].let { it.copy(details = SearchResultDetails.Calendar(event = requireNotNull(it.calendar).copy(color = 0xff0000))) }
        val earlier = events[index - 1]
        val later = events.getOrNull(index + 1)
        val results = mutableStateOf(listOf(app(1)) + events.filterNot { it.id == added.id })
        val opened = mutableListOf<SearchResult>()
        showSearch(results, query = "", withCalendar = true, onExecute = { opened.add(it) })
        val earlierStart = bounds(earlier).center.y
        val laterStart = later?.let { bounds(it).center.y }

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread {
            results.value = listOf(app(1)) + events.toMutableList().apply { set(index, added) }
        }
        compose.mainClock.advanceTimeBy(96)
        assertEquals(earlierStart, bounds(earlier).center.y, 1f)
        if (later != null) {
            val moving = bounds(later)
            assertTrue(moving.center.y < requireNotNull(laterStart))
            val overlap = moving.intersect(bounds(added))
            assertTrue(overlap.height > 0)
            assertTrue("The entering event should wait while its slot is covered", !showsRedAccent(added))
            compose.onRoot().performTouchInput { click(overlap.center) }
            compose.runOnIdle { assertEquals(listOf(later), opened) }
        }
        compose.mainClock.advanceTimeBy(600)
        assertTrue("The whole event should appear when its slot is clear", showsRedAccent(added))
        compose.onNode(hasText(added.title) and hasClickAction()).performClick()
        compose.runOnIdle { assertEquals(added, opened.last()) }
    }

    @Test
    fun theGridMovesFasterWhenAppsArriveForTheClearedQuery() {
        val apps = List(8) { app(it + 1) }
        val firstRow = apps.take(4)
        val results = mutableStateOf(firstRow)
        val query = mutableStateOf("m")
        val displayedQuery = mutableStateOf(query.value)
        showSearch(
            results = results,
            currentQuery = { query.value },
            displayedQuery = { displayedQuery.value },
            current = { query.value == displayedQuery.value },
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val heading = compose.onNodeWithText(context.getString(SearchSource.APPS.title))

        fun headingTop() = heading.fetchSemanticsNode().boundsInRoot.top
        val start = headingTop()

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { results.value = apps }
            compose.mainClock.advanceTimeBy(80)
            val sameQuery = headingTop()
            compose.mainClock.advanceTimeBy(500)
            val end = headingTop()
            assertTrue(sameQuery > end && sameQuery < start)

            compose.runOnIdle { results.value = firstRow }
            compose.mainClock.advanceTimeBy(500)
            assertEquals(start, headingTop(), 1f)

            compose.runOnIdle { query.value = "" }
            compose.mainClock.advanceTimeBy(80)
            assertEquals(start, headingTop(), 1f)

            compose.runOnIdle {
                displayedQuery.value = query.value
                results.value = apps
            }
            compose.mainClock.advanceTimeBy(80)
            assertTrue(headingTop() < sameQuery - 1f)
            compose.mainClock.advanceTimeBy(500)
            assertEquals(end, headingTop(), 1f)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun removingTheSecondQueryCharacterRevealsAllSixNewAppsTogether() {
        val apps = List(8) { app(it + 1) }
        val retained = apps.take(2)
        val incoming = apps.drop(2)
        val query = mutableStateOf("ma")
        val results = mutableStateOf(retained)
        val imeSettled = AtomicBoolean(false)
        showSearch(
            results = results,
            query = query.value,
            currentQuery = { query.value },
            active = true,
            resultContainer = Color.Red,
            onImeSettled = imeSettled::set,
            onEvent = { event ->
                if (event is SearchEvent.QueryChanged) {
                    query.value = event.query
                    if (event.query == "m") results.value = apps
                }
            },
        )
        compose.waitUntil(5_000) { imeSettled.get() }
        val heading = compose.onNodeWithText(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.apps))
        val retainedBounds = retained.map(::bounds)
        val retainedWidths = appIconWidths(retainedBounds)
        assertTrue(retainedWidths.all { it > 0 })

        compose.mainClock.autoAdvance = false
        try {
            compose.onNode(hasSetTextAction()).performTextReplacement("m")
            var crossedRow = false
            val widthsByFrame = List(28) {
                compose.mainClock.advanceTimeByFrame()
                val title = heading.fetchSemanticsNode().boundsInRoot
                val newBounds = incoming.map(::bounds)
                val widths = appIconWidths(retainedBounds + newBounds)
                assertEquals(retainedBounds, retained.map(::bounds))
                assertEquals(retainedWidths, widths.take(2))
                val enteringWidths = widths.drop(2)
                if (title.bottom > newBounds.last().top) {
                    crossedRow = true
                    assertTrue("A new tile painted before the title cleared the top row", enteringWidths.all { it == 0 })
                }
                assertTrue("New tiles must become visible in the same frame: $enteringWidths", enteringWidths.all { it == 0 } || enteringWidths.all { it > 0 })
                enteringWidths
            }
            assertTrue(crossedRow)
            val settled = widthsByFrame.last()
            assertTrue(settled.all { it > 0 })
            assertTrue(
                "All six icons should grow into their settled width",
                widthsByFrame.any { frame ->
                    frame.zip(settled).all { (current, full) -> current in 1 until full }
                },
            )
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun typingWhileTilesEnterKeepsTheNextRowTogetherAndClearOfItsHeading() {
        val apps = List(8) { app(it + 1) }
        val firstPair = apps.take(2)
        val firstArrivals = apps.subList(2, 4)
        val secondArrivals = apps.drop(4)
        val query = mutableStateOf("a")
        val results = mutableStateOf(firstPair)
        val input = MutableStateFlow(SearchInput(query.value))
        val imeSettled = AtomicBoolean(false)
        showSearch(
            results = results,
            query = query.value,
            currentQuery = { query.value },
            editorInput = input,
            active = true,
            resultContainer = Color.Red,
            onImeSettled = imeSettled::set,
            onEvent = { event ->
                if (event is SearchEvent.QueryChanged) {
                    query.value = event.query
                    results.value = if (event.query == "ap") apps.take(4) else apps
                }
            },
        )
        compose.waitUntil(5_000) { imeSettled.get() }
        val field = compose.onNode(hasSetTextAction()).assertIsFocused()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val heading = compose.onNodeWithText(context.getString(R.string.apps))
        val retainedWidths = appIconWidths(firstPair.map(::bounds))

        compose.mainClock.autoAdvance = false
        try {
            field.performTextInput("p")
            val entering = requireNotNull(
                generateSequence {
                    compose.mainClock.advanceTimeByFrame()
                    appIconWidths(firstArrivals.map(::bounds))
                }.take(12).firstOrNull { widths -> widths.all { it > 0 } },
            )
            field.performTextInput("p")
            val editor = field.fetchSemanticsNode().config
            assertEquals("app", editor[SemanticsProperties.EditableText].text)
            assertEquals(TextRange(3), editor[SemanticsProperties.TextSelectionRange])

            var checkedOcclusion = false
            var paintedSecondRow = false
            repeat(28) { frame ->
                compose.mainClock.advanceTimeByFrame()
                val secondRow = secondArrivals.map(::bounds)
                val widths = appIconWidths(apps.map(::bounds))
                assertEquals("Frame $frame: retained tiles changed width", retainedWidths, widths.take(2))
                assertTrue("Frame $frame: an entering tile disappeared", widths.subList(2, 4).zip(entering).all { (now, before) -> now >= before })
                val secondWidths = widths.drop(4)
                val title = heading.fetchSemanticsNode().boundsInRoot
                if (title.bottom > secondRow.first().top) {
                    assertTrue("Frame $frame: a new tile painted under the heading", secondWidths.all { it == 0 })
                    checkedOcclusion = true
                }
                assertTrue("Frame $frame: the new row split its reveal", secondWidths.all { it == 0 } || secondWidths.all { it > 0 })
                paintedSecondRow = paintedSecondRow || secondWidths.all { it > 0 }
            }
            assertTrue("The exercise should cover a blocked row", checkedOcclusion)
            assertTrue("The new row should appear while its query is displayed", paintedSecondRow)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun appIconWidths(tiles: List<Rect>): List<Int> {
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        return tiles.map { tile ->
            val xRange = tile.left.toInt().coerceAtLeast(0) until tile.right.toInt().coerceAtMost(pixels.width)
            val yRange = tile.top.toInt().coerceAtLeast(0) until (tile.top + tile.height * 0.65f).toInt().coerceAtMost(pixels.height)
            xRange.count { x ->
                yRange.any { y ->
                    val pixel = pixels[x, y]
                    pixel.red > maxOf(pixel.green, pixel.blue) + 0.10f
                }
            }
        }
    }

    @Test
    fun aRetainedHeadingDoesNotMoveWhenASectionAppearsAboveIt() {
        val app = app(1)
        val results = mutableStateOf(listOf(app))
        showSearch(
            results = results,
            withCalendar = true,
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val heading = compose.onNodeWithText(context.getString(SearchSource.APPS.title))
        val settled = heading.fetchSemanticsNode().boundsInRoot
        val calendar = event(1)
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = listOf(app, calendar) }
            repeat(24) {
                compose.mainClock.advanceTimeByFrame()
                assertEquals(settled.top, heading.fetchSemanticsNode().boundsInRoot.top, 1f)
            }
            compose.onNode(hasText(calendar.title) and hasClickAction()).assertIsDisplayed()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun theCalendarKeepsItsGapAboveTheAppsHeadingWhileSixTilesFadeOut() {
        val apps = List(8) { app(it + 1) }
        val events = listOf(event(1), event(2))
        val nextEvents = listOf(event(3), event(4))
        val query = mutableStateOf("m")
        val results = mutableStateOf(apps + events)
        val pending = mutableStateOf(emptySet<SearchSource>())
        showSearch(
            results = results,
            query = query.value,
            currentQuery = { query.value },
            pendingSources = { pending.value },
            retainPending = true,
            withCalendar = true,
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val heading = compose.onNodeWithText(context.getString(SearchSource.APPS.title))
        val start = heading.fetchSemanticsNode().boundsInRoot
        val expectedGap = start.top - events.maxOf { bounds(it).bottom }
        assertTrue(expectedGap > 0f)

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread {
                query.value = "ma"
                pending.value = setOf(SearchSource.CALENDAR)
                results.value = apps.take(2) + events
            }
            repeat(27) { frame ->
                if (frame == 4) {
                    compose.runOnUiThread {
                        results.value = apps.take(2) + nextEvents
                        pending.value = emptySet()
                    }
                }
                compose.mainClock.advanceTimeByFrame()
                val title = heading.fetchSemanticsNode().boundsInRoot
                val shownEvents = if (frame < 4) events else nextEvents
                val gap = title.top - shownEvents.maxOf { bounds(it).bottom }
                assertEquals("Frame $frame: Calendar and the Apps heading should move at the same rate", expectedGap, gap, 1f)
            }
            assertTrue(heading.fetchSemanticsNode().boundsInRoot.top > start.top)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun searchFieldKeepsItsMagnifierDuringShortAndLongSearches() {
        val query = mutableStateOf("apps")
        val searching = mutableStateOf(false)
        showSearch(
            results = mutableStateOf(listOf(app(1))),
            currentQuery = { query.value },
            current = { !searching.value },
        )
        val field = compose.onNode(hasSetTextAction())
        val iconAreaWidth = with(compose.density) { 40.dp.roundToPx() }

        fun leadingPixels(): IntArray {
            val pixels = field.captureToImage().toPixelMap()
            return IntArray(iconAreaWidth * pixels.height) { index ->
                pixels[index % iconAreaWidth, index / iconAreaWidth].toArgb()
            }
        }

        val initial = leadingPixels()
        assertTrue(initial.contains(lightColorScheme().onSurfaceVariant.toArgb()))
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle {
                query.value = "apple"
                searching.value = true
            }
            compose.mainClock.advanceTimeBy(96)
            assertTrue("The magnifier changed during a short search", initial.contentEquals(leadingPixels()))

            compose.runOnIdle { searching.value = false }
            compose.mainClock.advanceTimeByFrame()
            assertTrue("The magnifier changed when the short search finished", initial.contentEquals(leadingPixels()))

            compose.runOnIdle {
                query.value = "apples"
                searching.value = true
            }
            compose.mainClock.advanceTimeBy(320)
            assertTrue("The magnifier changed during a long search", initial.contentEquals(leadingPixels()))

            compose.runOnIdle { searching.value = false }
            compose.mainClock.advanceTimeByFrame()
            assertTrue("The magnifier changed when the long search finished", initial.contentEquals(leadingPixels()))
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun rapidTypingAndErasingKeepsTheReplacementBetweenVisibleStates() {
        val google = appWithArtwork(103, Color.Red).copy(id = "google.messages", title = "Messages")
        val hyperOs = appWithArtwork(104, Color.Blue).copy(id = "hyperos.messages", title = "Messages")
        val opened = mutableListOf<String>()
        val keyboardSettled = AtomicBoolean(false)
        val query = mutableStateOf("")
        val results = mutableStateOf(listOf(google))
        showSearch(
            results = results,
            query = "",
            active = true,
            onImeSettled = keyboardSettled::set,
            currentQuery = { query.value },
            resultContainer = Color.Red,
            onExecute = { opened.add(it.id) },
            onEvent = { event ->
                if (event is SearchEvent.QueryChanged) {
                    query.value = event.query
                    results.value = listOf(if (event.query.isEmpty()) google else hyperOs)
                }
            },
        )
        compose.waitUntil(5_000) { keyboardSettled.get() }
        val field = compose.onNode(hasSetTextAction())
        val stable = bounds(google)

        fun fieldGap(tile: Rect) = field.fetchSemanticsNode().boundsInRoot.top - tile.bottom
        val gap = fieldGap(stable)

        fun color(tile: Rect): Color = appArtworkRow(tile).let { it[it.size / 2] }
        assertTrue(color(stable).red > 0.99f)

        compose.mainClock.autoAdvance = false
        try {
            repeat(3) {
                field.performTextReplacement("щ")
                val beforeErase = requireNotNull(
                    generateSequence {
                        compose.mainClock.advanceTimeByFrame()
                        color(stable)
                    }.take(10).firstOrNull { it.blue in 0.55f..0.94f && it.green < 0.08f },
                ) { "The blue background should take over gradually before erasing" }
                val occupied = bounds(hyperOs)
                assertEquals(stable.center.x, occupied.center.x, 1f)
                assertEquals(gap, fieldGap(occupied), 1f)
                field.performTextReplacement("")
                compose.mainClock.advanceTimeByFrame()
                val returned = bounds(google)
                assertEquals(stable.center.x, returned.center.x, 1f)
                assertEquals(gap, fieldGap(returned), 1f)
                val afterErase = color(returned)
                assertEquals("Erasing should resume the visible transition", beforeErase.blue, afterErase.blue, 0.25f)
                val reverse = listOf(afterErase) + List(12) {
                    compose.mainClock.advanceTimeByFrame()
                    color(returned)
                }
                assertTrue("The tile should stay opaque: $reverse", reverse.all { it.red + it.blue > 0.94f && it.green < 0.08f })
                assertTrue("The blend should reverse monotonically: $reverse", reverse.zipWithNext().all { (before, after) -> after.blue <= before.blue + 0.02f })
                assertTrue("The reverse transition should include mixed frames: $reverse", reverse.drop(1).any { it.blue in 0.05f..(afterErase.blue - 0.02f) })
                assertTrue(reverse.last().red > 0.99f)
            }
            val tile = compose.onNode(hasText("Messages") and hasClickAction())
            tile.performClick()
            field.performTextReplacement("щ")
            compose.mainClock.advanceTimeBy(320)
            tile.performClick()
            compose.runOnIdle { assertEquals(listOf(google.id, hyperOs.id), opened) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun bothMatchingAppsCanDrawAndOpenAfterTheirSectionReturnsDuringExit() {
        val google = app(1).copy(id = "google.messages", title = "Messages")
        val hyperOs = app(2).copy(id = "hyperos.messages", title = "Messages")
        val settings = result(SearchSource.SETTINGS, "Wi-Fi")
        val apps = listOf(google, hyperOs)
        val results = mutableStateOf(apps + settings)
        val opened = mutableListOf<String>()
        showSearch(
            results = results,
            resultContainer = Color.Red,
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.SETTINGS) },
            onExecute = { opened.add(it.id) },
        )
        val tiles = hasText("Messages") and hasClickAction()
        val full = compose.onAllNodes(tiles).fetchSemanticsNodes().map { redStrength(it.boundsInRoot) }
        assertEquals(2, full.size)

        compose.mainClock.autoAdvance = false
        try {
            for (interruption in listOf(16L, 32L, 48L, 64L)) {
                compose.runOnUiThread { results.value = listOf(settings) }
                compose.mainClock.advanceTimeBy(interruption)
                compose.runOnUiThread { results.value = apps + settings }
                compose.mainClock.advanceTimeBy(600)
                val restored = compose.onAllNodes(tiles).fetchSemanticsNodes()
                assertEquals(2, restored.size)
                restored.forEachIndexed { index, tile ->
                    assertEquals("Tile $index after returning in ${interruption}ms", full[index], redStrength(tile.boundsInRoot), 0.04f)
                    compose.onRoot().performTouchInput { click(tile.boundsInRoot.center) }
                }
                compose.runOnIdle {
                    assertEquals(apps.map { it.id }.toSet(), opened.toSet())
                    opened.clear()
                }
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun partiallyVisibleRowsStayOpaqueDuringInterruptedSectionReflow() {
        val clipped = event(1).let { result ->
            result.copy(details = SearchResultDetails.Calendar(requireNotNull(result.calendar).copy(color = 0xff0000)))
        }
        val neighbor = result(SearchSource.SETTINGS, "Wi-Fi")
        val settings = listOf(neighbor, result(SearchSource.SETTINGS, "Display"), result(SearchSource.SETTINGS, "Sound"), result(SearchSource.SETTINGS, "Storage"))
        var viewport: SearchViewportState? = null
        showSearch(
            results = mutableStateOf(listOf(app(1), clipped, event(25), event(26)) + settings),
            query = "",
            withCalendar = true,
            upcomingCount = 2,
            viewportHeight = 430.dp,
            resultContainer = Color(0.45f, 0.45f, 0.45f),
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR, SearchSource.SETTINGS) },
            onViewport = { viewport = it },
        )
        val grid = compose.runOnIdle { requireNotNull(viewport).grid }
        compose.runOnIdle {
            val row = grid.layoutInfo.visibleItemsInfo.first { it.key == "agenda_${clipped.id}" }
            grid.requestScrollToItem(row.index, row.size.height / 2)
        }
        val start = bounds(clipped)
        val neighborStart = bounds(neighbor).top
        val anchorAlpha = redStrength(start)
        assertTrue("The retained event must be painted at the start", anchorAlpha > 0.03f)
        compose.runOnIdle {
            val row = grid.layoutInfo.visibleItemsInfo.first { it.key == "agenda_${clipped.id}" }
            assertTrue(row.offset.y < 0 && row.offset.y + row.size.height > 0)
        }
        val more = compose.onNodeWithContentDescription("More results in Calendar")
        val collapse = compose.onNodeWithContentDescription("Collapse results in Calendar")

        fun checkFrame(label: String) {
            compose.mainClock.advanceTimeByFrame()
            assertEquals("$label: retained card moved from its anchor", start.top, bounds(clipped).top, 1f)
            assertEquals("$label: retained card lost its accent", anchorAlpha, redStrength(start), 0.015f)
        }

        compose.mainClock.autoAdvance = false
        try {
            more.performSemanticsAction(SemanticsActions.OnClick)
            val movingNeighbor = (0 until 8).firstNotNullOfOrNull { frame ->
                checkFrame("expanding frame $frame")
                bounds(neighbor).top.takeIf { it < neighborStart }
            }
            checkNotNull(movingNeighbor) { "The neighboring section must start moving during expansion" }
            collapse.performSemanticsAction(SemanticsActions.OnClick)
            val reverse = List(30) { frame ->
                checkFrame("reversing expansion frame $frame")
                bounds(neighbor).top
            }
            assertEquals("The neighboring row must keep its position on retargeting", movingNeighbor, reverse.first(), 1f)
            assertTrue(
                "The neighboring row must continue moving briefly before reversing: $movingNeighbor, ${reverse.take(6)}",
                reverse.take(6).min() < movingNeighbor - 1f,
            )
            assertEquals(neighborStart, bounds(neighbor).top, 1f)
            more.performClick()
            repeat(30) { checkFrame("re-expanding frame $it") }
            collapse.performClick()
            repeat(30) { checkFrame("collapsing frame $it") }
            assertEquals(neighborStart, bounds(neighbor).top, 1f)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun collapsingFromTheCalendarHeadingPaintsRetainedCardsOnArrival() = verifyDeepCalendarCollapse(settingsVisibleHeight = 0.dp)

    @Test
    fun collapsingTheCalendarKeepsPartiallyVisibleSettingsInOrder() = verifyDeepCalendarCollapse(settingsVisibleHeight = 20.dp)

    private fun verifyDeepCalendarCollapse(settingsVisibleHeight: Dp) {
        val apps = List(4) { app(it + 1) }
        val settings = result(SearchSource.SETTINGS, "Wi-Fi")
        lateinit var viewport: SearchViewportState
        val events = List(20) { index ->
            val result = event(index + 1)
            if (index < 2) {
                result.copy(details = SearchResultDetails.Calendar(requireNotNull(result.calendar).copy(color = 0xff0000)))
            } else {
                result
            }
        }
        showSearch(
            results = mutableStateOf(apps + events + settings),
            query = "",
            withCalendar = true,
            upcomingCount = 2,
            viewportHeight = 430.dp,
            resultContainer = Color(0.45f, 0.45f, 0.45f),
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR, SearchSource.SETTINGS) },
            resultColumns = { ResultColumns(settings = 1) },
            onViewport = { viewport = it },
        )
        val retained = events.take(2)
        val retainedCards = retained.map { compose.onNode(hasText(it.title) and hasClickAction()) }
        val preview = retained.map { redStrength(bounds(it)) }
        assertTrue("Both calendar preview badges must be painted: $preview", preview.all { it > 0.4f })
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val more = hasContentDescription("More results in Calendar")
        val expandedMore = more and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        val calendarHeading = compose.onNode(hasText(context.getString(SearchSource.CALENDAR.title)) and heading)
        val settingsHeading = compose.onNode(hasText(context.getString(SearchSource.SETTINGS.title)) and heading)
        val settingsMatch = hasText(settings.title) and hasClickAction()
        val settingsRow = compose.onNode(settingsMatch)
        grid.performScrollToNode(more)
        compose.onNode(more).performSemanticsAction(SemanticsActions.OnClick)
        grid.performScrollToNode(settingsMatch)
        val visibleHeight = with(compose.density) { settingsVisibleHeight.roundToPx() }
        compose.runOnIdle {
            val state = viewport.grid
            val layout = state.layoutInfo
            val row = layout.visibleItemsInfo.first { it.key == settings.id }
            val distanceToTop = layout.viewportEndOffset - row.offset.y - visibleHeight + 1
            state.requestScrollToItem(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset - distanceToTop)
        }
        compose.waitForIdle()
        retainedCards.forEachIndexed { index, card ->
            assertTrue("${retained[index].title} must begin outside the viewport", !card.isDisplayed())
        }
        assertTrue("The settings heading should begin outside the viewport", !settingsHeading.isDisplayed())
        assertEquals("The settings row should have deliberate viewport clipping", visibleHeight > 0, settingsRow.isDisplayed())
        val settingsAtStart = if (visibleHeight > 0) bounds(settings) else null

        compose.mainClock.autoAdvance = false
        try {
            compose.onNode(expandedMore).assertIsDisplayed().performSemanticsAction(SemanticsActions.OnLongClick)
            var revealed = false
            val previewGaps = mutableListOf<Pair<Int, Float>>()
            repeat(28) { frame ->
                compose.mainClock.advanceTimeByFrame()
                if (frame == 0 && settingsAtStart != null) {
                    assertEquals("The previously visible settings row must keep its position", settingsAtStart.bottom, bounds(settings).bottom, 1f)
                }
                val visibleCards = retainedCards.map { it.isDisplayed() }
                if (calendarHeading.isDisplayed()) {
                    val calendarTitle = calendarHeading.fetchSemanticsNode().boundsInRoot
                    val top = calendarTitle.top
                    if (settingsHeading.isDisplayed()) {
                        assertTrue("Frame $frame: Settings and Calendar headings crossed", settingsHeading.fetchSemanticsNode().boundsInRoot.bottom <= top)
                    }
                    if (settingsRow.isDisplayed()) {
                        assertTrue("Frame $frame: Calendar crossed the Settings row", bounds(settings).bottom <= top)
                    }
                    if (visibleCards.all { it }) {
                        val firstPreviewTop = retained.minOf { bounds(it).top }
                        previewGaps.add(frame to (firstPreviewTop - calendarTitle.bottom))
                    }
                }
                retained.forEachIndexed { index, card ->
                    if (visibleCards[index]) {
                        assertEquals("Frame $frame: ${card.title} was empty after the viewport returned", preview[index], redStrength(bounds(card)), 0.015f)
                    }
                }
                revealed = revealed || visibleCards.all { it }
            }
            assertTrue("The calendar preview should return after collapsing", revealed)
            assertTrue("The heading and the calendar preview should be visible together", previewGaps.isNotEmpty())
            val settledGap = previewGaps.last().second
            previewGaps.forEach { (frame, gap) ->
                assertEquals("Frame $frame: Calendar heading separated from its preview: $previewGaps", settledGap, gap, 1f)
            }
            settingsRow.assertIsDisplayed()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun anOffscreenCalendarCardAppearsWholeAtItsNewPosition() {
        val apps = List(8) { app(it + 1) }
        val arriving = event(1)
        val results = mutableStateOf(apps + arriving)
        showSearch(
            results = results,
            query = "events",
            withCalendar = true,
            viewportHeight = 260.dp,
            resultContainer = Color(0f, 0.65f, 0f),
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
        )
        val card = compose.onNode(hasText(arriving.title) and hasClickAction())
        assertTrue("The retained event should start outside the viewport", !card.isDisplayed())
        val height = with(compose.density) { SearchElementHeight.toPx() }
        val inset = with(compose.density) { 12.dp.toPx() }.toInt()

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = listOf(arriving) }
            var paintedCard = false
            repeat(28) { frame ->
                compose.mainClock.advanceTimeByFrame()
                val pixels = card.captureToImage().toPixelMap()
                val betweenAppColumns = pixels.width / 2
                val first = pixels[betweenAppColumns, inset.coerceAtMost(pixels.height - 1)]
                val last = pixels[betweenAppColumns, (pixels.height - 1 - inset).coerceAtLeast(0)]
                val topPaint = first.green - maxOf(first.red, first.blue)
                val bottomPaint = last.green - maxOf(last.red, last.blue)
                if (topPaint > 0.019f || bottomPaint > 0.019f) {
                    paintedCard = true
                    val rect = bounds(arriving)
                    assertEquals("Frame $frame, $rect", height, rect.height, 2f)
                    assertEquals("Frame $frame, $rect, top $first, bottom $last", topPaint, bottomPaint, 0.018f)
                }
            }
            assertTrue("The retained event never painted its card at the destination", paintedCard)
            card.assertIsDisplayed()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun expandingAndCollapsingCalendarInAQueryKeepsTheAppsBelowItOnEveryFrame() {
        val apps = List(4) { app(it + 1) }
        val events = List(6) { event(it * 26 + 1) }
        showSearch(
            results = mutableStateOf(apps + events),
            query = "event",
            withCalendar = true,
            viewportHeight = 720.dp,
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
        )
        val app = apps.first()
        val anchor = bounds(app)

        compose.mainClock.autoAdvance = false
        try {
            for (action in listOf("More results in Calendar", "Collapse results in Calendar")) {
                compose.onNodeWithContentDescription(action).performClick()
                repeat(26) {
                    compose.mainClock.advanceTimeByFrame()
                    val appRect = bounds(app)
                    assertTrue("The app crossed the calendar during $action", bounds(events.first()).bottom <= appRect.top)
                    assertEquals("The preceding app row jumped during $action", anchor.center.y, appRect.center.y, 1f)
                }
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun theEndCollapseButtonNamesTheCalendarInItsVisibleLabel() {
        val events = List(12) { event(it + 1) }
        showSearch(
            results = mutableStateOf(events),
            query = "events",
            withCalendar = true,
            viewportHeight = 340.dp,
        )
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val more = hasContentDescription("More results in Calendar")
        repeat(2) {
            grid.performScrollToNode(more)
            compose.onNode(more).performClick()
        }
        val footer = hasContentDescription("Collapse Calendar from the end of the section")
        grid.performScrollToNode(footer)
        compose.onNode(footer and hasText("Collapse Calendar")).assertIsDisplayed()
    }

    private fun redStrength(
        area: Rect,
        pixels: PixelMap = compose.onRoot().captureToImage().toPixelMap(),
    ): Float {
        var strength = 0f
        for (y in area.top.toInt().coerceAtLeast(0) until area.bottom.toInt().coerceAtMost(pixels.height)) {
            for (x in area.left.toInt().coerceAtLeast(0) until area.right.toInt().coerceAtMost(pixels.width)) {
                val color = pixels[x, y]
                strength = maxOf(strength, color.red - maxOf(color.green, color.blue))
            }
        }
        return strength
    }

    @Test
    fun aCalendarCardClippedByTheUpperEdgeLeavesThroughTheEdgeDuringReflow() {
        val apps = List(8) { app(it + 1) }
        val calendar = event(1).let { result ->
            result.copy(details = SearchResultDetails.Calendar(requireNotNull(result.calendar).copy(color = 0xff0000)))
        }
        val results = mutableStateOf(apps.take(4) + calendar)
        val height = mutableStateOf(520.dp)
        lateinit var viewport: SearchViewportState
        showSearch(
            results = results,
            query = "event",
            withCalendar = true,
            resultContainer = Color(0.45f, 0.45f, 0.45f),
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
            onViewport = { viewport = it },
            viewportHeightOverride = { height.value },
        )
        compose.waitForIdle()
        clipResultAtUpperEdge("agenda_${calendar.id}", viewport, height)
        val clipped = bounds(calendar)
        val fullHeight = with(compose.density) { SearchElementHeight.toPx() }
        assertTrue("The retained card should begin visibly clipped: $clipped", clipped.height in (fullHeight / 3)..(fullHeight - 2f))
        val accent = redStrength(clipped)
        assertTrue("The visible portion should be painted: $accent", accent > 0.25f)
        val node = compose.onNode(hasText(calendar.title) and hasClickAction())

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = apps + calendar }
            compose.mainClock.advanceTimeByFrame()
            assertEquals("Visible paint should survive the first reflow frame", accent, redStrength(clipped), 0.02f)
            val visibleHeights = List(28) {
                compose.mainClock.advanceTimeByFrame()
                if (node.isDisplayed()) bounds(calendar).height else 0f
            }
            assertTrue("The visible portion should shrink through multiple frames: $visibleHeights", visibleHeights.filter { it in 1f..(clipped.height - 1f) }.distinct().size >= 2)
            assertTrue("The card should leave through the upper edge without returning: $visibleHeights", visibleHeights.zipWithNext().all { (before, after) -> after <= before + 1f })
            assertEquals("The card should settle outside the viewport", 0f, visibleHeights.last())
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun aCalendarResultCanRevealWhenItsDestinationIsPartiallyVisibleAtTheUpperEdge() {
        val apps = List(8) { app(it + 1) }
        val moving = apps[4]
        val calendar = event(1).let { result ->
            result.copy(details = SearchResultDetails.Calendar(requireNotNull(result.calendar).copy(color = 0xff0000)))
        }
        val results = mutableStateOf(listOf(moving, calendar))
        val height = mutableStateOf(520.dp)
        lateinit var viewport: SearchViewportState
        showSearch(
            results = results,
            query = "event",
            withCalendar = true,
            resultContainer = Color(0.45f, 0.45f, 0.45f),
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
            onViewport = { viewport = it },
            viewportHeightOverride = { height.value },
        )
        compose.waitForIdle()
        clipResultAtUpperEdge("agenda_${calendar.id}", viewport, height)
        val destination = bounds(calendar)
        val fullHeight = with(compose.density) { SearchElementHeight.toPx() }
        assertTrue("The destination should be partially clipped: $destination", destination.height in (fullHeight / 3)..(fullHeight - 2f))

        fun greenAt(
            rect: Rect,
            fraction: Float,
        ): Float {
            val pixels = compose.onRoot().captureToImage().toPixelMap()
            return pixels[(rect.left + rect.width * fraction).toInt(), rect.center.y.toInt()].green
        }

        val bodySample = 0.86f
        val empty = greenAt(destination, -0.02f)
        val full = greenAt(destination, bodySample)
        val contrast = empty - full
        assertTrue("A plain part of the card should be distinct from the viewport background", contrast > 0.3f)

        compose.runOnUiThread { results.value = apps }
        compose.waitForIdle()
        val card = compose.onNode(hasText(calendar.title) and hasClickAction())
        assertTrue(!card.isDisplayed())
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = listOf(moving, calendar) }
            val frames = List(28) {
                compose.mainClock.advanceTimeByFrame()
                if (card.isDisplayed()) {
                    val current = bounds(calendar)
                    current.height to (empty - greenAt(current, bodySample)) / contrast
                } else {
                    0f to 0f
                }
            }
            val revealing = frames.indexOfFirst { (_, opacity) -> opacity > 0.06f }
            assertTrue("The partially clipped result should start to appear: $frames", revealing >= 0)
            assertTrue("The result should begin painting before its own bounds settle: $frames", frames[revealing].first < destination.height - 1f)
            val visibleOpacity = frames.drop(revealing).map { it.second }
            assertTrue("The visible surface should show several intermediate opacities: $frames", visibleOpacity.filter { it in 0.06f..0.94f }.distinct().size >= 2)
            assertTrue("The visible surface should brighten without flickering: $frames", visibleOpacity.zipWithNext().all { (before, after) -> after >= before - 0.025f })
            assertEquals(1f, visibleOpacity.last(), 0.02f)
            assertEquals(destination, bounds(calendar))
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun pinnedColumnsLeaveTheUpperEdgeAsOneRtlRow() {
        val apps = List(8) { app(it + 1) }
        val files = List(2) { index ->
            result(SearchSource.FILES, "File ${index + 1}").copy(
                action = ResultAction.OpenDocument(uri = "content://fixture/${index + 1}", mime = "text/plain"),
            )
        }
        val results = mutableStateOf(apps.take(4) + files)
        val height = mutableStateOf(520.dp)
        lateinit var viewport: SearchViewportState
        showSearch(
            results = results,
            query = "file",
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.FILES) },
            resultColumns = { ResultColumns(files = 2) },
            leftHanded = { true },
            layoutDirection = { LayoutDirection.Rtl },
            onViewport = { viewport = it },
            viewportHeightOverride = { height.value },
        )
        compose.waitForIdle()
        clipResultAtUpperEdge(files.first().id, viewport, height)
        val start = files.map(::bounds)
        val nodes = files.map { result -> compose.onNode(hasText(result.title) and hasClickAction()) }
        assertEquals(start.first().height, start.last().height, 1f)
        assertTrue(start.first().center.x < start.last().center.x)
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { results.value = apps + files }
            val heights = List(28) { frame ->
                compose.mainClock.advanceTimeByFrame()
                val positions = nodes.mapIndexed { index, node -> if (node.isDisplayed()) bounds(files[index]) else null }
                assertEquals("Frame $frame: both columns should cross the edge together", positions.first() != null, positions.last() != null)
                if (positions.all { it != null }) {
                    val left = requireNotNull(positions.first())
                    val right = requireNotNull(positions.last())
                    assertEquals("Frame $frame: the row should stay aligned", left.bottom, right.bottom, 1f)
                    assertEquals("Frame $frame: the row should keep its columns", start.last().center.x - start.first().center.x, right.center.x - left.center.x, 1f)
                    left.height
                } else {
                    0f
                }
            }
            assertTrue("The row should leave over multiple frames: $heights", heights.filter { it in 1f..(start.first().height - 1f) }.distinct().size >= 2)
            assertEquals(0f, heights.last())
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun clipResultAtUpperEdge(
        key: Any,
        viewport: SearchViewportState,
        height: MutableState<Dp>,
    ) {
        val density = compose.density
        compose.runOnIdle {
            val layout = viewport.grid.layoutInfo
            val card = layout.visibleItemsInfo.first { it.key == key }
            val revisedViewportEnd = card.offset.y + card.size.height * 2 / 3
            height.value += with(density) { (revisedViewportEnd - layout.viewportEndOffset).toDp() }
        }
    }

    @Test
    fun clearingAQueryContinuesTheReturningCalendarFade() {
        val calendar = event(1).let { result ->
            result.copy(details = SearchResultDetails.Calendar(requireNotNull(result.calendar).copy(color = 0xff0000)))
        }
        val app = app(1)
        val query = mutableStateOf("event")
        val results = mutableStateOf(listOf(app, calendar))
        showSearch(
            results = results,
            query = query.value,
            currentQuery = { query.value },
            withCalendar = true,
            resultContainer = Color(0.45f, 0.45f, 0.45f),
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
        )
        val area = bounds(calendar)
        val full = redStrength(area)
        assertTrue(full > 0.4f)
        val card = compose.onNode(hasText(calendar.title) and hasClickAction())

        fun searchWithoutCalendar() {
            compose.runOnUiThread {
                query.value = "other"
                results.value = listOf(app)
            }
        }

        compose.mainClock.autoAdvance = false
        try {
            searchWithoutCalendar()
            val uninterrupted = List(12) {
                compose.mainClock.advanceTimeByFrame()
                redStrength(area)
            }
            val lastFrameBeforeReturn = uninterrupted.indexOfFirst { it in 0.2f..0.35f }
            assertTrue("The old calendar should fade through intermediate opacity: $uninterrupted", lastFrameBeforeReturn in 0..uninterrupted.lastIndex - 1)

            compose.runOnUiThread {
                query.value = "event"
                results.value = listOf(app, calendar)
            }
            compose.mainClock.advanceTimeBy(400)
            assertEquals(full, redStrength(area), 0.02f)
            searchWithoutCalendar()
            repeat(lastFrameBeforeReturn + 1) { compose.mainClock.advanceTimeByFrame() }
            val leaving = redStrength(area)
            assertEquals(uninterrupted[lastFrameBeforeReturn], leaving, 0.02f)
            compose.runOnUiThread {
                query.value = ""
                results.value = listOf(app, calendar)
            }
            val returning = List(12) {
                compose.mainClock.advanceTimeByFrame()
                card.isDisplayed() to redStrength(area)
            }
            val firstAccepted = returning.indexOfFirst { (displayed, _) -> displayed }
            assertTrue("The same event should return before the exit completes: $returning", firstAccepted >= 0)
            val resumed = returning.drop(firstAccepted).map { it.second }
            val nextExitFrame = uninterrupted[lastFrameBeforeReturn + 1]
            assertTrue("The return should start from the painted opacity: $uninterrupted -> $returning", resumed.first() in ((nextExitFrame - 0.02f).coerceAtLeast(0.06f))..(leaving + 0.02f))
            assertTrue("The accepted card should brighten without flickering: $returning", resumed.zipWithNext().all { (before, after) -> after >= before - 0.02f })
            assertTrue("The returning card should not pop in: $returning", resumed.count { it in 0.08f..(full - 0.08f) } >= 2)
            compose.mainClock.advanceTimeBy(400)
            assertEquals("The returned event should finish the fade", full, redStrength(bounds(calendar)), 0.02f)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun clearingAQueryFadesInANewCalendarResult() {
        val app = app(1)
        val replacement = event(2).let { result ->
            result.copy(details = SearchResultDetails.Calendar(requireNotNull(result.calendar).copy(color = 0xff0000)))
        }
        val query = mutableStateOf("event")
        val initial = listOf(app, event(1))
        val results = mutableStateOf(initial)
        showSearch(
            results = results,
            query = query.value,
            currentQuery = { query.value },
            withCalendar = true,
            resultContainer = Color(0.45f, 0.45f, 0.45f),
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
        )
        val card = compose.onNode(hasText(replacement.title) and hasClickAction())
        card.assertDoesNotExist()
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread {
                query.value = ""
                results.value = initial + replacement
            }
            val accent = List(24) {
                compose.mainClock.advanceTimeByFrame()
                if (card.isDisplayed()) redStrength(bounds(replacement)) else 0f
            }
            val full = accent.last()
            assertTrue("The new calendar result should settle fully painted: $accent", full > 0.4f)
            assertTrue("The new calendar result should not pop in: $accent", accent.filter { it in 0.08f..(full - 0.08f) }.distinct().size >= 2)
            assertTrue("The new calendar result should not dim as it enters: $accent", accent.zipWithNext().all { (before, after) -> after >= before - 0.02f })
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun asynchronousCalendarQueryResultsReuseOccupiedRowsWhenTypingAndClearing() {
        val app = app(1)
        val initial = listOf(event(1), event(2))
        val filtered = listOf(event(2), event(3))
        val input = mutableStateOf("")
        val calendarPending = mutableStateOf(false)
        val results = mutableStateOf(listOf(app) + initial)
        val opened = mutableListOf<SearchResult>()
        showSearch(
            results = results,
            query = input.value,
            currentQuery = { input.value },
            pendingSources = { if (calendarPending.value) setOf(SearchSource.CALENDAR) else emptySet() },
            retainPending = true,
            withCalendar = true,
            resultContainer = Color(0.45f, 0.45f, 0.45f),
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
            onExecute = { opened.add(it) },
        )
        val slots = initial.map(::bounds)

        fun surfaceColors(): List<Color> {
            val pixels = compose.onRoot().captureToImage().toPixelMap()
            return slots.map { slot -> pixels[(slot.right - 20).toInt(), slot.center.y.toInt()] }
        }
        val baseline = surfaceColors()

        fun switchQuery(
            query: String,
            previous: List<SearchResult>,
            next: List<SearchResult>,
        ) {
            val phase = if (query.isBlank()) "Clearing" else "Typing"
            compose.runOnUiThread {
                input.value = query
                calendarPending.value = true
            }
            repeat(3) { compose.mainClock.advanceTimeByFrame() }
            assertEquals("$phase must keep the previous rows while Calendar is pending", slots, previous.map(::bounds))
            compose.runOnUiThread {
                calendarPending.value = false
                results.value = listOf(app) + next
            }
            repeat(12) {
                compose.mainClock.advanceTimeByFrame()
                assertEquals("$phase frame $it must keep both row positions", slots, next.map(::bounds))
                assertEquals("$phase frame $it must keep both row surfaces painted", baseline, surfaceColors())
            }
        }
        compose.mainClock.autoAdvance = false
        try {
            switchQuery("event", initial, filtered)
            switchQuery("", filtered, initial)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onRoot().performTouchInput { click(slots.first().center) }
        compose.runOnIdle { assertEquals(listOf(initial.first()), opened) }
    }

    @Test
    fun clearingAQueryWaitsForCalendarBeforePaintingTheAppsHeading() {
        val apps = List(12) { app(it + 1) }
        val events = List(4) { index ->
            val result = event(index + 1)
            result.copy(details = SearchResultDetails.Calendar(requireNotNull(result.calendar).copy(color = 0xff0000)))
        }
        val query = mutableStateOf("event")
        val results = mutableStateOf(events)
        showSearch(
            results = results,
            query = query.value,
            currentQuery = { query.value },
            withCalendar = true,
            upcomingCount = 2,
            viewportHeight = 640.dp,
            resultContainer = Color(0.45f, 0.45f, 0.45f),
            primaryColor = Color(0f, 0.65f, 0f),
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
        )
        val retained = events.take(2)
        val exiting = events.drop(2).map(::bounds)
        val more = compose.onNodeWithContentDescription("More results in Apps")
        more.assertDoesNotExist()

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread {
                query.value = ""
                results.value = apps + events
            }
            var checkedOcclusion = false
            var paintedApps = false
            repeat(28) { frame ->
                compose.mainClock.advanceTimeByFrame()
                val retainedRows = retained.map(::bounds)
                retainedRows.forEach { assertTrue("Frame $frame: retained calendar art disappeared", redStrength(it) > 0.4f) }
                if (more.isDisplayed()) {
                    val control = more.fetchSemanticsNode().boundsInRoot
                    val pixels = compose.onRoot().captureToImage().toPixelMap()
                    val green = (control.top.toInt() until control.bottom.toInt()).any { y ->
                        (control.left.toInt() until control.right.toInt()).any { x ->
                            val pixel = pixels[x, y]
                            pixel.green > maxOf(pixel.red, pixel.blue) + 0.12f
                        }
                    }
                    val retainedBlocks = retainedRows.any { it.intersect(control).height > 0 }
                    val exitingBlocks = exiting.any { row ->
                        val crossing = row.intersect(control)
                        crossing.height > 0 && redStrength(Rect(row.left, crossing.top, row.right, crossing.bottom)) > 0.12f
                    }
                    if (retainedBlocks || exitingBlocks) {
                        assertTrue("Frame $frame: Apps painted over the calendar", !green)
                        checkedOcclusion = true
                    }
                    paintedApps = paintedApps || green
                }
            }
            assertTrue("The scenario should exercise a temporarily covered heading slot", checkedOcclusion)
            assertTrue("The Apps action should paint when its slot is clear", paintedApps)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun aRetainedHeadingDoesNotCrossDepartingRowsDuringRapidQueryEdits() {
        val apps = List(12) { app(it + 1) }
        val events = List(6) { index ->
            val result = event(index + 1)
            result.copy(details = SearchResultDetails.Calendar(requireNotNull(result.calendar).copy(color = 0xff0000)))
        }
        val query = mutableStateOf("mee")
        val results = mutableStateOf(events)
        val imeSettled = AtomicBoolean(false)
        showSearch(
            results = results,
            query = query.value,
            currentQuery = { query.value },
            withCalendar = true,
            upcomingCount = 2,
            active = true,
            resultContainer = Color(0.45f, 0.45f, 0.45f),
            primaryColor = Color(0f, 0.65f, 0f),
            sourceOrder = { listOf(SearchSource.APPS, SearchSource.CALENDAR) },
            onImeSettled = imeSettled::set,
            onEvent = { if (it is SearchEvent.QueryChanged) query.value = it.query },
        )
        compose.waitUntil(5_000) { imeSettled.get() }
        val field = compose.onNode(hasSetTextAction())
        val more = compose.onNodeWithContentDescription("More results in Calendar")
        val initialHeading = more.fetchSemanticsNode().boundsInRoot
        val exitingRows = events.subList(2, 4).map(::bounds)
        val retained = events.take(2)
        var checked = false

        fun checkVisibleFrame(frame: Int) {
            val pixels = compose.onRoot().captureToImage().toPixelMap()
            val greenByRow = (0 until pixels.height).map { y ->
                (initialHeading.left.toInt() until initialHeading.right.toInt()).any { x ->
                    val pixel = pixels[x, y]
                    pixel.green > maxOf(pixel.red, pixel.blue) + 0.12f
                }
            }
            checked = checked || greenByRow.any { it }
            for (row in exitingRows) {
                for (y in row.top.toInt() until row.bottom.toInt()) {
                    if (!greenByRow[y]) continue
                    val calendarPaint = (row.left.toInt() until (row.left + row.width / 3).toInt()).any { x ->
                        val pixel = pixels[x, y]
                        pixel.red > maxOf(pixel.green, pixel.blue) + 0.045f
                    }
                    assertTrue("Frame $frame: retained Calendar heading crossed a still-painted outgoing card at y=$y", !calendarPaint)
                }
            }
        }

        compose.mainClock.autoAdvance = false
        try {
            for ((frame, text) in listOf("me", "m", "").withIndex()) {
                field.performTextReplacement(text)
                compose.mainClock.advanceTimeByFrame()
                checkVisibleFrame(frame)
            }
            repeat(9) { frame ->
                compose.mainClock.advanceTimeByFrame()
                checkVisibleFrame(frame + 3)
            }
            compose.runOnUiThread { results.value = apps + events }
            repeat(28) { frame ->
                compose.mainClock.advanceTimeByFrame()
                checkVisibleFrame(frame + 12)
                retained.forEach { event ->
                    val area = bounds(event)
                    if (area.height > with(compose.density) { SearchElementHeight.toPx() } * 0.8f) {
                        assertTrue("Frame $frame: retained calendar paint disappeared", redStrength(area) > 0.4f)
                    }
                }
            }
            assertTrue("The retained heading should be visible during the exercise", checked)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun clearingTheQueryFadesOutTheOldResultWhileShowingHome() {
        val outgoing = event(1).let { it.copy(details = SearchResultDetails.Calendar(event = requireNotNull(it.calendar).copy(color = 0xff0000))) }
        val query = mutableStateOf("apps")
        val results = mutableStateOf(listOf(app(1), outgoing))
        showSearch(
            results = results,
            query = query.value,
            withCalendar = true,
            currentQuery = { query.value },
            onEvent = { event ->
                if (event is SearchEvent.QueryChanged) {
                    query.value = event.query
                    results.value = listOf(app(1), app(2))
                }
            },
        )
        val previous = bounds(outgoing)
        val clearLabel = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.clear_query)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription(clearLabel).performClick()
        compose.mainClock.advanceTimeBy(48)
        compose.onNode(hasText(app(2).title) and hasClickAction()).assertIsDisplayed()
        assertTrue("Old result should still be fading out", compose.onRoot().captureToImage().hasRedAccent(previous))
        compose.mainClock.advanceTimeBy(160)
        assertTrue("Old result should be gone", !compose.onRoot().captureToImage().hasRedAccent(previous))
    }

    private fun showsRedAccent(result: SearchResult): Boolean = compose
        .onNode(hasText(result.title) and hasClickAction())
        .captureToImage()
        .hasRedAccent()

    private fun ImageBitmap.hasRedAccent(area: Rect = Rect(0f, 0f, width.toFloat(), height.toFloat())): Boolean {
        val pixels = toPixelMap()
        return (area.top.toInt().coerceAtLeast(0) until area.bottom.toInt().coerceAtMost(height)).any { y ->
            (area.left.toInt().coerceAtLeast(0) until area.right.toInt().coerceAtMost(width)).any { x ->
                val color = pixels[x, y]
                color.red > color.green + 0.25f && color.red > color.blue + 0.25f
            }
        }
    }

    @Test
    fun theAgendaKeepsEventIdentityWhenAnEventAndAnAppRowAreRemoved() {
        val apps = List(8) { app(it + 1) }
        val events = List(4) { event(it + 1) }
        val results = mutableStateOf(apps + events)
        showSearch(results, query = "", withCalendar = true)
        val surviving = events.first()
        val leaving = events[1]
        val start = bounds(surviving).center.y
        val removedRowHeight = bounds(apps.first()).center.y - bounds(apps[4]).center.y

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread {
                results.value = apps.take(4) + events.filterNot { it.id == leaving.id }
            }
            val positions = listOf(start) + List(32) {
                compose.mainClock.advanceTimeByFrame()
                compose.onNode(hasText(leaving.title) and hasClickAction()).assertDoesNotExist()
                bounds(surviving).center.y
            }
            val target = start + removedRowHeight
            assertEquals(target, positions.last(), 1f)
            assertTrue("The surviving event reversed direction: $positions", positions.zipWithNext().all { (before, after) -> after >= before })
            assertTrue(
                "The surviving event must move through intermediate positions: $positions",
                positions.filter { it > start && it < target }.distinct().size > 1,
            )
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun fullAndPartialRowsKeepRankAtTheChosenEdgeAndKeyboardOrderStable() {
        val apps = (1..6).map(::app)
        val leftHanded = mutableStateOf(true)
        val direction = mutableStateOf(LayoutDirection.Ltr)
        val actions = mutableListOf<String>()
        showSearch(
            results = mutableStateOf(apps),
            active = true,
            leftHanded = { leftHanded.value },
            layoutDirection = { direction.value },
            onExecute = { actions += it.id },
        )
        for (layoutDirection in LayoutDirection.entries) {
            for (left in listOf(true, false)) {
                compose.runOnIdle {
                    direction.value = layoutDirection
                    leftHanded.value = left
                }
                val centers = apps.map { bounds(it).center }
                val firstRow = centers.take(4).map { it.x }
                assertEquals(if (left) firstRow.sorted() else firstRow.sortedDescending(), firstRow)
                assertEquals(centers[0].x, centers[4].x, 1f)
                assertEquals(centers[1].x, centers[5].x, 1f)
                assertTrue(centers[4].y < centers[0].y)
            }
        }
        compose.onNode(hasSetTextAction()).performClick().performKeyInput {
            repeat(4) { pressKey(Key.DirectionUp) }
            pressKey(Key.Enter)
        }
        compose.runOnIdle { assertEquals(listOf(apps[4].id), actions) }
    }

    @Test
    fun cardsKeepThePartialRowAtTheChosenPhysicalEdgeInBothDirections() {
        val files = List(3) { index ->
            result(SearchSource.FILES, "File ${index + 1}").copy(
                action = ResultAction.OpenDocument(uri = "content://fixture/${index + 1}", mime = "text/plain"),
            )
        }
        val leftHanded = mutableStateOf(true)
        val direction = mutableStateOf(LayoutDirection.Ltr)
        showSearch(
            results = mutableStateOf(files),
            query = "file",
            resultColumns = { ResultColumns(files = 2) },
            leftHanded = { leftHanded.value },
            layoutDirection = { direction.value },
        )
        for (layoutDirection in LayoutDirection.entries) {
            for (left in listOf(true, false)) {
                compose.runOnIdle {
                    direction.value = layoutDirection
                    leftHanded.value = left
                }
                val (first, second, third) = files.map { bounds(it).center }
                assertEquals(left, first.x < second.x)
                assertEquals(first.x, third.x, 1f)
                assertEquals(first.y, second.y, 1f)
                assertTrue(third.y < first.y)
            }
        }
    }

    @Test
    fun longPressWithoutBrowsersReportsTheMissingBrowser() {
        val web = result(SearchSource.WEB, "Google").copy(action = ResultAction.OpenUrl("https://www.google.com/search?q=fixture"))
        val messages = mutableListOf<SearchMessage>()
        showSearch(
            results = mutableStateOf(listOf(web)),
            showMessage = { messages += it },
            onChoice = { error("Unexpected selection: $it") },
        )
        compose.onNode(hasText(web.title) and hasClickAction()).performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(listOf(SearchMessage.NO_BROWSER), messages) }
    }

    @Test
    fun theWebTileOpensItsBrowserMenuAndHandsOffTheSameUrl() {
        val url = "https://example.com/?q=fixture"
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val browser = SearchBrowser(ComponentName(context, SearchActivity::class.java), "Fixture browser")
        val web = result(SearchSource.WEB, "Web fixture").copy(action = ResultAction.OpenUrl(url))
        val actions = mutableListOf<ResultChoice>()
        showSearch(
            results = mutableStateOf(listOf(web)),
            onChoice = { actions += it.choice },
            resolveBrowsers = {
                assertEquals(url, it)
                listOf(browser)
            },
            showMessage = { error("Unexpected message: $it") },
        )
        val tile = compose.onNode(hasText(web.title) and hasClickAction())
        tile.performTouchInput { longClick() }
        compose.onNodeWithText(browser.label).assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(listOf(ResultChoice.Browser(packageName = browser.component.packageName)), actions)
        }
        tile.performClick()
        compose.runOnIdle { assertEquals(ResultChoice.Default, actions.last()) }
    }

    @Test
    fun aCalendarHeaderCanRequestAccessWhenThereAreNoResults() {
        var requests = 0
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        showSearch(
            results = mutableStateOf(emptyList()),
            query = "calendar:",
            currentSource = { SearchSource.CALENDAR },
            onRequestCalendar = { requests++ },
        )
        compose
            .onNode(hasText(context.getString(R.string.settings_calendar)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertIsDisplayed()
        val action = context.getString(
            R.string.search_access_source_action,
            context.getString(R.string.search_access_configure),
            context.getString(R.string.settings_calendar),
        )
        compose.onNodeWithContentDescription(action).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, requests) }
    }

    @OptIn(ExperimentalLayoutApi::class)
    private fun showSearch(
        results: State<List<SearchResult>>,
        query: String = "apps",
        withCalendar: Boolean = false,
        extraSources: Set<SearchSource> = emptySet(),
        retainPending: Boolean = false,
        current: () -> Boolean = { true },
        currentQuery: () -> String = { query },
        displayedQuery: () -> String = currentQuery,
        currentSource: () -> SearchSource? = { null },
        pendingSources: () -> Set<SearchSource> = { emptySet() },
        resultContainer: Color = lightColorScheme().surfaceContainerLow,
        primaryColor: Color = lightColorScheme().primary,
        backgroundColor: Color = lightColorScheme().background,
        onEvent: (SearchEvent) -> Unit = {},
        message: () -> SearchMessage? = { null },
        messageSequence: () -> Long = { 0L },
        onMessageDismissed: (Long) -> Unit = {},
        visible: () -> Boolean = { true },
        onExecute: (SearchResult) -> Unit = {},
        onChoice: (SearchResultSelection) -> Unit = {},
        resolveBrowsers: (String) -> List<SearchBrowser> = { emptyList() },
        showMessage: (SearchMessage) -> Unit = {},
        onAppInfo: (ComponentName) -> Unit = {},
        onRequestCalendar: () -> Unit = {},
        columnActions: ColumnSuggestionActions? = null,
        settingsHidden: Boolean = false,
        onOpenSettings: () -> Unit = {},
        viewportHeight: Dp = Dp.Unspecified,
        sourceOrder: () -> List<SearchSource> = { SearchSource.entries.toList() },
        upcomingCount: Int = 5,
        resultColumns: () -> ResultColumns = { ResultColumns() },
        active: Boolean = false,
        onViewport: ((SearchViewportState) -> Unit)? = null,
        onImeSettled: ((Boolean) -> Unit)? = null,
        leftHanded: () -> Boolean = { false },
        layoutDirection: () -> LayoutDirection = { LayoutDirection.Ltr },
        viewportHeightOverride: () -> Dp = { viewportHeight },
        installedApps: List<AppEntry> = emptyList(),
        webRows: Int = SearchPreferences().webRows,
        editorInput: MutableStateFlow<SearchInput>? = null,
    ) {
        compose.setContent {
            if (!visible()) return@setContent
            val queryEvents = remember { Channel<SearchEvent.QueryChanged>(Channel.UNLIMITED) }
            val handleEvent by rememberUpdatedState(onEvent)
            LaunchedEffect(queryEvents) {
                for (event in queryEvents) handleEvent(event)
            }
            if (onImeSettled != null) {
                val density = LocalDensity.current
                val ime = WindowInsets.ime.getBottom(density)
                val target = WindowInsets.imeAnimationTarget.getBottom(density)
                SideEffect { onImeSettled(ime > 0 && ime == target) }
            }
            val preferences = SearchPreferences(
                order = sourceOrder(),
                hideSettingsButton = settingsHidden,
                leftHanded = leftHanded(),
                upcomingCount = upcomingCount,
                resultColumns = resultColumns(),
                webRows = webRows,
                folders = listOf("content://test/folder"),
                enabled = buildSet {
                    addAll(setOf(SearchSource.APPS, SearchSource.SETTINGS, SearchSource.WEB, SearchSource.CONTACTS, SearchSource.FILES, SearchSource.ACTIONS))
                    if (withCalendar || currentSource() == SearchSource.CALENDAR) add(SearchSource.CALENDAR)
                    addAll(extraSources)
                    if (settingsHidden) remove(SearchSource.SETTINGS)
                },
            )
            val previousUpdate = remember { arrayOfNulls<SearchUpdate>(1) }
            val searchInput = SearchInput(text = currentQuery())
            val session = SearchSession(searchInput, preferences.searchConfiguration())
            val supplied = SearchState(
                query = displayedQuery(),
                sourceFilter = currentSource(),
                providers = results.value.groupBy { it.source }.let { sections ->
                    val pending = pendingSources()
                    (sections.keys + pending).associateWith { source ->
                        SearchProviderSnapshot(
                            phase = if (source in pending) SearchProviderPhase.Pending else SearchProviderPhase.Ready,
                            displayed = sections[source],
                            origin = SearchResultOrigin(displayedQuery(), currentSource()).takeIf { source in sections },
                        )
                    }
                },
            )
            val update = SearchUpdate(session, supplied)
            val shown = previousUpdate[0]?.takeIf { retainPending }?.let(update::keepPendingSectionsFrom) ?: update
            SideEffect { previousUpdate[0] = shown }
            var expansion by remember { mutableStateOf<SearchExpansion?>(null) }
            val state = SearchUiState(
                input = searchInput,
                message = message(),
                messageSequence = messageSequence(),
                results = shown.state,
                preferences = preferences,
                device = DeviceData(
                    apps = installedApps,
                    permissions = DevicePermissions(calendar = withCalendar, contacts = true, readableFolders = setOf("content://test/folder")),
                    status = SourceStatus(appsLoading = false),
                ),
                resultsCurrent = current(),
                displayReady = true,
            ).let { it.copy(expansion = expansion?.withCurrentResults(it), calculation = it.calculation.prepare(it)).prepareSections() }
            val screenState = rememberSearchScreenState(
                initialSelection = androidx.compose.ui.text
                    .TextRange(query.length),
                query = currentQuery(),
                source = state.sourceFilter,
            )
            SideEffect { onViewport?.invoke(screenState.viewport) }
            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection()) {
                MaterialTheme(colorScheme = lightColorScheme(surfaceContainerLow = resultContainer, primary = primaryColor, background = backgroundColor)) {
                    val viewportHeight = viewportHeightOverride()
                    Box(modifier = if (viewportHeight != Dp.Unspecified) Modifier.height(viewportHeight) else Modifier) {
                        fun applyQueryEdit(edit: SearchTextEdit): SearchTextEdit {
                            val previous = editorInput?.value ?: state.input
                            if (edit.text != previous.text) {
                                if (editorInput != null) editorInput.value = previous.changeQuery(edit.text)
                                queryEvents.trySend(SearchEvent.QueryChanged(edit.text))
                            }
                            return edit
                        }

                        SearchScreen(
                            uiState = state,
                            onMessageDismissed = onMessageDismissed,
                            editorInput = editorInput,
                            inputActions = SearchInputActions(
                                editQuery = { applyQueryEdit(state.calculation.edit(it)) },
                                editCalculationQuery = { applyQueryEdit(normalizeCalculation(it)) },
                                toggleNumericKeyboard = {},
                                addDraft = { null },
                                focusDraft = {},
                                editDraft = { _, text -> SearchTextEdit(text) },
                                removeDraft = {},
                                copyDraft = { _, _, _ -> },
                            ),
                            onExpandSection = { source -> state.expandSection(source)?.let { expansion = it } },
                            onCollapseSection = { source ->
                                val next = state.collapseSection(source)
                                if (next != null) expansion = next
                                next != null
                            },
                            screenState = screenState,
                            columnActions = columnActions,
                            active = active,
                            resultActions = SearchResultActions(
                                execute = { selection ->
                                    onChoice(selection)
                                    onExecute(selection.result)
                                },
                                convert = { _, _ -> null },
                                resolveBrowsers = resolveBrowsers,
                                showMessage = showMessage,
                                appInfo = onAppInfo,
                                shortcut = { _, _ -> },
                                aliases = {},
                            ),
                            onSubmitResult = onExecute,
                            onOpenSettings = onOpenSettings,
                            onConfigureAccess = { if (it == SearchSource.CALENDAR) onRequestCalendar() },
                        )
                    }
                }
            }
        }
    }

    private fun bounds(result: SearchResult): Rect = bounds(hasText(result.title) and hasClickAction())

    private fun bounds(matcher: SemanticsMatcher): Rect = compose
        .onNode(matcher)
        .fetchSemanticsNode()
        .boundsInRoot

    private fun result(
        source: SearchSource,
        title: String,
    ) = SearchResult(
        id = "${source.name}:$title",
        title = title,
        subtitle = "",
        source = source,
        score = 1,
        action = ResultAction.Copy(title),
    )

    private fun event(number: Int) = result(SearchSource.CALENDAR, "Event $number").copy(
        details = SearchResultDetails.Calendar(
            event = CalendarResultDetails(
                start = number * 3_600_000L,
                end = number * 3_600_000L + 900_000L,
                allDay = false,
                calendarName = "Fixture",
                account = "",
                color = 0,
                location = "",
            ),
        ),
    )

    private fun app(number: Int) = SearchResult(
        id = "app:$number",
        title = "App $number",
        subtitle = "",
        source = SearchSource.APPS,
        score = 1,
        action = ResultAction.LaunchApp(ComponentName("com.example.searchfixture", "App$number")),
    )
}
