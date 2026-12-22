package com.simad.global_search

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.feature.search.model.OpenAppSetting
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.presentation.SearchUiState
import com.simad.global_search.feature.search.presentation.presentResult
import com.simad.global_search.feature.search.ui.ColumnSuggestionActions
import com.simad.global_search.feature.search.ui.ColumnSuggestionCard
import com.simad.global_search.feature.search.ui.needsSingleColumn
import com.simad.global_search.ui.theme.LocalLeftHanded
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.util.Locale

@OptIn(ExperimentalTestApi::class)
class ColumnSuggestionUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun russian() = verify("ru-RU")

    @Test
    fun english() = verify("en-US")

    private fun verify(language: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) })
        val title = localized.getString(R.string.settings_result_type)
        val home = SearchResult("settings", title, "", SearchSource.SETTINGS, 1, OpenAppSetting(SettingId.MAIN.id))
        val alarm = SearchResult("alarm", localized.getString(R.string.action_open_alarms), "", SearchSource.ACTIONS, 1, ResultAction.Copy(""))
        val result = mutableStateOf(alarm.copy(title = "ABC"))
        val scale = mutableStateOf(1f)
        val widthDp = mutableStateOf(360.dp)
        val hand = mutableStateOf(false)
        val direction = mutableStateOf(LayoutDirection.Ltr)
        val answers = mutableListOf<SearchSource?>()
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalDensity provides Density(LocalDensity.current.density, scale.value),
                LocalLeftHanded provides hand.value,
                LocalLayoutDirection provides direction.value,
            ) {
                MaterialTheme {
                    Box(Modifier.width(widthDp.value)) {
                        val width = with(LocalDensity.current) { widthDp.value.roundToPx() }
                        if (needsSingleColumn(listOf(SearchUiState().presentResult(result.value)), width)) {
                            ColumnSuggestionCard(
                                source = result.value.source,
                                actions = ColumnSuggestionActions(open = { answers += it }, dismiss = { answers += null }),
                            )
                        }
                    }
                }
            }
        }
        val settings = compose.onNodeWithText(localized.getString(R.string.column_suggestion_settings))
        val dismiss = compose.onNodeWithText(localized.getString(R.string.column_suggestion_dismiss))
        settings.assertDoesNotExist()
        result.value = home.copy(title = "$title $title $title $title $title")
        settings.assertIsDisplayed()
        for (fontScale in listOf(1f, 2f)) {
            scale.value = fontScale
            for (rtl in LayoutDirection.entries) {
                for (left in listOf(false, true)) {
                    direction.value = rtl
                    hand.value = left
                    val primary = settings.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                    val secondary = dismiss.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                    if (primary.top == secondary.top) {
                        assertEquals(left, primary.left < secondary.left)
                    } else {
                        assertEquals(true, primary.top >= secondary.bottom)
                    }
                }
            }
        }
        widthDp.value = 280.dp
        val narrowSettings = settings.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val narrowDismiss = dismiss.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(true, narrowSettings.top >= narrowDismiss.bottom)
        widthDp.value = 360.dp
        dismiss.performClick()
        settings.performClick()
        assertEquals(listOf(null, SearchSource.SETTINGS), answers)
        result.value = alarm.copy(title = "ABC")
        settings.assertDoesNotExist()
        if (language == "ru-RU") {
            result.value = alarm
            settings.assertIsDisplayed()
        }
    }
}
