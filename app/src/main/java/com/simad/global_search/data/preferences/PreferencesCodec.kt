package com.simad.global_search.data.preferences

import com.simad.global_search.core.math.currency.CurrencyPair
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.core.settings.CalendarDisplay
import com.simad.global_search.core.settings.IconCorners
import com.simad.global_search.core.settings.ResultColumns
import com.simad.global_search.core.settings.ResultExpansion
import com.simad.global_search.core.settings.SearchLanguage
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.core.settings.WebTemplates
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull

internal object PreferencesCodec {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val importJson = Json(json) { coerceInputValues = false }

    private const val SCHEMA_KEY = "schemaVersion"
    private const val CURRENT_SCHEMA = 1
    private val ADDITIVE_V1_FIELDS = setOf("fileAccessMode", "dateCalculations", "contactActions", "calendarDisplay", "upcomingCount", "contactMessengers", "expandedResultLimit", "resultColumns", "prioritizeCalculations", "suggestedCurrencies", "animation")
    private val defaults by lazy { SearchPreferences(searchServices = SearchServiceCatalog.services) }

    fun encodeSettings(value: SearchPreferences): String = encodeDocument(
        JsonObject(settingsFields(value) + (SCHEMA_KEY to JsonPrimitive(CURRENT_SCHEMA))),
    )

    fun encodeDocument(document: JsonObject): String = json.encodeToString(document)

    fun encodeActivity(value: SearchActivityHistory): String = json.encodeToString(value)

    fun decodeActivity(
        settings: String?,
        activity: String?,
    ): SearchActivityHistory = (parseObject(activity) ?: parseObject(settings))?.let { decodeObject<SearchActivityHistory>(it) } ?: SearchActivityHistory()

    fun decodeSettings(settings: String?): SearchPreferences = readSettings(settings).preferences

    fun decodeImportedSettings(settings: String): SearchPreferences? {
        val document = parseObject(settings) ?: return null
        if (document.schemaVersion() != CURRENT_SCHEMA || !document.keys.containsAll(settingsFields(defaults).keys - ADDITIVE_V1_FIELDS)) return null
        val imported = decodeObject<SearchPreferences>(migrateCalendarSettings(legacyDefaults(document), legacyDefaults = true), decoder = importJson) ?: return null
        if (imported.searchServices.distinctBy { it.id }.size != imported.searchServices.size) return null
        return normalize(imported, document, CURRENT_SCHEMA)
    }

    fun readSettings(settings: String?): StoredSettings {
        if (settings == null) return StoredSettings(defaults, SettingsFormat.Canonical)
        val document = parseObject(settings)
            ?: return StoredSettings(defaults, SettingsFormat.Recover(settings))
        val version = document.schemaVersion()
        val effectiveVersion = version ?: CURRENT_SCHEMA
        val migrated = migrate(migrateCalendarSettings(document, legacyDefaults = version != null && version <= CURRENT_SCHEMA), effectiveVersion)
        val decoded = decodeObject<SearchPreferences>(migrated)
        val preferences = decoded ?: recoverSettings(migrated)
        val format = when {
            version == null || version >= CURRENT_SCHEMA -> SettingsFormat.Patch(document)
            decoded != null -> SettingsFormat.Canonical
            else -> SettingsFormat.Recover(settings)
        }
        return StoredSettings(normalize(preferences, document, effectiveVersion), format)
    }

