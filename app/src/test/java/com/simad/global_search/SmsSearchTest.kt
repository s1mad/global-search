package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.search.SourceQuery
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.DevicePermissions
import com.simad.global_search.data.device.SearchAccessDecision
import com.simad.global_search.data.sms.SmsSearch
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchInput
import com.simad.global_search.feature.search.model.SearchProviderPhase
import com.simad.global_search.feature.search.model.SearchProviderSnapshot
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import com.simad.global_search.feature.search.model.SearchState
import com.simad.global_search.feature.search.presentation.SearchAccessAction
import com.simad.global_search.feature.search.presentation.SearchUiState
import com.simad.global_search.feature.search.presentation.resultForKeyboardSelection
import com.simad.global_search.feature.search.presentation.smsCard
import com.simad.global_search.platform.access.AccessAction
import com.simad.global_search.platform.access.AccessPurpose
import com.simad.global_search.platform.access.SearchAccessRequest
import com.simad.global_search.platform.access.accessDialogData
import com.simad.global_search.platform.access.qualifiesAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsSearchTest {
    @Test
    fun findsWordsLateInMessageAndShowsSnippetAroundMatch() {
        val body = "Other words ".repeat(20) + "Delivery\nTOMORROW at noon."
        val excerpt = SmsSearch("delivery tomorrow").excerpt(body, "", null)?.text

        assertTrue(requireNotNull(excerpt).startsWith("…"))
        assertTrue(excerpt.contains("Delivery TOMORROW at noon."))
        assertTrue(excerpt.length < body.length)
        assertNull(SmsSearch("different words").excerpt(body, "", null))
    }

    @Test
    fun searchesFormattedPhoneAndOptionalContactName() {
        val body = "On my way"
        val phone = "+1 (415) 555-0112"

        assertEquals(body, SmsSearch("415555-0112").excerpt(body, phone, null)?.text)
        assertEquals(body, SmsSearch("service").excerpt(body, "Service123", null)?.text)
        assertNull(SmsSearch("123-4").excerpt(body, "Service123456", null))
        assertEquals(body, SmsSearch("иван").excerpt(body, phone, "Иванова Анна")?.text)
        assertNull(SmsSearch("иван").excerpt(body, phone, null)?.text)
        assertNull(SmsSearch(" ").excerpt(body, phone, "Иванова Анна")?.text)
    }

    @Test
    fun highlightsRepeatedBodyMatchesAndCroppedMatch() {
        val query = "  ПРИВЕТ   мир "
        val search = SmsSearch(query)
        val excerpt = requireNotNull(search.excerpt("начало " + "Привет мир! ".repeat(20), "", null))
        val card = smsResult()
            .copy(
                subtitle = excerpt.text,
                details = SearchResultDetails.Sms(1, null, excerpt.matches),
            ).smsCard()
        assertEquals(13, card.subtitleMatches.size)
        assertEquals("Привет мир", excerpt.text.substring(card.subtitleMatches.first()))
        assertTrue(card.subtitleMatches.last().last == excerpt.text.lastIndex)

        val late = requireNotNull(search.excerpt("другое ".repeat(10) + "Привет мир", "", null))
        assertTrue(late.text.startsWith("…"))
        assertEquals("Привет мир", late.text.substring(late.matches.single()))
    }

    @Test
    fun highlightsOnlyActualMatchesIncludingOverlaps() {
        val partial = requireNotNull(SmsSearch("код").excerpt("код к", "", null))
        val overlapping = requireNotNull(SmsSearch("111").excerpt("1111", "", null))
        assertEquals(listOf(0..2), partial.matches)
        assertEquals(listOf(0..2, 1..3), overlapping.matches)
        val card = smsResult()
            .copy(
                subtitle = overlapping.text,
                details = SearchResultDetails.Sms(1, null, overlapping.matches),
            ).smsCard()
        assertEquals(overlapping.matches, card.subtitleMatches)
    }

    @Test
    fun doesNotHighlightPartialBodyForNameOrNumberMatch() {
        for ((query, address, name) in listOf(Triple("иванов", "555", "Иванов"), Triple("123456", "123456", null))) {
            val excerpt = requireNotNull(SmsSearch(query).excerpt("Текст ${query.dropLast(1)}", address, name))
            val card = smsResult()
                .copy(
                    subtitle = excerpt.text,
                    details = SearchResultDetails.Sms(1, name, excerpt.matches),
                ).smsCard()
            assertTrue(card.subtitleMatches.isEmpty())
        }
    }

    @Test
    fun bothPrefixesSelectSms() {
        for (prefix in listOf("sms", "СМС")) {
            assertEquals(SearchSource.SMS, SourceQuery.parse("$prefix: delivery").source)
            assertEquals("delivery", SourceQuery.parse("$prefix: delivery").query)
        }
    }

    @Test
    fun explicitAccessPromptAsksForSmsIndependentlyOfContacts() {
        val request = SearchAccessRequest(SearchSource.SMS, AccessPurpose.Search)
        val preferences = SearchPreferences()
        val dialog = accessDialogData(
            request,
            message = null,
            settingsRequired = false,
            folderAvailable = true,
            sharedAvailable = true,
            appSettingsAvailable = true,
            permissionGroup = null,
        )

        assertEquals(R.string.search_access_sms_help, dialog.text)
        assertEquals(listOf(AccessAction.Permission, AccessAction.Hide, AccessAction.Close), dialog.actions.map { it.action })
        assertTrue(qualifiesAccess(request, DevicePermissions(sms = true), preferences))
        assertFalse(qualifiesAccess(request, DevicePermissions(contacts = true), preferences))
    }

    @Test
    fun revokingSmsRemovesDisplayedResultsAndDisallowsKeyboardSelection() {
        val result = smsResult()
        val allowed = state(result, DevicePermissions(sms = true))
        val revoked = allowed.copy(device = DeviceData(permissions = DevicePermissions()))
        assertEquals(listOf(result), allowed.sources.getValue(SearchSource.SMS).visible)
        assertNotNull(resultForKeyboardSelection(allowed, allowed, result))
        assertTrue(
            revoked.sources
                .getValue(SearchSource.SMS)
                .visible
                .isNullOrEmpty(),
        )
        assertNull(resultForKeyboardSelection(allowed, revoked, result))
        assertEquals(SearchAccessAction.Configure, revoked.sources.getValue(SearchSource.SMS).accessAction)

        val denied = revoked.copy(
            input = SearchInput("delivery"),
            results = revoked.results.copy(sourceFilter = null),
            device = DeviceData(accessDecisions = mapOf(SearchSource.SMS to SearchAccessDecision.Denied)),
        )
        assertNull(denied.sources.getValue(SearchSource.SMS).accessAction)
    }

    @Test
    fun onlyResultsWithContactDataRequireContactsAccess() {
        val permissions = DevicePermissions(sms = true)
        val numberOnly = smsResult()
        val withName = smsResult(contactName = "Alex")
        assertTrue(
            state(withName, permissions)
                .sources
                .getValue(SearchSource.SMS)
                .visible
                .isNullOrEmpty(),
        )
        assertEquals(listOf(numberOnly), state(numberOnly, permissions).sources.getValue(SearchSource.SMS).visible)
    }

    private fun state(
        result: SearchResult,
        permissions: DevicePermissions,
    ) = SearchUiState(
        input = SearchInput("sms: delivery"),
        preferences = SearchPreferences(enabled = setOf(SearchSource.SMS)),
        device = DeviceData(permissions = permissions),
        results = SearchState(
            query = "delivery",
            sourceFilter = SearchSource.SMS,
            providers = mapOf(SearchSource.SMS to SearchProviderSnapshot(SearchProviderPhase.Ready, displayed = listOf(result))),
        ),
        resultsCurrent = true,
    )

    private fun smsResult(contactName: String? = null) = SearchResult(
        id = "sms:7",
        title = contactName ?: "5550112",
        subtitle = "Delivery tomorrow",
        source = SearchSource.SMS,
        score = 1,
        action = ResultAction.OpenSmsConversation("5550112"),
        details = SearchResultDetails.Sms(timestamp = 1, contactName = contactName),
    )
}
