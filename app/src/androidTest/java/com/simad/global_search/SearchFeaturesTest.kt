package com.simad.global_search

import android.app.SearchManager
import android.content.ComponentName
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.ViewTreeObserver
import android.view.WindowInsets
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.data.preferences.PreferencesCodec
import com.simad.global_search.platform.AppIcons
import com.simad.global_search.ui.theme.AppDimensions
import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class SearchFeaturesTest {
    @Test
    fun recreationKeepsTheSettingsPageAndUnsavedUrlDraft() {
        compose.openGlobalSearchSettings()
        compose.openSourceSettings("Web")
        compose.openSettingsRow("Add service")
        compose.onNodeWithText("Add a website").performClick()
        val draft = "https://example.com/search?q={query}"
        compose.onNode(hasSetTextAction() and hasText("Search URL")).performTextReplacement(draft)
        activity = InstrumentationRegistry.getInstrumentation().recreateSearchActivity(activity)
        compose.waitForIdle()
        compose.onNodeWithText("Add a website").assertIsDisplayed()
        compose
            .onNode(
                hasSetTextAction() and SemanticsMatcher.expectValue(
                    SemanticsProperties.EditableText,
                    AnnotatedString(draft),
                ),
            ).assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
    }

    @get:Rule val compose = createEmptyComposeRule()
    private lateinit var activity: SearchWindowActivity

    @Before
    fun launch() {
        val instrument = InstrumentationRegistry.getInstrumentation()
        activity = instrument.startActivitySync(
            Intent(
                instrument.targetContext,
                SearchWindowActivity::class.java,
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as SearchWindowActivity
    }

    @After
    fun finish() {
        compose.runOnUiThread { activity.finish() }
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun undoClearRestoresQuerySelectionAndResults() {
        val field = compose.onNode(hasSetTextAction())
        val selection = TextRange(1, 4)
        field.performTextReplacement("camera")
        field.performTextInputSelection(selection)
        val clear = compose.onNodeWithContentDescription("Clear query")
        val undo = compose.onNodeWithContentDescription("Undo clear query")
        val position = clear.fetchSemanticsNode().boundsInRoot.center
        clear.performClick()
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(""))).assertIsFocused()
        org.junit.Assert.assertEquals(position, undo.fetchSemanticsNode().boundsInRoot.center)
        undo.performClick()
        field.assertTextEquals("camera").assertIsFocused()
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, selection))
        undo.assertDoesNotExist()
        val camera = compose.onNode(hasText("Camera") and isSelected() and hasClickAction())
        compose.waitUntil(5000) { camera.isDisplayed() }
    }

    @Test
    fun undoClearExpiresAndDoesNotReturnAfterNewInput() {
        val field = compose.onNode(hasSetTextAction())
        val clear = compose.onNodeWithContentDescription("Clear query")
        val undo = compose.onNodeWithContentDescription("Undo clear query")
        field.performTextReplacement("camera")
        clear.performClick()
        undo.assertIsDisplayed()
        field.performTextInput("maps")
        undo.assertDoesNotExist()
        field.performTextClearance()
        undo.assertDoesNotExist()
        field.performTextReplacement("calendar")
        clear.performClick()
        undo.assertIsDisplayed()
        compose.mainClock.advanceTimeBy(2100)
        undo.assertDoesNotExist()
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
    }

    @Test
    fun editingAppQueriesKeepsTheEditorAndBestResultAtTheBottom() {
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement("camera")
        val camera = compose.onNode(hasText("Camera") and isSelected() and hasClickAction())
        compose.waitUntil(5000) { camera.isDisplayed() && imeVisible() }
        compose.waitForIdle()
        val editorBottom = field.fetchSemanticsNode().boundsInRoot.bottom
        val density = activity.resources.displayMetrics.density

        listOf(
            "nastroyki" to "Settings",
            "камера" to "Camera",
            "yotube" to "YouTube",
        ).forEach { (query, label) ->
            field.performTextReplacement(query)
            val result = compose.onNode(hasText(label) and isSelected() and hasClickAction())
            compose.waitUntil(5000) { result.isDisplayed() }
            field.assert(hasImeAction(androidx.compose.ui.text.input.ImeAction.Search)).assertIsFocused()
            val editor = field.fetchSemanticsNode().boundsInRoot
            val gap = editor.top - result.fetchSemanticsNode().boundsInRoot.bottom
            org.junit.Assert.assertEquals(editorBottom, editor.bottom, 2f)
            org.junit.Assert.assertEquals("Gap between result and input in pixels", 8f * density, gap, 2f)
        }
    }

    @Test
    fun recreatingSearchKeepsTheAlreadyRenderedAppIcon() {
        val component = cameraComponent()
        compose.onNode(hasSetTextAction()).performTextReplacement("camera")
        val tile = compose.onNode(hasText("Camera") and isSelected() and hasClickAction())
        compose.waitUntil(5000) { tile.isDisplayed() && AppIcons.cached(component) != null }
        val bitmap = checkNotNull(AppIcons.cached(component))
        activity = InstrumentationRegistry.getInstrumentation().recreateSearchActivity(activity)
        compose.waitUntil(5000) { tile.isDisplayed() }
        compose.onNode(hasSetTextAction()).assertTextEquals("camera")
        assertSame(bitmap, AppIcons.cached(component))
    }

    @Test
    fun calculatorAndSettingsScreenAreReachable() {
        compose.onNode(hasSetTextAction()).performTextReplacement("2+2")
        compose.waitUntil(
            5000,
        ) { compose.onAllNodesWithText("4").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("4").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithContentDescription("Copy result").assertHasClickAction().performClick()
        compose.onNodeWithContentDescription("Copied").assertIsDisplayed()
        compose.onNodeWithText("Copied").assertDoesNotExist()
        compose.openGlobalSearchSettings()
        compose.onNodeWithText("Search sources").assertIsDisplayed().performClick()
        compose.openSettingsRow("Result section order")
        compose.onAllNodesWithTag("reorder_handle", useUnmergedTree = true).onFirst().assertExists()
        repeat(3) { compose.onNodeWithContentDescription("Back").performClick() }
        compose.onNode(hasSetTextAction()).assertIsFocused()
    }

    @Test
    fun calculatorShowsAFractionAndSwitchesToUnitConversion() {
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement("1/3")
        val fractionResult = hasAnyChild(hasText("0.3333333333333333")) and hasAnyChild(hasText("1/3"))
        compose.waitUntil(5000) {
            compose.onAllNodes(fractionResult).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("123").assertIsDisplayed()
        val add = compose.onNodeWithContentDescription("More. Add calculation").fetchSemanticsNode().boundsInRoot
        val heading = compose.onNodeWithText("Calculator").fetchSemanticsNode().boundsInRoot
        val result = compose.onNode(fractionResult).fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertEquals(heading.center.y, add.center.y, activity.resources.displayMetrics.density)
        org.junit.Assert.assertTrue(heading.right <= add.left)
        val fieldRight = field.fetchSemanticsNode().boundsInRoot.right
        val edgeInset = 8 * activity.resources.displayMetrics.density
        org.junit.Assert.assertTrue(add.right in (fieldRight - edgeInset)..fieldRight)
        org.junit.Assert.assertTrue(add.bottom <= result.top)
        field.performTextReplacement("1.5 см**2 в мм**2")
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("150").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun groupedNumbersAndLongAnswersAreReadableInSearch() {
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement("10 00 00 / 2")
        compose.waitUntil(5000) { compose.onAllNodesWithText("50 000").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("50 000").assertIsDisplayed()
        field.performTextReplacement("99**50")
        val answer = java.math.BigInteger
            .valueOf(99)
            .pow(50)
            .toString()
        val display = answer
            .reversed()
            .chunked(3)
            .joinToString(" ")
            .reversed()
        compose.waitUntil(5000) {
            compose.onAllNodesWithText(display).fetchSemanticsNodes().isNotEmpty()
        }
        val full = compose.onNodeWithText(display, useUnmergedTree = true).assertIsDisplayed()
        val scientific = compose.onNodeWithText("≈ 6.05006E+99", useUnmergedTree = true).assertIsDisplayed()
        val (numberLayout, scientificLayout) = listOf(full, scientific).map { line ->
            val layouts = mutableListOf<TextLayoutResult>()
            line.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            layouts.single()
        }
        org.junit.Assert.assertEquals(FontFamily.Monospace, numberLayout.layoutInput.style.fontFamily)
        org.junit.Assert.assertEquals(FontFamily.Monospace, scientificLayout.layoutInput.style.fontFamily)
        org.junit.Assert.assertTrue(numberLayout.lineCount > 1)
        val firstDigit = numberLayout.getBoundingBox(offset = 0)
        val nextLineDigit = numberLayout.getBoundingBox(offset = numberLayout.getLineStart(lineIndex = 1))
        org.junit.Assert.assertEquals(2 * firstDigit.width, firstDigit.left - nextLineDigit.left, 1f)
        org.junit.Assert.assertTrue(
            scientific
                .fetchSemanticsNode()
                .boundsInRoot.top >= full.fetchSemanticsNode().boundsInRoot.bottom,
        )
        compose.onNodeWithContentDescription("Copy result").performClick()
        compose.onNodeWithContentDescription("Copied").assertExists()
        compose.onNodeWithText("Show full answer").assertDoesNotExist()
        field.assertTextEquals("99**50")
    }

    @Test
    fun dateCalculationHelpIsIndependentOfTheSetting() {
        compose.openGlobalSearchSettings()
        compose.openSourceSettings("Calculator & converter")
        val toggle = hasText("Date calculations") and isToggleable()
        val checked = compose.onNode(toggle).fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        compose.onNodeWithContentDescription("About Date calculations").performClick()
        val help = hasText("weekday on 2027-05-01", substring = true)
        compose.onNode(help).assertExists()
        compose.onNodeWithText("Close").performClick()
        compose.waitUntil(5000) { compose.onAllNodes(help).fetchSemanticsNodes().isEmpty() }
        org.junit.Assert.assertEquals(checked, compose.onNode(toggle).fetchSemanticsNode().config[SemanticsProperties.ToggleableState])
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun searchIsSingleLineAndExpressionsCanScrollBeyondThreeLines() {
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement("camera\nsettings")
        field.assertTextEquals("camera settings")
        val compact = field.fetchSemanticsNode().boundsInRoot.height
        val longSearch = "calendar settings contacts camera ".repeat(5).trim()
        field.performTextReplacement(longSearch)
        field.assertTextEquals(longSearch)
        field.performTextInputSelection(
            androidx.compose.ui.text
                .TextRange(longSearch.length),
        )
        val searchLayout = mutableListOf<TextLayoutResult>()
        field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(searchLayout) }
        org.junit.Assert.assertEquals(1, searchLayout.single().lineCount)
        org.junit.Assert.assertEquals(compact, field.fetchSemanticsNode().boundsInRoot.height, 1f)
        compose.onNodeWithText("123").assertDoesNotExist()

        field.performTextReplacement("a+b=5")
        val clear = compose.onNodeWithContentDescription("Clear query")
        val singleBottom = field.fetchSemanticsNode().boundsInRoot.bottom
        val clearInset = singleBottom - clear.fetchSemanticsNode().boundsInRoot.bottom
        field.performTextInputSelection(
            androidx.compose.ui.text
                .TextRange(5),
        )
        field.performKeyInput { pressKey(Key.Enter) }
        field.performTextInput("a-b=1")
        compose.waitUntil(5000) { compose.onNodeWithText("a = 3\nb = 2").isDisplayed() }
        field.assertTextContains("a+b=5\na-b=1")
        field.performTextReplacement("a+b=5\na-b=1\n2*a=6")
        val expanded = field.fetchSemanticsNode().boundsInRoot
        val threeLines = expanded.height
        org.junit.Assert.assertTrue(threeLines > compact)
        org.junit.Assert.assertEquals(clearInset, expanded.bottom - clear.fetchSemanticsNode().boundsInRoot.bottom, 1f)
        field.performTextReplacement("a+b=5\na-b=1\n2*a=6\n2*b=4")
        field.assertTextContains("2*b=4", substring = true)
        org.junit.Assert.assertEquals(threeLines, field.fetchSemanticsNode().boundsInRoot.height, 1f)
        val expressionLayout = mutableListOf<TextLayoutResult>()
        field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(expressionLayout) }
        org.junit.Assert.assertEquals(4, expressionLayout.single().lineCount)
    }

    @Test
    fun mathToolbarAppearsForDigitsWithoutFilteringOrdinaryResults() {
        val field = compose.onNode(hasSetTextAction())
        val tools = compose.onNodeWithText("123")
        field.performTextReplacement("2")
        tools.assertIsDisplayed()
        field.performTextReplacement("10 min")
        val timer = compose.onNodeWithText("Timer: 10 min")
        compose.waitUntil(5000) { timer.isDisplayed() }
        tools.assertIsDisplayed()
        field.performTextReplacement("camera")
        compose.waitUntil(5000) { compose.onNode(hasText("Camera") and hasClickAction()).isDisplayed() }
        tools.assertDoesNotExist()
        field.performTextReplacement("a+b=5")
        tools.assertIsDisplayed()
    }

    @Test
    fun calculationKeepsItsSurfaceFromErrorToAnswerAndBack() {
        val field = compose.onNode(hasSetTextAction())

        fun resultSurface(text: String): SemanticsNodeInteraction {
            val surface = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected) and hasAnyDescendant(hasText(text)))
            compose.waitUntil(5000) { surface.isDisplayed() }
            return surface
        }

        field.performTextReplacement("1/0")
        val problem = resultSurface("Division by zero").fetchSemanticsNode()
        val errorHeight = problem.size.height
        compose.onNodeWithContentDescription("Copy result").assertDoesNotExist()
        field.performTextReplacement("a=3\nb=2\nc=1")
        val system = resultSurface("a = 3\nb = 2\nc = 1").fetchSemanticsNode()
        org.junit.Assert.assertEquals(problem.id, system.id)
        org.junit.Assert.assertTrue(
            "The system measured ${system.size.height}px and the error measured ${errorHeight}px",
            system.size.height > errorHeight,
        )
        val systemText = compose.onNodeWithText("a = 3\nb = 2\nc = 1").assertHasNoClickAction()
        val resultLayout = mutableListOf<TextLayoutResult>()
        systemText.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(resultLayout) }
        org.junit.Assert.assertEquals(3, resultLayout.single().lineCount)
        compose.onNodeWithContentDescription("Copy result").assertIsEnabled().assertHasClickAction()
        field.performTextReplacement("1/0")
        val problemAgain = resultSurface("Division by zero").fetchSemanticsNode()
        org.junit.Assert.assertEquals(problem.id, problemAgain.id)
        org.junit.Assert.assertEquals(errorHeight, problemAgain.size.height)
        compose.onNodeWithContentDescription("Copy result").assertDoesNotExist()
    }

    @Test
    fun enterFromTheImeOpensTheSelectedResultInOrdinarySearch() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val launched = java.util.concurrent.atomic
            .AtomicBoolean()
        val monitor = object : android.app.Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): android.app.Instrumentation.ActivityResult? {
                if (intent.action != android.provider.Settings.ACTION_WIFI_SETTINGS) return null
                launched.set(true)
                return android.app.Instrumentation.ActivityResult(android.app.Activity.RESULT_OK, null)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            val field = compose.onNode(hasSetTextAction())
            field.performTextReplacement("wi-fi")
            compose.waitUntil(5000) { compose.onNode(hasText("Wi-Fi") and hasClickAction()).isDisplayed() }
            field.performImeAction()
            compose.waitUntil(5000) { launched.get() }
            field.assertTextEquals("wi-fi")
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test
    fun timerWithMinutesAndWithoutACommandPrefixOpensAClockTimer() {
        val started = java.util.concurrent.atomic
            .AtomicReference<Intent>()
        val monitor = object : android.app.Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): android.app.Instrumentation.ActivityResult? {
                if (intent.action != android.provider.AlarmClock.ACTION_SET_TIMER) return null
                started.set(intent)
                return android.app.Instrumentation.ActivityResult(android.app.Activity.RESULT_OK, null)
            }
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.addMonitor(monitor)
        try {
            val input = compose.onNode(hasSetTextAction())
            val timer = compose.onNodeWithText("Timer: 10 min")
            listOf("10 мин", "10 min", "timer 10").forEach { query ->
                started.set(null)
                input.performTextReplacement(query)
                compose.waitUntil(5000) { timer.isDisplayed() }
                timer.performClick()
                compose.waitUntil(5000) { started.get() != null }
                org.junit.Assert.assertEquals(600, started.get().getIntExtra(android.provider.AlarmClock.EXTRA_LENGTH, 0))
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 30)
    fun draggingTheResultsDownMovesReturnsAndDismissesTheKeyboard() {
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement("chrome")
        val result = compose.onNode(hasText("Chrome") and hasClickAction())
        compose.waitUntil(5_000) { result.isDisplayed() }

        fun editorBounds() = field.fetchSemanticsNode().boundsInRoot

        fun awaitStableKeyboard(): Rect {
            var bounds = Rect.Zero
            var stableSince = SystemClock.uptimeMillis()
            compose.waitUntil(5_000) {
                val visible = imeVisible()
                val current = editorBounds()
                val now = SystemClock.uptimeMillis()
                if (!visible || current != bounds) {
                    bounds = current
                    stableSince = now
                }
                visible && now - stableSince >= 100L
            }
            return bounds
        }

        field.performTouchInput { click() }
        val initial = awaitStableKeyboard()
        val density = activity.resources.displayMetrics.density
        val start = initial.topCenter - Offset(0f, 160f * density)
        val root = compose.onNode(isRoot() and hasAnyDescendant(hasSetTextAction()))

        fun editorMovedBy() = editorBounds().bottom - initial.bottom

        root.performTouchInput {
            down(start)
            moveTo(start + Offset(0f, 55f * density), delayMillis = 300)
        }
        try {
            compose.waitUntil(5_000) { editorMovedBy() in (24f * density)..(55f * density) }
            val moved = editorMovedBy()
            root.performTouchInput { moveTo(start + Offset(0f, 30f * density), delayMillis = 300) }
            compose.waitUntil(5_000) { moved - editorMovedBy() in (22f * density)..(28f * density) }
        } finally {
            root.performTouchInput { up() }
        }
        org.junit.Assert.assertEquals(initial.bottom, awaitStableKeyboard().bottom, 2f)
        field.assertTextEquals("chrome").assertIsFocused()

        val end = start + Offset(0f, 140f * density)
        root.performTouchInput {
            down(start)
            moveTo(end, delayMillis = 450)
        }
        try {
            compose.waitUntil(5_000) { editorMovedBy() > 96f * density }
        } finally {
            root.performTouchInput { cancel() }
        }
        org.junit.Assert.assertEquals(initial.bottom, awaitStableKeyboard().bottom, 2f)

        root.performTouchInput { swipe(start, end, durationMillis = 450) }
        compose.waitUntil(5_000) { !imeVisible() }
        field.assertTextEquals("chrome").assertIsFocused()
        field.performTouchInput { click() }
        awaitStableKeyboard()
        result.assertIsDisplayed()
        field.assertTextEquals("chrome").assertIsFocused()
    }

    @Test
    fun tappingAnExistingExpressionKeepsTheKeyboardAtTheSameHeight() {
        val search = compose.onNode(hasSetTextAction())
        search.performTextReplacement("3+4")
        val add = compose.onNodeWithContentDescription("More. Add calculation")
        compose.waitUntil(5000) { add.isDisplayed() && imeVisible() }
        add.performTouchInput { click() }
        val draft = compose.onNode(hasSetTextAction() and hasContentDescription("Expression"))
        draft.assertIsFocused().performTextReplacement("12+8")
        compose.waitUntil(5000) { compose.onNodeWithText("20").isDisplayed() && imeVisible() }
        val main = compose.onNode(hasSetTextAction() and hasText("3+4"))
        val view = activity.window.decorView
        val frames = mutableListOf<Int>()
        val observer = ViewTreeObserver.OnPreDrawListener {
            frames.add(view.rootWindowInsets?.getInsets(WindowInsets.Type.ime())?.bottom ?: 0)
            true
        }
        val keyboardHeight = compose.runOnUiThread {
            view.viewTreeObserver.addOnPreDrawListener(observer)
            view.rootWindowInsets.getInsets(WindowInsets.Type.ime()).bottom
        }
        try {
            repeat(3) {
                main.performTouchInput { click() }.assertIsFocused()
                draft.performTouchInput { click() }.assertIsFocused()
            }
            compose.waitForIdle()
        } finally {
            compose.runOnUiThread { view.viewTreeObserver.removeOnPreDrawListener(observer) }
        }
        org.junit.Assert.assertTrue("Keyboard heights were $frames", keyboardHeight > 0 && frames.isNotEmpty() && frames.all { it == keyboardHeight })
        draft.assertTextContains("12+8")
    }

    @Test
    fun anAdditionalExpressionWaitsForTheCalculatorHeadingToClear() {
        compose.onNode(hasSetTextAction()).performTextReplacement("3+4")
        val add = compose.onNode(paintedAddCalculation)
        val draft = compose.onNode(hasSetTextAction() and hasContentDescription("Expression"))
        val result = compose.onNodeWithText("7")
        compose.waitUntil(5000) { add.isDisplayed() && result.isDisplayed() && imeVisible() }
        compose.waitForIdle()

        fun fieldIsPainted(): Boolean {
            val bounds = draft.fetchSemanticsNode().boundsInRoot
            val pixels = compose.onRoot().captureToImage().toPixelMap()
            val x = bounds.center.x.toInt()
            val y = bounds.center.y.toInt()
            return pixels[x, y] != pixels[(bounds.left / 2f).toInt(), y]
        }

        val originalHeading = add.fetchSemanticsNode().boundsInRoot
        val headingTops = mutableListOf<Float>()
        compose.mainClock.autoAdvance = false
        try {
            add.performClick()
            repeat(24) {
                compose.mainClock.advanceTimeByFrame()
                val heading = add.fetchSemanticsNode().boundsInRoot
                headingTops.add(heading.top)
                if (!draft.isDisplayed() || !fieldIsPainted()) return@repeat
                val field = draft.fetchSemanticsNode().boundsInRoot
                org.junit.Assert.assertTrue("Expression painted before the header cleared", field.top >= heading.bottom - 1f)
            }
            val settledHeading = add.fetchSemanticsNode().boundsInRoot
            val settledField = draft.fetchSemanticsNode().boundsInRoot
            org.junit.Assert.assertTrue(
                "The header did not move through intermediate positions",
                headingTops.any {
                    it > settledHeading.top + 1f && it < originalHeading.top - 1f
                },
            )
            org.junit.Assert.assertTrue("The expression must occupy the header's previous slot", originalHeading.overlaps(settledField))
            org.junit.Assert.assertTrue("Expression did not paint at its destination", fieldIsPainted())
            draft.assertIsFocused()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun growingDraftKeepsItsFirstLineAndHeadingAligned() {
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement("3+4")
        val add = compose.onNode(paintedAddCalculation)
        val result = compose.onNodeWithText("7")
        compose.waitUntil(5000) { add.isDisplayed() && result.isDisplayed() && imeVisible() }
        compose.waitForIdle()
        val view = activity.window.decorView
        val imeFrames = mutableListOf<Boolean>()
        val observer = android.view.ViewTreeObserver.OnPreDrawListener {
            imeFrames.add(
                view.rootWindowInsets?.isVisible(
                    android.view.WindowInsets.Type
                        .ime(),
                ) == true,
            )
            true
        }
        compose.runOnUiThread { view.viewTreeObserver.addOnPreDrawListener(observer) }
        val expression = hasSetTextAction() and hasContentDescription("Expression")
        val draft = compose.onNode(expression)
        try {
            add.performClick()
            compose.waitUntil(5000) { compose.onAllNodes(expression and isFocused()).fetchSemanticsNodes().isNotEmpty() }
            draft.assertIsFocused()
            compose.waitForIdle()
        } finally {
            compose.runOnUiThread { view.viewTreeObserver.removeOnPreDrawListener(observer) }
        }
        org.junit.Assert.assertTrue(imeFrames.isNotEmpty() && imeFrames.all { it })
        draft.performTextReplacement("a=6")
        compose.waitUntil(5000) { compose.onNodeWithText("a = 6").isDisplayed() }

        fun answerGap(text: String): Float {
            val result = compose.onNode(hasAnyChild(hasText(text)) and hasAnyChild(hasContentDescription("Copy result for calculation 1")))
            compose.waitUntil(5000) { result.isDisplayed() }
            return result.fetchSemanticsNode().boundsInRoot.top - draft.fetchSemanticsNode().boundsInRoot.bottom
        }
        val initialAnswerGap = answerGap("a = 6")
        val close = compose.onNodeWithContentDescription("Remove calculation 1")
        val heading = compose.onNodeWithText("Calculator")

        fun gaps(): Pair<Float, Float> {
            val top = draft.fetchSemanticsNode().boundsInRoot.top
            return top - heading.fetchSemanticsNode().boundsInRoot.bottom to
                close
                    .fetchSemanticsNode()
                    .boundsInRoot.center.y - top
        }
        val initialGaps = gaps()
        val initialHeight = draft.fetchSemanticsNode().boundsInRoot.height
        compose.mainClock.autoAdvance = false
        draft.performTextReplacement("a=6\n")
        compose.mainClock.advanceTimeBy(112)
        val midHeight = draft.fetchSemanticsNode().boundsInRoot.height
        val midGaps = gaps()
        compose.mainClock.advanceTimeBy(400)
        val settledHeight = draft.fetchSemanticsNode().boundsInRoot.height
        org.junit.Assert.assertTrue(initialHeight < midHeight && midHeight < settledHeight)
        org.junit.Assert.assertEquals(initialGaps.first, midGaps.first, 2f)
        org.junit.Assert.assertEquals(initialGaps.second, midGaps.second, 2f)
        compose.mainClock.autoAdvance = true
        draft.performTextReplacement("a=6\nb=7\nc=8")
        org.junit.Assert.assertEquals(initialAnswerGap, answerGap("a = 6\nb = 7\nc = 8"), 2f)
    }

    private val paintedAddCalculation =
        hasContentDescription("More. Add calculation") and !hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility))

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun additionalCalculationKeepsTheSearchAndHasItsOwnInput() {
        val original = "3+4"
        compose.onNode(hasSetTextAction()).performTextReplacement(original)
        compose.waitUntil(5000) {
            compose.onAllNodesWithContentDescription("More. Add calculation").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("More. Add calculation").performClick()
        val draft = compose.onNode(hasSetTextAction() and hasContentDescription("Expression"))
        draft.assertIsFocused()
        val emptyDraft = draft.fetchSemanticsNode().boundsInRoot.height
        val mainInputHeight = compose
            .onNode(hasSetTextAction() and hasText(original))
            .fetchSemanticsNode()
            .boundsInRoot.height
        org.junit.Assert.assertTrue(emptyDraft <= mainInputHeight + 1f)
        draft.performTextReplacement("  1+1\n\n 2+2\n  3+3\n 4+4\n 5+5")
        draft.assertTextContains("1+1\n2+2\n3+3\n4+4\n5+5")
        val fiveLines = draft.fetchSemanticsNode().boundsInRoot.height
        org.junit.Assert.assertTrue(fiveLines > emptyDraft * 2)
        draft.performTextReplacement("")
        compose.onNodeWithContentDescription("More operators").performClick()
        compose.onNodeWithText("√").performClick()
        draft.assertTextContains("sqrt()")
        org.junit.Assert.assertEquals(
            androidx.compose.ui.text
                .TextRange(5),
            draft.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.TextSelectionRange],
        )
        draft.performTextReplacement("1,5 см**2 в мм**2")
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("150 mm²").fetchSemanticsNodes().isNotEmpty()
        }
        draft.performTextReplacement("a+b=5")
        draft.performTextInputSelection(
            androidx.compose.ui.text
                .TextRange(5),
        )
        draft.performKeyInput { pressKey(Key.Enter) }
        draft.performTextInput("a-b=1")
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("a = 3\nb = 2").fetchSemanticsNodes().isNotEmpty()
        }
        InstrumentationRegistry.getInstrumentation().captureReleaseScreen("calculator-expression")
        compose.onNode(hasSetTextAction() and hasText(original)).assertTextEquals(original)
        activity = InstrumentationRegistry.getInstrumentation().recreateSearchActivity(activity)
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("a = 3\nb = 2").fetchSemanticsNodes().isNotEmpty()
        }
        draft.assertTextContains("a+b=5\na-b=1")
        compose.onNodeWithContentDescription("Remove calculation 1").performClick()
        compose.onNodeWithText(activity.getString(R.string.discard_draft)).performClick()
        compose.waitUntil(5000) {
            compose.onAllNodes(hasSetTextAction() and hasContentDescription("Expression")).fetchSemanticsNodes().isEmpty()
        }
        compose.onNode(hasSetTextAction()).assertTextEquals(original)
    }

    @Test
    fun additionalExpressionsKeepIndependentAnswersAndAllowEightFields() {
        val search = "2+3"
        compose.onNode(hasSetTextAction()).performTextReplacement(search)
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val expression = hasSetTextAction() and hasContentDescription("Expression")
        val adding = hasContentDescription("More. Add calculation")
        val add = compose.onNode(adding)
        compose.waitUntil(5000) { add.isDisplayed() && imeVisible() }
        add.assertTextContains(activity.getString(R.string.more_results), substring = false)

        fun reveal(matcher: SemanticsMatcher) = compose.onNode(matcher).also { node ->
            if (!node.isDisplayed()) grid.performScrollToNode(matcher)
            node.assertIsDisplayed()
        }

        fun draft(number: Int) = expression and hasText("$number*17")

        for (number in 1..8) {
            reveal(adding).assertIsEnabled().performClick()
            val focused = compose.onNode(expression and isFocused())
            compose.waitUntil(5000) { focused.isDisplayed() && imeVisible() }
            focused.performTextReplacement("$number*17")
            focused.assertTextContains("$number*17", substring = false)
        }
        add.assertDoesNotExist()
        compose.onNodeWithContentDescription("Collapse calculation").assertDoesNotExist()

        val clipboard = activity.getSystemService(android.content.ClipboardManager::class.java)
        for (number in listOf(1, 8)) {
            reveal(draft(number))
            val answer = (number * 17).toString()
            val copyResult = hasContentDescription("Copy result for calculation $number") and hasParent(hasAnyChild(hasText(answer)))
            compose.waitUntil(5000) { compose.onNode(copyResult).isDisplayed() }
            compose.onNode(copyResult).performClick()
            compose.runOnIdle {
                org.junit.Assert.assertEquals(
                    answer,
                    clipboard.primaryClip
                        ?.getItemAt(0)
                        ?.text
                        ?.toString(),
                )
            }
        }

        reveal(draft(4))
        compose.onNodeWithContentDescription("Remove calculation 4").performClick()
        compose.onNodeWithText(activity.getString(R.string.discard_draft)).performClick()
        compose.waitUntil(5000) { compose.onAllNodes(draft(4)).fetchSemanticsNodes().isEmpty() }
        reveal(adding).assertIsEnabled()

        activity = InstrumentationRegistry.getInstrumentation().recreateSearchActivity(activity)
        for (number in (1..8).filter { it != 4 }) reveal(draft(number)).assertTextContains("$number*17")
        reveal(adding).performClick()
        compose.waitUntil(5000) { compose.onNode(expression and isFocused()).isDisplayed() && imeVisible() }
        add.assertDoesNotExist()
        compose.onNode(hasSetTextAction() and hasText(search)).assertTextEquals(search)
    }

    @Test
    fun emptySearchKeepsTheQueryWithoutSourceFilters() {
        val query = "apps: zzznoopqqzz"
        val input = compose.onNode(hasSetTextAction())
        input.performTextReplacement(query)
        compose.waitUntil(5000) { compose.onNodeWithText("Nothing found").isDisplayed() }
        input.assertTextEquals(query)
        compose.onNodeWithContentDescription("Choose a source").assertDoesNotExist()
        val notice = compose.onNodeWithText("Nothing found")
        val initial = notice.fetchSemanticsNode()
        val bounds = initial.boundsInRoot
        for (next in listOf(query + "a", query + "ab", query)) {
            input.performTextReplacement(next)
            compose.waitUntil(5000) { notice.isDisplayed() }
            val shown = notice.fetchSemanticsNode()
            org.junit.Assert.assertEquals(bounds, shown.boundsInRoot)
        }
    }

    @Test
    fun settingsScreenScrollsToOptionalAccess() {
        compose.onNode(hasSetTextAction()).performTextReplacement("app settings")
        compose.waitUntil(5000) { compose.onNode(globalSearchSettingsCard).isDisplayed() }
        compose.openGlobalSearchSettings()
        compose.waitUntil(5000) { !imeVisible() }
        compose.waitForIdle()
        val grid = compose.onNode(hasScrollAction())
        val top = grid.fetchSemanticsNode().boundsInRoot.top
        val first = compose.onNodeWithText("Search sources").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(first.top - top < 16 * activity.resources.displayMetrics.density)
        compose.openSourceSettings("Files")
        compose.waitUntil(5000) { compose.onNodeWithText("Where to search for files").isDisplayed() }
        compose.openSettingsRow("Manage folders")
        compose.onNodeWithText("Add a folder").assertIsDisplayed()
        repeat(4) { compose.onNodeWithContentDescription("Back").performClick() }
        compose.onNode(hasSetTextAction()).assertIsFocused()
    }

    @Test
    fun theAliasEditorOpenedFromSearchReturnsOnSystemBack() {
        val query = "apps: settings"
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement(query)
        val app = hasText("Settings") and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)
        compose.waitUntil(timeoutMillis = 5000) { compose.onNode(app).isDisplayed() }
        compose.onNode(app).performTouchInput { longClick() }
        compose.onNodeWithText("Alternative names").performClick()
        val done = compose.onNodeWithText("Done")
        compose.waitUntil(timeoutMillis = 5000) { done.isDisplayed() && imeVisible() }
        field.assertIsFocused()

        hideIme()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)

        compose.waitUntil(timeoutMillis = 5000) { field.isDisplayed() && imeVisible() }
        field.assertTextEquals(query).assertIsFocused()
        compose.onNodeWithText("Alternative names").assertDoesNotExist()
    }

    @Test
    fun predictiveBackFromAliasesPreservesInputUntilCommit() = withAliases("com.android.settings", emptyList()) {
        val query = "apps: settings"
        compose.onNode(hasSetTextAction()).performTextReplacement(query)
        val app = hasText("Settings") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        compose.waitUntil(5000) { compose.onNode(app).isDisplayed() }
        compose.onNode(app).performTouchInput { longClick() }
        compose.onNodeWithText("Alternative names").performClick()
        compose.onNode(hasSetTextAction()).assertIsFocused().performTextReplacement("  preserved  ")
        val alias = compose.onNode(hasSetTextAction() and hasText("  preserved  "))
        val search = compose.onNode(hasSetTextAction() and hasText(query))
        val done = compose.onNodeWithText("Done")
        val selection = TextRange(2, 5)
        alias.performTextInputSelection(selection)
        val aliasSelection = SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, selection)

        fun preview(keyboardVisible: Boolean) {
            compose.runOnUiThread {
                activity.onBackPressedDispatcher.dispatchOnBackStarted(
                    androidx.activity.BackEventCompat(0f, 1000f, 0f, androidx.activity.BackEventCompat.EDGE_LEFT),
                )
                activity.onBackPressedDispatcher.dispatchOnBackProgressed(
                    androidx.activity.BackEventCompat(360f, 1000f, 0.6f, androidx.activity.BackEventCompat.EDGE_LEFT),
                )
            }
            compose.waitUntil(5000) { search.isDisplayed() }
            search.assertIsNotFocused()
            alias.assertIsFocused().assert(aliasSelection)
            org.junit.Assert.assertEquals(keyboardVisible, imeVisible())
        }

        compose.waitUntil(5000) { imeVisible() }
        preview(keyboardVisible = true)
        compose.runOnUiThread { activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
        search.assertDoesNotExist()
        alias.assertIsFocused().assert(aliasSelection)
        org.junit.Assert.assertTrue(imeVisible())

        hideIme()
        done.assertIsDisplayed()
        preview(keyboardVisible = false)
        compose.runOnUiThread { activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
        search.assertDoesNotExist()
        alias.assertIsFocused().assert(aliasSelection)
        org.junit.Assert.assertFalse(imeVisible())

        preview(keyboardVisible = false)
        compose.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(5000) { search.isDisplayed() && imeVisible() }
        search.assertIsFocused().assertTextEquals(query)
        done.assertDoesNotExist()
        waitForSavedAliases("com.android.settings", listOf("preserved"))
    }

    @Test
    fun deepSettingSearchRestoresItsParentStack() {
        val query = "settings: event colors"
        val input = compose.onNode(hasSetTextAction())
        input.performTextReplacement(query)
        val result = compose.onNode(hasText("Event colors") and hasText("Global Search") and hasClickAction())
        compose.waitUntil(5000) { result.isDisplayed() }
        result.performClick()
        compose.onNodeWithText("Calendar").assertIsDisplayed()
        compose.onNodeWithText("Event colors").assertIsDisplayed()

        activity = InstrumentationRegistry.getInstrumentation().recreateSearchActivity(activity)
        compose.onNodeWithText("Calendar").assertIsDisplayed()
        compose.onNodeWithText("Event colors").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Calendar").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Search sources").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        input.assertTextEquals(query)
    }

    @Test
    fun theAliasPickerOpenedFromASettingsResultReturnsToTheSameQuery() {
        val query = "settings: user aliases"
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement(query)
        val result = compose.onNode(hasText("User aliases") and hasText("Global Search") and hasClickAction())
        compose.waitUntil(timeoutMillis = 5000) { result.isDisplayed() }
        result.performClick()
        compose.onNodeWithText("User aliases").assertIsDisplayed().performClick()
        compose.onNodeWithText("Find an app").assertIsDisplayed()
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Alternative names").assertIsDisplayed()
        compose.waitUntil(timeoutMillis = 5000) { imeVisible() }
        field.assertIsFocused()
        hideIme()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)

        compose.onNodeWithText("Find an app").assertIsDisplayed()

        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)

        compose.onNodeWithText("User aliases").assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)

        repeat(2) { compose.onNodeWithContentDescription("Back").performClick() }
        compose.waitUntil(timeoutMillis = 5000) { field.isDisplayed() && imeVisible() }
        field.assertTextEquals(query).assertIsFocused()
    }

    @Test
    fun aliasDoneReturnsHomeWithTheKeyboardOpen() = withAliases("com.android.chrome", emptyList()) {
        val app = hasText("Chrome") and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)
        compose.waitUntil(5000) { compose.onNode(app).isDisplayed() }
        compose.onNode(app).performTouchInput { longClick() }
        compose.onNodeWithText("Alternative names").performClick()
        compose.waitUntil(5000) { imeVisible() }
        compose.onNode(hasSetTextAction()).assertIsFocused()
        compose.onNodeWithText("Done").performTouchInput { click() }
        compose.waitUntil(5000) { compose.onNode(app).isDisplayed() && imeVisible() }
    }

    @Test
    fun aliasBackClosesEditorAfterKeyboardIsDismissed() = withAliases("com.android.chrome", emptyList()) {
        val app = hasText("Chrome") and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)
        compose.waitUntil(5000) { compose.onNode(app).isDisplayed() }
        compose.onNode(app).performTouchInput { longClick() }
        compose.onNodeWithText("Alternative names").performClick()
        compose.onNode(hasSetTextAction()).performClick().performTextReplacement("map")
        compose.waitUntil(5000) { imeVisible() }
        hideIme()
        compose.onNodeWithContentDescription("Back").performTouchInput { click() }
        compose.waitUntil(5000) { compose.onNode(app).isDisplayed() }
    }

    @Test
    fun aliasBackReturnsToPickerAfterKeyboardIsDismissed() = withAliases("com.android.chrome", emptyList()) {
        compose.openGlobalSearchSettings()
        compose.openSourceSettings("Apps")
        compose.openSettingsRow("User aliases")
        compose.onNodeWithText("Chrome").performClick()
        compose.onNode(hasSetTextAction()).performClick().performTextReplacement("map")
        compose.waitUntil(5000) { imeVisible() }
        hideIme()
        compose.onNodeWithContentDescription("Back").performTouchInput { click() }
        val picker = compose.onNodeWithText("Find an app")
        val editor = compose.onAllNodesWithText("Alternative names")
        compose.waitUntil(5000) { picker.isDisplayed() && editor.fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun aliasButtonsKeepTheKeyboardVisibleAfterWarmLaunch() = withAliases("com.android.settings", emptyList()) {
        val query = "apps: settings"
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.startActivity(
            Intent(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
                .setClass(context, SearchActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(SearchManager.QUERY, query),
        )
        val search = compose.onNode(hasSetTextAction())
        val app = hasText("Settings") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        compose.waitUntil(5000) { compose.onNode(app).isDisplayed() && imeVisible() }
        search.assertTextEquals(query)
        compose.runOnIdle { org.junit.Assert.assertEquals(query, activity.intent.getStringExtra(SearchManager.QUERY)) }

        val done = compose.onNodeWithText("Done")
        val back = compose.onNodeWithContentDescription("Back")
        val view = activity.window.decorView
        val keyboardFrames = mutableListOf<Int>()
        val observer = ViewTreeObserver.OnPreDrawListener {
            keyboardFrames.add(view.rootWindowInsets?.getInsets(WindowInsets.Type.ime())?.bottom ?: 0)
            true
        }
        compose.runOnUiThread { view.viewTreeObserver.addOnPreDrawListener(observer) }
        try {
            for (close in listOf(done, back)) {
                compose.onNode(app).performTouchInput { longClick() }
                compose.onNodeWithText("Alternative names").performClick()
                compose.waitUntil(5000) { done.isDisplayed() && imeVisible() }
                compose.onNode(hasSetTextAction()).assertIsFocused()
                close.performTouchInput { click() }
                compose.waitUntil(5000) { compose.onAllNodesWithText("Alternative names").fetchSemanticsNodes().isEmpty() && imeVisible() }
                search.assertTextEquals(query).assertIsFocused()
            }
        } finally {
            compose.runOnUiThread { view.viewTreeObserver.removeOnPreDrawListener(observer) }
        }
        org.junit.Assert.assertTrue("Keyboard heights were $keyboardFrames", keyboardFrames.isNotEmpty() && keyboardFrames.all { it > 0 })
    }

    @Test
    fun aliasImeNextKeepsKeyboardOpenAndDoneReturnsToSearch() = withAliases("com.android.settings", emptyList()) {
        val query = "apps: settings"
        compose.onNode(hasSetTextAction()).performTextReplacement(query)
        val app = hasText("Settings") and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)
        compose.waitUntil(5000) { compose.onNode(app).isDisplayed() }
        compose.onNode(app).performTouchInput { longClick() }
        compose.onNodeWithText("Alternative names").performClick()
        val field = compose.onNode(hasSetTextAction())
        field.assertIsFocused().performTextReplacement("  map  ")
        compose.onNode(hasSetTextAction() and SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("  map  "))).performImeAction()
        val empty = compose.onNode(hasSetTextAction() and SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        empty.assertIsFocused()
        org.junit.Assert.assertTrue(imeVisible())
        compose.onNodeWithText("Done").performClick()
        compose.onNode(hasSetTextAction()).assertTextEquals(query)
        waitForSavedAliases("com.android.settings", listOf("map"))
    }

    @Test
    fun longPressAddsMultipleNamesAndPreservesExistingAliases() = withAliases("com.android.settings", listOf("Existing name")) {
        compose.onNode(hasSetTextAction()).performTextReplacement("settings")
        val app = hasText("Settings") and
            SemanticsMatcher.keyIsDefined(
                androidx.compose.ui.semantics.SemanticsActions.OnLongClick,
            )
        compose.waitUntil(5000) { compose.onAllNodes(app).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(5000) { imeVisible() }
        val before = compose.onNode(app).fetchSemanticsNode().boundsInRoot
        compose.onNode(app).performTouchInput { longClick() }
        compose.onNodeWithText("App info").assertIsDisplayed()
        compose.onNodeWithText("Add to Home screen").assertIsDisplayed()
        compose.waitForIdle()
        org.junit.Assert.assertTrue(imeVisible())
        org.junit.Assert.assertEquals(
            before,
            compose.onNode(app).fetchSemanticsNode().boundsInRoot,
        )
        compose.onNode(hasSetTextAction()).assertIsFocused()
        compose.onNodeWithText("Alternative names").performClick()

        fun fieldMatcher(value: String) = hasSetTextAction() and
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(value))

        fun field(value: String) = compose.onNode(fieldMatcher(value))

        val zeta = "zzglobalzeta"
        val alpha = "zzglobalalpha"
        field("").assertIsFocused().performTextReplacement("  $zeta  ")
        activity = InstrumentationRegistry.getInstrumentation().recreateSearchActivity(activity)
        compose.waitForIdle()
        field("  $zeta  ").assertIsDisplayed()
        field("").performClick().performTextReplacement(alpha)
        field("").assertIsDisplayed()
        org.junit.Assert.assertTrue(
            field("  $zeta  ").fetchSemanticsNode().boundsInRoot.top <
                field(alpha).fetchSemanticsNode().boundsInRoot.top,
        )
        compose.onNodeWithContentDescription("Back").performClick()
        listOf(zeta, alpha).forEach { name ->
            compose.onNode(hasSetTextAction()).performTextReplacement(name)
            compose.waitUntil(5000) { compose.onAllNodes(app).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(app).assertIsDisplayed()
        }

        compose.onNode(app).performTouchInput { longClick() }
        compose.onNodeWithText("Alternative names").performClick()
        field("Existing name").assertExists()
        org.junit.Assert.assertTrue(
            field(alpha).fetchSemanticsNode().boundsInRoot.top <
                field(zeta).fetchSemanticsNode().boundsInRoot.top,
        )

        fun removeName(
            value: String,
            position: Int,
        ) {
            compose
                .onNode(
                    hasContentDescription("Remove field $position") and hasAnyAncestor(fieldMatcher(value)),
                    useUnmergedTree = true,
                ).performTouchInput { click() }
        }
        field("").assertIsFocused()
        val selection = TextRange(2, 4)
        field(alpha).performTouchInput { click() }.performTextInputSelection(selection)
        removeName("Existing name", 1)
        field("Existing name").assertDoesNotExist()
        field(alpha).assertIsFocused().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, selection),
        )
        field(zeta).assertIsDisplayed()
        field("").assertIsDisplayed()
        org.junit.Assert.assertTrue(imeVisible())
        val caret = TextRange(3)
        field(alpha).performTextInputSelection(caret)
        hideIme()
        val done = compose.onNodeWithText("Done")
        val root = compose.onNode(isRoot() and hasAnyDescendant(hasText("Done")))
        val bottomInset = compose.runOnUiThread {
            ViewCompat
                .getRootWindowInsets(activity.window.decorView)
                ?.getInsets(WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout())
                ?.bottom ?: 0
        }
        val spacing = AppDimensions.BottomSpacing.value * activity.resources.displayMetrics.density
        compose.waitUntil(5000) {
            val bottom = root.fetchSemanticsNode().boundsInRoot.bottom - bottomInset - spacing
            kotlin.math.abs(done.fetchSemanticsNode().boundsInRoot.bottom - bottom) <= 1f
        }
        removeName("", 3)
        field("").assertDoesNotExist()
        field(alpha).assertIsFocused().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, caret),
        )
        org.junit.Assert.assertFalse(imeVisible())
        done.performClick()
        compose.onNode(hasSetTextAction()).assertIsFocused()
        waitForSavedAliases("com.android.settings", listOf(alpha, zeta))
    }

    @Test
    fun aliasFocusMovesToTheEndAndOnlyFollowsDeletionToAnEmptyField() = withAliases("com.android.settings", listOf("Alpha", "Beta", "Gamma")) {
        compose.onNode(hasSetTextAction()).performTextReplacement("apps: settings")
        val app = hasText("Settings") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        compose.waitUntil(5000) { compose.onNode(app).isDisplayed() }
        compose.onNode(app).performTouchInput { longClick() }
        compose.onNodeWithText("Alternative names").performClick()

        fun field(text: String) = compose.onNode(
            hasSetTextAction() and SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(text)),
        )

        fun removeName(text: String) {
            field(text).performTouchInput { click(Offset(width - 24.dp.toPx(), centerY)) }
        }

        field("").assertIsFocused()
        field("Beta").performTouchInput { click() }.performTextInputSelection(TextRange(1, 2))
        field("Alpha").performTouchInput { click() }.performImeAction()
        field("Beta").assertIsFocused().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(4)),
        )

        removeName("Beta")
        field("Beta").assertDoesNotExist()
        field("Gamma").assertIsNotFocused()
        field("").assertIsFocused()
        removeName("")
        field("").assertDoesNotExist()
        field("Alpha").assertIsNotFocused()
        field("Gamma").assertIsNotFocused()
        compose.onNodeWithText("Add an alternative name").assertIsDisplayed().performClick()
        field("").assertIsFocused()
    }

    @Test
    fun newAliasFollowsTheFocusedFieldWhenTheEditorFillsTheScreen() = withAliases(cameraComponent().packageName, emptyList()) {
        compose.openGlobalSearchSettings()
        compose.openSourceSettings("Apps")
        compose.openSettingsRow("User aliases")
        compose.onNodeWithText("Camera").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Find an app").fetchSemanticsNodes().isEmpty() }
        compose.waitForIdle()

        val emptyField = compose.onNode(
            hasSetTextAction() and SemanticsMatcher.expectValue(
                SemanticsProperties.EditableText,
                AnnotatedString(""),
            ),
        )
        val names = (1..12).map { "Long list alias $it" }
        val done = compose.onNodeWithText("Done")
        val minHeight = 55 * activity.resources.displayMetrics.density
        emptyField.performClick()
        compose.waitUntil(5000) { imeVisible() }
        names.forEach { name ->
            emptyField.performClick().performTextReplacement(name)
            compose.waitUntil(
                conditionDescription = "the empty field is at least 55 dp high and above Done after adding $name",
                timeoutMillis = 5000,
            ) {
                if (!emptyField.isDisplayed() || !done.isDisplayed()) {
                    false
                } else {
                    val field = emptyField.fetchSemanticsNode().boundsInRoot
                    field.height >= minHeight && field.bottom <= done.fetchSemanticsNode().boundsInRoot.top
                }
            }
        }
        names.asReversed().forEach { name ->
            val field = hasSetTextAction() and SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(name))
            compose.onNode(hasScrollAction()).performScrollToNode(field)
            compose.onNode(field).performTextReplacement("")
        }
        compose.onNodeWithContentDescription("Back").performClick()
    }

    @Test
    fun aliasAppPickerKeepsSearchAtTheBottomAndRestoresTheFilter() {
        compose.openGlobalSearchSettings()
        compose.openSourceSettings("Apps")
        compose.openSettingsRow("User aliases")
        val field = compose.onNode(hasSetTextAction())
        field.performClick().performTextReplacement("com.android.settings")
        val app = compose.onNodeWithText("Settings").assertIsDisplayed()
        val gap = field.fetchSemanticsNode().boundsInRoot.top - app.fetchSemanticsNode().boundsInRoot.bottom
        val density = activity.resources.displayMetrics.density
        val fontScale = activity.resources.configuration.fontScale
            .coerceIn(1f, 2f)
        org.junit.Assert.assertEquals(AppDimensions.BottomSpacing.value * density / fontScale, gap, 1f)
        app.performClick()
        compose.onNodeWithText("Alternative names").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        field.assertTextContains("com.android.settings")
        compose.onNodeWithText("Settings").assertIsDisplayed()
    }

    @Test
    fun homeSettingsAreInTheirOwnSectionAndUseFullScreenBackNavigation() {
        compose.waitUntil(5000) { imeVisible() }
        compose.waitForIdle()
        compose.onNode(hasText("Settings") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertIsDisplayed()
        val input = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        val settings = compose
            .onNode(globalSearchSettingsCard and hasText("Open search settings"))
            .fetchSemanticsNode()
            .boundsInRoot
        org.junit.Assert.assertEquals(
            input.center.x + AppDimensions.ItemGap.value * activity.resources.displayMetrics.density / 2,
            settings.left,
            1f,
        )
        org.junit.Assert.assertEquals(
            input.right,
            settings.right,
            1f,
        )
        org.junit.Assert.assertTrue(settings.bottom < input.top)
        val app = SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.OnLongClick) and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button)
        compose.waitUntil(5000) { compose.onAllNodes(app).fetchSemanticsNodes().size == 8 }
        val nodes = compose.onAllNodes(app).fetchSemanticsNodes()
        val cells = compose.runOnIdle { nodes.map { it.boundsInRoot } }
        Log.i(
            "GridGeometry",
            cells.joinToString(),
        )
        org.junit.Assert.assertEquals(
            8,
            cells.size,
        )
        compose.onNodeWithText("Commands").assertDoesNotExist()
        val bottom = cells.maxOf { it.bottom }
        val bottomRow = cells
            .filter {
                kotlin.math.abs(
                    it.bottom - bottom,
                ) < 1f
            }.sortedBy { it.left }
        org.junit.Assert.assertEquals(
            4,
            bottomRow.size,
        )
        org.junit.Assert.assertTrue(
            bottomRow.zipWithNext().all { (left, right) ->
                left.right <=
                    right.left
            },
        )
        val firstCell = bottomRow.first { cell ->
            cells.any {
                it.bottom < cell.top && kotlin.math.abs(it.center.x - cell.center.x) < 1f
            }
        }
        val upper = cells.first {
            it.bottom < firstCell.top &&
                kotlin.math.abs(it.center.x - firstCell.center.x) < 1f
        }
        val horizontal = bottomRow[1].left - bottomRow[0].right
        val vertical = firstCell.top - upper.bottom
        org.junit.Assert.assertEquals(
            horizontal,
            vertical,
            2f,
        )
        compose.onNodeWithText("Find\nanything.").assertDoesNotExist()
        compose
            .onNodeWithText(
                "Local search",
                substring = true,
            ).assertDoesNotExist()
        compose.openGlobalSearchSettings()
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.openSourceSettings("Apps")
        compose.openSettingsRow("User aliases")
        val filter = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        val back = compose.onNodeWithContentDescription("Back").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(filter.top > back.bottom)
        val appGrid = compose.onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(filter.center.y > appGrid.center.y)
        compose.onNodeWithText("Done").assertDoesNotExist()
        androidx.test.espresso.Espresso
            .pressBack()
        compose.onNodeWithText("User aliases").assertIsDisplayed()
        repeat(3) { compose.onNodeWithContentDescription("Back").performClick() }
        compose.onNode(hasSetTextAction()).assertIsFocused()
    }

    @Test
    fun commandColumnsDefaultToTwoAndRememberOne() {
        compose.openGlobalSearchSettings()
        compose.openSettingsRow("Search sources")
        compose.openSettingsRow("Commands")
        val commands = hasText("Two columns for commands")
        val commandColumns = compose.onNode(commands)
        compose.onNode(hasScrollAction()).performScrollToNode(commands)
        commandColumns.assertIsOn().performClick().assertIsOff()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.openSettingsRow("Commands")
        compose.onNode(hasScrollAction()).performScrollToNode(commands)
        commandColumns.assertIsOff().performClick().assertIsOn()
    }

    @Test
    fun bestAppMovesToChosenHandAndPreferenceIsStored() {
        fun savedLeftHanded(): Boolean {
            val data = activity
                .getSharedPreferences(
                    "search_preferences",
                    android.content.Context.MODE_PRIVATE,
                ).getString("data", null)
            return org.json.JSONObject(data ?: "{}").optBoolean("leftHanded")
        }

        if (savedLeftHanded()) {
            compose.openGlobalSearchSettings()
            compose.openSettingsRow("Appearance & controls")
            compose.openSettingsRow("Left-handed mode")
            compose.waitUntil(5000) { !savedLeftHanded() }
            repeat(2) { compose.onNodeWithContentDescription("Back").performClick() }
        }
        compose.onNode(hasSetTextAction()).performTextReplacement("settings")
        val app = hasText("Settings") and
            SemanticsMatcher.keyIsDefined(
                androidx.compose.ui.semantics.SemanticsActions.OnLongClick,
            )
        compose.waitUntil(5000) { compose.onAllNodes(app).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(5000) { imeVisible() }
        compose.waitForIdle()
        val right = compose.onNode(app).fetchSemanticsNode().boundsInRoot
        val input = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(right.center.x > input.center.x)
        InstrumentationRegistry.getInstrumentation().captureReleaseScreen("right-hand")
        val clear = compose
            .onNodeWithContentDescription(
                "Clear query",
            ).fetchSemanticsNode()
            .boundsInRoot
        org.junit.Assert.assertEquals(
            clear.top - input.top,
            input.right - clear.right,
            2f,
        )
        org.junit.Assert.assertEquals(
            clear.top - input.top,
            input.bottom - clear.bottom,
            2f,
        )
        compose.openGlobalSearchSettings()
        compose.openSettingsRow("Appearance & controls")
        compose.openSettingsRow("Left-handed mode")
        compose.waitUntil(5000) { savedLeftHanded() }
        repeat(2) { compose.onNodeWithContentDescription("Back").performClick() }
        compose.waitUntil(5000) {
            imeVisible() &&
                compose
                    .onAllNodes(
                        hasSetTextAction(),
                    ).fetchSemanticsNodes()
                    .singleOrNull()
                    ?.boundsInRoot
                    ?.bottom
                    ?.let {
                        kotlin.math.abs(it - input.bottom) < 2f
                    } == true &&
                compose.onAllNodes(app).fetchSemanticsNodes().isNotEmpty()
        }
        val left = compose.onNode(app).fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(left.center.x < input.center.x)
        InstrumentationRegistry.getInstrumentation().captureReleaseScreen("left-hand")
        org.junit.Assert.assertEquals(
            right.bottom,
            left.bottom,
            2f,
        )
        compose.openGlobalSearchSettings()
        compose.openSettingsRow("Appearance & controls")
        compose.openSettingsRow("Left-handed mode")
        compose.waitUntil(5000) { !savedLeftHanded() }
        repeat(2) { compose.onNodeWithContentDescription("Back").performClick() }
    }

    @Test
    fun addsAndRemovesMultipleSearchWebsites() {
        compose.openGlobalSearchSettings()
        compose.openSourceSettings("Web")
        val websites = listOf(
            uniqueServiceTitle("Test dictionary") to "https://dictionary.example/?q={query}",
            uniqueServiceTitle("Test wiki") to "https://wiki.example/?q={query}",
        )
        for ((name, url) in websites) {
            compose.openSettingsRow("Add service")
            compose.onNodeWithText("Add a website").performClick()
            compose.onNode(hasSetTextAction() and hasText("Name")).performTextReplacement(name)
            compose.onNode(hasSetTextAction() and hasText("Search URL")).performTextReplacement(url)
            compose.onNodeWithText("Save").performClick()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(name))
            compose.onNodeWithText(name).assertIsDisplayed()
            compose.onNode(hasContentDescription(name) and isToggleable()).assertDoesNotExist()
        }
        for ((index, website) in websites.withIndex()) {
            val (name, _) = website
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(name))
            if (index == 0) {
                compose.onNodeWithText(name).performClick()
            } else {
                compose.onNodeWithContentDescription("Edit $name").performClick()
            }
            val delete = hasText("Delete") and hasClickAction()
            compose.onNode(delete and !hasAnyAncestor(isDialog())).performClick()
            compose.onNodeWithText("Delete $name from search services?").assertIsDisplayed()
            compose.onNode(delete and hasAnyAncestor(isDialog())).performClick()
            compose.waitUntil(timeoutMillis = 5000) { compose.onNodeWithText("Web").isDisplayed() }
            compose.onNodeWithText(name).assertDoesNotExist()
        }
        compose.openSettingsRow("Previously added")
        val restored = websites.first().first
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToNode(hasText(restored))
        compose.onNodeWithText(restored).performClick()
        compose.onNodeWithText("Restore").assertIsEnabled().performClick()
        compose.waitUntil(5000) { compose.onNodeWithText("Previously added").isDisplayed() }
        compose.onNodeWithText(restored).assertDoesNotExist()
        val forgotten = websites.last().first
        forgetPreviousSearchService(forgotten)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText(restored).assertIsDisplayed()
        deleteActiveSearchService(restored)
        compose.openSettingsRow("Previously added")
        forgetPreviousSearchService(restored)
    }

    @Test
    fun customAppServiceCopiesTheQueryBeforeOpeningTheSelectedApp() {
        val name = "Settings"
        val query = "sample text & 42"
        compose.openGlobalSearchSettings()
        compose.openSourceSettings("Web")
        compose.openSettingsRow("Add service")
        compose.onNodeWithText("Add an app").performClick()
        compose.onNodeWithText("Save").assertDoesNotExist()
        compose.waitUntil(timeoutMillis = 5000) { compose.onNodeWithText("Find an app").isDisplayed() }
        val camera = cameraComponent()
        compose.onNode(hasSetTextAction()).performTextReplacement(camera.packageName)
        activity = InstrumentationRegistry.getInstrumentation().recreateSearchActivity(activity)
        compose.onNode(hasSetTextAction()).assertTextContains(camera.packageName)
        compose.onNode(hasText("Camera") and hasClickAction()).performClick()
        compose.onNodeWithText("Add an app").assertIsDisplayed()
        compose.onNodeWithText("Save").assertDoesNotExist()
        activity = InstrumentationRegistry.getInstrumentation().recreateSearchActivity(activity)
        compose.onNodeWithText("Add an app").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Camera"))
        compose.onNodeWithText("Camera").performClick()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("Camera").assertIsDisplayed()
        compose.onNodeWithText("Choose an app").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("com.android.settings")
        compose.onNodeWithText(name).performClick()
        compose.onNodeWithText(name).assertIsDisplayed()
        activity = InstrumentationRegistry.getInstrumentation().recreateSearchActivity(activity)
        compose.onNodeWithText(name).assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Camera").assertDoesNotExist()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(name))
        compose.onNodeWithText(name).assertIsDisplayed()
        activity = InstrumentationRegistry.getInstrumentation().recreateSearchActivity(activity)
        compose.onNodeWithText(name).assertIsDisplayed()
        repeat(3) { compose.onNodeWithContentDescription("Back").performClick() }
        compose.onNode(hasSetTextAction()).performTextReplacement(query)

        val clipboard = activity.getSystemService(android.content.ClipboardManager::class.java)
        val originalClip = compose.runOnIdle { clipboard.primaryClip }
        var copiedAtLaunch: String? = null
        val monitor = object : android.app.Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): android.app.Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_MAIN || intent.component?.packageName != "com.android.settings") {
                    return null
                }
                copiedAtLaunch = clipboard.primaryClip
                    ?.getItemAt(0)
                    ?.text
                    ?.toString()
                return android.app.Instrumentation.ActivityResult(android.app.Activity.RESULT_OK, null)
            }
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.addMonitor(monitor)
        try {
            showWebService(name).performClick()
            org.junit.Assert.assertEquals(query, copiedAtLaunch)
        } finally {
            instrumentation.removeMonitor(monitor)
            if (copiedAtLaunch != null) {
                compose.runOnIdle {
                    if (originalClip == null) clipboard.clearPrimaryClip() else clipboard.setPrimaryClip(originalClip)
                }
            }
        }

        compose.openGlobalSearchSettings()
        compose.openSourceSettings("Web")
        deleteActiveSearchService(name)
        compose.openSettingsRow("Previously added")
        forgetPreviousSearchService(name)
    }

    private fun uniqueServiceTitle(title: String): String = "$title ${UUID.randomUUID().toString().take(8)}"

    private fun deleteActiveSearchService(title: String) {
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToNode(hasText(title))
        compose.onNodeWithText(title).performClick()
        val delete = hasText("Delete") and hasClickAction()
        compose.onNode(delete and !hasAnyAncestor(isDialog())).performClick()
        compose.onNode(delete and hasAnyAncestor(isDialog())).performClick()
        compose.waitUntil(5000) { compose.onNodeWithText("Web").isDisplayed() }
        compose.onNodeWithText(title).assertDoesNotExist()
    }

    private fun forgetPreviousSearchService(title: String) {
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).performScrollToNode(hasText(title))
        compose.onNodeWithText(title).performClick()
        val delete = hasText("Delete permanently") and hasClickAction()
        compose.onNode(delete and !hasAnyAncestor(isDialog())).performClick()
        compose.onNode(delete and hasAnyAncestor(isDialog())).performClick()
        compose.waitUntil(5000) { compose.onNodeWithText("Previously added").isDisplayed() }
        compose.onNodeWithText(title).assertDoesNotExist()
    }

    @Test
    fun addingAnAppCanBeCancelledAndRestoresThePreviouslyAddedService() {
        val camera = cameraComponent()
        val target = SearchServiceDestination.App(camera.flattenToString())
        val initial = activity.preferences.state.value
        val addApp = compose.onNodeWithText("Add an app")
        val picker = compose.onNode(hasSetTextAction())
        val cameraTile = compose.onNode(hasText("Camera") and hasClickAction())
        val back = compose.onNodeWithContentDescription("Back")
        compose.openGlobalSearchSettings()
        compose.openSourceSettings("Web")
        compose.openSettingsRow("Add service")

        addApp.performClick()
        picker.performTextReplacement(camera.packageName)
        cameraTile.assertIsDisplayed().assertHasClickAction()
        back.performClick()
        addApp.assertIsDisplayed()
        compose.runOnIdle {
            val settings = activity.preferences.state.value
            org.junit.Assert.assertEquals(initial.searchServices, settings.searchServices)
            org.junit.Assert.assertEquals(initial.previousSearchServices, settings.previousSearchServices)
        }

        addApp.performClick()
        compose.onNodeWithText("Find an app").assertIsDisplayed()
        picker.performTextReplacement(camera.packageName)
        cameraTile.performClick()
        addApp.assertIsDisplayed()
        val added = compose.runOnIdle {
            activity.preferences.state.value.searchServices
                .single { it.destination == target }
        }

        addApp.performClick()
        picker.performTextReplacement(camera.packageName)
        cameraTile.assertDoesNotExist()
        back.performClick()
        back.performClick()
        deleteActiveSearchService("Camera")

        compose.openSettingsRow("Add service")
        addApp.performClick()
        picker.performTextReplacement(camera.packageName)
        cameraTile.performClick()
        addApp.assertIsDisplayed()
        compose.runOnIdle {
            val settings = activity.preferences.state.value
            org.junit.Assert.assertEquals(initial.searchServices + added, settings.searchServices)
            org.junit.Assert.assertFalse(settings.previousSearchServices.any { it.id == added.id })
        }
        back.performClick()
        deleteActiveSearchService("Camera")
        compose.openSettingsRow("Previously added")
        forgetPreviousSearchService("Camera")
    }

    @Test
    fun multipleServicesPersistAndHandOffOnlyTheTappedQuery() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val query = "кошка & чай + кофе?#"
        val store = activity.getSharedPreferences("search_preferences", android.content.Context.MODE_PRIVATE)
        val language = activity.resources.configuration.locales[0]
            .language
        val presetIds = listOf("GOOGLE", "YANDEX", "DUCKDUCKGO", "CHATGPT", "GOOGLE_PLAY", "RUSTORE", "CLAUDE", "PERPLEXITY", "GEMINI")
        val titles = presetIds.associateWith { id -> SearchServiceCatalog.services.single { it.id == id }.titleFor(language) }

        fun savedServiceIds(): List<String> {
            val settings = store.getString("data", null)
            val services = settings?.let { org.json.JSONObject(it).optJSONArray("searchServices") }
            if (services == null) return PreferencesCodec.decodeSettings(settings).searchServices.map { it.id }
            return (0 until services.length())
                .map(services::getJSONObject)
                .filter { it.optBoolean("enabled") }
                .map { it.getString("id") }
        }

        val initialIds = savedServiceIds()
        val addedIds = presetIds.filterNot(initialIds::contains)
        val expectedIds = initialIds + addedIds
        val intercepted = mutableListOf<Intent>()
        val monitor = object : android.app.Instrumentation.ActivityMonitor() {
            override fun onStartActivity(
                intent: Intent,
            ): android.app.Instrumentation.ActivityResult? {
                if (intent.action !in setOf(Intent.ACTION_VIEW, Intent.ACTION_MAIN, Intent.ACTION_SEND)) {
                    return null
                }
                Log.i(
                    "ExternalSearchTest",
                    "Intercepted ${intent.action} ${intent.data}",
                )
                intercepted += intent
                return android.app.Instrumentation.ActivityResult(
                    android.app.Activity.RESULT_OK,
                    null,
                )
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            compose.onNode(hasSetTextAction()).performTextReplacement(query)
            compose.openGlobalSearchSettings()
            compose.openSourceSettings("Web")
            compose.openSettingsRow("Add service")
            val settingsList = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
            addedIds.forEach { id ->
                val title = titles.getValue(id)
                settingsList.performScrollToNode(hasText(title))
                compose.onNodeWithText(title).performClick()
                val restore = compose.onNodeWithText("Restore")
                if (restore.isDisplayed()) restore.performClick() else compose.onNodeWithText("Add").performClick()
                compose.waitUntil(5000) { compose.onNodeWithText("Add service").isDisplayed() }
            }
            compose.onNodeWithContentDescription("Back").performClick()
            titles.values.forEach { title ->
                settingsList.performScrollToNode(hasText(title))
                compose.onNodeWithText(title).assertIsDisplayed()
            }
            compose.waitUntil(5000) { savedServiceIds() == expectedIds }
            org.junit.Assert.assertEquals(expectedIds, savedServiceIds())
            repeat(3) { compose.onNodeWithContentDescription("Back").performClick() }
            org.junit.Assert.assertTrue(intercepted.isEmpty())
            val urlServices = listOf(
                Triple("GOOGLE", "www.google.com", "q"),
                Triple("YANDEX", "yandex.ru", "text"),
                Triple("DUCKDUCKGO", "duckduckgo.com", "q"),
                Triple("GOOGLE_PLAY", "play.google.com", "q"),
                Triple("RUSTORE", "www.rustore.ru", "query"),
                Triple("PERPLEXITY", "www.perplexity.ai", "q"),
                Triple("GEMINI", "gemini.google.com", "q"),
            )
            urlServices.forEachIndexed { index, (id, host, parameter) ->
                showWebService(titles.getValue(id)).performClick()
                compose.waitForIdle()
                org.junit.Assert.assertEquals(index + 1, intercepted.size)
                val intent = intercepted.last()
                val uri = requireNotNull(intent.data)
                org.junit.Assert.assertEquals(Intent.ACTION_VIEW, intent.action)
                org.junit.Assert.assertEquals(host, uri.host)
                org.junit.Assert.assertEquals(query, uri.getQueryParameter(parameter))
                if (id == "RUSTORE") {
                    org.junit.Assert.assertNotNull(intent.getPackage())
                    org.junit.Assert.assertNotEquals("ru.vk.store", intent.getPackage())
                }
                if (id == "GOOGLE_PLAY") {
                    org.junit.Assert.assertEquals("apps", uri.getQueryParameter("c"))
                    org.junit.Assert.assertEquals("com.android.vending", intent.getPackage())
                }
            }
            val assistants = listOf(
                Triple("CHATGPT", "com.openai.chatgpt", "https://chatgpt.com/"),
                Triple("CLAUDE", "com.anthropic.claude", "https://claude.ai/"),
            )
            assistants.forEachIndexed { index, (id, appPackage, website) ->
                showWebService(titles.getValue(id)).performClick()
                compose.waitForIdle()
                org.junit.Assert.assertEquals(urlServices.size + index + 1, intercepted.size)
                val launch = intercepted.last()
                if (launch.action == Intent.ACTION_SEND) {
                    org.junit.Assert.assertEquals("CHATGPT", id)
                    org.junit.Assert.assertEquals(query, launch.getStringExtra(Intent.EXTRA_TEXT))
                    org.junit.Assert.assertEquals(appPackage, launch.`package`)
                } else {
                    if (activity.packageManager.getLaunchIntentForPackage(appPackage) != null) {
                        org.junit.Assert.assertEquals(Intent.ACTION_MAIN, launch.action)
                        org.junit.Assert.assertEquals(appPackage, launch.component?.packageName)
                    } else {
                        org.junit.Assert.assertEquals(Intent.ACTION_VIEW, launch.action)
                        org.junit.Assert.assertEquals(website, launch.dataString)
                    }
                    org.junit.Assert.assertFalse(launch.hasExtra(Intent.EXTRA_TEXT))
                    compose.runOnUiThread {
                        val clipboard = activity.getSystemService(android.content.ClipboardManager::class.java)
                        org.junit.Assert.assertEquals(
                            query,
                            clipboard.primaryClip!!
                                .getItemAt(0)
                                .text
                                .toString(),
                        )
                    }
                }
            }
            compose.onNode(hasSetTextAction()).performTextReplacement("ru.yandex.yandexmaps")
            showWebService(titles.getValue("RUSTORE")).performClick()
            compose.waitForIdle()
            org.junit.Assert.assertEquals(urlServices.size + assistants.size + 1, intercepted.size)
            val ruStore = intercepted.last()
            org.junit.Assert.assertEquals(Intent.ACTION_VIEW, ruStore.action)
            org.junit.Assert.assertEquals("ru.vk.store", ruStore.`package`)
            org.junit.Assert.assertEquals("rustore://apps.rustore.ru/app/ru.yandex.yandexmaps", ruStore.dataString)
            compose.openGlobalSearchSettings()
            compose.openSourceSettings("Web")
            addedIds.forEach { id -> deleteActiveSearchService(titles.getValue(id)) }
            compose.waitUntil(5000) { savedServiceIds() == initialIds }
            repeat(3) { compose.onNodeWithContentDescription("Back").performClick() }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    private fun showWebService(title: String): SemanticsNodeInteraction {
        val result = hasText(title) and hasClickAction()
        val tile = compose.onNode(result)
        val expand = hasContentDescription("More results in Web")
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        compose.waitUntil(5000) {
            compose.onAllNodes(result or expand).fetchSemanticsNodes().isNotEmpty()
        }
        grid.performScrollToNode(result or expand)
        if (!tile.isDisplayed()) {
            compose.onNode(expand).assertIsEnabled().performClick()
            grid.performScrollToNode(result)
        }
        return tile.assertIsDisplayed()
    }

    @Test
    fun predictiveBackPreviewsAndCancellationPreserveTheCurrentScreen() {
        compose.onNode(hasSetTextAction()).performTextReplacement("settings")
        compose.openGlobalSearchSettings()
        compose.onNodeWithText("Search sources").performClick()
        compose.waitUntil(5000) { !imeVisible() }
        compose.waitForIdle()

        fun startAndProgress() {
            compose.runOnUiThread {
                activity.onBackPressedDispatcher.dispatchOnBackStarted(
                    androidx.activity.BackEventCompat(
                        0f,
                        1000f,
                        0f,
                        androidx.activity.BackEventCompat.EDGE_LEFT,
                    ),
                )
            }
            compose.waitForIdle()
            compose.runOnUiThread {
                activity.onBackPressedDispatcher.dispatchOnBackProgressed(
                    androidx.activity.BackEventCompat(
                        360f,
                        1000f,
                        0.6f,
                        androidx.activity.BackEventCompat.EDGE_LEFT,
                    ),
                )
            }
        }
        startAndProgress()
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("Search & results").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Search & results").assertIsDisplayed()
        compose.runOnUiThread { activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
        compose.onNodeWithText("Search & results").assertDoesNotExist()
        compose.onNodeWithText("Search sources").assertIsDisplayed()
        startAndProgress()
        compose.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithText("Search & results").assertIsDisplayed()
        startAndProgress()
        compose.waitUntil(5000) {
            compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasSetTextAction()).assertTextEquals("settings")
        org.junit.Assert.assertFalse(imeVisible())
        compose.runOnUiThread { activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("Search & results").assertIsDisplayed()
        startAndProgress()
        compose.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertTextEquals("settings").assertIsFocused()
        compose.waitUntil(5000) { imeVisible() }
    }

    @Test
    fun rightEdgeBackPreviewsAndCancelsBeforeReturningToSearch() {
        compose.onNode(hasSetTextAction()).performTextReplacement("2**3")
        compose
            .onNode(
                hasSetTextAction(),
            ).performTextInputSelection(
                androidx.compose.ui.text
                    .TextRange(2),
            )
        compose.openGlobalSearchSettings()
        compose.onNodeWithText("Search sources").performClick()

        fun preview() {
            compose.waitUntil(5000) {
                compose.onAllNodesWithContentDescription("Back").fetchSemanticsNodes().size == 1 &&
                    compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty() &&
                    !imeVisible()
            }
            compose.waitForIdle()
            compose.runOnUiThread {
                activity.onBackPressedDispatcher.dispatchOnBackStarted(
                    androidx.activity.BackEventCompat(
                        1080f,
                        1000f,
                        0f,
                        androidx.activity.BackEventCompat.EDGE_RIGHT,
                    ),
                )
            }
            compose.waitForIdle()
            compose.runOnUiThread {
                activity.onBackPressedDispatcher.dispatchOnBackProgressed(
                    androidx.activity.BackEventCompat(
                        720f,
                        1040f,
                        .6f,
                        androidx.activity.BackEventCompat.EDGE_RIGHT,
                    ),
                )
            }
            compose.waitForIdle()
        }
        preview()
        compose.waitUntil(5000) {
            runCatching { compose.onNodeWithText("Search & results").assertIsDisplayed() }.isSuccess
        }
        compose.onNodeWithText("Search & results").assertIsDisplayed()
        compose.runOnUiThread { activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
        compose.onNodeWithText("Search & results").assertDoesNotExist()
        compose.onNodeWithText("Search sources").assertIsDisplayed()
        preview()
        compose.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithText("Search & results").assertIsDisplayed()
        preview()
        compose.waitUntil(5000) {
            compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasSetTextAction()).assertTextEquals("2**3")
        org.junit.Assert.assertFalse(imeVisible())
        compose.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertTextEquals("2**3").assertIsFocused()
        org.junit.Assert.assertEquals(
            androidx.compose.ui.text
                .TextRange(2),
            compose
                .onNode(hasSetTextAction())
                .fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.TextSelectionRange],
        )
        compose.waitUntil(5000) { imeVisible() }
        compose.onNodeWithText("123").assertIsDisplayed()
    }

    @Test
    fun repeatedBackRequestsReturnThroughBothScreensWithoutLosingQuery() {
        compose.onNode(hasSetTextAction()).performTextReplacement("calendar")
        compose.openGlobalSearchSettings()
        compose.onNodeWithText("Search sources").performClick()
        compose.runOnUiThread {
            activity.onBackPressedDispatcher.onBackPressed()
            activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitUntil(5000) {
            compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertTextEquals("calendar").assertIsFocused()
        compose.waitUntil(5000) { imeVisible() }
    }

    @Test
    fun newSearchLaunchReplacesAnInProgressSettingsGesture() {
        compose.openGlobalSearchSettings()
        compose.onNodeWithText("Search sources").performClick()
        compose.runOnUiThread {
            activity.onBackPressedDispatcher.dispatchOnBackStarted(
                androidx.activity.BackEventCompat(
                    0f,
                    1000f,
                    0f,
                    androidx.activity.BackEventCompat.EDGE_LEFT,
                ),
            )
        }
        compose.waitForIdle()
        compose.runOnUiThread {
            activity.onBackPressedDispatcher.dispatchOnBackProgressed(
                androidx.activity.BackEventCompat(
                    360f,
                    1000f,
                    .5f,
                    androidx.activity.BackEventCompat.EDGE_LEFT,
                ),
            )
        }
        compose.waitForIdle()
        val instrument = InstrumentationRegistry.getInstrumentation()
        instrument.targetContext.startActivity(
            Intent("android.search.action.GLOBAL_SEARCH")
                .setClass(
                    instrument.targetContext,
                    SearchActivity::class.java,
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(
                    "query",
                    "camera",
                ),
        )
        compose.waitUntil(5000) {
            compose
                .onAllNodes(
                    hasSetTextAction() and hasText("camera"),
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertTextEquals("camera").assertIsFocused()
        compose.onNodeWithText("Search sources").assertDoesNotExist()
        compose.waitUntil(5000) { imeVisible() }
    }

    @Test
    fun themeAndRateChoicesSelectOneValueAndPersistIt() {
        fun preferences() = org.json.JSONObject(
            activity
                .getSharedPreferences(
                    "search_preferences",
                    android.content.Context.MODE_PRIVATE,
                ).getString(
                    "data",
                    null,
                ) ?: "{}",
        )
        val originalAppearance = when (
            preferences().optString(
                "appearance",
                "SYSTEM",
            )
        ) {
            "DARK" -> "Dark"
            "LIGHT" -> "Light"
            else -> "System"
        }
        val originalRate = if (preferences().optString(
                "rateSource",
                "CBR",
            ) == "ECB"
        ) {
            "European Central Bank"
        } else {
            "Bank of Russia"
        }
        compose.openGlobalSearchSettings()
        compose.onNodeWithText("Appearance & controls").performClick()
        try {
            val light = compose.onNodeWithText("Light").fetchSemanticsNode().boundsInRoot
            val dark = compose.onNodeWithText("Dark").fetchSemanticsNode().boundsInRoot
            org.junit.Assert.assertEquals(
                light.center.y,
                dark.center.y,
                1f,
            )
            compose.onNodeWithText("Dark").performClick().assertIsSelected()
            compose.onNodeWithText("Light").assertIsNotSelected()
            compose.onNodeWithText("System").assertIsNotSelected()
            org.junit.Assert.assertEquals(
                "DARK",
                preferences().getString("appearance"),
            )
            compose.onNodeWithText("Light").performClick().assertIsSelected()
            compose.onNodeWithText("Dark").assertIsNotSelected()
            org.junit.Assert.assertEquals(
                "LIGHT",
                preferences().getString("appearance"),
            )
        } finally {
            compose.onNodeWithText(originalAppearance).performClick()
        }
        compose.onNodeWithContentDescription("Back").performClick()
        compose.openSourceSettings("Calculator & converter")
        try {
            compose.onNodeWithText("European Central Bank").performClick().assertIsSelected()
            compose.onNodeWithText("Bank of Russia").assertIsNotSelected()
            org.junit.Assert.assertEquals(
                "ECB",
                preferences().getString("rateSource"),
            )
            compose.onNodeWithText("Bank of Russia").performClick().assertIsSelected()
            compose.onNodeWithText("European Central Bank").assertIsNotSelected()
            org.junit.Assert.assertEquals(
                "CBR",
                preferences().getString("rateSource"),
            )
        } finally {
            compose.onNodeWithText(originalRate).performClick()
        }
    }

    @Test
    fun paletteChoicesPersistAndSettingsScrollBehindTheNavigationBar() {
        fun preferences() = org.json.JSONObject(
            activity
                .getSharedPreferences(
                    "search_preferences",
                    android.content.Context.MODE_PRIVATE,
                ).getString(
                    "data",
                    null,
                ) ?: "{}",
        )
        val original = preferences().optString(
            "palette",
            "SYSTEM",
        )
        val labels = mapOf(
            "SYSTEM" to "Wallpaper",
            "PURPLE" to "Purple",
            "BLUE" to "Blue",
            "GREEN" to "Green",
            "ROSE" to "Rose",
            "ORANGE" to "Orange",
        )
        compose.openGlobalSearchSettings()
        compose.waitUntil(5000) { !imeVisible() }
        compose.waitForIdle()
        compose.waitUntil(5000) {
            kotlin.math.abs(
                compose
                    .onNode(hasScrollAction())
                    .fetchSemanticsNode()
                    .boundsInRoot.bottom -
                    activity.window.decorView.height,
            ) < 1f
        }
        val viewport = compose.onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertEquals(
            activity.window.decorView.height
                .toFloat(),
            viewport.bottom,
            1f,
        )
        compose.onNodeWithText("Appearance & controls").performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Green"))
        try {
            compose.onNodeWithText("Green").performClick().assertIsSelected()
            compose.onNodeWithText("Blue").assertIsNotSelected()
            org.junit.Assert.assertEquals(
                "GREEN",
                preferences().getString("palette"),
            )
            org.junit.Assert.assertFalse(activity.window.isNavigationBarContrastEnforced)
            org.junit.Assert.assertFalse(activity.window.isStatusBarContrastEnforced)
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithText("Appearance & controls").performClick()
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Green"))
            compose.onNodeWithText("Green").assertIsSelected()
        } finally {
            compose.onNodeWithText(labels.getValue(original)).performClick()
        }
    }

    @Test
    fun draggingSourceHandleMovesItsRowAndCancelDoesNotPersist() {
        fun order(): List<String> {
            val json = org.json.JSONObject(
                activity
                    .getSharedPreferences(
                        "search_preferences",
                        android.content.Context.MODE_PRIVATE,
                    ).getString(
                        "data",
                        null,
                    ) ?: "{}",
            )
            return json.optJSONArray("order")?.let { array ->
                (0 until array.length()).map(array::getString)
            }
                ?: listOf(
                    "APPS",
                    "CALENDAR",
                    "SETTINGS",
                    "ACTIONS",
                    "CALCULATOR",
                    "CONVERTER",
                    "CONTACTS",
                    "SMS",
                    "FILES",
                    "WEB",
                )
        }
        val original = order()
        val sourceLabel = mapOf(
            "APPS" to "Apps",
            "CALENDAR" to "Calendar",
            "SETTINGS" to "Settings",
            "ACTIONS" to "Commands",
            "CALCULATOR" to "Calculator",
            "CONVERTER" to "Unit converter",
            "CONTACTS" to "Contacts",
            "SMS" to "SMS",
            "FILES" to "Files",
            "WEB" to "Web",
        ).getValue(original.first())
        compose.openGlobalSearchSettings()
        compose.openSettingsRow("Search & results")
        compose.openSettingsRow("Result section order")
        compose.waitUntil(5000) {
            !imeVisible() &&
                compose.onAllNodesWithTag("reorder_handle", useUnmergedTree = true).fetchSemanticsNodes().size >= 2
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(sourceLabel))
        compose.waitUntil(5000) {
            compose.onAllNodesWithTag("reorder_handle", useUnmergedTree = true).fetchSemanticsNodes().size >= 2 &&
                compose.onNodeWithText(sourceLabel).isDisplayed()
        }
        val handles = compose.onAllNodesWithTag("reorder_handle", useUnmergedTree = true)
        val before = compose.onNodeWithText(sourceLabel).fetchSemanticsNode().boundsInRoot
        val index = handles.fetchSemanticsNodes().indices.minBy {
            kotlin.math.abs(
                handles[it]
                    .fetchSemanticsNode()
                    .boundsInRoot.center.y - before.center.y,
            )
        }
        val handle = handles[index]
        val distance = activity.resources.displayMetrics.density * 70f
        handle.performTouchInput {
            down(center)
            moveTo(
                center +
                    androidx.compose.ui.geometry.Offset(
                        0f,
                        distance * .7f,
                    ),
                delayMillis = 300,
            )
        }
        compose.waitForIdle()
        org.junit.Assert.assertTrue(
            compose
                .onNodeWithText(sourceLabel)
                .fetchSemanticsNode()
                .boundsInRoot.center.y >
                before.center.y + 20f,
        )
        org.junit.Assert.assertEquals(
            original,
            order(),
        )
        handle.performTouchInput { cancel() }
        compose.waitForIdle()
        org.junit.Assert.assertEquals(
            original,
            order(),
        )
        org.junit.Assert.assertEquals(
            before.center.y,
            compose
                .onNodeWithText(sourceLabel)
                .fetchSemanticsNode()
                .boundsInRoot.center.y,
            1f,
        )
        handle.performTouchInput {
            down(center)
            moveTo(
                center +
                    androidx.compose.ui.geometry.Offset(
                        0f,
                        distance,
                    ),
                delayMillis = 300,
            )
            up()
        }
        compose.waitForIdle()
        val expected = original.toMutableList().apply {
            add(
                1,
                removeAt(0),
            )
        }
        try {
            org.junit.Assert.assertEquals(
                expected,
                order(),
            )
        } finally {
            val label = compose
                .onNodeWithText(sourceLabel)
                .fetchSemanticsNode()
                .boundsInRoot.center
            val row = compose
                .onAllNodes(
                    SemanticsMatcher.keyIsDefined(
                        androidx.compose.ui.semantics.SemanticsActions.CustomActions,
                    ),
                ).fetchSemanticsNodes()
                .single { it.boundsInRoot.contains(label) }
            compose.runOnUiThread {
                row.config[androidx.compose.ui.semantics.SemanticsActions.CustomActions]
                    .single { it.label == "Move closer to input" }
                    .action()
            }
            compose.waitUntil(5000) { order() == original }
        }
        org.junit.Assert.assertEquals(
            original,
            order(),
        )
    }

    private fun cameraComponent(): ComponentName {
        val camera = activity.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .first { it.loadLabel(activity.packageManager).toString() == "Camera" }
            .activityInfo
        return ComponentName(camera.packageName, camera.name)
    }

    private fun withAliases(
        packageName: String,
        initial: List<String>,
        block: () -> Unit,
    ) {
        val original = activity.preferences.state.value.aliases[packageName]

        fun setAliases(names: List<String>?) {
            activity.preferences.update { preferences ->
                preferences.copy(
                    aliases = if (names.isNullOrEmpty()) {
                        preferences.aliases - packageName
                    } else {
                        preferences.aliases + (packageName to names)
                    },
                )
            }
        }
        try {
            setAliases(initial)
            block()
        } finally {
            setAliases(original)
            waitForSavedAliases(packageName, original.orEmpty())
        }
    }

    private fun waitForSavedAliases(
        packageName: String,
        expected: List<String>,
    ) {
        compose.waitUntil(5000) {
            val raw = activity
                .getSharedPreferences("search_preferences", android.content.Context.MODE_PRIVATE)
                .getString("data", null)
            val array = org.json
                .JSONObject(raw ?: "{}")
                .optJSONObject("aliases")
                ?.optJSONArray(packageName)
            val saved = array?.let { values -> (0 until values.length()).map(values::getString) }.orEmpty()
            saved == expected
        }
    }

    private fun hideIme() {
        compose.runOnUiThread {
            WindowCompat.getInsetsController(activity.window, activity.window.decorView).hide(WindowInsetsCompat.Type.ime())
        }
        compose.waitUntil(5000) { !imeVisible() }
    }

    private fun imeVisible(): Boolean {
        var visible = false
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            visible = ViewCompat
                .getRootWindowInsets(activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
        return visible
    }
}
