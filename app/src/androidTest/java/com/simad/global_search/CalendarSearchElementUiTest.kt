package com.simad.global_search

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.LocaleList
import android.provider.CalendarContract
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.CalendarColorSource
import com.simad.global_search.core.settings.CalendarDisplay
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.calendar.CalendarResultDetails
import com.simad.global_search.feature.search.execution.SearchResultExecutor
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import com.simad.global_search.feature.search.presentation.CalendarIndicator
import com.simad.global_search.feature.search.presentation.CalendarTimeline
import com.simad.global_search.feature.search.presentation.EventAccent
import com.simad.global_search.feature.search.presentation.SearchUiState
import com.simad.global_search.feature.search.presentation.presentResult
import com.simad.global_search.feature.search.ui.elements.CalendarSearchElement
import com.simad.global_search.feature.search.ui.elements.SearchGridContent
import com.simad.global_search.feature.search.ui.elements.SearchResultActions
import com.simad.global_search.feature.search.ui.layout.SearchElementShape
import com.simad.global_search.feature.search.ui.layout.SearchGridItem
import com.simad.global_search.feature.settings.presentation.CalendarDisplayFlag
import com.simad.global_search.feature.settings.presentation.SettingsChanges
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalTestApi::class)
class CalendarSearchElementUiTest {
    @get:Rule val compose = createComposeRule()

