package com.simad.global_search

import android.app.SearchManager
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.text.TextRange
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class SearchLaunchTest {
    @get:Rule val compose = createEmptyComposeRule()
    private lateinit var activity: SearchActivity

    @Before
    fun launchActivity() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        activity = instrumentation.startActivitySync(
            Intent(
                instrumentation.targetContext,
                SearchActivity::class.java,
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as SearchActivity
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
                    SearchActivity::class.java,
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
    fun identicalSystemRequestsStartSeparateSearchSessions() {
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
        compose.onNode(grid).performTouchInput { swipeDown() }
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
                    SearchActivity::class.java,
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
