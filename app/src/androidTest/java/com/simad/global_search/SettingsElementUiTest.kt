package com.simad.global_search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.catalog.SettingsItem
import com.simad.global_search.feature.settings.catalog.SettingsSlot
import com.simad.global_search.feature.settings.catalog.SettingsText
import com.simad.global_search.feature.settings.presentation.SettingsChanges
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.ui.SettingsGraph
import com.simad.global_search.feature.settings.ui.SettingsListDestination
import com.simad.global_search.feature.settings.ui.SettingsListPage
import com.simad.global_search.feature.settings.ui.components.ReorderRows
import com.simad.global_search.feature.settings.ui.components.SettingsBindings
import com.simad.global_search.feature.settings.ui.components.SettingsElement
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsElementShape
import com.simad.global_search.feature.settings.ui.components.SettingsListScope
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.feature.settings.ui.pages.SettingsPage
import com.simad.global_search.ui.theme.LocalAnimationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsElementUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun switchAndRowTapsTriggerSeparateActions() {
        val checked = mutableStateOf(false)
        var opened = 0
        compose.setContent {
            MaterialTheme {
                SettingsElement(
                    title = "Example service",
                    subtitle = "Search with this service",
                    leading = { Box(Modifier.size(40.dp).testTag("leading")) },
                    modifier = Modifier.testTag("row"),
                    action = SettingsElementAction.SwitchWithChevron(
                        checked = checked.value,
                        onCheckedChange = { checked.value = it },
                        onClick = { opened++ },
                        navigationLabel = "Edit example service",
                    ),
                )
            }
        }
        val row = compose.onNodeWithTag("row")
        val toggle = compose.onNodeWithContentDescription("Example service")
        toggle.assertIsOff().performTouchInput { click() }
        toggle.assertIsOn()
        compose.runOnIdle { assertEquals(0, opened) }

        compose.onNodeWithTag("leading", useUnmergedTree = true).performTouchInput { click() }
        compose.onNodeWithText("Search with this service", useUnmergedTree = true).performTouchInput { click() }
        row.performTouchInput { click(Offset(width - 2f, center.y)) }
        compose.runOnIdle { assertEquals(3, opened) }
        toggle.assertIsOn()

        compose.onNodeWithContentDescription("Edit example service").performClick()
        compose.runOnIdle { assertEquals(4, opened) }
    }

    @Test
    fun reorderHandleConsumesTapWhileSourceTitleToggles() {
        val checked = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                ReorderRows(ids = listOf("Source"), reorder = {}) { label, shape, handle ->
                    SettingsElement(
                        title = label,
                        shape = shape,
                        leading = handle,
                        action = SettingsElementAction.Switch(checked.value) { checked.value = it },
                    )
                }
            }
        }

        val source = compose.onNodeWithText("Source")
        source.assertIsOff()
        compose.onNodeWithContentDescription("Reorder", useUnmergedTree = true).performTouchInput { click() }
        source.assertIsOff()
        compose.onNodeWithText("Source", useUnmergedTree = true).performTouchInput { click() }
        source.assertIsOn()
    }

    @Test
    fun searchTargetRevealsAnOffscreenSetting() {
        displaySettings(page = SettingsSection.SEARCH, targetSetting = SettingId.SEARCH_HISTORY.id, onEvent = {})
        compose.onNodeWithText("Search history").assertIsDisplayed()
    }

    @Test
    fun currencyMenuRetainsItsActionOnASearchTargetRow() {
        displaySettings(page = SettingsSection.MATH, targetSetting = SettingsSlot.QuickCurrencyFrom.name, onEvent = {})
        compose.onNodeWithText("Primary currency").performTouchInput { click() }
        compose.onNodeWithText("Choose currency").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Choose currency").assertDoesNotExist()
    }

    @Test
    fun searchTargetOnlyScrollsEnoughToRevealTheRow() {
        val target = mutableStateOf<String?>(null)
        val height = mutableStateOf(480.dp)
        val content = SettingsListScope().apply {
            settingsGroup {
                (1..12).forEach { number ->
                    val title = "Example $number"
                    this += SettingsRow(key = "row-$number", item = SettingsItem(title, SettingsText { title })) {
                        SettingsElementAction.Switch(checked = false, onCheckedChange = {})
                    }
                }
            }
        }
        compose.setContent {
            MaterialTheme {
                Box(Modifier.height(height.value)) {
                    key(target.value) {
                        SettingsListPage(
                            title = R.string.settings_appearance,
                            onBack = {},
                            targetKey = target.value,
                            entries = content.bind(SettingsBindings(SettingsUiState(), supportsSharedStorage = true)),
                        )
                    }
                }
            }
        }

        fun bounds(title: String) = compose
            .onNodeWithText(title)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        fun viewport() = compose.onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot

        val reduction = with(compose.density) { (viewport().bottom - bounds("Example 4").center.y).toDp() }
        compose.runOnIdle { height.value -= reduction }
        val visible = bounds("Example 2")
        val clipped = bounds("Example 4")
        assertTrue(clipped.height < visible.height)

        compose.runOnIdle { target.value = "Example 2" }
        assertEquals(visible, bounds("Example 2"))

        for (title in listOf("Example 4", "Example 8")) {
            compose.runOnIdle { target.value = title }
            val revealed = bounds(title)
            assertEquals(visible.height, revealed.height, 1f)
            assertTrue(revealed.bottom > viewport().center.y)
        }
    }

    @Test
    fun radioAndCheckboxKeepTheirOwnState() {
        val radio = mutableStateOf(false)
        val checkbox = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                Column {
                    SettingsElement(
                        title = "Calendar colors",
                        shape = SettingsElementShape.TopEdge,
                        action = SettingsElementAction.Radio(selected = radio.value, onClick = { radio.value = true }),
                    )
                    SettingsElement(
                        title = "Work calendar",
                        shape = SettingsElementShape.BottomEdge,
                        action = SettingsElementAction.Checkbox(checkbox.value) { checkbox.value = it },
                    )
                }
            }
        }
        val radioRow = compose.onNodeWithText("Calendar colors")
        val checkboxRow = compose.onNodeWithText("Work calendar")
        radioRow.assertIsNotSelected()
        checkboxRow.assertIsOff()
        radioRow.performTouchInput { click() }
        radioRow.assertIsSelected()
        checkboxRow.assertIsOff().performTouchInput { click() }
        checkboxRow.assertIsOn()
        radioRow.assertIsSelected()
    }

    @Test
    fun calendarOptionsExposeASingleSelectionGroup() {
        displaySettings(page = SettingsSection.CALENDAR_COLORS, onEvent = {})
        compose
            .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup), useUnmergedTree = true)
            .assertExists()
    }

    @Test
    fun presetButtonAddsTheNamedService() {
        val events = mutableListOf<SettingsEvent>()
        val first = SearchServiceCatalog.services.first()
        displaySettings(page = SettingsSection.SERVICES, onEvent = events::add)
        compose.onNodeWithText(first.title).assertIsDisplayed()
        compose.onNodeWithContentDescription("Add ${first.title}").performClick()
        compose.runOnIdle {
            assertEquals(listOf(SettingsEvent.SaveService(first.copy(enabled = true))), events)
        }
    }

    @Test
    fun resetRequiresConfirmation() {
        val events = mutableListOf<SettingsEvent>()
        displaySettings(page = SettingsSection.APPEARANCE, onEvent = events::add)
        val title = "Reset icons"
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(title))
        compose.onNodeWithText(title).performClick()
        compose.onNodeWithText("Restore the default icon size and corner radius?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertTrue(events.isEmpty()) }

        compose.onNodeWithText(title).performClick()
        compose.onNodeWithText("Reset", substring = false).performClick()
        compose.runOnIdle { assertEquals(listOf(SettingsEvent.ResetIcons), events) }
    }

    @Test
    fun animationSwitchesShowTemporaryAndManualOverrides() {
        val settings = mutableStateOf(
            SearchPreferences(
                animation = AnimationPreferences(
                    lowBattery = true,
                    automaticTypes = setOf(AnimationType.SEARCH_RESULTS),
                ),
            ),
        )
        val level = mutableStateOf(15)
        compose.setContent {
            MaterialTheme {
                val current = settings.value
                CompositionLocalProvider(
                    LocalAnimationPolicy provides current.animation.resolve(level.value, false, false),
                ) {
                    Box(Modifier.height(480.dp)) {
                        SettingsListDestination(
                            state = SettingsUiState(preferences = current),
                            page = SettingsGraph.definition(SettingsSection.APPEARANCE) as SettingsPage.ListPage,
                            onEvent = { event ->
                                if (event is SettingsEvent.PreferenceChange) {
                                    settings.value = SettingsChanges.apply(settings.value, event)
                                }
                            },
                            onNavigate = {},
                            onBack = {},
                            onSystemAction = {},
                        )
                    }
                }
            }
        }

        fun scrollTo(title: String) = compose.onNode(hasScrollAction()).performScrollToNode(hasText(title))

        val resultsTitle = "Search results and tiles"
        val masterTitle = "Animations"
        val results = compose.onNodeWithText(resultsTitle)
        val master = compose.onNodeWithText(masterTitle)
        scrollTo(resultsTitle)
        results.assertIsOff().assertIsNotEnabled()
        compose.runOnIdle { level.value = 20 }
        results.assertIsOn().assertIsEnabled()
        scrollTo(masterTitle)
        master.performClick()
        scrollTo(resultsTitle)
        results.assertIsOff().assertIsNotEnabled()
        scrollTo(masterTitle)
        master.assertIsEnabled().performClick()
        scrollTo(resultsTitle)
        results.assertIsOn().assertIsEnabled()
    }

    @Test
    fun revokeRequiresConfirmationAndUsesTheSelectedFolder() {
        val folders = listOf("content://folders/first", "content://folders/second")
        val events = mutableListOf<SettingsEvent>()
        displaySettings(
            page = SettingsSection.FILE_FOLDERS,
            preferences = SearchPreferences(folders = folders),
            onEvent = events::add,
        )
        val second = compose.onNodeWithText(folders.last())
        second.performClick()
        compose.onNodeWithText("Global Search will stop using this folder.\n\n${folders.last()}").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertTrue(events.isEmpty()) }

        second.performClick()
        compose.onNodeWithText("Revoke access").performClick()
        compose.runOnIdle { assertEquals(listOf(SettingsEvent.FolderRemoved(folders.last())), events) }
    }

    private fun displaySettings(
        page: SettingsSection,
        preferences: SearchPreferences = SearchPreferences(),
        targetSetting: String? = null,
        onEvent: (SettingsEvent) -> Unit,
    ) {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.height(480.dp)) {
                    SettingsListDestination(
                        state = SettingsUiState(preferences = preferences),
                        page = SettingsGraph.definition(page) as SettingsPage.ListPage,
                        onEvent = onEvent,
                        onNavigate = {},
                        onBack = {},
                        onSystemAction = {},
                        targetSetting = targetSetting,
                    )
                }
            }
        }
    }
}
