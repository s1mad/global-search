package com.simad.global_search

import android.content.res.Configuration
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.feature.search.ui.elements.CalculationDraftSearchElement
import com.simad.global_search.feature.search.ui.input.SearchField
import com.simad.global_search.feature.settings.ui.components.SettingsTextField
import com.simad.global_search.ui.theme.AppDimensions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.Locale

@OptIn(ExperimentalTestApi::class)
class SearchFieldScaleTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun russian() = verify("ru-RU")

    @Test
    fun english() = verify("en-US")

    @Test
    fun settingsClearButtonStaysCenteredAtTheTrailingEdge() {
        val scale = mutableFloatStateOf(1f)
        val direction = mutableStateOf(LayoutDirection.Ltr)
        val value = mutableStateOf(TextFieldValue("http://example.org/my page?q={query}"))
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, scale.floatValue),
                LocalLayoutDirection provides direction.value,
            ) {
                MaterialTheme {
                    SettingsTextField(
                        value = value.value,
                        onValueChange = { value.value = it },
                        modifier = Modifier.width(320.dp),
                        clearDescription = "Clear address",
                        errorMessage = "Spaces",
                    )
                }
            }
        }
        val field = compose.onNode(hasSetTextAction())
        val clear = compose.onNodeWithContentDescription("Clear address")
        val height = with(compose.density) { AppDimensions.SearchFieldHeight.toPx() }
        for (layout in LayoutDirection.entries) {
            for (size in listOf(1f, 1.5f, 2f)) {
                compose.runOnIdle {
                    direction.value = layout
                    scale.floatValue = size
                }
                val bounds = field.fetchSemanticsNode().boundsInRoot
                val button = clear.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                assertEquals(height, bounds.height, 1f)
                assertEquals(bounds.center.y, button.center.y, 1f)
                val trailingGap = if (layout == LayoutDirection.Ltr) bounds.right - button.center.x else button.center.x - bounds.left
                assertEquals(height / 2, trailingGap, 1f)
            }
        }
        clear.performClick()
        compose.runOnIdle { assertEquals("", value.value.text) }
        clear.assertDoesNotExist()
    }

    @Test
    fun draftRemovalStaysAlignedWithTheFirstLineAtLargeScale() {
        val expression = mutableStateOf(TextFieldValue("1+2"))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val remove = compose.onNodeWithContentDescription(context.getString(R.string.remove_calculation, 1))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                MaterialTheme {
                    CalculationDraftSearchElement(
                        input = expression.value,
                        response = null,
                        requestFocus = false,
                        numericKeyboard = false,
                        onFocus = {},
                        onInput = {},
                        onRemove = {},
                    )
                }
            }
        }
        val field = compose.onNode(hasSetTextAction())

        fun removeCenter() = remove
            .fetchSemanticsNode()
            .boundsInRoot.center.y
        val single = field.fetchSemanticsNode().boundsInRoot
        assertEquals(single.center.y, removeCenter(), 1f)
        compose.runOnIdle { expression.value = TextFieldValue("a=1\nb=2") }
        val expanded = field.fetchSemanticsNode().boundsInRoot
        assertTrue(expanded.height > single.height)
        assertEquals(expanded.top + single.height / 2, removeCenter(), 1f)
    }

    private fun verify(language: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) })
        val hint = localized.getString(R.string.search_hint)
        val clear = localized.getString(R.string.clear_query)
        val scale = mutableFloatStateOf(1f)
        val multiline = mutableStateOf(false)
        val state = TextFieldState()
        val focus = FocusRequester()
        val interactions = MutableInteractionSource()
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalDensity provides Density(LocalDensity.current.density, scale.floatValue),
            ) {
                MaterialTheme {
                    SearchField(
                        state = state,
                        inputTransformation = InputTransformation {},
                        onClearQuery = { state.setTextAndPlaceCursorAtEnd("") },
                        onKeyboardAction = {},
                        focusRequester = focus,
                        numericKeyboard = false,
                        multiline = multiline.value,
                        onFocused = {},
                        interactionSource = interactions,
                        modifier = Modifier.width(320.dp),
                    )
                }
            }
        }
        val field = compose.onNode(hasSetTextAction())
        val button = compose.onNodeWithContentDescription(clear)
        val height = with(compose.density) { AppDimensions.SearchFieldHeight.toPx() }
        var normalLineHeight = 0f
        for (size in listOf(1f, 2f)) {
            scale.floatValue = size
            compose.onNodeWithText(hint, useUnmergedTree = true).assertIsDisplayed()
            assertEquals(height, field.fetchSemanticsNode().boundsInRoot.height, 1f)
            val query = "$hint $hint"
            compose.runOnIdle { state.setTextAndPlaceCursorAtEnd(query) }
            field.assertContentDescriptionEquals(hint).assertTextContains(query)
            val bounds = field.fetchSemanticsNode().boundsInRoot
            assertEquals(height, bounds.height, 1f)
            assertEquals(
                bounds.center.y,
                button
                    .assertIsDisplayed()
                    .fetchSemanticsNode()
                    .boundsInRoot.center.y,
                1f,
            )
            val layouts = mutableListOf<TextLayoutResult>()
            field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertEquals(1, layout.lineCount)
            val lineHeight = layout.getLineBottom(0) - layout.getLineTop(0)
            if (size == 1f) normalLineHeight = lineHeight else assertTrue(lineHeight > normalLineHeight)
            assertTrue(lineHeight <= bounds.height)
            compose.runOnIdle {
                multiline.value = true
                state.setTextAndPlaceCursorAtEnd("a+b=5\na-b=1\n2*a=6")
            }
            val expanded = field.fetchSemanticsNode().boundsInRoot
            assertTrue(expanded.height > bounds.height)
            assertEquals(
                expanded.bottom - bounds.height / 2,
                button
                    .fetchSemanticsNode()
                    .boundsInRoot.center.y,
                1f,
            )
            button.performClick()
            compose.runOnIdle { multiline.value = false }
            button.assertDoesNotExist()
            assertEquals(height, field.fetchSemanticsNode().boundsInRoot.height, 1f)
        }
    }
}
