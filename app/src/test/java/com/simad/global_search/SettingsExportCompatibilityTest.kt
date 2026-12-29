package com.simad.global_search

import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.CalendarDisplay
import com.simad.global_search.core.settings.ContactMessenger
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.ResultColumns
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.data.preferences.PreferencesCodec
import com.simad.global_search.data.preferences.SettingsFormat
import com.simad.global_search.data.preferences.SettingsImport
import com.simad.global_search.data.preferences.StoredSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsExportCompatibilityTest {
    @Test
    fun legacyExpansionIsCappedForStoredAndImportedSettings() {
        val legacy = PreferencesCodec.encodeSettings(PreferencesCodec.decodeSettings(null).copy(expandedResultLimit = 30))
        val expected = PreferencesCodec.decodeSettings(null).copy(expandedResultLimit = 20)
        assertEquals(expected, PreferencesCodec.decodeSettings(legacy))
        assertEquals(SettingsImport.Ready(expected), PreferencesCodec.decodeImportedSettings(legacy))
    }

    @Test
    fun columnSuggestionDismissalsPersistAndAreOptionalInEarlierExports() {
        val settings = PreferencesCodec.decodeSettings(null).copy(resultColumns = ResultColumns(actions = 1))
        val dismissed = settings.copy(columnSuggestionDismissed = true)
        val exported = PreferencesCodec.encodeSettings(dismissed)
        assertEquals(SettingsImport.Ready(dismissed), PreferencesCodec.decodeImportedSettings(exported))
        val legacy = JsonObject(Json.parseToJsonElement(exported).jsonObject - "columnSuggestionDismissed")
        assertEquals(SettingsImport.Ready(settings), PreferencesCodec.decodeImportedSettings(legacy.toString()))
        val patched = PreferencesCodec.patchSettings(legacy, settings, dismissed)
        assertEquals(dismissed, PreferencesCodec.decodeSettings(patched.toString()))
    }

    @Test
    fun rejectsVersionOneAndUnversionedExportsEvenWhenTheyContainAllCurrentFields() {
        val defaults = PreferencesCodec.decodeSettings(null)
        val configured = defaults.copy(historyEnabled = false, aliases = mapOf("example" to listOf("Example")), webRows = 1)
        val full = Json.parseToJsonElement(PreferencesCodec.encodeSettings(configured)).jsonObject
        val versionOne = JsonObject(full + ("schemaVersion" to JsonPrimitive(1)))
        val unversioned = JsonObject(versionOne - "schemaVersion")
        val missingField = JsonObject(full - "webRows")

        assertEquals(JsonPrimitive(2), full["schemaVersion"])
        assertEquals(SettingsImport.Ready(configured), PreferencesCodec.decodeImportedSettings(full.toString()))
        assertEquals(SettingsImport.Invalid, PreferencesCodec.decodeImportedSettings(missingField.toString()))
        assertEquals(SettingsImport.Invalid, PreferencesCodec.decodeImportedSettings(full.toString().dropLast(1)))
        assertEquals(SettingsImport.Invalid, PreferencesCodec.decodeImportedSettings("""{"schemaVersion":"1"}"""))
        assertEquals(SettingsImport.UnsupportedSchema, PreferencesCodec.decodeImportedSettings(versionOne.toString()))
        assertEquals(SettingsImport.Invalid, PreferencesCodec.decodeImportedSettings(unversioned.toString()))
        for (old in listOf(versionOne, unversioned)) {
            assertEquals(StoredSettings(defaults, SettingsFormat.Recover(old.toString())), PreferencesCodec.readSettings(old.toString()))
        }
    }

    @Test
    fun damagedDocumentContentsFlagDoesNotEnableReadingExistingFolders() {
        val folders = listOf("content://example/tree/documents")
        val enabled = PreferencesCodec.decodeSettings(null).copy(folders = folders)
        val full = Json.parseToJsonElement(PreferencesCodec.encodeSettings(enabled)).jsonObject
        for (invalid in listOf("{}", "null", "[]", "1", "\"true\"")) {
            val damaged = JsonObject(full + ("fileContents" to Json.parseToJsonElement(invalid)))
            val recovered = PreferencesCodec.decodeSettings(damaged.toString())
            assertEquals(enabled.copy(fileContents = false), recovered)
        }
        assertEquals(enabled.copy(fileContents = false), PreferencesCodec.decodeSettings(JsonObject(full - "fileContents").toString()))
        assertEquals(enabled, PreferencesCodec.decodeSettings(full.toString()))
        assertEquals(SettingsImport.Invalid, PreferencesCodec.decodeImportedSettings(JsonObject(full + ("fileContents" to JsonObject(emptyMap()))).toString()))
    }

    @Test
    fun missingFileContentsDoesNotEnableReadingSharedStorage() {
        val configured = PreferencesCodec.decodeSettings(null).copy(fileAccessMode = FileAccessMode.SHARED_STORAGE)
        val full = Json.parseToJsonElement(PreferencesCodec.encodeSettings(configured)).jsonObject
        val damaged = JsonObject(full - "fileContents")

        assertEquals(configured.copy(fileContents = false), PreferencesCodec.decodeSettings(damaged.toString()))
        assertEquals(SettingsImport.Invalid, PreferencesCodec.decodeImportedSettings(damaged.toString()))
        assertEquals(configured, PreferencesCodec.decodeSettings(full.toString()))
    }

    @Test
    fun freshDefaultsAndExplicitChoicesRemainDistinct() {
        val fresh = PreferencesCodec.decodeSettings(null)
        assertEquals(ResultColumns(), fresh.resultColumns)
        assertEquals(ResultColumns(2, 2, 2, 2), fresh.resultColumns)
        assertEquals(true, fresh.fileContents)

        val explicit = PreferencesCodec.decodeSettings("""{"schemaVersion":2,"resultColumns":{"contacts":1,"files":1,"settings":1,"actions":1},"fileContents":false}""")
        assertEquals(ResultColumns(1, 1, 1, 1), explicit.resultColumns)
        assertEquals(false, explicit.fileContents)
        val restarted = PreferencesCodec.decodeSettings(PreferencesCodec.encodeSettings(fresh.copy(historyEnabled = false)))
        assertEquals(fresh.resultColumns, restarted.resultColumns)
        assertEquals(true, restarted.fileContents)
    }

    @Test
    fun defaultsAndPersistsSmsColumnsIndependentlyOfFiles() {
        val partial = PreferencesCodec.decodeSettings("""{"schemaVersion":2,"resultColumns":{"files":1}}""")
        assertEquals(2, partial.resultColumns.forSource(SearchSource.SMS))
        val oneColumn = partial.copy(resultColumns = partial.resultColumns.withColumns(SearchSource.SMS, 1))
        val restored = PreferencesCodec.decodeSettings(PreferencesCodec.encodeSettings(oneColumn))
        assertEquals(1, restored.resultColumns.forSource(SearchSource.SMS))
        assertEquals(1, restored.resultColumns.forSource(SearchSource.FILES))
        val damaged = PreferencesCodec.decodeSettings("""{"schemaVersion":2,"resultColumns":{"sms":9}}""")
        assertEquals(2, damaged.resultColumns.forSource(SearchSource.SMS))
    }

    @Test
    fun importRejectsUnknownSourceValues() {
        val full = Json.parseToJsonElement(PreferencesCodec.encodeSettings(PreferencesCodec.decodeSettings(null))).jsonObject
        val invalid = JsonObject(full + ("enabled" to JsonArray(listOf(JsonPrimitive("UNKNOWN_SOURCE")))))
        assertEquals(SettingsImport.Invalid, PreferencesCodec.decodeImportedSettings(invalid.toString()))
    }

    @Test
    fun roundTripsTheNewOptions() {
        val configured = PreferencesCodec.decodeSettings(null).copy(
            fileAccessMode = FileAccessMode.SHARED_STORAGE,
            dateCalculations = false,
            contactActions = false,
            prioritizeCalculations = false,
            suggestedCurrencies = setOf(QuickCurrency.CNY, QuickCurrency.USD),
            expandedResultLimit = 15,
            resultColumns = ResultColumns(contacts = 1, files = 1, settings = 2, actions = 2),
            contactMessengers = setOf(ContactMessenger.TELEGRAM, ContactMessenger.MAX),
            calendarDisplay = CalendarDisplay(allToday = true, pastMinutes = 4320, showCalendarName = true, countdownHours = 12),
        )
        assertEquals(SettingsImport.Ready(configured), PreferencesCodec.decodeImportedSettings(PreferencesCodec.encodeSettings(configured)))
        val exported = PreferencesCodec.encodeSettings(configured)
        assertEquals(false, exported.contains("showProgress"))
        val empty = configured.copy(suggestedCurrencies = emptySet())
        assertEquals(SettingsImport.Ready(empty), PreferencesCodec.decodeImportedSettings(PreferencesCodec.encodeSettings(empty)))
    }

    @Test
    fun roundTripsActiveOrderAndPreviouslyAddedServices() {
        val defaults = PreferencesCodec.decodeSettings(null)
        val one = SearchService("one", "One", SearchServiceDestination.Url("https://one.example/?q={query}"), enabled = true)
        val two = one.copy(id = "two", title = "Two")
        val archived = one.copy(id = "archived", title = "Archived", enabled = false)
        val configured = defaults.copy(searchServices = listOf(two, one), previousSearchServices = listOf(archived), webRows = 5)
        val backup = PreferencesCodec.encodeSettings(configured)
        assertEquals(SettingsImport.Ready(configured), PreferencesCodec.decodeImportedSettings(backup))
        assertEquals(configured, PreferencesCodec.decodeSettings(backup))
        assertEquals(SettingsImport.Invalid, PreferencesCodec.decodeImportedSettings(PreferencesCodec.encodeSettings(configured.copy(previousSearchServices = listOf(one)))))
    }

    @Test
    fun roundTripsAnimationChoicesAndNormalizesMalformedThresholds() {
        val defaults = PreferencesCodec.decodeSettings(null)
        val preferences = defaults.copy(
            animation = AnimationPreferences(
                enabled = false,
                manualTypes = setOf(AnimationType.TEXT),
                automaticTypes = setOf(AnimationType.SEARCH_RESULTS),
                lowBattery = true,
                powerSaver = true,
                batteryThreshold = 35,
                applyWhilePluggedIn = true,
            ),
        )
        val exported = PreferencesCodec.encodeSettings(preferences)
        assertEquals(preferences, PreferencesCodec.decodeSettings(exported))
        assertEquals(SettingsImport.Ready(preferences), PreferencesCodec.decodeImportedSettings(exported))

        val fields = Json.parseToJsonElement(exported).jsonObject
        val animation = fields.getValue("animation").jsonObject
        val replaced = JsonObject(fields + ("animation" to JsonObject(animation + ("batteryThreshold" to JsonPrimitive(37)))))
        val expected = preferences.copy(animation = preferences.animation.copy(batteryThreshold = 35))
        assertEquals(expected, PreferencesCodec.decodeSettings(replaced.toString()))
        assertEquals(SettingsImport.Ready(expected), PreferencesCodec.decodeImportedSettings(replaced.toString()))
    }

    @Test
    fun defaultsCalendarCountdownToOneHourAndKeepsSavedWindows() {
        val defaults = PreferencesCodec.decodeSettings(null)
        assertEquals(1, defaults.calendarDisplay.countdownHours)

        val configured = defaults.copy(calendarDisplay = defaults.calendarDisplay.copy(countdownHours = 24))
        val backup = PreferencesCodec.encodeSettings(configured)
        assertEquals(24, PreferencesCodec.decodeSettings(backup).calendarDisplay.countdownHours)
        assertEquals(SettingsImport.Ready(configured), PreferencesCodec.decodeImportedSettings(backup))

        val stored = Json.parseToJsonElement(backup).jsonObject
        val calendar = stored.getValue("calendarDisplay").jsonObject
        val incomplete = JsonObject(stored + ("calendarDisplay" to JsonObject(calendar - "countdownHours")))
        assertEquals(1, PreferencesCodec.decodeSettings(incomplete.toString()).calendarDisplay.countdownHours)
        assertEquals(SettingsImport.Invalid, PreferencesCodec.decodeImportedSettings(incomplete.toString()))
    }

    @Test
    fun rejectsExportsMissingRequiredNestedOptions() {
        val configured = PreferencesCodec.decodeSettings(null).copy(aliases = mapOf("example.app" to listOf("Work", "Example")))
        val full = Json.parseToJsonElement(PreferencesCodec.encodeSettings(configured)).jsonObject
        assertEquals(SettingsImport.Ready(configured), PreferencesCodec.decodeImportedSettings(full.toString()))

        for ((key, missingField) in listOf("animation" to "batteryThreshold", "resultColumns" to "sms", "quickCurrencyPair" to "to")) {
            val incomplete = JsonObject(full + (key to JsonObject(full.getValue(key).jsonObject - missingField)))
            assertEquals("$key.$missingField", SettingsImport.Invalid, PreferencesCodec.decodeImportedSettings(incomplete.toString()))
        }
    }

    @Test
    fun rejectsIncompleteServiceTargetsAndAcceptsOmittedOptionalServiceData() {
        val defaults = PreferencesCodec.decodeSettings(null)
        val website = SearchService("one", "One", SearchServiceDestination.Url("https://one.example/?q={query}"), enabled = true)
        val assistant = SearchService("two", "Two", SearchServiceDestination.Assistant.CLAUDE, enabled = true)
        val configured = defaults.copy(searchServices = listOf(website), previousSearchServices = listOf(assistant.copy(enabled = false)))
        val full = Json.parseToJsonElement(PreferencesCodec.encodeSettings(configured)).jsonObject

        for ((key, missingField) in listOf("searchServices" to "template", "searchServices" to "enabled", "previousSearchServices" to "handoff")) {
            val record = full
                .getValue(key)
                .jsonArray
                .single()
                .jsonObject
            val incomplete = JsonObject(full + (key to JsonArray(listOf(JsonObject(record - missingField)))))
            assertEquals("$key.$missingField", SettingsImport.Invalid, PreferencesCodec.decodeImportedSettings(incomplete.toString()))
        }

        val fieldsWithoutOptionalData = full.toMutableMap()
        for (key in listOf("searchServices", "previousSearchServices")) {
            val record = full
                .getValue(key)
                .jsonArray
                .single()
                .jsonObject
            val optional = if (key == "searchServices") setOf("badge", "localizedTitles", "appComponent") else setOf("badge", "localizedTitles", "appComponent", "template")
            fieldsWithoutOptionalData[key] = JsonArray(listOf(JsonObject(record - optional)))
        }
        assertEquals(SettingsImport.Ready(configured), PreferencesCodec.decodeImportedSettings(JsonObject(fieldsWithoutOptionalData).toString()))
    }

    @Test
    fun calendarDefaultsPreserveStrictImportAndTheOriginalFutureDocument() {
        val defaults = PreferencesCodec.decodeSettings(null)
        val full = Json.parseToJsonElement(PreferencesCodec.encodeSettings(defaults)).jsonObject
        val brokenCalendar = JsonObject(full + ("calendarDisplay" to JsonNull))
        val brokenCount = JsonObject(full + ("upcomingCount" to JsonPrimitive("bad")))
        val future = JsonObject(
            (full - setOf("calendarDisplay", "upcomingCount")) +
                mapOf("schemaVersion" to JsonPrimitive(3), "futureOption" to JsonPrimitive(true)),
        )

        assertEquals(SettingsImport.Invalid, PreferencesCodec.decodeImportedSettings(brokenCalendar.toString()))
        assertEquals(SettingsImport.Invalid, PreferencesCodec.decodeImportedSettings(brokenCount.toString()))
        assertEquals(SettingsImport.UnsupportedSchema, PreferencesCodec.decodeImportedSettings(future.toString()))
        val stored = PreferencesCodec.readSettings(future.toString())
        assertEquals(defaults, stored.preferences)
        assertEquals(SettingsFormat.Patch(future), stored.format)
    }

    @Test
    fun defaultsCalendarPreviewAndRejectsLegacyCalendarHours() {
        val defaults = PreferencesCodec.decodeSettings(null)
        assertEquals(3, defaults.upcomingCount)
        assertEquals(60, defaults.calendarDisplay.pastMinutes)
        assertEquals(true, defaults.calendarDisplay.allToday)
        assertEquals(true, defaults.calendarDisplay.showCalendarName)

        val stored = Json.parseToJsonElement(PreferencesCodec.encodeSettings(defaults)).jsonObject
        val legacyCalendar = JsonObject(mapOf("pastHours" to JsonPrimitive(5), "allToday" to JsonPrimitive(false)))
        val legacy = JsonObject(stored + mapOf("schemaVersion" to JsonPrimitive(1), "calendarDisplay" to legacyCalendar))
        assertEquals(defaults, PreferencesCodec.decodeSettings(legacy.toString()))
        assertEquals(SettingsImport.UnsupportedSchema, PreferencesCodec.decodeImportedSettings(legacy.toString()))
    }

    @Test
    fun preservesNonPresetCalendarPeriodsAcrossImportAndExport() {
        val defaults = PreferencesCodec.decodeSettings(null)
        val saved = defaults.copy(
            calendarDays = 14,
            calendarDisplay = defaults.calendarDisplay.copy(countdownHours = 2, soonMinutes = 20),
        )
        val backup = PreferencesCodec.encodeSettings(saved)
        val imported = (PreferencesCodec.decodeImportedSettings(backup) as SettingsImport.Ready).settings
        assertEquals(saved, imported)
        assertEquals(saved, PreferencesCodec.decodeSettings(PreferencesCodec.encodeSettings(imported)))
    }

    @Test
    fun boundsColumnCountsToTwo() {
        val previous = PreferencesCodec.decodeSettings(null).copy(
            resultColumns = ResultColumns(contacts = 3, files = 1, settings = 3, actions = 3),
        )
        val backup = PreferencesCodec.encodeSettings(previous)
        val expected = previous.copy(resultColumns = ResultColumns(contacts = 2, files = 1, settings = 2, actions = 2))
        assertEquals(expected, PreferencesCodec.decodeSettings(backup))
        assertEquals(SettingsImport.Ready(expected), PreferencesCodec.decodeImportedSettings(backup))
    }
}
