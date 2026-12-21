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
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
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
import com.simad.global_search.core.settings.AnimationPreferences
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
import com.simad.global_search.feature.search.ui.elements.calendarCardColor
import com.simad.global_search.feature.search.ui.layout.SearchElementShape
import com.simad.global_search.feature.search.ui.layout.SearchGridItem
import com.simad.global_search.feature.settings.presentation.CalendarDisplayFlag
import com.simad.global_search.feature.settings.presentation.SettingsChanges
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.ui.theme.AnimationPolicyProvider
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.calendarBadgeColors
import com.simad.global_search.ui.theme.toneAgainst
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneOffset
import java.time.format.TextStyle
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
        selected: Boolean = false,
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
            selected = selected,
            actions = SearchResultActions(
                execute = { onClick(it.result) },
                convert = { _, _ -> null },
                resolveBrowsers = { emptyList() },
                showMessage = {},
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
        val status = "Status fixture"
        val locale = mutableStateOf(english)
        val fontScale = mutableStateOf(1f)
        var opens = 0
        compose.setContent {
            WithLocale(locale.value) {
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
        }
        val card = compose.onNodeWithTag("calendar-card")
        val inset = with(compose.density) { 12.dp.toPx() }
        val cardHeight = with(compose.density) { 72.dp.toPx() }
        val square = with(compose.density) { 48.dp.toPx() }
        for (language in listOf(english, russian)) {
            val ongoing = context.withLocale(language).getString(R.string.calendar_ongoing)
            val month = Month.NOVEMBER.getDisplayName(TextStyle.SHORT, language).trimEnd('.')
            compose.runOnIdle { locale.value = language }
            for (scale in listOf(1f, 1.5f, 2f)) {
                compose.runOnIdle { fontScale.value = scale }
                val bounds = card.assertIsSelected().fetchSemanticsNode().boundsInRoot
                val badge = checkNotNull(compose.onNodeWithText("27", useUnmergedTree = true).fetchSemanticsNode().parent).boundsInRoot
                val titleBounds = textBounds(title)
                val monthBounds = textBounds(month)
                val timeBounds = textBounds(time)
                val statusBounds = textBounds(status)
                val ring = compose
                    .onNodeWithContentDescription(ongoing, useUnmergedTree = true)
                    .assertIsDisplayed()
                    .fetchSemanticsNode()
                    .boundsInRoot
                assertEquals("${language.toLanguageTag()} at font scale $scale", cardHeight, bounds.height, 1f)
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
        }
        card.performClick()
        compose.runOnIdle { assertEquals(1, opens) }
    }

    @Test
    fun eventLabelsAndColorsFollowTheSuppliedCalendarPreferences() {
        val locale = mutableStateOf(english)
        val colors = mutableStateOf(lightColorScheme())
        val now = Instant.parse("2026-11-27T12:00:00Z").toEpochMilli()
        val initialPreferences = SearchPreferences(calendarDisplay = CalendarDisplay(showCalendarName = false))
        val preferences = mutableStateOf(initialPreferences)
        val events = listOf(
            event(title = "On call", allDay = true),
            event(title = "Daily sync", start = now + Duration.ofMinutes(125).toMillis()),
            event(title = "Design review", start = now - Duration.ofHours(3).toMillis()),
        )
        compose.setContent {
            val display = preferences.value.calendarDisplay
            val indicators = CalendarTimeline(events, now, showAgenda = true, display = display, zone = ZoneOffset.UTC).indicators(events)
            WithLocale(locale.value) {
                MaterialTheme(colorScheme = colors.value) {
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
        }
        for (language in listOf(english, russian)) {
            val localized = context.withLocale(language)
            val allDay = localized.getString(R.string.all_day)
            val soon = localized.getString(R.string.calendar_countdown_hours_minutes, 2, 5)
            val finished = localized.getString(R.string.calendar_finished_hours, 2)
            val calendarName = localized.getString(R.string.calendar_result_time_and_name, allDay, "Work")
            for (scheme in listOf(lightColorScheme(), darkColorScheme())) {
                compose.runOnIdle {
                    locale.value = language
                    colors.value = scheme
                    preferences.value = initialPreferences
                }
                compose.onNodeWithText(allDay).assertIsDisplayed()
                compose.onNodeWithText(soon).assertDoesNotExist()
                compose.onNodeWithText(finished).assertDoesNotExist()
                compose.runOnIdle {
                    preferences.value = SettingsChanges.apply(preferences.value, SettingsEvent.CalendarCountdownHours(3))
                    preferences.value = SettingsChanges.apply(preferences.value, SettingsEvent.CalendarPastMinutes(120))
                }
                compose.onNodeWithText(soon).assertIsDisplayed()
                compose.onNodeWithText(finished).assertIsDisplayed()
                val cardBefore = backgroundOf("On call")
                val badgeBefore = backgroundOf("On call", badge = true)
                compose.runOnIdle {
                    preferences.value = SettingsChanges.apply(preferences.value, SettingsEvent.CalendarFlag(CalendarDisplayFlag.Name, true))
                    preferences.value = SettingsChanges.apply(preferences.value, SettingsEvent.CalendarColors(CalendarColorSource.APP_THEME))
                }
                compose.onNodeWithText(calendarName).assertIsDisplayed()
                assertEquals(scheme.surfaceContainerLow.toArgb(), cardBefore)
                assertEquals(cardBefore, backgroundOf("On call"))
                assertEquals(scheme.calendarBadgeColors(null, scheme.surfaceContainerLow).background.toArgb(), backgroundOf("On call", badge = true))
                assertNotEquals(badgeBefore, backgroundOf("On call", badge = true))
            }
        }
    }

    @Test
    fun androidCalendarColorsOnlyChangeTheDateBadgeAcrossEventStates() {
        val title = "Design review"
        val start = Instant.parse("2026-11-27T12:00:00Z").toEpochMilli()
        val red = 0xffe02828.toInt()
        val green = 0xff008800.toInt()
        val event = mutableStateOf(event(title = title, start = start, color = red))
        val date = (event.value.details as SearchResultDetails.Calendar).event.startDate()
        val dayText = date.dayOfMonth.toString()
        val monthText = date.month.getDisplayName(TextStyle.SHORT, english)
        val scheme = mutableStateOf(lightColorScheme())
        val display = CalendarDisplay(showCalendarName = false, countdown = false)
        val preferences = mutableStateOf(SearchPreferences(calendarDisplay = display))
        val selected = mutableStateOf(false)
        val offsetMinutes = mutableStateOf(-90L)
        compose.setContent {
            val result = event.value
            val events = listOf(result)
            val timeline = CalendarTimeline(
                results = events,
                now = start + Duration.ofMinutes(offsetMinutes.value).toMillis(),
                showAgenda = true,
                display = preferences.value.calendarDisplay,
            )
            WithLocale(english) {
                AnimationPolicyProvider(AnimationPreferences(enabled = false)) {
                    MaterialTheme(colorScheme = scheme.value) {
                        CalendarResultFixture(
                            event = result,
                            shape = SearchElementShape.Single,
                            indicator = timeline.indicators(timeline.preview(limit = 3))[result.id],
                            preferences = preferences.value,
                            selected = selected.value,
                        )
                    }
                }
            }
        }
        val card = compose.onNode(hasText(title) and hasClickAction())
        val local = context.withLocale(english)
        val timeLabel = DateUtils.formatDateRange(local, start, start + Duration.ofHours(1).toMillis(), DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL)
        val time = compose.onNodeWithText(timeLabel, useUnmergedTree = true)
        val progress = compose.onNodeWithContentDescription(local.getString(R.string.calendar_ongoing), useUnmergedTree = true)
        for (colors in listOf(lightColorScheme(), darkColorScheme())) {
            for (selection in listOf(false, true)) {
                for (offset in listOf(-90L, -30L, 30L, 70L)) {
                    compose.runOnIdle {
                        scheme.value = colors
                        selected.value = selection
                        offsetMinutes.value = offset
                        event.value = event(title = title, start = start, color = red)
                        preferences.value = SearchPreferences(calendarDisplay = display)
                    }
                    val original = card.captureToImage().toPixelMap()
                    val badgeBackground = original.badgeBackground()
                    val redDayInk = dateInk(dayText, badgeBackground)
                    val redMonthInk = dateInk(monthText, badgeBackground)
                    val accent = when (offset) {
                        -90L -> EventAccent.DEFAULT
                        -30L -> EventAccent.UPCOMING
                        30L -> EventAccent.ONGOING
                        else -> EventAccent.FINISHED
                    }
                    val rowColor = colors.calendarCardColor(accent)
                    assertEquals(rowColor.toArgb(), original[original.width * 3 / 4, original.height / 2].toArgb())
                    if (selection) {
                        card.assertIsSelected()
                        assertEquals(colors.primary.toArgb(), original[original.width / 2, 0].toArgb())
                    }
                    val foreground = if (accent == EventAccent.ONGOING) colors.onPrimaryContainer else colors.onSurface
                    val timeColor = if (offset == -90L) colors.onSurfaceVariant else toneAgainst(colors.primary, rowColor, foreground)
                    assertTrue(time.captureToImage().toPixelMap().containsColor(timeColor))
                    if (offset == 30L) {
                        assertTrue(progress.captureToImage().toPixelMap().containsColor(colors.primary))
                    } else {
                        progress.assertDoesNotExist()
                    }
                    compose.runOnIdle { event.value = event(title = title, start = start, color = green) }
                    val recolored = card.captureToImage().toPixelMap()
                    val greenBackground = recolored.badgeBackground()
                    assertNotEquals(badgeBackground.toArgb(), greenBackground.toArgb())
                    assertNotEquals(redDayInk.toArgb(), dateInk(dayText, greenBackground).toArgb())
                    assertNotEquals(redMonthInk.toArgb(), dateInk(monthText, greenBackground).toArgb())
                    assertArrayEquals(original.pixelsOutsideBadge(), recolored.pixelsOutsideBadge())
                    compose.runOnIdle {
                        preferences.value = SettingsChanges.apply(preferences.value, SettingsEvent.CalendarColors(CalendarColorSource.APP_THEME))
                    }
                    val themed = card.captureToImage().toPixelMap()
                    assertEquals(colors.calendarBadgeColors(null, rowColor).background.toArgb(), themed.badgeBackground().toArgb())
                    assertArrayEquals(original.pixelsOutsideBadge(), themed.pixelsOutsideBadge())
                }
            }
        }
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
        val locale = mutableStateOf(english)
        compose.setContent {
            WithLocale(locale.value) {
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
        compose.runOnIdle { locale.value = russian }
        compose.onNodeWithText("1", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("янв", useUnmergedTree = true).assertIsDisplayed()
    }

    @Composable
    private fun WithLocale(
        locale: Locale,
        content: @Composable () -> Unit,
    ) {
        val context = LocalContext.current
        val configuration = LocalConfiguration.current
        val localized = remember(context, configuration, locale) { context.withLocale(locale) }
        CompositionLocalProvider(
            LocalContext provides localized,
            LocalConfiguration provides localized.resources.configuration,
            content = content,
        )
    }

    private fun Context.withLocale(locale: Locale): Context = createConfigurationContext(Configuration(resources.configuration).apply { setLocales(LocaleList(locale)) })

    private val english = Locale.forLanguageTag("en-US")
    private val russian = Locale.forLanguageTag("ru-RU")

    private fun textBounds(text: String): Rect = compose
        .onNodeWithText(text, useUnmergedTree = true)
        .assertIsDisplayed()
        .fetchSemanticsNode()
        .boundsInRoot

    private fun backgroundOf(
        title: String,
        badge: Boolean = false,
    ): Int {
        val image = compose.onNode(hasText(title) and hasClickAction()).captureToImage().toPixelMap()
        val x = if (badge) image.height / 4 else image.width * 3 / 4
        return image[x, image.height / 2].toArgb()
    }

    private fun PixelMap.badgeBackground(): Color = this[height / 4, height / 2]

    private fun PixelMap.pixelsOutsideBadge(): IntArray {
        val badgeStart = with(compose.density) { AppDimensions.CardInset.roundToPx() }
        val badgeSize = with(compose.density) { AppDimensions.BadgeSize.roundToPx() }
        val badge = badgeStart until badgeStart + badgeSize
        return IntArray(width * height) { index ->
            val x = index % width
            val y = index / width
            if (x in badge && y in badge) 0 else this[x, y].toArgb()
        }
    }

    private fun PixelMap.containsColor(color: Color): Boolean = (0 until height).any { y ->
        (0 until width).any { x -> this[x, y].toArgb() == color.toArgb() }
    }

    private fun dateInk(
        text: String,
        background: Color,
    ): Color {
        val pixels = compose.onNodeWithText(text, useUnmergedTree = true).captureToImage().toPixelMap()
        val base = background.luminance()
        var highestContrast = 1f
        var ink = background
        for (y in 0 until pixels.height) {
            for (x in 0 until pixels.width) {
                val candidate = pixels[x, y]
                val value = candidate.luminance()
                val contrast = (maxOf(value, base) + 0.05f) / (minOf(value, base) + 0.05f)
                if (contrast > highestContrast) {
                    highestContrast = contrast
                    ink = candidate
                }
            }
        }
        assertTrue("Rendered contrast for $text was $highestContrast", highestContrast >= 4.5f)
        return ink
    }

    private fun event(
        title: String,
        allDay: Boolean = false,
        start: Long = 0L,
        color: Int = 0xffe02828.toInt(),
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
                color = color,
                location = "",
            ),
        ),
    )
}
