package com.simad.global_search

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.text.format.DateUtils
import android.view.WindowInsets
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.ui.theme.AppDimensions
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class LocalToolsTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrument = InstrumentationRegistry.getInstrumentation()

    private val verticalGrid =
        SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex)

    @Test
    fun calculatorQueryIncludesConversionsAndSwitchesKeyboard() {
        var activity: SearchWindowActivity? = null
        try {
            val launch = Intent(
                instrument.targetContext,
                SearchWindowActivity::class.java,
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .setAction(android.app.SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
                .putExtra(
                    android.app.SearchManager.QUERY,
                    "2+2",
                )
            val screen = instrument.startActivitySync(launch) as SearchWindowActivity
            activity = screen

            fun imeInset() = screen.window.decorView.rootWindowInsets
                ?.getInsets(WindowInsets.Type.ime())
                ?.bottom
                ?: 0

            fun editorType(): String? {
                val descriptor = instrument.uiAutomation.executeShellCommand("dumpsys input_method")
                val dump = android.os.ParcelFileDescriptor
                    .AutoCloseInputStream(
                        descriptor,
                    ).bufferedReader()
                    .use {
                        it.readText()
                    }
                return Regex(
                    "curEditorInfo:\\s+inputType=(0x[0-9a-f]+)",
                ).find(dump)?.groupValues?.get(1)
            }
            val input = compose.onNode(hasSetTextAction())
            val keyboardGap =
                AppDimensions.BottomSpacing.value * screen.resources.displayMetrics.density
            compose.waitUntil(5000) {
                val inset = imeInset()
                val bounds = input.fetchSemanticsNode().boundsInRoot
                inset > 0 &&
                    kotlin.math.abs(
                        bounds.bottom + keyboardGap + inset - screen.window.decorView.height,
                    ) <
                    2f
            }
            val originalInset = imeInset()
            input.assertIsFocused()
            val fieldBefore = input.fetchSemanticsNode().boundsInRoot
            val originalType = editorType()
            assertNotNull(originalType)
            assertNotEquals(
                "0x2002",
                originalType,
            )
            input.performTextReplacement("calc: 2+2")
            compose.onNodeWithText("123").assertIsDisplayed()
            input.assertIsFocused().assertTextEquals("calc: 2+2")
            assertEquals(
                originalInset,
                imeInset(),
            )
            assertEquals(
                originalType,
                editorType(),
            )
            assertEquals(
                fieldBefore,
                input.fetchSemanticsNode().boundsInRoot,
            )
            input.performTextReplacement("calc: (10+10) cm to m")
            compose.waitUntil(
                5000,
            ) { compose.onAllNodesWithText("0.2").fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasSetTextAction()).performTextReplacement("calc: 200 м2 в см2")
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("2 000 000").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("2 000 000").assertIsDisplayed().performClick()
            compose.runOnUiThread {
                assertEquals(
                    "2000000 cm²",
                    instrument.targetContext
                        .getSystemService(android.content.ClipboardManager::class.java)
                        .primaryClip!!
                        .getItemAt(0)
                        .text
                        .toString(),
                )
            }
            compose.onNode(hasSetTextAction()).performTextReplacement("calc: 1 м3 в см3")
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("1 000 000").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("1 000 000").assertIsDisplayed().performClick()
            compose.runOnUiThread {
                assertEquals(
                    "1000000 cm³",
                    instrument.targetContext
                        .getSystemService(android.content.ClipboardManager::class.java)
                        .primaryClip!!
                        .getItemAt(0)
                        .text
                        .toString(),
                )
            }
            compose.onNode(hasSetTextAction()).performTextReplacement("calc: 1 мм3 в м3")
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("0.000000001").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("0.000000001").assertIsDisplayed()
            compose.onNodeWithText("123").assertIsDisplayed()
            compose.onNode(hasSetTextAction()).performTextReplacement("calc: sin(30°)")
            compose.waitUntil(
                5000,
            ) { compose.onAllNodesWithText("0.5").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("123").performClick()
            compose.onNodeWithText("ABC").assertIsDisplayed()
            compose.waitUntil(5000) { editorType() == "0x2002" }
            compose.onNodeWithText("ABC").performClick()
            compose.waitUntil(5000) { editorType() == originalType }
            input.assertIsFocused()
        } finally {
            activity?.let { instrument.runOnMainSync { it.finish() } }
        }
    }

    @Test
    fun currencyMenusUseLocalRatesAndAllowExplicitHiddenCurrencies() {
        val storage = instrument.targetContext.getSharedPreferences(
            "currency_rates",
            android.content.Context.MODE_PRIVATE,
        )
        val previous = storage.all.toMap()
        var activity: SearchWindowActivity? = null
        try {
            val cbr =
                """<ValCurs Date="04.10.2026"><Valute><CharCode>USD</CharCode><Nominal>1</Nominal><Value>100,0000</Value></Valute><Valute><CharCode>EUR</CharCode><Nominal>1</Nominal><Value>125,0000</Value></Valute></ValCurs>"""
            val ecb =
                """<Envelope xmlns="http://www.ecb.int/vocabulary/2002-08-01/eurofxref"><Cube><Cube time="2026-10-04"><Cube currency="USD" rate="1.25"/></Cube></Cube></Envelope>"""
            val now = System.currentTimeMillis()
            storage
                .edit()
                .putString(
                    "CBR",
                    android.util.Base64.encodeToString(
                        cbr.toByteArray(),
                        android.util.Base64.NO_WRAP,
                    ),
                ).putString(
                    "ECB",
                    android.util.Base64.encodeToString(
                        ecb.toByteArray(),
                        android.util.Base64.NO_WRAP,
                    ),
                ).putLong(
                    "CBR_fetched",
                    now,
                ).putLong(
                    "ECB_fetched",
                    now,
                ).commit()
            activity = instrument.startActivitySync(
                Intent(
                    instrument.targetContext,
                    SearchWindowActivity::class.java,
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .setAction(android.app.SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
                    .putExtra(
                        android.app.SearchManager.QUERY,
                        "calc:200 $ > €",
                    ),
            ) as SearchWindowActivity

            fun output(amount: String) = compose.onNode(hasContentDescription("Copy result") and hasText(amount))

            fun waitForOutput(amount: String) = compose.waitUntil(5000) { output(amount).isDisplayed() }
            val inputCell = compose.onNodeWithContentDescription("Copy input")
            waitForOutput("160")
            compose.onNodeWithText("Calculator").assertDoesNotExist()
            instrument.captureReleaseScreen("currency-symbols")
            inputCell.performClick()
            compose.runOnUiThread {
                assertEquals(
                    "200 USD",
                    instrument.targetContext
                        .getSystemService(android.content.ClipboardManager::class.java)
                        .primaryClip
                        ?.getItemAt(0)
                        ?.text
                        ?.toString(),
                )
            }
            output("160").performClick()
            val copied = SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Copied")
            compose.waitUntil(1000) { compose.onAllNodes(copied, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            compose.runOnUiThread {
                assertEquals(
                    "160 EUR",
                    instrument.targetContext
                        .getSystemService(android.content.ClipboardManager::class.java)
                        .primaryClip
                        ?.getItemAt(0)
                        ?.text
                        ?.toString(),
                )
            }
            compose.onNodeWithText("2026-10-04", substring = true).assertDoesNotExist()
            compose.onNodeWithText("cached rate", substring = true).assertDoesNotExist()
            compose.onNodeWithText("CBR", substring = true).assertDoesNotExist()
            instrument.captureReleaseScreen("currency-symbols-copied")
            val input = compose.onNode(hasSetTextAction())
            input.performTextReplacement("calc:10 ¥ > EUR")
            val ambiguousStatus = hasText(instrument.targetContext.getString(R.string.currency_rate_missing)) and hasClickAction()
            compose.waitUntil(5000) { compose.onNode(ambiguousStatus).isDisplayed() }
            compose.onNodeWithContentDescription("Copy result").assertDoesNotExist()
            compose.onNodeWithText("Calculator").assertDoesNotExist()

            input.performTextReplacement("calc:200 $ > €")
            waitForOutput("160")
            compose.onNodeWithContentDescription("Swap currencies").performClick()
            input.assertTextEquals("calc: 160 EUR in USD")
            waitForOutput("200")
            input.performTextReplacement("calc:100")
            waitForOutput("1")
            compose.onNodeWithContentDescription("To unit: USD").performClick()
            compose.onNodeWithText("EUR · ", substring = true).performClick()
            waitForOutput("0.8")
            input.assertTextEquals("calc: 100 RUB in EUR").assertIsFocused()
            compose.onNodeWithContentDescription("From unit: RUB").performClick()
            compose.onNodeWithText("USD · ", substring = true).performClick()
            waitForOutput("80")
            input.assertTextEquals("calc: 100 USD in EUR").assertIsFocused()
            InstrumentationRegistry.getInstrumentation().captureReleaseScreen("math-quick-currency")
            compose.onNodeWithContentDescription("To unit: EUR").performClick()
            compose.onNodeWithText("GBP · ", substring = true).performClick()
            val missing = instrument.targetContext.getString(R.string.currency_rate_missing)
            compose.waitUntil(5000) { compose.onAllNodesWithText(missing).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("To unit: GBP").performClick()
            compose.onNodeWithText("EUR · ", substring = true).performClick()
            waitForOutput("80")
            compose.onNodeWithContentDescription("Swap currencies").performClick()
            waitForOutput("100")
            input.assertTextEquals("calc: 80 EUR in USD")
            input.performTextReplacement("calc:100")
            waitForOutput("1")
            compose.onNodeWithContentDescription("From unit: RUB").assertIsDisplayed()
            compose.onNodeWithContentDescription("To unit: USD").assertIsDisplayed()
            input.performTextReplacement("1000. RUB")
            waitForOutput("10")
            input.performTextReplacement("1000, RUB")
            waitForOutput("10")
            input.performTextReplacement("100000000000000000000 USD in EUR")
            val tooLarge = instrument.targetContext.getString(R.string.conversion_amount_too_large)
            compose.waitUntil(5000) { compose.onAllNodesWithText(tooLarge).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(tooLarge).assertIsDisplayed()
            compose.onNodeWithText(instrument.targetContext.getString(R.string.currency_rate_missing)).assertDoesNotExist()

            fun openSuggestedCurrencies() {
                compose.openGlobalSearchSettings()
                compose.openSourceSettings("Calculator & converter")
                compose.onNodeWithText("Suggested currencies").performClick()
            }

            val euro = compose.onNodeWithText("EUR · €")
            openSuggestedCurrencies()
            try {
                euro.assertIsOn().performClick().assertIsOff()
                instrument.captureReleaseScreen("suggested-currencies")
                repeat(4) { compose.onNodeWithContentDescription("Back").performClick() }
                input.performTextReplacement("calc:200 $ > €")
                waitForOutput("160")
                compose.onNodeWithContentDescription("From unit: USD").performClick()
                compose.onNode(hasText("USD · US Dollar") and hasText("$")).assertIsDisplayed()
                compose.onNodeWithText("EUR · ", substring = true).assertDoesNotExist()
                instrument.captureReleaseScreen("filtered-currency-menu")
                compose.onNodeWithText("USD · ", substring = true).performClick()
            } finally {
                if (!euro.isDisplayed()) openSuggestedCurrencies()
                euro.performClick().assertIsOn()
            }
            assertEquals(
                now,
                storage.getLong(
                    "CBR_fetched",
                    0,
                ),
            )
            assertEquals(
                now,
                storage.getLong(
                    "ECB_fetched",
                    0,
                ),
            )
        } finally {
            activity?.let { instrument.runOnMainSync { it.finish() } }
            val edit = storage.edit()
            listOf(
                "CBR",
                "ECB",
                "CBR_fetched",
                "ECB_fetched",
            ).forEach { key ->
                when (val value = previous[key]) {
                    is String -> {
                        edit.putString(
                            key,
                            value,
                        )
                    }

                    is Long -> {
                        edit.putLong(
                            key,
                            value,
                        )
                    }

                    else -> {
                        edit.remove(key)
                    }
                }
            }
            edit.commit()
        }
    }

    @Test
    fun calendarCombinesAccountsChangesColorsAndObservesChanges() {
        val automation = instrument.uiAutomation

        fun capture(name: String) {
            compose.waitForIdle()
            automation.waitForIdle(250, 5_000)
            instrument.captureReleaseScreen(name)
        }
        automation.grantRuntimePermission(
            instrument.targetContext.packageName,
            Manifest.permission.READ_CALENDAR,
        )
        automation.adoptShellPermissionIdentity(
            Manifest.permission.WRITE_CALENDAR,
            Manifest.permission.READ_CALENDAR,
        )
        val calendars = mutableListOf<Uri>()
        var activity: SearchWindowActivity? = null
        var opened: Intent? = null
        val monitor = object : android.app.Instrumentation.ActivityMonitor() {
            override fun onStartActivity(
                intent: Intent,
            ): android.app.Instrumentation.ActivityResult? {
                if (intent.data?.authority != CalendarContract.AUTHORITY) return null
                opened = intent
                return android.app.Instrumentation.ActivityResult(
                    android.app.Activity.RESULT_OK,
                    null,
                )
            }
        }
        try {
            fun calendar(
                name: String,
                color: Int,
                account: String = "global-search-fixture-$name",
            ): Long {
                val sync = CalendarContract.Calendars.CONTENT_URI
                    .buildUpon()
                    .appendQueryParameter(
                        CalendarContract.CALLER_IS_SYNCADAPTER,
                        "true",
                    ).appendQueryParameter(
                        CalendarContract.Calendars.ACCOUNT_NAME,
                        account,
                    ).appendQueryParameter(
                        CalendarContract.Calendars.ACCOUNT_TYPE,
                        CalendarContract.ACCOUNT_TYPE_LOCAL,
                    ).build()
                val uri = instrument.targetContext.contentResolver.insert(
                    sync,
                    ContentValues().apply {
                        put(
                            CalendarContract.Calendars.ACCOUNT_NAME,
                            account,
                        )
                        put(
                            CalendarContract.Calendars.ACCOUNT_TYPE,
                            CalendarContract.ACCOUNT_TYPE_LOCAL,
                        )
                        put(
                            CalendarContract.Calendars.NAME,
                            name,
                        )
                        put(
                            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                            name,
                        )
                        put(
                            CalendarContract.Calendars.CALENDAR_COLOR,
                            color,
                        )
                        put(
                            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
                            CalendarContract.Calendars.CAL_ACCESS_OWNER,
                        )
                        put(
                            CalendarContract.Calendars.OWNER_ACCOUNT,
                            account,
                        )
                        put(
                            CalendarContract.Calendars.VISIBLE,
                            1,
                        )
                        put(
                            CalendarContract.Calendars.SYNC_EVENTS,
                            1,
                        )
                    },
                )!!
                calendars += uri
                    .buildUpon()
                    .appendQueryParameter(
                        CalendarContract.CALLER_IS_SYNCADAPTER,
                        "true",
                    ).appendQueryParameter(
                        CalendarContract.Calendars.ACCOUNT_NAME,
                        account,
                    ).appendQueryParameter(
                        CalendarContract.Calendars.ACCOUNT_TYPE,
                        CalendarContract.ACCOUNT_TYPE_LOCAL,
                    ).build()
                return android.content.ContentUris.parseId(uri)
            }
            val gmail = "global-search-fixture@gmail.com"
            val microsoft = "global-search-fixture@outlook.com"
            val yandexAccount = "global-search-fixture@yandex.ru"
            val mailAccount = "global-search-fixture@mail.ru"
            val google = calendar("Работа", 0xff4285f4.toInt(), gmail)
            val outlook = calendar("Проекты", 0xff008272.toInt(), microsoft)
            val personal = calendar("Личное", 0xffa142f4.toInt(), gmail)
            val yandex = calendar("Яндекс Учёба", 0xffe65852.toInt(), yandexAccount)
            calendar("Mail Напоминания", 0xff1966ff.toInt(), mailAccount)
            val now = System.currentTimeMillis()

            fun event(
                title: String,
                id: Long,
                start: Long,
                status: Int = 1,
                declined: Boolean = false,
                recurring: Boolean = false,
                allDay: Boolean = false,
                location: String = "",
                description: String = "secretmeetingdescription",
            ): Uri = instrument.targetContext.contentResolver.insert(
                CalendarContract.Events.CONTENT_URI,
                ContentValues().apply {
                    put(
                        CalendarContract.Events.CALENDAR_ID,
                        id,
                    )
                    put(
                        CalendarContract.Events.TITLE,
                        title,
                    )
                    put(
                        CalendarContract.Events.DTSTART,
                        start,
                    )
                    if (recurring) {
                        put(
                            CalendarContract.Events.DURATION,
                            "PT1H",
                        )
                        put(
                            CalendarContract.Events.RRULE,
                            "FREQ=DAILY;COUNT=2",
                        )
                    } else {
                        put(
                            CalendarContract.Events.DTEND,
                            start + if (allDay) 86_400_000 else 3_600_000,
                        )
                    }
                    if (allDay) put(CalendarContract.Events.ALL_DAY, 1)
                    put(
                        CalendarContract.Events.EVENT_TIMEZONE,
                        "UTC",
                    )
                    put(
                        CalendarContract.Events.DESCRIPTION,
                        description,
                    )
                    put(
                        CalendarContract.Events.EVENT_LOCATION,
                        location,
                    )
                    put(
                        CalendarContract.Events.STATUS,
                        status,
                    )
                    if (declined) {
                        put(
                            CalendarContract.Events.SELF_ATTENDEE_STATUS,
                            CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED,
                        )
                    }
                },
            )!!
            val review = "Design review for the community library and neighborhood reading room"
            val reviewStart = now + Duration.ofMinutes(90).toMillis()
            val first = event(
                review,
                google,
                reviewStart,
                location = "Meeting room B",
            )
            event(
                "Project planning",
                outlook,
                now + 7_200_000,
            )
            event(
                "Project recurring",
                google,
                now + 10_800_000,
                recurring = true,
            )
            event(
                "Project cancelled",
                google,
                now + 14_400_000,
                status = CalendarContract.Events.STATUS_CANCELED,
            )
            event(
                "Project declined",
                google,
                now + 14_400_000,
                declined = true,
            )
            event(
                "Project past",
                google,
                now - 10_800_000,
            )
            val futureDay = LocalDate.now().plusDays(3)
            event(
                title = "Team offsite",
                id = outlook,
                start = futureDay.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                allDay = true,
                location = "Riverside campus",
            )
            val pastDay = LocalDate.now().minusDays(9)
            event(
                title = "Archive all-day fixture",
                id = google,
                start = pastDay.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                allDay = true,
            )
            event(
                title = "Archive timed fixture",
                id = google,
                start = pastDay
                    .atTime(12, 0)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli(),
            )
            activity = instrument.startActivitySync(
                Intent(
                    instrument.targetContext,
                    SearchWindowActivity::class.java,
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            ) as SearchWindowActivity
            instrument.addMonitor(monitor)
            compose.onNode(verticalGrid).performScrollToNode(hasText(review))
            val calendarHeading = hasText("Calendar") and
                SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Heading)
            compose.onNode(calendarHeading).assertIsDisplayed()
            compose.onNodeWithText("Project planning").assertIsDisplayed()
            compose.onNodeWithContentDescription("Calendar settings").assertDoesNotExist()
            assertTrue(
                compose
                    .onNodeWithText(review)
                    .fetchSemanticsNode()
                    .boundsInRoot.center.y >
                    compose
                        .onNodeWithText("Project planning")
                        .fetchSemanticsNode()
                        .boundsInRoot.center.y,
            )
            capture("calendar-widget")
            val more = hasContentDescription("More results in Calendar")
            val screen = checkNotNull(activity)
            val input = compose.onNode(hasSetTextAction())
            val density = screen.resources.displayMetrics.density

            fun keyboardVisible() = screen.window.decorView.rootWindowInsets
                ?.isVisible(WindowInsets.Type.ime()) == true

            fun assertHeaderCanReachThumb() {
                repeat(3) {
                    compose.onNode(verticalGrid).performTouchInput {
                        swipeDown(startY = height * 0.12f, endY = height * 0.90f, durationMillis = 420)
                    }
                }
                val preferredBottom = minOf(530f * density, screen.window.decorView.height * 0.60f)
                val preferredTop = screen.window.decorView.height - preferredBottom
                val searchTop = input.fetchSemanticsNode().boundsInRoot.top
                val moreBottom = compose
                    .onNode(more)
                    .assertIsDisplayed()
                    .fetchSemanticsNode()
                    .boundsInRoot.bottom
                val expectedBottom = minOf(preferredTop, searchTop) - AppDimensions.SearchResultGap.value * density
                val visibleBottom = searchTop - AppDimensions.SearchResultGap.value * density
                assertTrue(
                    "Calendar header bottom $moreBottom must be in the reachable area from $expectedBottom to $visibleBottom",
                    moreBottom in (expectedBottom - 1.5f * density)..(visibleBottom + 1.5f * density),
                )
            }

            compose.waitUntil(5000) { keyboardVisible() }
            assertHeaderCanReachThumb()
            capture("calendar-reach-keyboard")
            compose.runOnUiThread { screen.window.insetsController?.hide(WindowInsets.Type.ime()) }
            compose.waitUntil(5000) { !keyboardVisible() }
            assertHeaderCanReachThumb()
            capture("calendar-reach-no-keyboard")
            input.performClick()
            compose.waitUntil(5000) { keyboardVisible() }
            automation.waitForIdle(250, 5_000)
            compose.onNode(verticalGrid).performScrollToNode(more)
            compose.onNode(more).assertIsEnabled().performClick()
            val collapse = hasContentDescription("Collapse results in Calendar")
            compose.onNode(verticalGrid).performScrollToNode(collapse)
            val offsite = hasText("Team offsite")
            compose.onNode(verticalGrid).performScrollToNode(offsite)
            compose.onNode(offsite).assertIsDisplayed()
            compose.onNodeWithText("Riverside campus").assertDoesNotExist()
            capture("calendar-expanded")
            compose.onNode(verticalGrid).performScrollToNode(collapse)
            compose.onNode(collapse).performClick()
            val count = org.json
                .JSONObject(
                    instrument.targetContext
                        .getSharedPreferences(
                            "search_preferences",
                            android.content.Context.MODE_PRIVATE,
                        ).getString(
                            "data",
                            "{}",
                        )!!,
                ).optInt(
                    "upcomingCount",
                    SearchPreferences().upcomingCount,
                )

            fun openCalendarSettings() {
                compose.openGlobalSearchSettings()
                compose.openSourceSettings("Calendar")
                compose.waitUntil(5000) { compose.onAllNodesWithText("Calendar access").fetchSemanticsNodes().isNotEmpty() }
            }

            fun closeCalendarSettings() {
                repeat(3) { compose.onNodeWithContentDescription("Back").performClick() }
                compose.waitUntil(5000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 1 }
            }

            fun chooseCountdownWindow(label: String) {
                openCalendarSettings()
                val window = hasText("Countdown window")
                compose.onNode(verticalGrid).performScrollToNode(window)
                compose.onNode(window).performClick()
                compose.onNodeWithText(label).performClick().assertIsSelected()
                compose.onNodeWithContentDescription("Back").performClick()
                closeCalendarSettings()
                compose.onNode(verticalGrid).performScrollToNode(hasText(review))
            }

            val reviewCard = hasClickAction() and hasAnyDescendant(hasText(review))
            val countdown = hasText("In ", substring = true) and hasAnyAncestor(reviewCard)
            chooseCountdownWindow("1 hour")
            compose.onNode(countdown, useUnmergedTree = true).assertDoesNotExist()
            try {
                chooseCountdownWindow("3 hours")
                compose.onNode(countdown, useUnmergedTree = true).assertIsDisplayed()
            } finally {
                chooseCountdownWindow("1 hour")
            }
            compose.onNode(countdown, useUnmergedTree = true).assertDoesNotExist()

            fun switchToday(enabled: Boolean) {
                compose.onNode(verticalGrid).performScrollToNode(hasText("Show all events today"))
                val toggle = compose.onNodeWithText("Show all events today")
                if (enabled) toggle.assertIsOff().performClick() else toggle.assertIsOn().performClick()
            }

            fun changeUpcomingCount(newCount: Int) {
                openCalendarSettings()
                compose.onNode(verticalGrid).performScrollToNode(hasText("Events in preview"))
                compose.onNodeWithText("Events in preview").performClick()
                compose.onNodeWithText(newCount.toString()).performClick().assertIsSelected()
                compose.onNodeWithContentDescription("Back").performClick()
                closeCalendarSettings()
            }
            openCalendarSettings()
            switchToday(enabled = false)
            closeCalendarSettings()
            try {
                changeUpcomingCount(1)
                compose.waitUntil(5000) {
                    compose.onAllNodesWithText("Project planning").fetchSemanticsNodes().isEmpty()
                }
                compose.onNode(verticalGrid).performScrollToNode(hasText(review))
                compose.onNodeWithText(review).assertIsDisplayed()
                capture("calendar-single")
                changeUpcomingCount(4)
                compose.waitUntil(5000) {
                    compose.onAllNodesWithText("Project recurring").fetchSemanticsNodes().size == 2
                }
                compose.onNode(verticalGrid).performScrollToNode(calendarHeading)
                capture("calendar-many")
            } finally {
                changeUpcomingCount(count)
            }
            val ongoingTitle = "Планирование релиза и разбор замечаний по поиску и календарю"
            val ongoing = event(
                title = ongoingTitle,
                id = outlook,
                start = now - 1_800_000L,
                location = "https://meet.google.com/abc-defg-hij",
                description = "План встречи и материалы для обсуждения.\nhttps://meet.google.com/abc-defg-hij",
            )

            fun choosePalette(name: String) {
                compose.openGlobalSearchSettings()
                compose.onNode(verticalGrid).performScrollToNode(hasText("Appearance & controls"))
                compose.onNodeWithText("Appearance & controls").performClick()
                compose.onNode(verticalGrid).performScrollToNode(hasText(name))
                compose.onNodeWithText(name).performClick().assertIsSelected()
                repeat(2) { compose.onNodeWithContentDescription("Back").performClick() }
            }

            val palette = org.json
                .JSONObject(instrument.targetContext.getSharedPreferences("search_preferences", 0).getString("data", "{}")!!)
                .optString("palette", SearchPreferences().palette.name)
            try {
                compose.onNode(verticalGrid).performScrollToIndex(0)
                compose.waitUntil(5000) { compose.onAllNodesWithText(ongoingTitle).fetchSemanticsNodes().isNotEmpty() }
                compose.onNode(verticalGrid).performScrollToNode(hasText(ongoingTitle))
                compose.onNodeWithText(ongoingTitle).assertIsDisplayed()
                compose.onNodeWithText("https://meet.google.com/abc-defg-hij").assertDoesNotExist()
                capture("calendar-aligned")
                val progress = compose.onNodeWithContentDescription("In progress", useUnmergedTree = true).assertIsDisplayed()
                val title = compose.onNodeWithText(ongoingTitle, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                val ring = progress.fetchSemanticsNode().boundsInRoot
                val ongoingCardSelector = hasClickAction() and hasAnyDescendant(hasText(ongoingTitle))
                val ongoingCard = compose
                    .onNode(ongoingCardSelector, useUnmergedTree = true)
                    .fetchSemanticsNode()
                    .boundsInRoot
                val reviewCard = compose
                    .onNode(hasClickAction() and hasAnyDescendant(hasText(review)), useUnmergedTree = true)
                    .fetchSemanticsNode()
                    .boundsInRoot
                val inset = 12f * instrument.targetContext.resources.displayMetrics.density
                assertEquals(reviewCard.left, ongoingCard.left, 1f)
                assertEquals(reviewCard.right, ongoingCard.right, 1f)
                assertEquals(ongoingCard.top + inset, title.top, 1f)
                assertEquals(ongoingCard.bottom - inset, ring.bottom, 1f)
                assertEquals(ongoingCard.right - inset, ring.right, 1f)
                assertEquals(title.right, ring.right, 1f)
                val ongoingTime = DateUtils.formatDateRange(
                    instrument.targetContext,
                    now - 1_800_000L,
                    now + 1_800_000L,
                    DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL,
                )
                val ongoingLabel = instrument.targetContext.getString(R.string.calendar_result_time_and_name, ongoingTime, "Проекты")
                val time = compose
                    .onNode(hasText(ongoingLabel) and hasAnyAncestor(ongoingCardSelector), useUnmergedTree = true)
                    .fetchSemanticsNode()
                    .boundsInRoot
                assertEquals(ring.center.y, time.center.y, 1f)
                compose.onNode(verticalGrid).performScrollToNode(calendarHeading)
                capture("calendar-live")
                choosePalette(name = "Wallpaper")
                compose.onNode(verticalGrid).performScrollToNode(hasText(ongoingTitle))
                compose.onNodeWithText(ongoingTitle).assertIsDisplayed()
                capture("calendar-live-dynamic")
            } finally {
                instrument.targetContext.contentResolver.delete(ongoing, null, null)
                choosePalette(name = instrument.targetContext.getString(ThemePalette.valueOf(palette).title))
            }
            openCalendarSettings()
            val names = "Show calendar name"
            compose.onNode(verticalGrid).performScrollToNode(hasText(names))
            compose.onNodeWithText(names).assertIsOn().performClick()
            closeCalendarSettings()
            compose.onNode(verticalGrid).performScrollToNode(hasText(review))
            compose.onNodeWithText(" · Работа", substring = true).assertDoesNotExist()
            openCalendarSettings()
            compose.onNode(verticalGrid).performScrollToNode(hasText(names))
            compose.onNodeWithText(names).assertIsOff().performClick()
            closeCalendarSettings()
            val namedReview = hasText(review) and hasText(" · Работа", substring = true)
            compose.onNode(verticalGrid).performScrollToNode(namedReview)
            compose.onNode(namedReview).assertIsDisplayed()
            capture("calendar-name-enabled")
            val today = LocalDate
                .now()
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
            val fullDay = event("Выезд команды", yandex, today, allDay = true, location = "Лофт на набережной")
            try {
                openCalendarSettings()
                switchToday(enabled = true)
                closeCalendarSettings()
                compose.onNode(verticalGrid).performScrollToNode(hasText("Выезд команды"))
                compose.onNodeWithText("Выезд команды").assertIsDisplayed()
                capture("calendar-dense-day")
            } finally {
                instrument.targetContext.contentResolver.delete(fullDay, null, null)
            }
            compose.onNode(hasSetTextAction()).performTextReplacement("calendar: from ${pastDay.minusDays(1)} to $pastDay")
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("Archive all-day fixture").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Archive all-day fixture").assertIsDisplayed()
            compose.onNodeWithText("Archive timed fixture").assertIsDisplayed()
            compose.onNodeWithText(" ago", substring = true).assertDoesNotExist()
            capture("calendar-all-day")
            val december = LocalDate.now().withMonth(12).withDayOfMonth(8)

            fun decemberEvent(
                title: String,
                day: LocalDate,
                calendar: Long,
            ) {
                event(title = title, id = calendar, start = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), allDay = true)
            }
            decemberEvent("День рождения Саши", december, google)
            decemberEvent("Birthday of Nina", december, personal)
            decemberEvent("День рождения Кати", december.plusDays(10), outlook)
            decemberEvent("Winter trip", december.plusDays(20), yandex)
            val overnight = "Overnight sync"
            event(
                title = overnight,
                id = google,
                start = december
                    .minusDays(1)
                    .atTime(23, 30)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli(),
            )
            val decemberInput = compose.onNode(hasSetTextAction())
            val sasha = hasText("День рождения Саши")
            val nina = hasText("Birthday of Nina")
            val katya = hasText("День рождения Кати")
            val trip = hasText("Winter trip")
            val eighth = hasText("8") and hasAnyAncestor(hasClickAction() and hasAnyDescendant(sasha))
            decemberInput.performTextReplacement("calendar: 8 дке")
            compose.waitUntil(5000) { compose.onAllNodes(sasha).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(nina).assertIsDisplayed()
            compose.onNodeWithText(overnight).assertIsDisplayed()
            compose.onNode(katya).assertDoesNotExist()
            compose.onNode(eighth, useUnmergedTree = true).assertIsDisplayed()
            capture("calendar-short-date")
            decemberInput.performTextReplacement("calendar: декабрь др")
            compose.waitUntil(5000) { compose.onAllNodes(katya).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(nina).assertIsDisplayed()
            compose.onNode(trip).assertDoesNotExist()
            assertTrue(
                compose
                    .onNode(sasha)
                    .fetchSemanticsNode()
                    .boundsInRoot.center.y > compose
                    .onNode(katya)
                    .fetchSemanticsNode()
                    .boundsInRoot.center.y,
            )
            capture("calendar-month-and-title")
            decemberInput.performTextReplacement("calendar: 8")
            compose.runOnUiThread { screen.window.insetsController?.hide(WindowInsets.Type.ime()) }
            compose.waitUntil(5000) { !keyboardVisible() }
            compose.waitUntil(5000) {
                runCatching {
                    compose.onNode(verticalGrid).performScrollToNode(trip)
                    true
                }.getOrDefault(false)
            }
            compose.onNode(trip).assertIsDisplayed()
            compose.onNodeWithText(overnight).assertDoesNotExist()
            capture("calendar-partial-day")
            compose.onNode(hasSetTextAction()).performTextReplacement("calendar: Project")
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("Project recurring").fetchSemanticsNodes().size ==
                    2
            }
            compose.onNodeWithText("Project cancelled").assertDoesNotExist()
            compose.onNodeWithText("Project declined").assertDoesNotExist()
            compose.onNodeWithText("Project past").assertDoesNotExist()
            compose
                .onNode(
                    hasSetTextAction(),
                ).performTextReplacement("calendar: neighborhood reading room")
            compose.waitUntil(5000) {
                compose.onAllNodesWithText(review).fetchSemanticsNodes().size ==
                    1
            }
            compose.onNode(verticalGrid).performScrollToNode(hasText(review))
            capture("calendar-event")
            compose.onNodeWithText(review).performClick()
            compose.waitForIdle()
            assertEquals(
                first,
                opened!!.data,
            )
            assertEquals(
                reviewStart,
                opened!!.getLongExtra(
                    CalendarContract.EXTRA_EVENT_BEGIN_TIME,
                    0,
                ),
            )
            compose.onNode(hasSetTextAction()).performTextReplacement("")
            openCalendarSettings()
            capture("calendar-settings")
            val colorChoice = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
            val appColors = compose.onNode(hasText("App color scheme") and colorChoice)
            val androidColors = compose.onNode(hasText("Android calendar color") and colorChoice)

            fun openColorSettings() {
                val link = hasText("Event colors") and hasClickAction()
                compose.onNode(verticalGrid).performScrollToNode(link)
                compose.onNode(link).assertIsDisplayed().performClick()
                compose.waitUntil(5000) { androidColors.isDisplayed() }
            }

            openColorSettings()
            androidColors.assertIsSelected()
            capture("calendar-color-settings")
            appColors.performClick().assertIsSelected()
            compose.onNodeWithContentDescription("Back").performClick()
            closeCalendarSettings()
            compose.onNode(verticalGrid).performScrollToNode(hasText(review))
            capture("calendar-app-colors")
            openCalendarSettings()
            openColorSettings()
            appColors.assertIsSelected()
            androidColors.performClick().assertIsSelected()
            compose.onNodeWithContentDescription("Back").performClick()
            closeCalendarSettings()
            compose
                .onNode(
                    hasSetTextAction(),
                ).performTextReplacement("calendar: secretmeetingdescription")
            compose.waitUntil(
                5000,
            ) { compose.onAllNodesWithText(review).fetchSemanticsNodes().isNotEmpty() }
            instrument.targetContext.contentResolver.update(
                first,
                ContentValues().apply {
                    put(
                        CalendarContract.Events.TITLE,
                        "Fixture renamed review",
                    )
                },
                null,
                null,
            )
            compose.waitUntil(5000) {
                compose
                    .onAllNodesWithText(
                        "Fixture renamed review",
                    ).fetchSemanticsNodes()
                    .isNotEmpty()
            }
            compose.onNodeWithText(review).assertDoesNotExist()
            compose.onNode(hasSetTextAction()).performTextReplacement("")
            calendars.forEach { instrument.targetContext.contentResolver.delete(it, null, null) }
            calendars.clear()
            compose.onNode(verticalGrid).performScrollToIndex(0)
            compose.waitUntil(5000) {
                compose.onAllNodesWithText("Fixture renamed review").fetchSemanticsNodes().isEmpty() &&
                    compose.onAllNodes(calendarHeading).fetchSemanticsNodes().isEmpty()
            }
            capture("calendar-empty")
        } finally {
            instrument.removeMonitor(monitor)
            activity?.let { current -> compose.runOnUiThread { current.finish() } }
            calendars.forEach {
                instrument.targetContext.contentResolver.delete(
                    it,
                    null,
                    null,
                )
            }
            automation.dropShellPermissionIdentity()
        }
    }

    @Test
    fun converterAndConfigurableIconsPersist() {
        val activity = instrument.startActivitySync(
            Intent(
                instrument.targetContext,
                SearchWindowActivity::class.java,
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as SearchWindowActivity
        try {
            val input = compose.onNode(hasSetTextAction())
            input.performTextReplacement("36 км/ч в м/с")
            compose.waitUntil(
                5000,
            ) { compose.onAllNodesWithText("10").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Swap units").assertIsDisplayed()
            val clipboard = instrument.targetContext.getSystemService(ClipboardManager::class.java)

            fun assertCopy(action: () -> Unit) {
                compose.runOnUiThread { clipboard.setPrimaryClip(ClipData.newPlainText("test", "")) }
                action()
                compose.runOnUiThread {
                    assertEquals(
                        "10 m/s",
                        clipboard.primaryClip
                            ?.getItemAt(0)
                            ?.text
                            ?.toString(),
                    )
                }
            }
            assertCopy { compose.onNodeWithText("10").performClick() }
            assertCopy { input.performKeyInput { pressKey(Key.Enter) } }
            compose.openGlobalSearchSettings()
            compose.onNodeWithText("Pinned & hidden apps").assertDoesNotExist()
            compose.onNode(verticalGrid).performScrollToNode(hasText("Appearance & controls"))
            compose.onNodeWithText("Appearance & controls").performClick()
            compose.onNodeWithText("System icon shape").assertDoesNotExist()
            compose.onNode(verticalGrid).performScrollToNode(hasText("Icon size"))
            compose
                .onAllNodes(
                    SemanticsMatcher.keyIsDefined(
                        androidx.compose.ui.semantics.SemanticsActions.SetProgress,
                    ),
                ).onFirst()
                .performSemanticsAction(
                    androidx.compose.ui.semantics.SemanticsActions.SetProgress,
                ) { it(72f) }
            compose.waitForIdle()
            val data = org.json.JSONObject(
                instrument.targetContext
                    .getSharedPreferences(
                        "search_preferences",
                        android.content.Context.MODE_PRIVATE,
                    ).getString(
                        "data",
                        "{}",
                    )!!,
            )
            assertEquals(
                72,
                data.getInt("iconSize"),
            )
            compose.onNode(verticalGrid).performScrollToNode(hasText("Reset icons"))
            compose.onNodeWithText("Reset icons").performClick()
            compose.onNodeWithText("Reset").performClick()
            compose.waitForIdle()
            val reset = org.json.JSONObject(
                instrument.targetContext
                    .getSharedPreferences(
                        "search_preferences",
                        android.content.Context.MODE_PRIVATE,
                    ).getString(
                        "data",
                        "{}",
                    )!!,
            )
            assertEquals(
                60,
                reset.getInt("iconSize"),
            )
            assertEquals(
                16.8,
                reset.getDouble("iconCornerRadius"),
                0.001,
            )
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNode(hasSetTextAction()).performTextReplacement("apps: settings")
            val app = hasText("Settings") and
                SemanticsMatcher.keyIsDefined(
                    androidx.compose.ui.semantics.SemanticsActions.OnLongClick,
                )
            compose.waitUntil(5000) { compose.onAllNodes(app).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(app).performTouchInput { longClick() }
            compose.onNodeWithText("Pin in search").assertDoesNotExist()
            compose.onNodeWithText("Hide from search").assertDoesNotExist()
            compose.onNodeWithText("App info").assertIsDisplayed()
            compose.onNodeWithText("Add to Home screen").assertIsDisplayed()
            compose.onNodeWithText("Alternative names").assertIsDisplayed()
        } finally {
            compose.runOnUiThread { activity.finish() }
        }
    }
}
