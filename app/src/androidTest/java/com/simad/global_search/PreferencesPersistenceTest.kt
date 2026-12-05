package com.simad.global_search

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.math.currency.CurrencyPair
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.math.currency.RateSource
import com.simad.global_search.core.search.FuzzyMode
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.Appearance
import com.simad.global_search.core.settings.CalendarColorSource
import com.simad.global_search.core.settings.CalendarDisplay
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.LaunchRecord
import com.simad.global_search.core.settings.SearchLanguage
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.core.settings.Usage
import com.simad.global_search.data.preferences.FolderSelection
import com.simad.global_search.data.preferences.FolderSelectionEffect
import com.simad.global_search.data.preferences.PreferencesCodec
import com.simad.global_search.data.preferences.PreferencesStore
import com.simad.global_search.data.preferences.SearchActivityHistory
import com.simad.global_search.data.preferences.SettingsTransfer
import kotlinx.coroutines.*
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.Clock
import java.util.UUID

class PreferencesPersistenceTest {
    private val target = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "preferences-regression-${UUID.randomUUID()}"
    private val storage = target.getSharedPreferences(
        name,
        Context.MODE_PRIVATE,
    )
    private val context = object : ContextWrapper(target) {
        override fun getSharedPreferences(
            name: String,
            mode: Int,
        ) = storage
    }

