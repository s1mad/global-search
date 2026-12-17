package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.data.preferences.PreferencesCodec
import com.simad.global_search.data.preferences.SettingsFormat
import com.simad.global_search.data.preferences.StoredSettings
import com.simad.global_search.data.web.WebsiteIconLocation
import com.simad.global_search.feature.settings.presentation.ServiceMoveDirection
import com.simad.global_search.feature.settings.presentation.ServicePresetStatus
import com.simad.global_search.feature.settings.presentation.SettingsChanges
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsUiState
import com.simad.global_search.presentation.monogram
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class SearchServiceSettingsTest {
    @Test
    fun appServicesDeriveTheirStoredTitleFromTheComponentAcrossUpdateAndImport() {
        val old = PreferencesCodec
            .readSettings(
                """{"searchServices":[{"id":"app","title":"Old shortcut","localizedTitles":{"ru":"Старое имя"},"handoff":"COPY_AND_OPEN_APP","appComponent":"app.test/.Main","enabled":true}]}""",
            ).preferences
        val app = old.searchServices.single()
        assertTrue(app.valid)
        val missing = SettingsUiState(preferences = old).activeServices.single().presentation
        assertEquals("app.test", missing.titleFor("ru"))
        assertEquals("A", missing.icon.artwork.label("ru"))

        val edited = app.edit(displayedTitle = "Old shortcut", name = "Ignored", template = "", component = "app.next/.Next")
        val changed = SettingsChanges.apply(old, SettingsEvent.SaveService(edited))
        assertEquals(app.id, changed.searchServices.single().id)
        assertEquals("app.next", changed.searchServices.single().title)
        val exported = Json.parseToJsonElement(PreferencesCodec.encodeSettings(changed)).jsonObject
        val exportedApp = exported
            .getValue("searchServices")
            .jsonArray
            .single()
            .jsonObject
        val legacyExport = JsonObject(exported + ("searchServices" to JsonArray(listOf(JsonObject(exportedApp + ("title" to JsonPrimitive("Legacy name")))))))
        val reopened = PreferencesCodec.decodeImportedSettings(legacyExport.toString())
        assertEquals(changed.searchServices, reopened?.searchServices)
    }

    @Test
    fun importedAppServicesWithoutValidComponentsKeepAnArchiveLabel() {
        val defaults = PreferencesCodec.decodeSettings(null)
        val exported = Json.parseToJsonElement(PreferencesCodec.encodeSettings(defaults)).jsonObject
        val damaged = Json.parseToJsonElement(
            """
            [
                {"id":"missing","title":"Old shortcut","localizedTitles":{"ru":"Imported label"},"handoff":"COPY_AND_OPEN_APP","enabled":true},
                {"id":"malformed","title":"","handoff":"COPY_AND_OPEN_APP","appComponent":"example.missing","enabled":true},
                {"id":"incomplete","title":"Incomplete shortcut","handoff":"COPY_AND_OPEN_APP","appComponent":"example.missing/","enabled":true}
            ]
            """.trimIndent(),
        )
        val imported = requireNotNull(PreferencesCodec.decodeImportedSettings(JsonObject(exported + ("searchServices" to damaged)).toString()))
        assertTrue(imported.searchServices.isEmpty())
        val previous = SettingsUiState(preferences = imported).previousServices
        assertEquals(listOf("Old shortcut", "malformed", "Incomplete shortcut"), previous.map { it.presentation.titleFor("en") })
        assertEquals("Imported label", previous.first().presentation.titleFor("ru"))
        assertTrue(previous.all { !it.canRestore && it.canForget })
    }

    @Test
    fun freshInstallActivatesSixServicesInOrderAndShowsTwoRows() {
        val fresh = PreferencesCodec.decodeSettings(null)

        assertEquals(listOf("GOOGLE", "YANDEX", "DUCKDUCKGO", "CHATGPT", "GOOGLE_PLAY", "RUSTORE"), fresh.searchServices.map { it.id })
        assertEquals(2, fresh.webRows)
        assertTrue(fresh.previousSearchServices.isEmpty())
    }

    @Test
    fun assistantsAreAvailableOnDemandAndRetainTheirDestinationsWhenSaved() {
        val fresh = PreferencesCodec.decodeSettings(null)
        val available = SettingsUiState(preferences = fresh)
            .serviceCatalog
            .filter { it.status == ServicePresetStatus.AVAILABLE }
            .map { it.service.id }
        assertTrue(available.containsAll(listOf("CLAUDE", "PERPLEXITY", "GEMINI")))

        val configured = SettingsChanges.apply(fresh, SettingsEvent.AddServicePreset("CLAUDE"))
        val saved = PreferencesCodec.encodeSettings(configured)
        val restored = PreferencesCodec.decodeSettings(saved)
        assertEquals(SearchServiceDestination.Assistant.CLAUDE, restored.searchServices.last().destination)
        assertEquals(SearchServiceDestination.Assistant.CHATGPT, restored.searchServices.single { it.id == "CHATGPT" }.destination)
        assertEquals(configured, restored)
    }

    @Test
    fun upgradePreservesAnExplicitlyEmptyListAndRowCount() {
        val stored = PreferencesCodec.decodeSettings("""{"schemaVersion":1,"searchServices":[],"webRows":1}""")

        assertTrue(stored.searchServices.isEmpty())
        assertEquals(1, stored.webRows)
    }

    @Test
    fun catalogAdditionAndRestorationDoNotDuplicateServices() {
        val start = PreferencesCodec.decodeSettings(null)
        val bing = SearchServiceCatalog.services.first { it.id == "BING" }.copy(enabled = true)
        val add = SettingsEvent.AddServicePreset(bing.id)
        val added = SettingsChanges.apply(start, add)
        assertEquals(start.searchServices + bing, added.searchServices)
        assertEquals(added, SettingsChanges.apply(added, add))

        val removed = SettingsChanges.apply(added, SettingsEvent.RemoveService(bing.id))
        val reopened = PreferencesCodec.decodeSettings(PreferencesCodec.encodeSettings(removed))
        assertEquals(start.searchServices, reopened.searchServices)
        assertEquals(listOf(bing.copy(enabled = false)), reopened.previousSearchServices)
        assertEquals(reopened, SettingsChanges.apply(reopened, add))
        assertEquals(reopened, SettingsChanges.apply(reopened, SettingsEvent.ForgetService(bing.id)))
        assertEquals(ServicePresetStatus.PREVIOUS, SettingsUiState(preferences = reopened).serviceCatalog.single { it.service.id == bing.id }.status)

        val restore = SettingsEvent.RestoreService(bing.id)
        val restored = SettingsChanges.apply(reopened, restore)
        assertEquals(added, restored)
        assertEquals(restored, SettingsChanges.apply(restored, restore))
    }

    @Test
    fun savingCanEditCustomServicesAndCannotOverwriteOrCreateCatalogPresets() {
        val start = PreferencesCodec.decodeSettings(null)
        val google = start.searchServices.first()
        val template = SearchServiceDestination.Url("https://example.com/search?q={query}")
        val editedPreset = google.copy(title = "Other site", destination = template)
        assertEquals(start, SettingsChanges.apply(start, SettingsEvent.SaveService(editedPreset)))
        assertEquals(start, SettingsChanges.apply(start, SettingsEvent.SaveService(editedPreset.copy(id = "BING"))))

        val custom = editedPreset.copy(id = "custom")
        val added = SettingsChanges.apply(start, SettingsEvent.SaveService(custom))
        val renamed = custom.copy(title = "Renamed site")
        val edited = SettingsChanges.apply(added, SettingsEvent.SaveService(renamed))
        assertEquals(start.searchServices + renamed, edited.searchServices)
        assertFalse(SettingsUiState(preferences = edited).activeServices.first().editable)
        assertTrue(SettingsUiState(preferences = edited).activeServices.last().editable)
    }

    @Test
    fun addingAnAppKeepsItsComponentAndDoesNotDuplicateShortComponentRecords() {
        val start = SearchPreferences(searchServices = emptyList())
        val target = SearchServiceDestination.App("example.app/example.app.Main")
        val added = SettingsChanges.apply(start, SettingsEvent.AddAppService(target, id = "first"))
        val service = added.searchServices.single()
        assertEquals(SearchService("first", "example.app", target, enabled = true), service)

        val duplicate = SettingsEvent.AddAppService(SearchServiceDestination.App("example.app/.Main"), id = "second")
        assertEquals(added, SettingsChanges.apply(added, duplicate))
        val differentActivity = SearchServiceDestination.App("example.app/.Other")
        val withSecondActivity = SettingsChanges.apply(added, SettingsEvent.AddAppService(differentActivity, id = "other"))
        assertEquals(listOf(target, differentActivity), withSecondActivity.searchServices.map { it.destination })
    }

    @Test
    fun addingAPreviouslyRemovedAppRestoresTheExistingRecord() {
        val previous = SearchService("archived", "example.app", SearchServiceDestination.App("example.app/.Main"))
        val start = SearchPreferences(previousSearchServices = listOf(previous))
        val selected = SettingsEvent.AddAppService(SearchServiceDestination.App("example.app/example.app.Main"), id = "new")
        val restored = SettingsChanges.apply(start, selected)
        assertEquals(start.searchServices + previous.copy(enabled = true), restored.searchServices)
        assertTrue(restored.previousSearchServices.isEmpty())
        assertEquals(restored, SettingsChanges.apply(restored, selected))
    }

    @Test
    fun aDuplicateArchivedAppCannotBeRestoredWhileTheComponentIsActive() {
        val first = SearchService("first", "example.app", SearchServiceDestination.App("example.app/.Main"))
        val second = first.copy(id = "second", destination = SearchServiceDestination.App("example.app/example.app.Main"))
        val start = SearchPreferences(previousSearchServices = listOf(first, second))
        val added = SettingsChanges.apply(start, SettingsEvent.AddAppService(second.destination as SearchServiceDestination.App))
        assertEquals(start.searchServices + first.copy(enabled = true), added.searchServices)
        assertEquals(listOf(second), added.previousSearchServices)
        assertFalse(SettingsUiState(preferences = added).previousServices.single().canRestore)
        assertEquals(added, SettingsChanges.apply(added, SettingsEvent.RestoreService(second.id)))

        val removed = SettingsChanges.apply(added, SettingsEvent.RemoveService(first.id))
        assertTrue(SettingsUiState(preferences = removed).previousServices.first().canRestore)
        val restored = SettingsChanges.apply(removed, SettingsEvent.RestoreService(second.id))
        assertEquals(start.searchServices + second.copy(enabled = true), restored.searchServices)
    }

    @Test
    fun customWebsiteAndAppCanBeEditedAndRestoredFromSavedSettings() {
        val start = PreferencesCodec.decodeSettings(null)
        val website = SearchService("website", "Website", SearchServiceDestination.Url("https://example.com/?q={query}"), enabled = true)
        val app = SearchService("app", "App", SearchServiceDestination.App("example.app/.Main"), enabled = true)
        val added = listOf(website, app).fold(start) { settings, service ->
            SettingsChanges.apply(settings, SettingsEvent.SaveService(service))
        }
        val editedWebsite = website.copy(title = "Edited website", destination = SearchServiceDestination.Url("https://example.org/search?q={query}"))
        val editedApp = app.copy(title = "Edited app", destination = SearchServiceDestination.App("example.app/.Other"))
        val edited = listOf(editedWebsite, editedApp).fold(added) { settings, service ->
            SettingsChanges.apply(settings, SettingsEvent.SaveService(service))
        }
        val restored = PreferencesCodec.decodeSettings(PreferencesCodec.encodeSettings(edited))
        assertEquals(start.searchServices + listOf(editedWebsite, editedApp.copy(title = "example.app")), restored.searchServices)
        assertEquals(start.searchServices, restored.searchServices.take(start.searchServices.size))
    }

    @Test
    fun customAndModifiedServicesRetainTheirContentsUntilPermanentlyDeleted() {
        val start = PreferencesCodec.decodeSettings(null)
        val google = SearchServiceCatalog.services.first { it.id == "GOOGLE" }.copy(enabled = true, title = "My Google")
        val custom = SearchService(
            "custom",
            "Android Settings",
            SearchServiceDestination.App("com.android.settings/com.android.settings.Settings"),
            enabled = true,
        )
        val configured = start.copy(searchServices = listOf(google, custom))
        val archived = listOf(google, custom).fold(configured) { settings, service ->
            SettingsChanges.apply(settings, SettingsEvent.RemoveService(service.id))
        }
        assertTrue(archived.searchServices.isEmpty())
        assertEquals(listOf(google.copy(enabled = false), custom.copy(enabled = false)), archived.previousSearchServices)
        assertEquals(archived, SettingsChanges.apply(archived, SettingsEvent.AddServicePreset(google.id)))

        val restored = SettingsChanges.apply(archived, SettingsEvent.RestoreService(custom.id))
        assertEquals(listOf(custom), restored.searchServices)
        assertEquals(listOf(google.copy(enabled = false)), restored.previousSearchServices)

        val forgotten = SettingsChanges.apply(restored, SettingsEvent.ForgetService(google.id))
        assertTrue(forgotten.previousSearchServices.isEmpty())
        val stock = SettingsChanges.apply(forgotten, SettingsEvent.AddServicePreset(google.id))
        assertEquals(listOf(custom, google.copy(title = "Google")), stock.searchServices)
    }

    @Test
    fun reorderingRequiresExactlyTheActiveIdsAndCanMoveOneService() {
        val start = PreferencesCodec.decodeSettings("""{"engine":"DUCKDUCKGO"}""")
        val configured = listOf("BING", "GOOGLE").fold(start) { settings, id ->
            SettingsChanges.apply(settings, SettingsEvent.AddServicePreset(id))
        }
        assertEquals(configured, SettingsChanges.apply(configured, SettingsEvent.ServiceOrder(listOf("BING", "BING", "GOOGLE"))))
        val reversed = SettingsChanges.apply(configured, SettingsEvent.ServiceOrder(listOf("GOOGLE", "BING", "DUCKDUCKGO")))
        assertEquals(listOf("GOOGLE", "BING", "DUCKDUCKGO"), reversed.searchServices.map { it.id })
        val moved = SettingsChanges.apply(reversed, SettingsEvent.MoveService("DUCKDUCKGO", -1))
        assertEquals(listOf("GOOGLE", "DUCKDUCKGO", "BING"), moved.searchServices.map { it.id })
        assertEquals(moved, SettingsChanges.apply(moved, SettingsEvent.MoveService("GOOGLE", -1)))
    }

    @Test
    fun onlyAvailableMoveDirectionsAreExposedAtTheListBoundaries() {
        val start = PreferencesCodec.decodeSettings("""{"engine":"DUCKDUCKGO"}""")
        val state = SettingsUiState(preferences = start)
        assertTrue(
            state.activeServices
                .single()
                .moves
                .isEmpty(),
        )

        val two = state.copy(preferences = SettingsChanges.apply(start, SettingsEvent.AddServicePreset("GOOGLE")))
        assertEquals(listOf(ServiceMoveDirection.LATER), two.activeServices.first().moves)
        assertEquals(listOf(ServiceMoveDirection.EARLIER), two.activeServices.last().moves)
        val three = two.copy(preferences = SettingsChanges.apply(two.preferences, SettingsEvent.AddServicePreset("BING")))
        assertEquals(ServiceMoveDirection.entries.toList(), three.activeServices[1].moves)
    }

    @Test
    fun migratesAnExistingServiceListAndKeepsPermanentDeletionAfterReopening() {
        val old =
            """
            {
                "schemaVersion": 1,
                "futureOption": "preserved",
                "searchServices": [
                    {"id":"BING","title":"Bing","template":"https://www.bing.com/search?q={query}","badge":"b"},
                    {"id":"old","title":"Old website","template":"https://old.example/?q={query}"},
                    {"id":"GOOGLE","title":"Edited Google","template":"https://www.google.com/search?q={query}","badge":"G"},
                    {"id":"app","title":"My app","handoff":"COPY_AND_OPEN_APP","appComponent":"app.test/.Main","enabled":true}
                ]
            }
            """.trimIndent()
        val stored = PreferencesCodec.readSettings(old)
        val migrated = stored.preferences
        assertEquals(listOf("app"), migrated.searchServices.map { it.id })
        assertEquals(listOf("old", "GOOGLE"), migrated.previousSearchServices.map { it.id })
        assertEquals(1, migrated.webRows)
        val edited = SettingsChanges.apply(migrated, SettingsEvent.ForgetService("old"))
        val source = (stored.format as SettingsFormat.Patch).document
        val written = PreferencesCodec.patchSettings(source, previous = migrated, current = edited)
        assertTrue("futureOption" in written)
        assertEquals(edited, PreferencesCodec.decodeSettings(PreferencesCodec.encodeDocument(written)))
    }

    @Test
    fun changingAnUnrelatedPreferenceKeepsServiceRecordsFromCurrentAndFutureSchemas() {
        for (version in listOf(1, 2)) {
            val original = serviceDocument(version)
            val stored = PreferencesCodec.readSettings(original.toString())
            assertEquals(listOf("active"), stored.preferences.searchServices.map { it.id })
            assertEquals(listOf("previous", "disabled"), stored.preferences.previousSearchServices.map { it.id })

            val updated = stored.patch(stored.preferences.copy(historyEnabled = false))
            assertEquals(JsonObject(original + ("historyEnabled" to JsonPrimitive(false))), updated)
        }
    }

    @Test
    fun movingAndEditingServicesCarriesUnknownFieldsAcrossCollections() {
        val original = serviceDocument(2)
        val stored = PreferencesCodec.readSettings(original.toString())
        val start = stored.preferences
        val renamed = SettingsChanges.apply(start, SettingsEvent.SaveService(start.searchServices.single().copy(title = "Renamed")))
        val restored = SettingsChanges.apply(renamed, SettingsEvent.RestoreService("disabled"))
        val edited = SettingsChanges.apply(restored, SettingsEvent.RemoveService("active"))
        val updated = stored.patch(edited)
        val previous = updated.getValue("previousSearchServices").jsonArray.map { it.jsonObject }
        val active = updated.getValue("searchServices").jsonArray.map { it.jsonObject }
        assertEquals(edited, PreferencesCodec.decodeSettings(updated.toString()))
        assertEquals(original["schemaVersion"], updated["schemaVersion"])
        assertEquals(original["futureOption"], updated["futureOption"])
        assertEquals(JsonPrimitive("Renamed"), previous.last()["title"])
        assertEquals(
            original
                .getValue("searchServices")
                .jsonArray
                .first()
                .jsonObject["futureArtwork"],
            previous.last()["futureArtwork"],
        )
        assertEquals(original.getValue("searchServices").jsonArray[1].jsonObject["futureTarget"], active.first()["futureTarget"])
        assertEquals(original.getValue("searchServices").jsonArray[2], active.last())
        assertEquals(original.getValue("previousSearchServices").jsonArray.first(), previous.first())
    }

    @Test
    fun recoversOnlyBrokenServiceRecordsAndKeepsNewServicesAfterReopening() {
        for (version in listOf(0, 1, 2)) {
            val invalid = Json.parseToJsonElement("""{"id":"broken"}""")
            val original = serviceDocument(version)
            val archived = original.getValue("previousSearchServices").jsonArray
            val active = original.getValue("searchServices").jsonArray
            val damaged = JsonObject(
                original + mapOf(
                    "searchServices" to JsonArray(active + invalid),
                    "previousSearchServices" to JsonArray(archived + JsonPrimitive("bad archive entry")),
                ),
            )
            val stored = PreferencesCodec.readSettings(damaged.toString())
            assertEquals(listOf("active"), stored.preferences.searchServices.map { it.id })
            assertEquals(listOf("previous", "disabled"), stored.preferences.previousSearchServices.map { it.id })
            val edited = SettingsChanges.apply(stored.preferences, SettingsEvent.AddServicePreset("GOOGLE"))
            val repaired = stored.patch(edited)
            assertEquals(edited, PreferencesCodec.decodeSettings(repaired.toString()))
            assertEquals(active.first(), repaired.getValue("searchServices").jsonArray.first())
            assertEquals(archived.first(), repaired.getValue("previousSearchServices").jsonArray.first())
            val rejected = repaired.getValue("searchServiceRecovery").jsonArray.map { it.jsonObject.getValue("value") }
            assertEquals(listOf(invalid, JsonPrimitive("bad archive entry")), rejected)
            val reopened = PreferencesCodec.readSettings(repaired.toString())
            val nextWrite = reopened.patch(reopened.preferences.copy(historyEnabled = false))
            assertEquals(repaired["searchServiceRecovery"], nextWrite["searchServiceRecovery"])
        }
    }

    @Test
    fun addingAfterAnEntirelyBrokenListKeepsTheDefaultAndTheNewService() {
        val stored = PreferencesCodec.readSettings("""{"schemaVersion":1,"searchServices":[{"id":"broken"}]}""")
        assertEquals(listOf("DUCKDUCKGO"), stored.preferences.searchServices.map { it.id })
        val edited = SettingsChanges.apply(stored.preferences, SettingsEvent.AddServicePreset("GOOGLE"))
        val reopened = PreferencesCodec.decodeSettings(stored.patch(edited).toString())
        assertEquals(listOf("DUCKDUCKGO", "GOOGLE"), reopened.searchServices.map { it.id })
    }

    @Test
    fun recoveringLegacyServicesMigratesSourcesOnlyOnce() {
        val stored = PreferencesCodec.readSettings(
            """{"enabled":["APPS"],"futureOption":42,"searchServices":[{"id":"broken"}]}""",
        )
        val defaults = setOf(SearchSource.APPS, SearchSource.CALENDAR, SearchSource.CONVERTER)
        assertEquals(defaults, stored.preferences.enabled)
        val edited = stored.preferences.copy(enabled = setOf(SearchSource.APPS))
        val updated = stored.patch(edited)
        assertEquals(edited, PreferencesCodec.decodeSettings(updated.toString()))
        assertEquals(JsonPrimitive(1), updated["schemaVersion"])
        assertEquals(JsonPrimitive(42), updated["futureOption"])
        assertEquals(1, updated.getValue("searchServiceRecovery").jsonArray.size)
    }

    @Test
    fun recoveringBrokenActiveServicesKeepsAnArchivedVersionOfTheDefault() {
        val original =
            """
            {
                "schemaVersion": 2,
                "searchServices": [{"id":"broken"}],
                "previousSearchServices": [
                    {"id":"DUCKDUCKGO","title":"My DuckDuckGo","template":"https://duckduckgo.com/?q={query}","futureArtwork":"saved"}
                ]
            }
            """.trimIndent()
        val stored = PreferencesCodec.readSettings(original)
        assertTrue(stored.preferences.searchServices.isEmpty())
        assertEquals(
            "My DuckDuckGo",
            stored.preferences.previousSearchServices
                .single()
                .title,
        )
        val restored = SettingsChanges.apply(stored.preferences, SettingsEvent.RestoreService("DUCKDUCKGO"))
        val updated = stored.patch(restored)
        assertEquals(
            JsonPrimitive("saved"),
            updated
                .getValue("searchServices")
                .jsonArray
                .single()
                .jsonObject["futureArtwork"],
        )
        assertEquals(restored, PreferencesCodec.decodeSettings(updated.toString()))
    }

    private fun serviceDocument(version: Int): JsonObject = Json
        .parseToJsonElement(
            """
            {
                "schemaVersion": $version,
                "futureOption": {"value":3},
                "searchServices": [
                    {"id":"active","title":"Active","template":"https://active.example/?q={query}","enabled":true,"futureArtwork":{"style":"a"}},
                    {"id":"disabled","title":"Disabled","template":"https://disabled.example/?q={query}","enabled":false,"futureTarget":{"type":"b"}},
                    {"id":"BING","title":"Bing","template":"https://www.bing.com/search?q={query}","badge":"b","enabled":false,"futureFlags":[1,2]}
                ],
                "previousSearchServices": [
                    {"id":"previous","title":"Previous","template":"https://previous.example/?q={query}","futureOrigin":"c"}
                ]
            }
            """.trimIndent(),
        ).jsonObject

    private fun StoredSettings.patch(current: SearchPreferences): JsonObject = PreferencesCodec.patchSettings((format as SettingsFormat.Patch).document, previous = preferences, current = current)

    @Test
    fun monogramsUseOneUppercaseLetterOrDigitFromTheDisplayedTitle() {
        val service = SearchService("custom", " / ßearch", SearchServiceDestination.App(null), localizedTitles = mapOf("ru" to "- Яндекс"))
        assertEquals("ß", service.titleFor("en").monogram())
        assertEquals("Я", service.titleFor("ru").monogram())
        assertEquals("4", service.copy(title = " 4 sites").titleFor("en").monogram())
        assertEquals("𐐀", service.copy(title = "𐐨 site").titleFor("en").monogram())
        assertNull(service.copy(title = "--").titleFor("en").monogram())
    }

    @Test
    fun iconDiscoveryUsesOnlyTheHttpsOriginAndSameOriginIconPaths() {
        val website = SearchService("custom", "Custom", SearchServiceDestination.Url("https://www.example.org/search/{query}?secret=private#fragment"))
        val origin = checkNotNull(WebsiteIconLocation.origin(website))
        assertEquals("https://www.example.org/", origin.toString())
        val markup =
            """
            <link rel="icon" href="http://www.example.org/clear.png">
            <link rel="shortcut icon" href="https://another.example/foreign.png">
            <LINK href="/assets/site.png?token=private#fragment" REL="shortcut icon">
            """.trimIndent()
        assertEquals("https://www.example.org/assets/site.png", WebsiteIconLocation.declaredIcon(origin, markup).toString())
        val dynamicHost = website.copy(destination = SearchServiceDestination.Url("https://{query}.example.org/"))
        assertNull(WebsiteIconLocation.origin(dynamicHost))
        val local = website.copy(destination = SearchServiceDestination.Url("https://127.0.0.1/{query}"))
        assertNull(WebsiteIconLocation.origin(local))
    }
}
