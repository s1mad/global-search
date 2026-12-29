package com.simad.global_search

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.ResultColumns
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.feature.settings.catalog.SettingsItem
import com.simad.global_search.feature.settings.catalog.SettingsSlot
import com.simad.global_search.feature.settings.catalog.SettingsText
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.presentation.SettingsChanges
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsSystemAction
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.ui.SettingsGraph
import com.simad.global_search.feature.settings.ui.SettingsListDestination
import com.simad.global_search.feature.settings.ui.SettingsListPage
import com.simad.global_search.feature.settings.ui.SettingsNavigation
import com.simad.global_search.feature.settings.ui.components.ReorderRows
import com.simad.global_search.feature.settings.ui.components.SettingsBindings
import com.simad.global_search.feature.settings.ui.components.SettingsElement
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsElementShape
import com.simad.global_search.feature.settings.ui.components.SettingsListScope
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.feature.settings.ui.pages.SettingsPage
import com.simad.global_search.platform.access.AccessPurpose
import com.simad.global_search.platform.access.SearchAccessRequest
import com.simad.global_search.ui.theme.LocalAnimationPolicy
import com.simad.global_search.ui.theme.SearchTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsElementUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun onlyWrappedSettingsLabelsUseCompactSpacingAtLargeFontSizes() {
        val scale = mutableStateOf(1f)
        val wrappedTitle = "Две колонки для файлов"
        val shortTitle = "Файлы"
        val wrappedSubtitle = "Выбранные папки для поиска файлов"
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.value)) {
                SearchTheme(palette = SearchPreferences().palette) {
                    Column(Modifier.width(220.dp)) {
                        SettingsElement(
                            title = wrappedTitle,
                            action = SettingsElementAction.Switch(checked = true, onCheckedChange = {}),
                        )
                        SettingsElement(title = shortTitle, subtitle = wrappedSubtitle, action = null)
                    }
                }
            }
        }

        fun layout(text: String): TextLayoutResult {
            val layouts = mutableListOf<TextLayoutResult>()
            compose
                .onNodeWithText(text, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single()
        }

        val titleHeight = layout(wrappedTitle).layoutInput.style.lineHeight
        val subtitleHeight = layout(wrappedSubtitle).layoutInput.style.lineHeight
        assertTrue(titleHeight != 1.em)
        assertTrue(subtitleHeight != 1.em)

        compose.runOnIdle { scale.value = 2f }

        assertTrue(layout(wrappedTitle).lineCount > 1)
        assertEquals(1.em, layout(wrappedTitle).layoutInput.style.lineHeight)
        assertTrue(layout(wrappedSubtitle).lineCount > 1)
        assertEquals(1.em, layout(wrappedSubtitle).layoutInput.style.lineHeight)
        assertEquals(1, layout(shortTitle).lineCount)
        assertEquals(titleHeight, layout(shortTitle).layoutInput.style.lineHeight)
    }

    @Test
    fun openingColumnSettingsRevealsTheWholePreview() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        displaySettings(
            page = SettingsSection.ACCESS,
            preferences = SearchPreferences(resultColumns = ResultColumns(contacts = 1)),
            targetSetting = SettingId.CONTACT_COLUMNS.id,
            onEvent = {},
        )
        val description = context.getString(R.string.column_preview_one, context.getString(SearchSource.CONTACTS.title))
        val setting = compose.onNodeWithText(context.getString(R.string.contact_columns)).assertIsDisplayed().fetchSemanticsNode()
        val preview = compose.onNodeWithContentDescription(description).assertIsDisplayed().fetchSemanticsNode()
        assertEquals(setting.size.height.toFloat(), setting.boundsInRoot.height, 1f)
        assertEquals(preview.size.height.toFloat(), preview.boundsInRoot.height, 1f)
        assertTrue(setting.boundsInRoot.bottom <= preview.boundsInRoot.top)
    }

    @Test
    fun commonColumnChoicesReflectMixedAndIndividualSettings() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = mutableStateOf(SearchPreferences(resultColumns = ResultColumns(contacts = 1)))
        compose.setContent {
            MaterialTheme {
                SettingsListDestination(
                    state = SettingsUiState(preferences = preferences.value),
                    page = SettingsGraph.definition(SettingsSection.SEARCH) as SettingsPage.ListPage,
                    onEvent = { event ->
                        if (event is SettingsEvent.PreferenceChange) preferences.value = SettingsChanges.apply(preferences.value, event)
                    },
                    onNavigate = {},
                    onBack = {},
                    onSystemAction = {},
                    targetSetting = null,
                )
            }
        }

        fun row(label: Int) = context.getString(label).let { text ->
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
            compose.onNodeWithText(text)
        }

        row(R.string.column_mixed).assertIsDisplayed()
        row(R.string.all_one_column).assertIsNotSelected()
        row(R.string.all_two_columns).assertIsNotSelected().performClick()
        row(R.string.all_two_columns).assertIsSelected()
        org.junit.Assert.assertTrue(ResultColumns.editableSources.all { preferences.value.resultColumns.forSource(it) == 2 })
        row(R.string.all_one_column).assertIsNotSelected().performClick()
        row(R.string.all_one_column).assertIsSelected()
        org.junit.Assert.assertTrue(ResultColumns.editableSources.all { preferences.value.resultColumns.forSource(it) == 1 })
    }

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
        source.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
        source.assertIsOff()
        compose.onNodeWithTag("reorder_handle", useUnmergedTree = true).performTouchInput { click() }
        source.assertIsOff()
        compose.onNodeWithText("Source", useUnmergedTree = true).performTouchInput { click() }
        source.assertIsOn()
    }

    @Test
    fun reorderMenuCanBeOpenedAndActivatedWithTheKeyboard() {
        val order = mutableStateOf(listOf("Apps", "Contacts"))
        compose.setContent {
            MaterialTheme {
                ReorderRows(ids = order.value, reorder = { order.value = it }) { title, shape, handle ->
                    SettingsElement(title, action = null, shape = shape, leading = handle)
                }
            }
        }

        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        val handle = compose.onNodeWithContentDescription("Reorder Contacts")
        handle.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        handle.assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)

        val move = compose.onNodeWithText("Move up").assertIsEnabled()
        move.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        move.assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
        compose.runOnIdle { assertEquals(listOf("Contacts", "Apps"), order.value) }
    }

    @Test
    fun searchTargetRevealsAnOffscreenSetting() {
        displaySettings(page = SettingsSection.SEARCH, targetSetting = SettingId.SEARCH_HISTORY.id, onEvent = {})
        compose.onNodeWithText("Search history").assertIsDisplayed()
    }

    @Test
    fun historyAndLaunchStatisticsHaveSeparateConfirmations() {
        val events = mutableListOf<SettingsEvent>()
        displaySettings(page = SettingsSection.SEARCH, targetSetting = SettingsSlot.ClearLaunchStatistics.name, onEvent = { events += it })
        val history = compose.onNodeWithText("Clear search history")
        val statistics = compose.onNodeWithText("Clear launch statistics")

        history.performClick()
        compose.onNodeWithText("Delete saved queries and opened results from this device? This cannot be undone.").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertTrue(events.isEmpty()) }
        history.performClick()
        compose.onNodeWithText("Clear").performClick()

        statistics.performClick()
        compose.onNodeWithText("Delete the app launch statistics used to rank results? This cannot be undone.").assertIsDisplayed()
        compose.onNodeWithText("Clear").performClick()
        compose.runOnIdle {
            assertEquals(listOf(SettingsEvent.ClearActivity.History, SettingsEvent.ClearActivity.LaunchStatistics), events)
        }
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
    fun presetRowAddsTheNamedService() {
        val events = mutableListOf<SettingsEvent>()
        val first = SearchServiceCatalog.services.first()
        displayServiceNavigation(SettingsSection.SERVICE_CATALOG, SearchPreferences(searchServices = emptyList()), events::add)
        compose.onNodeWithText(first.title).assertIsDisplayed().performClick()
        compose.onNodeWithText("Add").performClick()
        compose.runOnIdle {
            assertEquals(listOf(SettingsEvent.AddServicePreset(first.id)), events)
        }
    }

    @Test
    fun serviceSettingsExposeTheCatalogAndItsCustomServiceActions() {
        val destination = mutableStateOf<SettingsDestination>(SettingsDestination.Page(SettingsSection.SERVICES))
        val events = mutableListOf<SettingsDestination>()
        compose.setContent {
            MaterialTheme {
                val page = destination.value as SettingsDestination.Page
                SettingsListDestination(
                    state = SettingsUiState(),
                    page = SettingsGraph.definition(page.section) as SettingsPage.ListPage,
                    onEvent = {},
                    onNavigate = {
                        if (it is SettingsDestination.Page) destination.value = it else events.add(it)
                    },
                    onBack = {},
                    onSystemAction = {},
                )
            }
        }
        compose.onNodeWithText("Add service").performClick()
        compose.onNodeWithText("Add an app").performClick()
        compose.onNodeWithText("Add a website").performClick()
        compose.runOnIdle {
            assertEquals(
                listOf(SettingsDestination.PickServiceApp(), SettingsDestination.NewWebsiteService),
                events,
            )
        }
    }

    @Test
    fun serviceDraggedAboveItsListStaysBelowNavigationAndMovesFirst() {
        val services = sampleServices(3)
        val events = mutableListOf<SettingsEvent>()
        displaySettings(SettingsSection.SERVICES, SearchPreferences(searchServices = services), onEvent = events::add)
        val moving = services[1]
        val scroll = compose.onNode(hasScrollAction())
        scroll.performScrollToNode(hasText("Previously added"))
        val viewport = scroll.fetchSemanticsNode().boundsInRoot
        val navigation = compose.onNodeWithText("Previously added")
        val offset = navigation.fetchSemanticsNode().boundsInRoot.top - viewport.top
        scroll.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, offset) }
        val previous = navigation.fetchSemanticsNode().boundsInRoot
        val handle = compose
            .onNode(
                hasTestTag("reorder_handle") and hasAnyAncestor(hasContentDescription("Edit ${moving.title}")),
                useUnmergedTree = true,
            ).fetchSemanticsNode()
            .boundsInRoot
        compose.mainClock.autoAdvance = false
        try {
            scroll.performTouchInput {
                down(handle.center - viewport.topLeft)
                moveTo(Offset(handle.center.x, previous.center.y) - viewport.topLeft)
            }
            compose.mainClock.advanceTimeBy(96)
            val row = compose.onNodeWithText(moving.title).fetchSemanticsNode().boundsInRoot
            assertTrue(row.top >= previous.bottom)
            scroll.performTouchInput { up() }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithText("Move up").assertDoesNotExist()
        compose.onNodeWithText("Move down").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(listOf(SettingsEvent.ServiceOrder(listOf(moving.id, services[0].id, services[2].id))), events)
        }
    }

    @Test
    fun draggingAServiceAtTheBottomScrollsTheListUntilDrop() {
        val services = sampleServices(12)
        val events = mutableListOf<SettingsEvent>()
        displaySettings(SettingsSection.SERVICES, SearchPreferences(searchServices = services), onEvent = events::add)
        val moving = services.first()
        val scroll = compose.onNode(hasScrollAction())
        scroll.performScrollToNode(hasText(moving.title))
        val viewport = scroll.fetchSemanticsNode().boundsInRoot
        val handle = compose
            .onNode(
                hasTestTag("reorder_handle") and hasAnyAncestor(hasContentDescription("Edit ${moving.title}")),
                useUnmergedTree = true,
            ).fetchSemanticsNode()
            .boundsInRoot
        compose.mainClock.autoAdvance = false
        try {
            scroll.performTouchInput {
                down(handle.center - viewport.topLeft)
                moveTo(Offset(handle.center.x, viewport.bottom - 1f) - viewport.topLeft)
            }
            compose.mainClock.advanceTimeBy(2200)
            compose.onNodeWithText(services.last().title).assertIsDisplayed()
            scroll.performTouchInput { up() }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.runOnIdle {
            assertEquals(listOf(SettingsEvent.ServiceOrder(services.drop(1).map { it.id } + moving.id)), events)
        }
    }

    @Test
    fun archivedServiceRowKeepsRestoreAndPermanentRemovalSeparate() {
        val title = "A research service with a long descriptive name for finding published papers"
        val service = SearchService(
            id = "archive",
            title = title,
            destination = SearchServiceDestination.Url("https://example.com/search?q={query}"),
        )
        val events = mutableListOf<SettingsEvent>()
        displayServiceNavigation(SettingsSection.PREVIOUS_SERVICES, SearchPreferences(previousSearchServices = listOf(service)), events::add)

        compose.onNodeWithText(title).assertIsDisplayed().performClick()
        val delete = hasText("Delete permanently") and hasClickAction()
        compose.onNode(delete and !hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertTrue(events.isEmpty()) }

        compose.onNodeWithText("Restore").performClick()
        compose.runOnIdle { assertEquals(listOf(SettingsEvent.RestoreService(service.id)), events) }

        compose.onNodeWithText(title).performClick()
        compose.onNode(delete and !hasAnyAncestor(isDialog())).performClick()
        compose.onNode(delete and hasAnyAncestor(isDialog())).performClick()
        compose.runOnIdle {
            assertEquals(listOf(SettingsEvent.RestoreService(service.id), SettingsEvent.ForgetService(service.id)), events)
        }
    }

    @Test
    fun readyToUseServiceCanBeRemovedAndRestoredWithoutAnEditor() {
        val google = SearchServiceCatalog.defaults.first()
        val preferences = mutableStateOf(SearchPreferences(searchServices = listOf(google)))
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(preferences = preferences.value),
                    onEvent = { event ->
                        if (event is SettingsEvent.PreferenceChange) preferences.value = SettingsChanges.apply(preferences.value, event)
                    },
                    onDismiss = {},
                    onSystemAction = {},
                    initialDestination = SettingsDestination.Page(SettingsSection.SERVICES),
                )
            }
        }
        compose.onNodeWithText(google.title).performClick()
        compose.onNodeWithText("Name").assertDoesNotExist()
        compose.onNodeWithText("Search URL").assertDoesNotExist()
        val delete = hasText("Delete") and hasClickAction()
        compose.onNode(delete and !hasAnyAncestor(isDialog())).performClick()
        compose.onNode(delete and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("No active search services").assertIsDisplayed()
        compose.onNodeWithText("Previously added").performClick()
        compose.onNodeWithText(google.title).performClick()
        compose.onNodeWithText("Delete permanently").assertDoesNotExist()
        compose.onNodeWithText("Restore").performClick()
        compose.onNodeWithText("No previously added services").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText(google.title).assertIsDisplayed()
    }

    private fun displayServiceNavigation(
        section: SettingsSection,
        preferences: SearchPreferences,
        onEvent: (SettingsEvent) -> Unit,
    ) {
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(preferences = preferences),
                    onEvent = onEvent,
                    onDismiss = {},
                    onSystemAction = {},
                    initialDestination = SettingsDestination.Page(section),
                )
            }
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
        val root = "content://com.android.externalstorage.documents/tree/primary%3A"
        val folders = listOf("${root}Pictures", "${root}Documents%2FA+B%20files")
        val events = mutableListOf<SettingsEvent>()
        displaySettings(
            page = SettingsSection.FILE_FOLDERS,
            preferences = SearchPreferences(folders = folders),
            permissions = DevicePermissions(readableFolders = folders.toSet()),
            onEvent = events::add,
        )
        val label = "Documents/A+B files"
        compose.onNodeWithText(label).assertIsDisplayed()
        compose.onNodeWithText(folders.last(), substring = true).assertDoesNotExist()
        val second = compose.onNodeWithContentDescription("Remove $label from the list")
        second.performClick()
        compose.onNodeWithText("Global Search will stop using this folder.\n\n$label").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertTrue(events.isEmpty()) }

        second.performClick()
        compose.onNodeWithText("Revoke access").performClick()
        compose.runOnIdle { assertEquals(listOf(SettingsEvent.FolderRemoved(folders.last())), events) }
    }

    @Test
    fun matchingPathsOnDifferentVolumesHaveDistinctRemovalActions() {
        val root = "content://com.android.externalstorage.documents/tree/"
        val folders = listOf("${root}primary%3ADocuments", "${root}AC12-34EF%3ADocuments")
        val events = mutableListOf<SettingsEvent>()
        displaySettings(
            page = SettingsSection.FILE_FOLDERS,
            preferences = SearchPreferences(folders = folders),
            permissions = DevicePermissions(readableFolders = folders.toSet()),
            onEvent = events::add,
        )
        compose.onNodeWithText("Internal storage", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Access granted").assertDoesNotExist()
        for (path in listOf("Documents", "AC12-34EF / Documents")) {
            compose
                .onNodeWithText(path)
                .assertIsDisplayed()
                .assert(!hasClickAction())
                .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
            val remove = "Remove $path from the list"
            compose
                .onNodeWithContentDescription(remove)
                .assert(hasClickAction())
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(remove)))
                .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
        }
        compose.onNodeWithContentDescription("Remove AC12-34EF / Documents from the list").performClick()
        compose.onNodeWithText("Revoke access").performClick()
        compose.runOnIdle { assertEquals(listOf(SettingsEvent.FolderRemoved(folders.last())), events) }
    }

    @Test
    fun lostFolderCanBeSelectedAgainOrRemovedWhileAnotherRemainsReadable() {
        val folders = listOf("content://provider/tree/Photos", "content://provider/tree/Notes")
        val actions = mutableListOf<SettingsSystemAction>()
        val events = mutableListOf<SettingsEvent>()
        displaySettings(
            page = SettingsSection.FILE_FOLDERS,
            preferences = SearchPreferences(folders = folders),
            permissions = DevicePermissions(readableFolders = setOf(folders.first())),
            onSystemAction = actions::add,
            onEvent = events::add,
        )
        compose.onNodeWithText("Access granted").assertDoesNotExist()
        compose.onNodeWithText("No access · Select again").performClick()
        compose.runOnIdle {
            assertEquals(listOf(SettingsSystemAction.Access(SearchAccessRequest(SearchSource.FILES, AccessPurpose.AddFolder, folders.last()))), actions)
            assertTrue(events.isEmpty())
        }
        compose.onNodeWithContentDescription("Remove Notes from the list").performClick()
        compose.onNodeWithText("Remove from list").performClick()
        compose.runOnIdle { assertEquals(listOf(SettingsEvent.FolderRemoved(folders.last())), events) }
    }

    private fun sampleServices(count: Int): List<SearchService> = List(count) { index ->
        SearchService(
            id = "service-$index",
            title = "Example service $index",
            destination = SearchServiceDestination.Url("https://example.com/search?q={query}"),
        )
    }

    private fun displaySettings(
        page: SettingsSection,
        preferences: SearchPreferences = SearchPreferences(),
        targetSetting: String? = null,
        permissions: DevicePermissions = DevicePermissions(),
        onSystemAction: (SettingsSystemAction) -> Unit = {},
        onEvent: (SettingsEvent) -> Unit,
    ) {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.height(480.dp)) {
                    SettingsListDestination(
                        state = SettingsUiState(preferences = preferences, device = DeviceData(permissions = permissions)),
                        page = SettingsGraph.definition(page) as SettingsPage.ListPage,
                        onEvent = onEvent,
                        onNavigate = {},
                        onBack = {},
                        onSystemAction = onSystemAction,
                        targetSetting = targetSetting,
                    )
                }
            }
        }
    }
}