    @Test
    fun exportRoundTripsEverySettingIncludingUserAliases() = runBlocking {
        val preferences = SearchPreferences(
            enabled = setOf(SearchSource.APPS, SearchSource.SETTINGS),
            order = SearchSource.entries.reversed(),
            languages = setOf(SearchLanguage.RUSSIAN),
            fuzzy = FuzzyMode.CONSERVATIVE,
            transliteration = false,
            historyEnabled = false,
            usageRanking = false,
            searchServices = listOf(
                SearchService(
                    id = "custom",
                    title = "Custom service",
                    destination = SearchServiceDestination.App(componentId = "example.app/.MainActivity"),
                    enabled = true,
                ),
            ),
            appearance = Appearance.DARK,
            palette = ThemePalette.GREEN,
            appRows = 3,
            hideSettingsButton = true,
            leftHanded = true,
            iconSize = 72,
            iconCornerRadius = 18f,
            calendarDisplay = CalendarDisplay(colorSource = CalendarColorSource.APP_THEME),
            calendarIds = setOf(123L),
            calendarDays = 90,
            upcomingCount = 5,
            calendarWidgetEnabled = false,
            fileContents = true,
            fileAccessMode = FileAccessMode.SHARED_STORAGE,
            aliases = mapOf("example.app" to listOf("Работа", "Work")),
            folders = listOf("content://com.android.externalstorage.documents/tree/primary%3ADocuments"),
            rateSource = RateSource.ECB,
            quickCurrencyPair = CurrencyPair(from = QuickCurrency.USD, to = QuickCurrency.RUB),
            quickCurrencyEnabled = false,
            dateCalculations = false,
            contactActions = false,
        )
        val transfer = SettingsTransfer(target, Dispatchers.IO)
        val file = File.createTempFile("global-search-settings", ".json", target.cacheDir)
        try {
            assertTrue(transfer.write(destination = Uri.fromFile(file), preferences = preferences))
            val exported = file.readText()
            val json = JSONObject(exported)
            assertEquals(1, json.getInt("schemaVersion"))
            assertFalse(json.has("history"))
            assertFalse(json.has("usage"))
            assertEquals(preferences, PreferencesCodec.decodeSettings(exported))
            assertEquals(preferences, transfer.read(source = Uri.fromFile(file)))

            listOf(
                exported.dropLast(1),
                JSONObject(exported).apply { put("schemaVersion", 2) }.toString(),
                JSONObject(exported).apply { remove("aliases") }.toString(),
                JSONObject(exported).apply { put("palette", "invalid") }.toString(),
            ).forEach { invalid ->
                file.writeText(invalid)
                assertNull(transfer.read(source = Uri.fromFile(file)))
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun restoresDefaultAndCustomizedSearchControls() {
        val defaults = PreferencesCodec.decodeSettings(settings = "{}")
        assertEquals(2, defaults.appRows)
        assertFalse(defaults.hideSettingsButton)
        val customized = defaults.copy(appRows = 3, hideSettingsButton = true)
        val restored = PreferencesCodec.decodeSettings(
            settings = PreferencesCodec.encodeSettings(customized),
        )
        assertEquals(3, restored.appRows)
        assertTrue(restored.hideSettingsButton)
        val low = PreferencesCodec.decodeSettings(settings = """{"appRows":0}""")
        val high = PreferencesCodec.decodeSettings(settings = """{"appRows":99}""")
        val oldMaximum = PreferencesCodec.decodeSettings(settings = """{"appRows":4}""")
        assertEquals(1, low.appRows)
        assertEquals(5, high.appRows)
        assertEquals(4, oldMaximum.appRows)
    }

    @Test
    fun migratesExplicitSearchLanguageTagsAndPreservesTheirMeaning() {
        val restored = PreferencesCodec.decodeSettings(
            settings = """{"languages":["en","system","unknown"]}""",
        )

        assertEquals(setOf(SearchLanguage.ENGLISH, SearchLanguage.SYSTEM), restored.languages)
        assertTrue(SearchLanguage.includes(tag = "en-US", selection = restored.languages))
        assertTrue(SearchLanguage.includes(tag = "de-DE", selection = restored.languages))
        assertFalse(SearchLanguage.includes(tag = "ru-RU", selection = restored.languages))

        val encoded = JSONObject(
            PreferencesCodec.encodeSettings(restored),
        ).getJSONArray("languages")
        val tags = (0 until encoded.length()).map(encoded::getString).toSet()
        assertEquals(setOf("en", "system"), tags)
    }

    @Test
    fun readsLegacySettingsAndPreservesDisabledQuickCurrency() {
        val legacy =
            """
            {
                "engine":"GOOGLE", "dynamicColor":true, "iconSize":72, "iconRoundness":25,
                "quickCurrencyEnabled":false, "quickCurrencyFrom":"USD", "quickCurrencyTo":"RUB",
                "enabled":["APPS","REMOVED"], "order":["APPS","REMOVED","CALCULATOR","APPS"]
            }
            """.trimIndent()
        val restored = PreferencesCodec.decodeSettings(settings = legacy)

        assertEquals(listOf("GOOGLE"), restored.searchServices.filter { it.enabled }.map { it.id })
        assertEquals(ThemePalette.SYSTEM, restored.palette)
        assertEquals(18f, restored.iconCornerRadius)
        assertEquals(
            CurrencyPair(from = QuickCurrency.USD, to = QuickCurrency.RUB),
            restored.quickCurrencyPair,
        )
        assertFalse(restored.quickCurrencyEnabled)
        assertEquals(
            setOf(SearchSource.APPS, SearchSource.CALENDAR, SearchSource.CONVERTER),
            restored.enabled,
        )
        assertEquals(
            listOf(
                SearchSource.APPS,
                SearchSource.CALENDAR,
                SearchSource.CALCULATOR,
                SearchSource.CONVERTER,
            ),
            restored.order.take(4),
        )
        assertEquals(
            restored,
            PreferencesCodec.decodeSettings(
                settings = PreferencesCodec.encodeSettings(restored),
            ),
        )
    }

    @Test
    fun versionedSettingsDoNotEnableSourcesFromTheLegacyMigration() {
        val restored = PreferencesCodec.decodeSettings("""{"schemaVersion":1,"enabled":["APPS"]}""")
        assertEquals(setOf(SearchSource.APPS), restored.enabled)
        val stored = JSONObject(PreferencesCodec.encodeSettings(restored))
        assertEquals(1, stored.getInt("schemaVersion"))
        assertEquals(restored, PreferencesCodec.decodeSettings(stored.toString()))
    }

    @Test
    fun readsSavedHistoryWhenSettingsAreCorrupted() {
        val record = LaunchRecord(id = "app", title = "App", query = "old", time = 123)
        val restored = PreferencesCodec.decodeActivity(
            settings = "{",
            activity = """{"history":[{"id":"app","title":"App","query":"old","time":123}]}""",
        )

        assertEquals(SearchActivityHistory(history = listOf(record)), restored)
    }

    @Test
    fun migratesLegacyHistoryWithoutLosingSettingsOrAliases() = runBlocking {
        val legacy = SearchPreferences(
            leftHanded = true,
            iconSize = 72,
            aliases = mapOf(
                "example.app" to
                    listOf(
                        "one",
                        "two",
                    ),
            ),
        )
        val legacyHistory = SearchActivityHistory(
            usage = mapOf(
                "app" to
                    Usage(
                        count = 3,
                        lastLaunch = 123,
                    ),
            ),
            history = listOf(
                LaunchRecord(
                    id = "app",
                    title = "App",
                    query = "old",
                    time = 123,
                ),
            ),
        )
        val combined = JSONObject(PreferencesCodec.encodeSettings(legacy))
        combined.remove("schemaVersion")
        val activity = JSONObject(PreferencesCodec.encodeActivity(legacyHistory))
        activity.keys().forEach { key ->
            combined.put(
                key,
                activity.get(key),
            )
        }
        storage
            .edit()
            .putString(
                "data",
                combined.toString(),
            ).commit()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferencesStore(
                context,
                Clock.systemUTC(),
                scope,
                Dispatchers.IO,
            )
            assertEquals(
                legacy,
                store.state.value,
            )
            assertEquals(legacyHistory, store.activity.value)
            awaitWrite { storage.contains("activity") }
            assertFalse(
                JSONObject(
                    storage.getString(
                        "data",
                        "{}",
                    )!!,
                ).has("usage"),
            )
            assertFalse(
                JSONObject(
                    storage.getString(
                        "data",
                        "{}",
                    )!!,
                ).has("history"),
            )
            val restored = PreferencesCodec.decodeSettings(storage.getString("data", null))
            assertEquals(
                legacy,
                restored,
            )
            assertEquals(
                legacyHistory,
                PreferencesCodec.decodeActivity(storage.getString("data", null), storage.getString("activity", null)),
            )
        } finally {
            scope.coroutineContext[Job]!!.cancelAndJoin()
            target.deleteSharedPreferences(name)
        }
    }

    @Test
    fun confirmingFolderSelectionClearsItsJournalAndPreservesFutureSettings() = runBlocking {
        val original = """{"schemaVersion":2,"futureFeature":{"enabled":true},"fileAccessMode":"SHARED_STORAGE"}"""
        val folder = FolderSelection("access-request", "content://test/tree/documents", FolderSelectionEffect.SelectFolders)
        withStoredSettings(original) { store ->
            store.recordFolderSelection(folder)
            assertEquals(folder, store.pendingFolderSelection())
            assertEquals(original, storage.getString("data", null))
            assertTrue(
                store.state.value.folders
                    .isEmpty(),
            )

            store.finishFolderSelection { it.copy(folders = listOf(folder.uri), fileAccessMode = FileAccessMode.FOLDERS) }
            assertNull(store.pendingFolderSelection())
            val saved = requireNotNull(storage.getString("data", null))
            assertTrue(JSONObject(saved).getJSONObject("futureFeature").getBoolean("enabled"))
            assertEquals(listOf(folder.uri), PreferencesCodec.decodeSettings(saved).folders)
            assertEquals(FileAccessMode.FOLDERS, PreferencesCodec.decodeSettings(saved).fileAccessMode)
        }
    }

    @Test
    fun invalidFieldKeepsAliasesAndUnchangedSettings() = runBlocking {
        val original = """{"schemaVersion":1,"iconSize":"broken","aliases":{"example.app":["work"]}}"""
        withStoredSettings(original) { store ->
            val aliases = mapOf("example.app" to listOf("work"))
            assertEquals(aliases, store.state.value.aliases)
            assertEquals(SearchPreferences().iconSize, store.state.value.iconSize)
            assertEquals(original, storage.getString("data", null))
            store.update { it.copy(leftHanded = true) }
            awaitWrite { storage.getString("data", null)?.contains("\"leftHanded\":true") == true }
            val updated = storage.getString("data", null)!!
            assertEquals("broken", JSONObject(updated).getString("iconSize"))
            assertEquals(store.state.value, PreferencesCodec.decodeSettings(updated))
        }
    }

    @Test
    fun newerVersionRetainsUnrecognizedSettingsWhenKnownSettingsChange() = runBlocking {
        val original =
            """
            {
                "schemaVersion":2,
                "themeFuture":{"color":"orange"},
                "order":["APPS","FUTURE"],
                "aliases":{"example.app":["work"]},
                "quickCurrencyPair":{"from":"RUB","to":"USD","rounding":3}
            }
            """.trimIndent()
        withStoredSettings(original) { store ->
            assertEquals(original, storage.getString("data", null))
            assertEquals(listOf("work"), store.state.value.aliases["example.app"])
            store.update { it.copy(iconSize = 72) }
            awaitWrite { storage.getString("data", null)?.contains("\"iconSize\":72") == true }
            store.update { it.copy(leftHanded = true, quickCurrencyPair = it.quickCurrencyPair.reversed()) }
            awaitWrite { storage.getString("data", null)?.contains("\"leftHanded\":true") == true }
            val updated = JSONObject(storage.getString("data", null)!!)
            assertEquals(2, updated.getInt("schemaVersion"))
            assertEquals("orange", updated.getJSONObject("themeFuture").getString("color"))
            assertEquals("FUTURE", updated.getJSONArray("order").getString(1))
            assertEquals(3, updated.getJSONObject("quickCurrencyPair").getInt("rounding"))
            assertEquals(store.state.value, PreferencesCodec.decodeSettings(updated.toString()))
        }
    }

    @Test
    fun unreadableSettingsAreKeptUntilAnEditAndBackedUpWithIt() = runBlocking {
        val original = """{"aliases":{"example.app":["work"]},"iconSize":"""
        withStoredSettings(original) { store ->
            assertEquals(original, storage.getString("data", null))
            store.update { it.copy(iconSize = 72) }
            awaitWrite { storage.getString("data", null)?.contains("\"iconSize\":72") == true }
            assertEquals(original, storage.getString("data_recovery", null))
            assertEquals(store.state.value, PreferencesCodec.decodeSettings(storage.getString("data", null)))
        }
    }

    @Test
    fun launchesWriteOnlyActivityAndRapidUpdatesKeepTheLatestState() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferencesStore(
                context,
                Clock.systemUTC(),
                scope,
                Dispatchers.IO,
            )
            awaitWrite { storage.contains("activity") }
            val settings = storage.getString(
                "data",
                null,
            )
            val modifiedKeys = java.util.concurrent.CopyOnWriteArrayList<String>()
            val listener =
                android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                    key?.let(modifiedKeys::add)
                }
            storage.registerOnSharedPreferenceChangeListener(listener)
            try {
                repeat(20) {
                    store.record(
                        id = "app",
                        title = "App",
                        source = SearchSource.APPS,
                        query = "query $it",
                    )
                }
                awaitWrite {
                    JSONObject(
                        storage.getString(
                            "activity",
                            "{}",
                        )!!,
                    ).optJSONObject("usage")
                        ?.optJSONObject("app")
                        ?.optInt("count") == 20
                }
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                assertEquals(
                    settings,
                    storage.getString(
                        "data",
                        null,
                    ),
                )
                assertFalse("data" in modifiedKeys)
                assertEquals(
                    "query 19",
                    store.activity.value.history
                        .single()
                        .query,
                )
                repeat(20) { index -> store.update { it.copy(iconSize = 40 + index) } }
                awaitWrite {
                    JSONObject(
                        storage.getString(
                            "data",
                            "{}",
                        )!!,
                    ).optInt("iconSize") == 59
                }
                val restored = PreferencesCodec.decodeSettings(storage.getString("data", null))
                assertEquals(
                    store.state.value,
                    restored,
                )
            } finally {
                storage.unregisterOnSharedPreferenceChangeListener(listener)
            }
        } finally {
            scope.coroutineContext[Job]!!.cancelAndJoin()
            target.deleteSharedPreferences(name)
        }
    }

    private suspend fun withStoredSettings(
        settings: String,
        verify: suspend (PreferencesStore) -> Unit,
    ) {
        assertTrue(storage.edit().putString("data", settings).commit())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferencesStore(context, Clock.systemUTC(), scope, Dispatchers.IO)
            awaitWrite { storage.contains("activity") }
            verify(store)
        } finally {
            scope.coroutineContext[Job]!!.cancelAndJoin()
            target.deleteSharedPreferences(name)
        }
    }

    private suspend fun awaitWrite(condition: () -> Boolean) {
        withTimeout(5000) {
            while (!condition()) delay(10)
        }
    }
}
