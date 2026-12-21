package com.simad.global_search

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.input.TextFieldValue
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.WebTemplates
import com.simad.global_search.data.preferences.PreferencesCodec
import com.simad.global_search.feature.settings.ui.services.ServiceEditorDraft
import org.junit.Assert.*
import org.junit.Test

class WebTemplatesTest {
    @Test
    fun builtInTemplatesAreHttpsAndContainQuery() {
        assertTrue(SearchServiceCatalog.services.isNotEmpty())
        assertTrue(SearchServiceCatalog.services.all { it.valid })
    }

    @Test
    fun savesAnAppServiceWithItsLaunchTargetAndNoUrl() {
        val service = SearchService(
            id = "open-app",
            title = "My app",
            destination = SearchServiceDestination.App("com.example.app/com.example.app.MainActivity"),
            enabled = true,
        )
        val prefs = PreferencesCodec.decodeSettings(settings = null).copy(searchServices = listOf(service))
        val restored = PreferencesCodec.decodeSettings(settings = PreferencesCodec.encodeSettings(prefs))
        assertEquals(service.copy(title = "com.example.app"), restored.searchServices.single())
        assertTrue(service.valid)
        assertFalse(service.copy(destination = SearchServiceDestination.App(null)).valid)
        assertFalse(service.copy(destination = SearchServiceDestination.App("com.example.app/")).valid)
    }

    @Test
    fun customTemplatesRejectUnsafeOrIncompleteUrls() {
        listOf(
            "javascript:{query}",
            "file:///{query}",
            "ftp://example.com?q={query}",
            "https://example.com?q=static",
            "https://user:password@example.com/{query}",
        ).forEach {
            assertFalse(
                it,
                WebTemplates.isValid(it),
            )
        }
        assertTrue(WebTemplates.isValid("https://example.com/?q={query}"))
    }

    @Test
    fun editorKeepsInvalidInputUntilTheUserAppliesTheCorrection() {
        val template = "https://example.com/my search?q={query}"
        val draft = ServiceEditorDraft(
            original = null,
            target = SearchServiceDestination.Url(""),
            initialName = "",
            id = "example",
            nameState = mutableStateOf(TextFieldValue("Example")),
            urlState = mutableStateOf(TextFieldValue(template)),
            chosenAppState = mutableStateOf(null),
            confirmDeleteState = mutableStateOf(false),
        )
        assertFalse(draft.service.valid)
        assertEquals(WebTemplates.Error.SPACES, draft.urlProblem?.error)
        assertEquals(template, draft.url.text)
        draft.correctUrl()
        assertTrue(draft.service.valid)
        assertNull(draft.urlProblem)
        assertEquals(SearchServiceDestination.Url("https://example.com/my%20search?q={query}"), draft.service.destination)
    }

    @Test
    fun correctingSpacesKeepsHttpUntilTheUserChoosesHttps() {
        val template = "http://example.com/my search?q={query}&next=http://example.com/%20"
        val draft = ServiceEditorDraft(
            original = null,
            target = SearchServiceDestination.Url(""),
            initialName = "",
            id = "example",
            nameState = mutableStateOf(TextFieldValue("Example")),
            urlState = mutableStateOf(TextFieldValue(template)),
            chosenAppState = mutableStateOf(null),
            confirmDeleteState = mutableStateOf(false),
        )
        assertFalse(draft.service.valid)
        assertNull(draft.httpsAlternative)
        draft.correctUrl()
        val corrected = template.replace(" ", "%20")
        assertTrue(draft.service.valid)
        assertNull(draft.urlProblem)
        assertEquals(SearchServiceDestination.Url(corrected), draft.service.destination)
        assertNull(WebTemplates.iconOrigin(corrected))
        val prefs = PreferencesCodec.decodeSettings(settings = null).copy(searchServices = listOf(draft.service))
        assertEquals(draft.service, PreferencesCodec.decodeSettings(PreferencesCodec.encodeSettings(prefs)).searchServices.single())
        draft.correctUrl()
        assertEquals(corrected.replaceFirst("http://", "https://"), draft.url.text)
        assertNull(draft.httpsAlternative)
        draft.url = TextFieldValue(corrected.padEnd(SearchService.MAX_TEMPLATE_LENGTH, 'x'))
        assertTrue(draft.service.valid)
        assertNull(draft.httpsAlternative)
    }

    @Test
    fun encodesOnlySpacesInPathAndQueryOnRequest() {
        val template = "https://example.com/my search?q={query}&lang=en us&next=%2F+%20#part"
        val problem = WebTemplates.problem(template)
        assertFalse(WebTemplates.isValid(template))
        assertEquals(WebTemplates.Error.SPACES, problem?.error)
        assertEquals("https://example.com/my%20search?q={query}&lang=en%20us&next=%2F+%20#part", problem?.correction)
        assertTrue(WebTemplates.isValid(requireNotNull(problem?.correction)))
    }

    @Test
    fun unsafeAndAmbiguousTemplatesHaveAnExplanationWithoutACorrection() {
        mapOf(
            "ftp://example.com/my search?q={query}" to WebTemplates.Error.SCHEME,
            "https://bad host/search?q={query}" to WebTemplates.Error.HOST,
            "https:///search?q={query}" to WebTemplates.Error.HOST,
            "https://user@example.com/my search?q={query}" to WebTemplates.Error.CREDENTIALS,
            "https://example.com/my search" to WebTemplates.Error.QUERY,
            "https://example.com/my search?q={query}#a b" to WebTemplates.Error.SYNTAX,
            "https://example.com/my search?q={query}&x=%2" to WebTemplates.Error.SYNTAX,
        ).forEach { (template, error) ->
            assertEquals(template, WebTemplates.Problem(error), WebTemplates.problem(template))
        }
    }

    @Test
    fun rejectsOverlongUrlsWithoutTruncatingOrOfferingAnOversizedCorrection() {
        val limit = SearchService.MAX_TEMPLATE_LENGTH
        val template = "https://example.com/?q={query}&a=".padEnd(limit, 'x')
        assertTrue(WebTemplates.isValid(template))
        val oversized = template + "x"
        val service = SearchService("id", "Website", SearchServiceDestination.Url(oversized)).normalizedForSearch()
        assertFalse(service.valid)
        assertEquals(SearchServiceDestination.Url(oversized), service.destination)
        assertEquals(WebTemplates.Problem(WebTemplates.Error.LENGTH), WebTemplates.problem(template.dropLast(2) + " x"))
    }
}
