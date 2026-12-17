package com.simad.global_search

import android.content.ComponentName
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.feature.search.presentation.SearchCardText
import com.simad.global_search.feature.search.presentation.SearchRowBadge
import com.simad.global_search.feature.search.presentation.SearchRowCard
import com.simad.global_search.feature.search.ui.elements.SearchElement
import com.simad.global_search.feature.search.ui.elements.SearchElementVariant
import com.simad.global_search.feature.search.ui.elements.SearchRowResult
import com.simad.global_search.feature.search.ui.layout.SearchElementShape
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.ui.components.InstalledAppPicker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class SearchElementUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun tapAndLongTapAreIndependent() {
        val actions = mutableListOf<String>()
        compose.setContent {
            MaterialTheme {
                Column {
                    SearchElement(
                        variant = SearchElementVariant.Row,
                        shape = SearchElementShape.Single,
                        title = "Open file",
                        subtitle = null,
                        onClick = { actions += "open" },
                        onLongClick = { actions += "menu" },
                        onLongClickLabel = "File actions",
                        leading = {},
                    )
                }
            }
        }
        val open = compose.onNodeWithText("Open file")
        open.performClick()
        open.performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(listOf("open", "menu"), actions) }
    }

    @Test
    fun titleCanUseTwoLinesAndBadgeSizeStaysFixedAsFontScaleIncreases() {
        val fontScale = mutableStateOf(1f)
        val file = "Quarterly report for operations and international distribution.pdf"
        val otherFile = "Quarterly report for operations and international distribution.txt"
        val subtitle = "Snippet of the quarterly report"
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale.value)) {
                MaterialTheme {
                    Column(modifier = Modifier.width(220.dp)) {
                        SearchElement(
                            modifier = Modifier.testTag("file-only"),
                            variant = SearchElementVariant.Row,
                            shape = SearchElementShape.TopEdge,
                            title = file,
                            subtitle = null,
                            onClick = {},
                            leading = { Box(Modifier.size(48.dp).testTag("leading")) },
                        )
                        SearchElement(
                            modifier = Modifier.testTag("file-with-subtitle"),
                            variant = SearchElementVariant.Row,
                            shape = SearchElementShape.BottomEdge,
                            title = otherFile,
                            subtitle = subtitle,
                            onClick = {},
                            leading = {},
                        )
                    }
                }
            }
        }

        for (scale in listOf(1f, 1.5f)) {
            compose.runOnIdle { fontScale.value = scale }
            val badge = compose.onNodeWithTag("leading", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val card = compose.onNodeWithTag("file-only").fetchSemanticsNode().boundsInRoot
            val cardWithSubtitle = compose.onNodeWithTag("file-with-subtitle").fetchSemanticsNode().boundsInRoot
            assertEquals(with(compose.density) { 72.dp.toPx() }, card.height, 1f)
            assertEquals(card.height, cardWithSubtitle.height, 1f)
            assertEquals(with(compose.density) { 48.dp.toPx() }, badge.width, 1f)
            assertEquals(badge.width, badge.height, 1f)
            assertEquals(badge.left - card.left, badge.top - card.top, 1f)
            assertEquals(badge.top - card.top, card.bottom - badge.bottom, 1f)
            val twoLines = textLayout(file)
            val oneLine = textLayout(otherFile)
            assertEquals(2, twoLines.lineCount)
            assertEquals(1, oneLine.lineCount)
            assertTrue(twoLines.isLineEllipsized(1))
            assertTrue(oneLine.isLineEllipsized(0))
            assertTrue(oneLine.getLineEnd(0, visibleEnd = true) < otherFile.lastIndexOf('.'))
            assertEquals(1, textLayout(subtitle).lineCount)
        }
    }

    @Test
    fun aSubtitleCanShrinkWithoutChangingItsCard() {
        val shrink = mutableStateOf(false)
        val number = "+7 123 456-78-90"
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(176.dp)) {
                    SearchElement(
                        modifier = Modifier.testTag("number-card"),
                        variant = SearchElementVariant.Grid,
                        shape = SearchElementShape.Single,
                        title = "Contact",
                        subtitle = number,
                        onClick = {},
                        shrinkSubtitleToFit = shrink.value,
                        leading = {},
                    )
                }
            }
        }
        val initialBounds = compose.onNodeWithTag("number-card").fetchSemanticsNode().boundsInRoot
        assertTrue(textLayout(number).isLineEllipsized(0))
        compose.runOnIdle { shrink.value = true }
        val fitted = textLayout(number)
        assertFalse(fitted.isLineEllipsized(0))
        val fittedSize = fitted.layoutInput.style.fontSize.value
        assertTrue("Fitted font size: $fittedSize sp", fittedSize in 9.99f..11.51f)
        assertEquals(initialBounds, compose.onNodeWithTag("number-card").fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun messagesShowDatesOnlyInSingleColumnRows() {
        val number = "+15550101001"
        val longName = "Alexandra Montgomery Alexander"
        val date = "12.12.2026, 06:10"
        val variant = mutableStateOf(SearchElementVariant.Grid)
        val direction = mutableStateOf(LayoutDirection.Ltr)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction.value) {
                MaterialTheme {
                    Column(Modifier.width(184.dp)) {
                        for (sender in listOf(number, longName)) {
                            SearchRowResult(
                                resultId = sender,
                                card = SearchRowCard(
                                    title = SearchCardText.Plain(sender),
                                    subtitle = SearchCardText.Plain("Picnic at noon"),
                                    badge = SearchRowBadge.Icon(R.drawable.symbol_sms),
                                    caption = SearchCardText.Plain(date),
                                ),
                                variant = variant.value,
                                shape = SearchElementShape.Single,
                                selected = false,
                                onAction = {},
                            )
                        }
                    }
                }
            }
        }

        for (layoutDirection in LayoutDirection.entries) {
            compose.runOnIdle {
                direction.value = layoutDirection
                variant.value = SearchElementVariant.Grid
            }
            compose.onAllNodesWithText(date, useUnmergedTree = true).assertCountEquals(0)
            val phoneLayout = textLayout(number)
            val nameLayout = textLayout(longName)
            assertTrue(phoneLayout.getLineEnd(0, visibleEnd = true) >= 8)
            assertTrue(nameLayout.getLineEnd(0, visibleEnd = true) >= "Alexandra".length)
            assertTrue(nameLayout.isLineEllipsized(0))
            compose.runOnIdle { variant.value = SearchElementVariant.Row }
            compose.onAllNodesWithText(date, useUnmergedTree = true).assertCountEquals(2)
        }
    }

    @Test
    fun ellipsisSharesTheMatchBackgroundOnlyWhenTheMatchIsCut() {
        val continuingMatch = "Matched words that must get cut before the end"
        val completedMatch = "Found text with a long continuation after the match"
        val highlight = Color.Magenta
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = highlight, onPrimary = Color.Black)) {
                Column(modifier = Modifier.width(185.dp)) {
                    SearchElement(
                        variant = SearchElementVariant.Row,
                        shape = SearchElementShape.TopEdge,
                        title = "Long match",
                        subtitle = continuingMatch,
                        onClick = {},
                        subtitleMatches = listOf(0 until continuingMatch.length),
                        leading = {},
                    )
                    SearchElement(
                        variant = SearchElementVariant.Row,
                        shape = SearchElementShape.BottomEdge,
                        title = "Short match",
                        subtitle = completedMatch,
                        onClick = {},
                        subtitleMatches = listOf(0..4),
                        leading = {},
                    )
                }
            }
        }

        fun edges(text: String): Pair<Boolean, Boolean> {
            val pixels = compose.onNodeWithText(text, useUnmergedTree = true).captureToImage().toPixelMap()
            val bandWidth = pixels.width / 5

            fun isHighlighted(columns: IntRange): Boolean = columns.any { x ->
                (0 until pixels.height).any { y -> pixels[x, y] == highlight }
            }
            return isHighlighted(0 until bandWidth) to isHighlighted(pixels.width - bandWidth until pixels.width)
        }

        assertEquals(true to true, edges(continuingMatch))
        assertEquals(true to false, edges(completedMatch))
    }

    @Test
    fun separateAndOverlappingMatchesKeepEveryVisibleBackground() {
        val subtitle = "alpha middle alpha"
        val highlight = Color.Magenta
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = highlight, onPrimary = Color.Black)) {
                SearchElement(
                    modifier = Modifier.width(320.dp),
                    variant = SearchElementVariant.Row,
                    shape = SearchElementShape.Single,
                    title = "Result",
                    subtitle = subtitle,
                    onClick = {},
                    subtitleMatches = listOf(0..3, 2..4, 13..17),
                    leading = {},
                )
            }
        }
        val pixels = compose.onNodeWithText(subtitle, useUnmergedTree = true).captureToImage().toPixelMap()

        fun highlighted(x: Int): Boolean = (0 until pixels.height).any { y -> pixels[x, y] == highlight }
        val groups = (0 until pixels.width).filter(::highlighted).fold(mutableListOf<IntRange>()) { ranges, x ->
            val last = ranges.lastOrNull()
            if (last == null || x > last.last + 1) ranges.add(x..x) else ranges[ranges.lastIndex] = last.first..x
            ranges
        }
        assertEquals(2, groups.size)
    }

    @Test
    fun pickerFillsRowsFromTheChosenPhysicalEdgeInBothDirections() {
        val leftHanded = mutableStateOf(true)
        val direction = mutableStateOf(LayoutDirection.Ltr)
        val apps = (1..6).map {
            AppEntry(ComponentName("com.example.searchfixture", "App$it"), "Picker app $it", emptyMap())
        }
        var selected: AppEntry? = null
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction.value) {
                MaterialTheme {
                    InstalledAppPicker(
                        title = R.string.find_an_app,
                        state = SettingsUiState(
                            preferences = SearchPreferences(leftHanded = leftHanded.value),
                            device = DeviceData(apps = apps),
                        ),
                        onAppSelected = { selected = it },
                        onBack = {},
                    )
                }
            }
        }
        for (layoutDirection in LayoutDirection.entries) {
            for (left in listOf(true, false)) {
                compose.runOnIdle {
                    leftHanded.value = left
                    direction.value = layoutDirection
                }
                val cells = (1..6).map {
                    compose
                        .onNodeWithText("Picker app $it")
                        .fetchSemanticsNode()
                        .boundsInRoot.center
                }
                val firstRow = cells.take(4).map { it.x }
                assertEquals(if (left) firstRow.sorted() else firstRow.sortedDescending(), firstRow)
                assertEquals(cells[0].x, cells[4].x, 1f)
                assertEquals(cells[1].x, cells[5].x, 1f)
                assertTrue(cells[4].y < cells[0].y)
            }
        }
        compose.onNodeWithText("Picker app 5").performClick()
        compose.runOnIdle { assertEquals(apps[4], selected) }
    }

    private fun textLayout(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose
            .onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }
}