    private fun JsonObject.schemaVersion(): Int? {
        val marker = this[SCHEMA_KEY] ?: return 0
        return (marker as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull?.takeIf { it >= 0 }
    }

    fun patchSettings(
        document: JsonObject,
        previous: SearchPreferences,
        current: SearchPreferences,
    ): JsonObject = patchFields(document, settingsFields(previous), settingsFields(current))

    private fun settingsFields(preferences: SearchPreferences): JsonObject = json.encodeToJsonElement(preferences) as JsonObject

    private fun patchFields(
        document: JsonObject,
        previous: JsonObject,
        current: JsonObject,
    ): JsonObject = JsonObject(
        document.toMutableMap().apply {
            (previous.keys - current.keys).forEach(::remove)
            current.forEach { (key, value) ->
                val old = previous[key]
                if (old != value) {
                    val stored = document[key]
                    this[key] = if (stored is JsonObject && old is JsonObject && value is JsonObject) {
                        patchFields(stored, old, value)
                    } else {
                        value
                    }
                }
            }
        },
    )

    private fun recoverSettings(document: JsonObject): SearchPreferences {
        val readable = document.filter { (key, value) ->
            decodeObject<SearchPreferences>(JsonObject(mapOf(key to value))) != null
        }
        val recovered = decodeObject<SearchPreferences>(JsonObject(readable)) ?: return defaults
        return if ("searchServices" in readable) recovered else recovered.copy(searchServices = defaults.searchServices)
    }

    private fun normalize(
        preferences: SearchPreferences,
        storedSettings: JsonObject,
        version: Int,
    ): SearchPreferences {
        val order = preferences.order.distinct().toMutableList()
        if (SearchSource.CALENDAR !in order) {
            order.add(order.indexOf(SearchSource.APPS) + 1, SearchSource.CALENDAR)
        }
        if (SearchSource.CONVERTER !in order) {
            order.add(order.indexOf(SearchSource.CALCULATOR) + 1, SearchSource.CONVERTER)
        }
        return preferences.copy(
            enabled = if (version >= CURRENT_SCHEMA || "calendarDays" in storedSettings) {
                preferences.enabled
            } else {
                preferences.enabled + setOf(SearchSource.CALENDAR, SearchSource.CONVERTER)
            },
            order = order + SearchSource.entries.filterNot(order::contains),
            appRows = AppGrid.rows(value = preferences.appRows),
            animation = preferences.animation.copy(
                batteryThreshold = AnimationPreferences.normalizeThreshold(preferences.animation.batteryThreshold),
            ),
            resultColumns = preferences.resultColumns.normalized(),
            iconSize = IconCorners.clampSize(preferences.iconSize),
            iconCornerRadius = IconCorners.restore(
                radius = preferences.iconCornerRadius.toDouble(),
                legacyPercent = 28,
                size = preferences.iconSize,
            ),
            expandedResultLimit = ResultExpansion.normalize(preferences.expandedResultLimit),
            calendarDays = preferences.calendarDays.coerceIn(CalendarDisplay.horizonRange),
            calendarDisplay = preferences.calendarDisplay.copy(
                pastMinutes = preferences.calendarDisplay.pastMinutes.coerceIn(CalendarDisplay.pastMinuteRange),
                soonMinutes = preferences.calendarDisplay.soonMinutes.coerceIn(CalendarDisplay.soonRange),
                countdownHours = preferences.calendarDisplay.countdownHours.coerceIn(CalendarDisplay.countdownHourRange),
            ),
            upcomingCount = preferences.upcomingCount.coerceIn(CalendarDisplay.upcomingCountRange),
            quickCurrencyPair = preferences.quickCurrencyPair
                .takeUnless { it.from == it.to } ?: CurrencyPair(),
        )
    }

    private fun legacyDefaults(document: JsonObject): JsonObject = JsonObject(
        document.toMutableMap().apply {
            if ("fileContents" !in this) put("fileContents", JsonPrimitive(false))
            val columns = document["resultColumns"] as? JsonObject
            if (columns == null && "resultColumns" !in document) {
                put("resultColumns", json.encodeToJsonElement(ResultColumns(settings = 1, actions = 1)))
            } else if (columns != null) {
                put(
                    "resultColumns",
                    JsonObject(
                        columns.toMutableMap().apply {
                            putIfAbsent("settings", JsonPrimitive(1))
                            putIfAbsent("actions", JsonPrimitive(1))
                        },
                    ),
                )
            }
        },
    )

    private fun migrateCalendarSettings(
        saved: JsonObject,
        legacyDefaults: Boolean,
    ): JsonObject = JsonObject(
        saved.toMutableMap().apply {
            if (legacyDefaults) putIfAbsent("upcomingCount", JsonPrimitive(2))
            val existing = this["calendarDisplay"]
            if (existing != null && existing !is JsonObject) return@apply
            val calendar = existing.orEmpty().toMutableMap()
            if ("pastMinutes" !in calendar) {
                val legacy = calendar["pastHours"]
                if (legacy != null) {
                    calendar["pastMinutes"] = (legacy as? JsonPrimitive)?.intOrNull?.let {
                        JsonPrimitive(it.coerceIn(0, CalendarDisplay.pastMinuteRange.last / 60) * 60)
                    } ?: legacy
                }
            }
            if (legacyDefaults) {
                calendar.putIfAbsent("allToday", JsonPrimitive(false))
                calendar.putIfAbsent("pastMinutes", JsonPrimitive(0))
                calendar.putIfAbsent("showCalendarName", JsonPrimitive(false))
            }
            if (calendar.isNotEmpty()) put("calendarDisplay", JsonObject(calendar))
        },
    )

    private fun migrate(
        saved: JsonObject,
        version: Int,
    ) = JsonObject(
        legacyDefaults(saved).toMutableMap().apply {
            if (saved.primitive("fileContents")?.takeUnless { it.isString }?.booleanOrNull == null) {
                put("fileContents", JsonPrimitive(false))
            }
            filterValues("enabled", SearchSource.entries.map { it.name })
            filterValues("order", SearchSource.entries.map { it.name })
            filterValues("languages", SearchLanguage.entries.map { it.tag })
            filterValues("suggestedCurrencies", QuickCurrency.entries.map { it.name })
            val animation = saved["animation"] as? JsonObject
            if (animation != null) {
                val animationTypes = AnimationType.entries.map { it.name }
                put(
                    "animation",
                    JsonObject(
                        animation.toMutableMap().apply {
                            filterValues("manualTypes", animationTypes)
                            filterValues("automaticTypes", animationTypes)
                        },
                    ),
                )
            }
            if (saved["searchServices"] == null) {
                val services = if (version < CURRENT_SCHEMA) migrateSearchServices(saved) else defaults.searchServices
                put("searchServices", json.encodeToJsonElement(services))
            }
            if (version >= CURRENT_SCHEMA) return@apply
            val storedPalette = saved.primitive("palette")?.contentOrNull
            if (ThemePalette.entries.none { it.name == storedPalette }) {
                val dynamic = saved.primitive("dynamicColor")?.booleanOrNull == true
                val palette = if (dynamic) ThemePalette.SYSTEM else ThemePalette.BLUE
                put("palette", JsonPrimitive(palette.name))
            }
            if ("iconCornerRadius" !in this) {
                val radius = IconCorners.restore(
                    radius = null,
                    legacyPercent = saved.primitive("iconRoundness")?.intOrNull ?: 28,
                    size = saved.primitive("iconSize")?.intOrNull ?: IconCorners.DEFAULT_SIZE,
                )
                put("iconCornerRadius", JsonPrimitive(radius))
            }
            if ("quickCurrencyPair" !in this) {
                val from = saved.currency("quickCurrencyFrom")
                val to = saved.currency("quickCurrencyTo")
                if (from != null && to != null && from != to) {
                    val pair = CurrencyPair(from = from, to = to)
                    put(
                        "quickCurrencyPair",
                        json.encodeToJsonElement(CurrencyPair.serializer(), pair),
                    )
                }
            }
        },
    )

    private fun MutableMap<String, JsonElement>.filterValues(
        key: String,
        allowed: List<String>,
    ) {
        val values = this[key] as? JsonArray ?: return
        this[key] = JsonArray(values.filter { (it as? JsonPrimitive)?.contentOrNull in allowed })
    }

    private fun migrateSearchServices(saved: JsonObject): List<SearchService> {
        val defaults = SearchServiceCatalog.services
        val enabled = (saved["engines"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            ?: saved.primitive("engine")?.contentOrNull?.let(::listOf)
        val migrated = if (enabled == null) defaults else defaults.map { it.copy(enabled = it.id in enabled) }
        val defaultUrl = defaults
            .asSequence()
            .filter { it.enabled }
            .mapNotNull { it.destination as? SearchServiceDestination.Url }
            .firstOrNull { it.valid }
            ?.template
        val custom = saved.primitive("customUrl")?.contentOrNull?.takeIf(WebTemplates::isValid)
        val customEnabled = enabled?.contains("CUSTOM") == true
        val template = custom ?: defaultUrl
        return if (template != null && (customEnabled || (custom != null && custom != defaultUrl))) {
            migrated + SearchService(id = "CUSTOM", title = "Custom website", destination = SearchServiceDestination.Url(template), enabled = customEnabled, localizedTitles = mapOf("ru" to "Свой сайт"))
        } else {
            migrated
        }
    }

    private fun JsonObject.primitive(key: String) = this[key] as? JsonPrimitive

    private fun JsonObject.currency(key: String): QuickCurrency? {
        val code = primitive(key)?.contentOrNull
        return QuickCurrency.entries.firstOrNull { it.name == code }
    }

    private fun parseObject(value: String?): JsonObject? = if (value == null) {
        null
    } else {
        try {
            json.parseToJsonElement(value) as? JsonObject
        } catch (_: SerializationException) {
            null
        }
    }

    private inline fun <reified T> decodeObject(
        value: JsonObject,
        decoder: Json = json,
    ): T? = try {
        decoder.decodeFromJsonElement<T>(value)
    } catch (_: SerializationException) {
        null
    }
}

internal data class StoredSettings(
    val preferences: SearchPreferences,
    val format: SettingsFormat,
)

internal sealed interface SettingsFormat {
    data object Canonical : SettingsFormat

    data class Patch(val document: JsonObject) : SettingsFormat

    data class Recover(val original: String) : SettingsFormat
}