    @Composable
    private fun CalendarResultFixture(
        event: SearchResult,
        shape: SearchElementShape,
        indicator: CalendarIndicator?,
        preferences: SearchPreferences,
        onClick: (SearchResult) -> Unit = {},
    ) {
        val state = SearchUiState(preferences = preferences)
        SearchGridContent(
            entry = SearchGridItem.CalendarEvent(
                item = state.presentResult(event, indicator),
                shape = shape,
                order = 0,
                firstInSection = true,
                separateDay = false,
            ),
            selected = false,
            actions = SearchResultActions(
                execute = { onClick(it.result) },
                convert = { _, _ -> null },
                browsers = { emptyList() },
                appInfo = {},
                shortcut = { _, _ -> },
                aliases = {},
            ),
            onQueryReplacement = {},
            draftContent = { _, _ -> },
        )
    }

    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun longTitlesAndLargeFontsKeepTheDateAndProgressAlignedInA72DpCard() {
        val title = "Release planning with all teams and several updates before the launch"
        val time = "09:00–10:00"
        val status = "In progress"
        val fontScale = mutableStateOf(1f)
        val ongoing = context.getString(R.string.calendar_ongoing)
        var opens = 0
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale.value)) {
                MaterialTheme {
                    Column(modifier = Modifier.width(312.dp)) {
                        CalendarSearchElement(
                            title = title,
                            date = LocalDate.of(2026, 11, 27),
                            timeLabel = time,
                            shape = SearchElementShape.Single,
                            modifier = Modifier.testTag("calendar-card"),
                            statusLabel = status,
                            eventAccent = EventAccent.ONGOING,
                            progress = 0.5f,
                            selected = true,
                            onClick = { opens++ },
                        )
                    }
                }
            }
        }
        val card = compose.onNodeWithTag("calendar-card")
        val inset = with(compose.density) { 12.dp.toPx() }
        val cardHeight = with(compose.density) { 72.dp.toPx() }
        val square = with(compose.density) { 48.dp.toPx() }
        for (scale in listOf(1f, 1.5f, 2f)) {
            compose.runOnIdle { fontScale.value = scale }
            val bounds = card.assertIsSelected().fetchSemanticsNode().boundsInRoot
            val badge = checkNotNull(compose.onNodeWithText("27", useUnmergedTree = true).fetchSemanticsNode().parent).boundsInRoot
            val titleBounds = textBounds(title)
            val monthBounds = textBounds("Nov")
            val timeBounds = textBounds(time)
            val statusBounds = textBounds(status)
            val ring = compose
                .onNodeWithContentDescription(ongoing, useUnmergedTree = true)
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInRoot
            assertEquals("Font scale $scale", cardHeight, bounds.height, 1f)
            assertEquals(square, badge.width, 1f)
            assertEquals(square, badge.height, 1f)
            assertEquals(inset, badge.left - bounds.left, 1f)
            assertEquals(inset, badge.top - bounds.top, 1f)
            assertEquals(inset, titleBounds.left - badge.right, 1f)
            assertEquals(badge.top, titleBounds.top, 1f)
            assertTrue(monthBounds.height > 0f && monthBounds.bottom <= badge.bottom)
            assertTrue(titleBounds.bottom <= timeBounds.top)
            assertEquals(badge.bottom, ring.bottom, 1f)
            assertEquals(inset, bounds.right - ring.right, 1f)
            assertEquals(ring.right, titleBounds.right, 1f)
            assertEquals(ring.center.y, timeBounds.center.y, 1f)
            assertEquals(ring.center.y, statusBounds.center.y, 1f)
        }
        card.performClick()
        compose.runOnIdle { assertEquals(1, opens) }
    }

    @Test
    fun eventLabelsAndColorsFollowTheSuppliedCalendarPreferences() {
        val allDay = context.getString(R.string.all_day)
        val soon = context.getString(R.string.calendar_countdown_hours_minutes, 2, 5)
        val finished = context.getString(R.string.calendar_finished_hours, 2)
        val colors = lightColorScheme()
        val now = Instant.parse("2026-11-27T12:00:00Z").toEpochMilli()
        val preferences = mutableStateOf(SearchPreferences())
        val events = listOf(
            event(title = "On call", allDay = true),
            event(title = "Daily sync", start = now + Duration.ofMinutes(125).toMillis()),
            event(title = "Design review", start = now - Duration.ofHours(3).toMillis()),
        )
        compose.setContent {
            val display = preferences.value.calendarDisplay
            val indicators = CalendarTimeline(events, now, showAgenda = true, display = display).indicators(events)
            MaterialTheme(colorScheme = colors) {
                Column {
                    events.forEachIndexed { index, result ->
                        CalendarResultFixture(
                            event = result,
                            shape = when (index) {
                                0 -> SearchElementShape.TopEdge
                                events.lastIndex -> SearchElementShape.BottomEdge
                                else -> SearchElementShape.Middle
                            },
                            indicator = indicators[result.id],
                            preferences = preferences.value,
                        )
                    }
                }
            }
        }
        compose.onNodeWithText(allDay).assertIsDisplayed()
        compose.onNodeWithText(soon).assertDoesNotExist()
        compose.onNodeWithText(finished).assertDoesNotExist()
        compose.runOnIdle {
            preferences.value = SettingsChanges.apply(preferences.value, SettingsEvent.CalendarCountdownHours(3))
            preferences.value = SettingsChanges.apply(preferences.value, SettingsEvent.CalendarPastHours(2))
        }
        compose.onNodeWithText(soon).assertIsDisplayed()
        compose.onNodeWithText(finished).assertIsDisplayed()
        val colorBefore = backgroundOf("On call")
        compose.runOnIdle {
            preferences.value = SettingsChanges.apply(preferences.value, SettingsEvent.CalendarFlag(CalendarDisplayFlag.Name, true))
            preferences.value = SettingsChanges.apply(preferences.value, SettingsEvent.CalendarColors(CalendarColorSource.APP_THEME))
        }
        compose.onNodeWithText("$allDay · Work").assertIsDisplayed()
        val colorAfter = backgroundOf("On call")
        assertEquals(colors.surfaceContainerLow.toArgb(), colorAfter)
        assertNotEquals(colorBefore, colorAfter)
    }

    @Test
    fun tappingAnEventOpensItsCalendarEntryAndTimeRange() {
        val action = ResultAction.OpenCalendarEvent(id = 41L, start = 0L, end = 3_600_000L)
        val event = event(title = "Design review").copy(action = action)
        val eventUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, action.id)
        val instrument = InstrumentationRegistry.getInstrumentation()
        instrument.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.READ_CALENDAR)
        var opened: Intent? = null
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.data?.authority != CalendarContract.AUTHORITY) return null
                opened = intent
                return Instrumentation.ActivityResult(Activity.RESULT_OK, null)
            }
        }
        compose.setContent {
            val executor = SearchResultExecutor(context = LocalContext.current)
            MaterialTheme {
                CalendarResultFixture(
                    event = event,
                    shape = SearchElementShape.Single,
                    indicator = null,
                    preferences = SearchPreferences(calendarDisplay = CalendarDisplay(colorSource = CalendarColorSource.APP_THEME)),
                    onClick = { executor.execute(it) },
                )
            }
        }
        instrument.addMonitor(monitor)
        try {
            compose.onNode(hasText(event.title) and hasClickAction()).performClick()
            compose.runOnIdle {
                val intent = checkNotNull(opened)
                assertEquals(Intent.ACTION_VIEW, intent.action)
                assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
                assertEquals(eventUri, intent.data)
                assertEquals(action.start, intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1))
                assertEquals(action.end, intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1))
            }
        } finally {
            instrument.removeMonitor(monitor)
        }
    }

    @Test
    fun formatsTheProvidedDateInTheActiveLocale() {
        val locale = mutableStateOf(Locale.ENGLISH)
        compose.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply { setLocales(LocaleList(locale.value)) }
            CompositionLocalProvider(LocalConfiguration provides configuration) {
                MaterialTheme {
                    CalendarSearchElement(
                        title = "Calendar fixture",
                        date = LocalDate.of(2026, 1, 1),
                        timeLabel = "23:55",
                        shape = SearchElementShape.Single,
                        onClick = {},
                    )
                }
            }
        }
        compose.onNodeWithText("1", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Jan", useUnmergedTree = true).assertIsDisplayed()
        compose.runOnIdle { locale.value = Locale.forLanguageTag("ru") }
        compose.onNodeWithText("1", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("янв", useUnmergedTree = true).assertIsDisplayed()
    }

    private fun textBounds(text: String): Rect = compose
        .onNodeWithText(text, useUnmergedTree = true)
        .assertIsDisplayed()
        .fetchSemanticsNode()
        .boundsInRoot

    private fun backgroundOf(title: String): Int {
        val image = compose.onNode(hasText(title) and hasClickAction()).captureToImage().toPixelMap()
        return image[image.width * 3 / 4, image.height / 2].toArgb()
    }

    private fun event(
        title: String,
        allDay: Boolean = false,
        start: Long = 0L,
    ) = SearchResult(
        id = title,
        title = title,
        subtitle = "",
        source = SearchSource.CALENDAR,
        score = 1,
        action = ResultAction.Copy(title),
        details = SearchResultDetails.Calendar(
            event = CalendarResultDetails(
                start = start,
                end = start + Duration.ofHours(1).toMillis(),
                allDay = allDay,
                calendarName = "Work",
                account = "",
                color = 0xffe02828.toInt(),
                location = "",
            ),
        ),
    )
}
