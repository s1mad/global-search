package com.simad.global_search

import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.CalendarDisplay
import com.simad.global_search.core.settings.ContactMessenger
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.ResultColumns
import com.simad.global_search.data.preferences.PreferencesCodec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsExportCompatibilityTest {
    @Test
    fun readsVersionOneExportsWithoutTheNewOptions() {
        val defaults = PreferencesCodec.decodeSettings(null)
        val original = defaults.copy(historyEnabled = false, aliases = mapOf("example" to listOf("Example")))
        val full = Json.parseToJsonElement(PreferencesCodec.encodeSettings(original)).jsonObject
        val old = JsonObject(full - setOf("fileAccessMode", "dateCalculations", "contactActions", "calendarDisplay", "contactMessengers", "expandedResultLimit", "resultColumns", "prioritizeCalculations", "suggestedCurrencies", "animation"))
        assertEquals(original.copy(resultColumns = ResultColumns(settings = 1, actions = 1)), PreferencesCodec.decodeImportedSettings(old.toString()))
        assertNull(PreferencesCodec.decodeImportedSettings(JsonObject(old - "historyEnabled").toString()))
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
        assertEquals(enabled, PreferencesCodec.decodeSettings(full.toString()))
        assertNull(PreferencesCodec.decodeImportedSettings(JsonObject(full + ("fileContents" to JsonObject(emptyMap()))).toString()))
    }

    @Test
    fun newDefaultsAndExistingValuesRemainDistinct() {
        val fresh = PreferencesCodec.decodeSettings(null)
        assertEquals(ResultColumns(), fresh.resultColumns)
        assertEquals(ResultColumns(2, 2, 2, 2), fresh.resultColumns)
        assertEquals(true, fresh.fileContents)

        val legacy = PreferencesCodec.decodeSettings("{}")
        assertEquals(ResultColumns(2, 2, 1, 1), legacy.resultColumns)
        assertEquals(false, legacy.fileContents)

        val explicit = PreferencesCodec.decodeSettings("""{"resultColumns":{"contacts":1,"files":1,"settings":1,"actions":1},"fileContents":false}""")
        assertEquals(ResultColumns(1, 1, 1, 1), explicit.resultColumns)
        assertEquals(false, explicit.fileContents)
        val restarted = PreferencesCodec.decodeSettings(PreferencesCodec.encodeSettings(fresh.copy(historyEnabled = false)))
        assertEquals(fresh.resultColumns, restarted.resultColumns)
        assertEquals(true, restarted.fileContents)
    }

    @Test
    fun defaultsAndPersistsSmsColumnsIndependentlyOfFiles() {
        val legacy = PreferencesCodec.decodeSettings("""{"resultColumns":{"files":1}}""")
        assertEquals(2, legacy.resultColumns.forSource(SearchSource.SMS))
        val oneColumn = legacy.copy(resultColumns = legacy.resultColumns.withColumns(SearchSource.SMS, 1))
        val restored = PreferencesCodec.decodeSettings(PreferencesCodec.encodeSettings(oneColumn))
        assertEquals(1, restored.resultColumns.forSource(SearchSource.SMS))
        assertEquals(1, restored.resultColumns.forSource(SearchSource.FILES))
        val damaged = PreferencesCodec.decodeSettings("""{"resultColumns":{"sms":9}}""")
        assertEquals(2, damaged.resultColumns.forSource(SearchSource.SMS))
    }

    @Test
    fun importRejectsUnknownSourceValues() {
        val full = Json.parseToJsonElement(PreferencesCodec.encodeSettings(PreferencesCodec.decodeSettings(null))).jsonObject
        val invalid = JsonObject(full + ("enabled" to JsonArray(listOf(JsonPrimitive("UNKNOWN_SOURCE")))))
        assertNull(PreferencesCodec.decodeImportedSettings(invalid.toString()))
    }

    @Test
    fun roundTripsTheNewOptions() {
        val configured = PreferencesCodec.decodeSettings(null).copy(
            fileAccessMode = FileAccessMode.SHARED_STORAGE,
            dateCalculations = false,
            contactActions = false,
            prioritizeCalculations = false,
            suggestedCurrencies = setOf(QuickCurrency.CNY, QuickCurrency.USD),
            expandedResultLimit = 30,
            resultColumns = ResultColumns(contacts = 1, files = 1, settings = 2, actions = 2),
            contactMessengers = setOf(ContactMessenger.TELEGRAM, ContactMessenger.MAX),
            calendarDisplay = CalendarDisplay(allToday = true, pastHours = 72, showProgress = false, showCalendarName = true, countdownHours = 12),
        )
        assertEquals(configured, PreferencesCodec.decodeImportedSettings(PreferencesCodec.encodeSettings(configured)))
        val empty = configured.copy(suggestedCurrencies = emptySet())
        assertEquals(empty, PreferencesCodec.decodeImportedSettings(PreferencesCodec.encodeSettings(empty)))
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
        assertEquals(preferences, PreferencesCodec.decodeImportedSettings(exported))

        val fields = Json.parseToJsonElement(exported).jsonObject
        val animation = fields.getValue("animation").jsonObject
        val replaced = JsonObject(fields + ("animation" to JsonObject(animation + ("batteryThreshold" to JsonPrimitive(37)))))
        val expected = preferences.copy(animation = preferences.animation.copy(batteryThreshold = 35))
        assertEquals(expected, PreferencesCodec.decodeSettings(replaced.toString()))
        assertEquals(expected, PreferencesCodec.decodeImportedSettings(replaced.toString()))
    }

    @Test
    fun defaultsCalendarCountdownToOneHourAndKeepsSavedWindows() {
        val defaults = PreferencesCodec.decodeSettings(null)
        assertEquals(1, defaults.calendarDisplay.countdownHours)

        val configured = defaults.copy(calendarDisplay = defaults.calendarDisplay.copy(countdownHours = 24))
        val backup = PreferencesCodec.encodeSettings(configured)
        assertEquals(24, PreferencesCodec.decodeSettings(backup).calendarDisplay.countdownHours)
        assertEquals(configured, PreferencesCodec.decodeImportedSettings(backup))

        val stored = Json.parseToJsonElement(backup).jsonObject
        val calendar = stored.getValue("calendarDisplay").jsonObject
        val olderBackup = JsonObject(stored + ("calendarDisplay" to JsonObject(calendar - "countdownHours")))
        assertEquals(1, PreferencesCodec.decodeSettings(olderBackup.toString()).calendarDisplay.countdownHours)
        assertEquals(defaults, PreferencesCodec.decodeImportedSettings(olderBackup.toString()))
    }

    @Test
    fun preservesNonPresetCalendarPeriodsAcrossImportAndExport() {
        val defaults = PreferencesCodec.decodeSettings(null)
        val saved = defaults.copy(
            calendarDays = 14,
            calendarDisplay = defaults.calendarDisplay.copy(countdownHours = 2, soonMinutes = 20),
        )
        val backup = PreferencesCodec.encodeSettings(saved)
        val imported = checkNotNull(PreferencesCodec.decodeImportedSettings(backup))
        assertEquals(saved, imported)
        assertEquals(saved, PreferencesCodec.decodeSettings(PreferencesCodec.encodeSettings(imported)))
    }

    @Test
    fun restoresLegacyPercentageWithTheSavedIconSize() {
        val document = Json.parseToJsonElement(PreferencesCodec.encodeSettings(PreferencesCodec.decodeSettings(null))).jsonObject
        val legacy = JsonObject(
            (document - setOf("schemaVersion", "iconCornerRadius")) +
                mapOf("iconSize" to JsonPrimitive(50), "iconRoundness" to JsonPrimitive(30)),
        )
        assertEquals(15f, PreferencesCodec.decodeSettings(legacy.toString()).iconCornerRadius, 0f)
    }

    @Test
    fun restoresFormerThreeColumnChoicesAsTwo() {
        val previous = PreferencesCodec.decodeSettings(null).copy(
            resultColumns = ResultColumns(contacts = 3, files = 1, settings = 3, actions = 3),
        )
        val backup = PreferencesCodec.encodeSettings(previous)
        val expected = previous.copy(resultColumns = ResultColumns(contacts = 2, files = 1, settings = 2, actions = 2))
        assertEquals(expected, PreferencesCodec.decodeSettings(backup))
        assertEquals(expected, PreferencesCodec.decodeImportedSettings(backup))
    }
}
