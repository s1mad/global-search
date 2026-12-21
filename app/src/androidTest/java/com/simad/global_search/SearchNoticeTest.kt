package com.simad.global_search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.feature.search.presentation.SearchMessage
import com.simad.global_search.feature.search.ui.SearchResultStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SearchNoticeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun largeErrorKeepsTheCloseIconCenteredBesideWrappedText() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val label = context.getString(R.string.close_help)
        val message = SearchMessage.SHORTCUT_UNAVAILABLE
        val color = Color(0xFFFFAAAA)
        var scale by mutableFloatStateOf(1f)
        var dismissed = false
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, scale),
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
                MaterialTheme(colorScheme = lightColorScheme(errorContainer = color)) {
                    Box(Modifier.width(320.dp)) {
                        SearchResultStatus(message, 1L, { dismissed = true }, Modifier)
                    }
                }
            }
        }
        val icon = compose.onNodeWithContentDescription(label, useUnmergedTree = true)
        val initialSize = icon
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot.width
        compose.runOnIdle { scale = 2f }
        val notice = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        val bounds = notice.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val close = icon.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val text = compose
            .onNodeWithText(context.getString(message.text))
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue(close.width > initialSize * 1.5f)
        assertTrue(text.left > close.right && text.height > close.height)
        assertEquals(bounds.center.y, close.center.y, 1f)
        assertEquals(bounds.center.y, text.center.y, 1f)
        val pixels = notice.captureToImage().toPixelMap()
        assertEquals(color, pixels[pixels.width / 2, pixels.height / 16])
        compose.onNodeWithContentDescription(label).performClick()
        compose.waitForIdle()
        assertTrue(dismissed)
    }
}
