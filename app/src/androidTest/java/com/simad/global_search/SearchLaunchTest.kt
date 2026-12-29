package com.simad.global_search

import android.app.SearchManager
import android.content.Intent
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.text.TextRange
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class SearchLaunchTest {
    @get:Rule val compose = createEmptyComposeRule()
    private lateinit var activity: SearchWindowActivity

    @Before
    fun launchActivity() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        activity = instrumentation.startActivitySync(
            Intent(
                instrumentation.targetContext,
                SearchWindowActivity::class.java,
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as SearchWindowActivity
    }

    @After
    fun finishActivity() {
        compose.runOnUiThread { activity.finish() }
    }

    @Test
    fun newGlobalSearchIntentUpdatesAndSelectsQuery() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.runOnUiThread {
            activity.startActivity(
                Intent(
                    context,
                    SearchWindowActivity::class.java,
                ).apply {
                    action = SearchManager.INTENT_ACTION_GLOBAL_SEARCH
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(
                        SearchManager.QUERY,
                        "telegram",
                    )
                    putExtra(
                        SearchManager.EXTRA_SELECT_QUERY,
                        true,
                    )
                },
            )
        }
        compose.waitUntil(5000) {
            compose.onAllNodes(hasText("telegram")).fetchSemanticsNodes().isNotEmpty()
        }
        val field = compose.onNode(hasSetTextAction()).assertIsFocused().assertTextEquals("telegram")
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(0, "telegram".length)))
        field.performTextInput("camera")
        field.assertTextEquals("camera")
    }

    @Test
    fun repeatedSystemRequestReplacesEditedText() {
        val request = Intent(activity, SearchActivity::class.java)
            .setAction(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(SearchManager.QUERY, "camera")
        val field = compose.onNode(hasSetTextAction())

        fun launchCameraSearch() {
            compose.runOnUiThread { activity.startActivity(request) }
            compose.waitUntil(timeoutMillis = 5000) {
                compose.onAllNodes(hasSetTextAction() and hasText("camera")).fetchSemanticsNodes().isNotEmpty()
            }
            field.assertIsFocused()
        }

        launchCameraSearch()
        field.performTextReplacement("telegram")
        field.assertTextEquals("telegram")
        launchCameraSearch()
        field.assertTextEquals("camera")
    }

    @Test
    @SdkSuppress(minSdkVersion = 31)
    fun newSearchShowsKeyboardAfterWindowRegainsFocus() {
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement("chrome")
        try {
            compose.runOnUiThread { activity.window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) }
            compose.waitUntil(5000) { !activity.hasWindowFocus() }
            compose.runOnUiThread {
                activity.startActivity(
                    Intent(activity, SearchWindowActivity::class.java)
                        .setAction(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                )
            }
            compose.waitUntil(5000) {
                compose.onAllNodes(hasSetTextAction() and hasText("")).fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            compose.runOnUiThread { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) }
        }
        compose.waitUntil(5000) {
            compose.runOnUiThread {
                val decor = activity.window.decorView
                val keyboardHeight = decor.rootWindowInsets?.getInsets(WindowInsets.Type.ime())?.bottom ?: 0
                decor.hasWindowFocus() && keyboardHeight > 0
            }
        }
        field.assertIsFocused().performTextInput("maps")
        field.assertTextEquals("maps")
    }

    @Test
    fun historyPreservesQueryAndNewSearchClearsIt() {
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement("chrome")
        val request = Intent(activity, SearchWindowActivity::class.java)
            .setAction(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        compose.runOnUiThread {
            activity.startActivity(Intent(request).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        }
        compose.waitForIdle()
        field.assertTextEquals("chrome")
        compose.runOnUiThread { activity.startActivity(request) }
        compose.waitUntil(5000) {
            compose.onAllNodes(hasSetTextAction() and hasText("")).fetchSemanticsNodes().isNotEmpty()
        }
        field.assertIsFocused()
    }

    @Test
    fun newGlobalSearchIntentResetsScrolledResultsNearInput() {
        compose.onNode(hasSetTextAction()).performTextReplacement("a")
        val grid = SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex)
        val more = hasContentDescription("More results in Settings")
        compose.waitUntil(5000) { compose.onAllNodes(more).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(grid).performScrollToNode(more)
        compose.onNode(more).performClick()
        compose.waitUntil(5000) {
            compose
                .onAllNodes(grid)
                .fetchSemanticsNodes()
                .singleOrNull()
                ?.config
                ?.getOrNull(
                    androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange,
                )?.maxValue()
                ?.let { it > 0 } == true
        }
        compose.onNode(grid).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) {
            it(0f, 600f)
        }
        compose.waitForIdle()
        val scroll = compose
            .onNode(grid)
            .fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange]
        org.junit.Assert.assertTrue(
            "Fixture did not scroll",
            scroll.value() > 0,
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.runOnUiThread {
            activity.startActivity(
                Intent(
                    context,
                    SearchWindowActivity::class.java,
                ).apply {
                    action = SearchManager.INTENT_ACTION_GLOBAL_SEARCH
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(
                        SearchManager.QUERY,
                        "camera",
                    )
                },
            )
        }
        compose.waitUntil(5000) {
            compose
                .onAllNodes(
                    hasText("camera") and hasSetTextAction(),
                ).fetchSemanticsNodes()
                .isNotEmpty() &&
                compose
                    .onAllNodes(
                        hasText("Camera") and hasClickAction(),
                    ).fetchSemanticsNodes()
                    .isNotEmpty()
        }
        val result = compose
            .onNode(
                hasText("Camera") and hasClickAction(),
            ).assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val input = compose
            .onNode(
                hasSetTextAction(),
            ).assertIsFocused()
            .fetchSemanticsNode()
            .boundsInRoot
        val gap = input.top - result.bottom
        org.junit.Assert.assertTrue(
            "Result did not return to bottom: $gap px",
            gap >= -1 && gap <= 36 * activity.resources.displayMetrics.density,
        )
    }
}
