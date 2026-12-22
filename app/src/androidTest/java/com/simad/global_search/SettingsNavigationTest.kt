package com.simad.global_search

import android.content.ComponentName
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.presentation.SettingsChanges
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.feature.settings.ui.SettingsNavigation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun tappingALinkTwiceBeforeRecompositionAddsOnlyOnePage() {
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(),
                    onEvent = {},
                    onSystemAction = {},
                    onDismiss = {},
                )
            }
        }
        val link = compose.onNodeWithText("Search services").fetchSemanticsNode()
        val click = checkNotNull(link.config[SemanticsActions.OnClick].action)
        compose.runOnIdle {
            click()
            click()
        }
        compose.onNodeWithText("Add service").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("User aliases").assertIsDisplayed()
    }

    @Test
    fun appRowsHelpOpensWithoutMovingTheSlider() {
        var events = 0
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(),
                    onEvent = { events++ },
                    onSystemAction = {},
                    onDismiss = {},
                    initialDestination = SettingsDestination.Page(SettingsSection.SEARCH),
                )
            }
        }
        compose.onNodeWithContentDescription("About Maximum app rows").performClick()
        compose.onNodeWithText("Sets the number of application rows shown before expanding the section.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, events) }
    }

    @Test
    fun documentContentsCanBeDisabledBeforeAccessIsGranted() {
        var event: SettingsEvent? = null
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(),
                    onEvent = { event = it },
                    onSystemAction = {},
                    onDismiss = {},
                    initialDestination = SettingsDestination.Page(SettingsSection.FILES),
                )
            }
        }
        compose.onNodeWithText("Search document contents").assertIsOn().performClick()
        compose.runOnIdle { assertEquals(SettingsEvent.FileContents(false), event) }
    }

    @Test
    fun documentContentsHelpDoesNotChangeTheSetting() {
        var events = 0
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(),
                    onEvent = { events++ },
                    onSystemAction = {},
                    onDismiss = {},
                    initialDestination = SettingsDestination.Page(SettingsSection.FILES),
                )
            }
        }
        compose.onNodeWithContentDescription("About Search document contents").performClick()
        compose.onNodeWithText("Search text inside UTF-8 text files, JSON and XML up to 128 KiB. PDF and office documents are not supported. Indexing has a shared size limit.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, events) }
    }

    @Test
    fun appServiceEditorResolvesAnImportedShortComponentName() {
        val component = ComponentName("example.reader", "example.reader.Launcher")
        val app = AppEntry(component, "Installed Reader", emptyMap())
        val service = SearchService(
            id = "reader",
            title = "Reader service",
            destination = SearchServiceDestination.App(component.flattenToShortString()),
            enabled = true,
        )
        val events = mutableListOf<SettingsEvent>()
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(
                        preferences = SearchPreferences(searchServices = listOf(service)),
                        device = DeviceData(apps = listOf(app)),
                    ),
                    onEvent = events::add,
                    onSystemAction = {},
                    onDismiss = {},
                    initialDestination = SettingsDestination.Page(SettingsSection.SERVICES),
                )
            }
        }
        compose.onNodeWithContentDescription("Edit ${app.label}").performClick()
        compose.onNodeWithText(app.label).assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle { assertEquals(listOf(SettingsEvent.SaveService(service.copy(title = component.packageName))), events) }
    }

    @Test
    fun customServiceEntriesAlignWithOtherRowsAndOpenThePickerOrWebsiteEditor() {
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(),
                    onEvent = {},
                    onSystemAction = {},
                    onDismiss = {},
                    initialDestination = SettingsDestination.Page(SettingsSection.SERVICES),
                )
            }
        }

        fun textStart(label: String) = compose
            .onNodeWithText(label, useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot.left

        val standardStart = textStart("Add service")
        compose.onNodeWithText("Add service").performClick()
        assertEquals(standardStart, textStart("Add an app"), 0.1f)
        assertEquals(standardStart, textStart("Add a website"), 0.1f)
        compose.onNodeWithText("Add an app").performClick()
        compose.onNodeWithText("Choose an app").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        compose.onNodeWithText("Save").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Add a website").performClick()
        compose.onNodeWithText("Search URL").assertIsDisplayed()
    }

    @Test
    fun leavingANonEmptyWebsiteDraftRequiresConfirmation() {
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(),
                    onEvent = {},
                    onSystemAction = {},
                    onDismiss = {},
                    initialDestination = SettingsDestination.Page(SettingsSection.SERVICES),
                )
            }
        }
        compose.onNodeWithText("Add service").performClick()
        compose.onNodeWithText("Add a website").performClick()
        val name = "Custom website"
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement(name)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Discard changes?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText(name).assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Discard").performClick()
        compose.onNodeWithText("Add a website").assertIsDisplayed()
    }

    @Test
    fun tappingTwoAppTilesBeforeThePickerClosesAddsOnlyTheFirst() {
        val apps = listOf("Reader", "Notes").map { label ->
            AppEntry(ComponentName("example.apps", "example.apps.$label"), label, emptyMap())
        }
        val preferences = mutableStateOf(SearchPreferences())
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(preferences = preferences.value, device = DeviceData(apps = apps)),
                    onEvent = { event ->
                        if (event is SettingsEvent.PreferenceChange) {
                            preferences.value = SettingsChanges.apply(preferences.value, event)
                        }
                    },
                    onSystemAction = {},
                    onDismiss = {},
                    initialDestination = SettingsDestination.Page(SettingsSection.SERVICE_CATALOG),
                )
            }
        }
        compose.onNodeWithText("Add an app").performClick()
        val select = apps.map { app ->
            val tile = compose.onNode(hasText(app.label) and hasClickAction()).assertIsDisplayed().fetchSemanticsNode()
            checkNotNull(tile.config[SemanticsActions.OnClick].action)
        }
        compose.runOnIdle {
            select.forEach { it() }
        }
        compose.onNodeWithText("Add an app").assertIsDisplayed()
        compose.runOnIdle {
            val added = preferences.value.searchServices.last()
            assertEquals(SearchServiceDestination.App(apps.first().component.flattenToString()), added.destination)
            assertEquals(SearchPreferences().searchServices + added, preferences.value.searchServices)
        }
    }

    @Test
    fun serviceHandleAndBadgeHaveEqualVisualBounds() {
        val services = listOf("First", "Second").map { title ->
            SearchService(id = title, title = title, destination = SearchServiceDestination.Url("https://example.com/?q={query}"), enabled = true)
        }
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(preferences = SearchPreferences(searchServices = services)),
                    onEvent = {},
                    onSystemAction = {},
                    onDismiss = {},
                    initialDestination = SettingsDestination.Page(SettingsSection.SERVICES),
                )
            }
        }
        val handle = compose
            .onAllNodesWithTag("reorder_handle", useUnmergedTree = true)
            .onFirst()
            .fetchSemanticsNode()
            .boundsInRoot
        val badge = compose
            .onAllNodesWithTag("service_badge", useUnmergedTree = true)
            .onFirst()
            .fetchSemanticsNode()
            .boundsInRoot
        assertEquals(badge.width, handle.width, 0.1f)
        assertEquals(badge.height, handle.height, 0.1f)
    }

    @Test
    fun serviceReorderingIsAvailableOnlyWhenAnotherServiceExists() {
        val services = listOf("First", "Second").map { title ->
            SearchService(id = title, title = title, destination = SearchServiceDestination.Url("https://example.com/?q={query}"), enabled = true)
        }
        val preferences = mutableStateOf(SearchPreferences(searchServices = services.take(1)))
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(preferences = preferences.value),
                    onEvent = { event ->
                        if (event is SettingsEvent.PreferenceChange) {
                            preferences.value = SettingsChanges.apply(preferences.value, event)
                        }
                    },
                    onSystemAction = {},
                    onDismiss = {},
                    initialDestination = SettingsDestination.Page(SettingsSection.SERVICES),
                )
            }
        }
        compose.onNodeWithTag("reorder_handle", useUnmergedTree = true).assertDoesNotExist()
        val first = compose.onNodeWithContentDescription("Edit First")
        assertEquals(null, first.fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions))
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions), useUnmergedTree = true).assertCountEquals(0)
        first.performClick()
        compose.onNodeWithText("Search service").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()

        compose.runOnIdle { preferences.value = preferences.value.copy(searchServices = services) }
        compose.onAllNodesWithTag("reorder_handle", useUnmergedTree = true).assertCountEquals(2)
        val action = compose
            .onNodeWithContentDescription("Edit First")
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
            .single { it.label == "Move down" }
        val secondActions = compose
            .onNodeWithContentDescription("Edit Second")
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        assertEquals(listOf("Move up"), secondActions.map { it.label })
        compose.runOnIdle { check(action.action()) }
        compose.runOnIdle { assertEquals(listOf("Second", "First"), preferences.value.searchServices.map { it.id }) }

        val secondRow = compose.onNodeWithContentDescription("Edit Second").fetchSemanticsNode().boundsInRoot
        val firstRow = compose.onNodeWithContentDescription("Edit First").fetchSemanticsNode().boundsInRoot
        val handles = compose.onAllNodesWithTag("reorder_handle", useUnmergedTree = true)
        val handleIndex = handles.fetchSemanticsNodes().indices.minBy { index ->
            kotlin.math.abs(
                handles[index]
                    .fetchSemanticsNode()
                    .boundsInRoot.center.y - secondRow.center.y,
            )
        }
        val distance = firstRow.center.y - secondRow.center.y
        org.junit.Assert.assertTrue(distance > 0f)
        handles[handleIndex].performTouchInput {
            down(center)
            moveTo(center + Offset(0f, distance * 0.7f), delayMillis = 300)
            moveTo(center + Offset(0f, distance), delayMillis = 300)
            up()
        }
        compose.waitUntil(5000) { preferences.value.searchServices.map { it.id } == listOf("First", "Second") }
    }

    @Test
    fun scrollBelongsToTheSettingsEntryUntilItIsClosed() {
        val services = List(32) { index ->
            SearchService(id = "site-$index", title = "Website $index", destination = SearchServiceDestination.Url("https://example.com/?q={query}"), enabled = true)
        }
        compose.setContent {
            MaterialTheme {
                SettingsNavigation(
                    state = SettingsUiState(preferences = SearchPreferences(searchServices = services)),
                    onEvent = {},
                    onSystemAction = {},
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithText("Search services").performClick()
        val first = compose.onNodeWithText("Website 0")
        val last = compose.onNodeWithText("Website 31")
        val firstAtOpening = first.fetchSemanticsNode().boundsInRoot.top
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Website 31"))
        val lastAtEditorOpening = last.fetchSemanticsNode().boundsInRoot.top
        first.assertIsNotDisplayed()
        compose.onNodeWithContentDescription("Edit Website 31").performClick()
        compose.onNodeWithText("Search service").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        last.assertIsDisplayed()
        assertEquals(lastAtEditorOpening, last.fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Search services").performClick()
        first.assertIsDisplayed()
        assertEquals(firstAtOpening, first.fetchSemanticsNode().boundsInRoot.top, 1f)
        last.assertIsNotDisplayed()
    }
}
