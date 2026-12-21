package com.simad.global_search.data.preferences

import com.simad.global_search.core.math.currency.CurrencyPair
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.core.settings.CalendarDisplay
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.IconCorners
import com.simad.global_search.core.settings.ResultExpansion
import com.simad.global_search.core.settings.SearchLanguage
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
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
    private const val CURRENT_SCHEMA = 2
    private const val SERVICE_RECOVERY = "searchServiceRecovery"
    private val serviceListKeys = listOf("searchServices", "previousSearchServices")
    private val defaults by lazy { SearchPreferences(searchServices = SearchServiceCatalog.defaults) }
    private val requiredExportFields by lazy { settingsFields(defaults) - "columnSuggestionDismissed" }
    private val requiredServiceFields = setOf("id", "title", "handoff", "enabled")

    fun encodeSettings(value: SearchPreferences): String = encodeDocument(
        JsonObject(settingsFields(value) + (SCHEMA_KEY to JsonPrimitive(CURRENT_SCHEMA))),
    )

    fun encodeDocument(document: JsonObject): String = json.encodeToString(document)

    fun encodeActivity(value: SearchActivityHistory): String = json.encodeToString(value)

    fun decodeActivity(activity: String?): SearchActivityHistory = parseObject(activity)?.let { decodeObject<SearchActivityHistory>(it) } ?: SearchActivityHistory()

    fun decodeSettings(settings: String?): SearchPreferences = readSettings(settings).preferences

    fun decodeImportedSettings(settings: String): SettingsImport {
        val document = parseObject(settings) ?: return SettingsImport.Invalid
        if (SCHEMA_KEY !in document) return SettingsImport.Invalid
        val version = document.schemaVersion() ?: return SettingsImport.Invalid
        if (version != CURRENT_SCHEMA) return SettingsImport.UnsupportedSchema
        if (!document.hasRequiredExportFields()) return SettingsImport.Invalid
        val imported = decodeObject<SearchPreferences>(document, decoder = importJson) ?: return SettingsImport.Invalid
        if (!document.hasRequiredServiceFields("searchServices", imported.searchServices) ||
            !document.hasRequiredServiceFields("previousSearchServices", imported.previousSearchServices)
        ) {
            return SettingsImport.Invalid
        }
        val services = imported.searchServices + imported.previousSearchServices
        if (services.distinctBy { it.id }.size != services.size) return SettingsImport.Invalid
        return SettingsImport.Ready(normalize(imported))
    }

    private fun JsonObject.hasRequiredExportFields(): Boolean = requiredExportFields.all { (key, shape) ->
        key in this && (shape !is JsonObject || (this[key] as? JsonObject)?.keys?.containsAll(shape.keys) == true)
    }

    private fun JsonObject.hasRequiredServiceFields(
        key: String,
        services: List<SearchService>,
    ): Boolean {
        val records = this[key] as? JsonArray ?: return false
        return records.size == services.size && records.zip(services).all { (record, service) ->
            record is JsonObject && record.keys.containsAll(requiredServiceFields) &&
                (service.destination !is SearchServiceDestination.Url || "template" in record)
        }
    }

    fun readSettings(settings: String?): StoredSettings {
        if (settings == null) return StoredSettings(defaults, SettingsFormat.Canonical)
        val document = parseObject(settings)
            ?: return StoredSettings(defaults, SettingsFormat.Recover(settings))
        val version = document.schemaVersion()
        if (version != null && version < CURRENT_SCHEMA) return StoredSettings(defaults, SettingsFormat.Recover(settings))

        val usableDocument = recoverServiceRecords(document)
        val readable = prepareStoredSettings(usableDocument)
        val preferences = decodeObject<SearchPreferences>(readable) ?: recoverSettings(readable)
        return StoredSettings(normalize(preferences), SettingsFormat.Patch(usableDocument))
    }

    private fun JsonObject.schemaVersion(): Int? {
        val marker = this[SCHEMA_KEY] ?: return 0
        return (marker as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull?.takeIf { it >= 0 }
    }

    fun patchSettings(
        document: JsonObject,
        previous: SearchPreferences,
        current: SearchPreferences,
    ): JsonObject {
        val fields = patchFields(document, settingsFields(previous), settingsFields(current))
        if (previous.searchServices == current.searchServices && previous.previousSearchServices == current.previousSearchServices) {
            return fields
        }
        val serviceLists = mapOf(
            "searchServices" to (previous.searchServices to current.searchServices),
            "previousSearchServices" to (previous.previousSearchServices to current.previousSearchServices),
        )
        return JsonObject(fields + patchServiceLists(document, serviceLists))
    }

    private fun patchServiceLists(
        document: JsonObject,
        lists: Map<String, Pair<List<SearchService>, List<SearchService>>>,
    ): Map<String, JsonArray> {
        val originals = lists.keys.associateWith { key -> (document[key] as? JsonArray).orEmpty() }
        val records = originals.mapValues { (_, entries) ->
            entries.filterIsInstance<JsonObject>().distinctBy { it.serviceId() }.associateBy { it.serviceId() }
        }
        val previousById = lists.values.flatMap { it.first }.associateBy { it.id }
        val previousList = lists.flatMap { (key, services) -> services.first.map { it.id to key } }.toMap()
        val knownIds = previousById.keys + lists.values.flatMap { it.second }.map { it.id }
        return lists.mapValues { (key, services) ->
            val updated = services.second.map { service ->
                val source = previousList[service.id] ?: key
                val stored = records.getValue(source)[service.id] ?: records.values.firstNotNullOfOrNull { it[service.id] }
                val next = json.encodeToJsonElement(service) as JsonObject
                val previous = previousById[service.id]
                when {
                    stored == null -> next
                    previous == null -> JsonObject(stored + next)
                    else -> patchFields(stored, json.encodeToJsonElement(previous) as JsonObject, next)
                }
            }
            val unrepresented = originals.getValue(key).filter { (it as? JsonObject)?.serviceId() !in knownIds }
            JsonArray(updated + unrepresented)
        }
    }

    private fun JsonObject.serviceId(): String? = primitive("id")?.takeIf { it.isString }?.contentOrNull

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

    private fun recoverServiceRecords(document: JsonObject): JsonObject {
        val recovered = document.toMutableMap()
        val rejected = buildList {
            serviceListKeys.forEach { key ->
                val stored = document[key] ?: return@forEach
                val entries = (stored as? JsonArray) ?: listOf(stored)
                val (readable, unreadable) = entries.partition { entry ->
                    stored is JsonArray && entry is JsonObject && decodeObject<SearchService>(entry) != null
                }
                if (unreadable.isEmpty()) return@forEach
                recovered[key] = when {
                    readable.isNotEmpty() -> JsonArray(readable)
                    key == "searchServices" -> json.encodeToJsonElement(defaultServicesOutsideArchive(document))
                    else -> JsonArray(emptyList())
                }
                unreadable.forEach { entry ->
                    add(JsonObject(mapOf("list" to JsonPrimitive(key), "value" to entry)))
                }
            }
        }
        if (rejected.isEmpty()) return document
        val existing = document[SERVICE_RECOVERY]
        val previous = (existing as? JsonArray) ?: listOfNotNull(existing)
        recovered[SERVICE_RECOVERY] = JsonArray(previous + rejected)
        return JsonObject(recovered)
    }

    private fun defaultServicesOutsideArchive(document: JsonObject): List<SearchService> {
        val archivedIds = (document["previousSearchServices"] as? JsonArray)
            .orEmpty()
            .filterIsInstance<JsonObject>()
            .mapNotNull { decodeObject<SearchService>(it)?.id }
            .toSet()
        return defaults.searchServices.filterNot { it.id in archivedIds }
    }

    private fun recoverSettings(document: JsonObject): SearchPreferences {
        val readable = document.filter { (key, value) ->
            decodeObject<SearchPreferences>(JsonObject(mapOf(key to value))) != null
        }
        return decodeObject<SearchPreferences>(JsonObject(readable)) ?: defaults
    }

    private fun normalize(preferences: SearchPreferences): SearchPreferences {
        val order = preferences.order.distinct()
        val services = preferences.searchServices.distinctBy { it.id }
        val (active, inactive) = services.partition { it.enabled && it.valid }
        val activeIds = active.mapTo(mutableSetOf()) { it.id }
        val previous = (preferences.previousSearchServices + inactive.filterNot(SearchServiceCatalog::isOriginal))
            .filter { it.id !in activeIds }
            .distinctBy { it.id }
        return preferences.copy(
            searchServices = active,
            previousSearchServices = previous.map { it.copy(enabled = false) },
            webRows = AppGrid.rows(preferences.webRows),
            order = order + SearchSource.entries.filterNot(order::contains),
            appRows = AppGrid.rows(value = preferences.appRows),
            animation = preferences.animation.copy(
                batteryThreshold = AnimationPreferences.normalizeThreshold(preferences.animation.batteryThreshold),
            ),
            resultColumns = preferences.resultColumns.normalized(),
            iconSize = IconCorners.clampSize(preferences.iconSize),
            iconCornerRadius = IconCorners.restoreRadius(preferences.iconCornerRadius),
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

    private fun prepareStoredSettings(saved: JsonObject): JsonObject = JsonObject(
        saved.toMutableMap().apply {
            val hasSavedFolders = (saved["folders"] as? JsonArray).orEmpty().isNotEmpty()
            val usesSharedStorage = saved.primitive("fileAccessMode")?.contentOrNull == FileAccessMode.SHARED_STORAGE.name
            val savedFileContents = saved.primitive("fileContents")?.takeUnless { it.isString }?.booleanOrNull
            if (savedFileContents == null && ("fileContents" in saved || hasSavedFolders || usesSharedStorage)) {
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
                put("searchServices", json.encodeToJsonElement(defaultServicesOutsideArchive(saved)))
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

    private fun JsonObject.primitive(key: String) = this[key] as? JsonPrimitive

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
