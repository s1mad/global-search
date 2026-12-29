package com.simad.global_search.feature.settings.presentation

import android.content.Context
import android.net.Uri
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.ResultColumns
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.SearchUrlKind
import com.simad.global_search.data.preferences.SettingsImport

internal data class ImportChange(
    val title: String,
    val current: String,
    val replacement: String,
)

internal data class SettingsImportSummary(
    val changes: List<ImportChange>,
    val warnings: List<String>,
)

internal fun SettingsUiState.importSummary(
    context: Context,
    review: SettingsImport.Ready,
): SettingsImportSummary {
    val old = preferences
    val new = review.settings.copy(folders = review.importableFolders)
    val changes = mutableListOf<ImportChange>()
    val warnings = mutableListOf<String>()

    fun flag(value: Boolean) = context.getString(if (value) R.string.import_on else R.string.import_off)

    fun names(items: Collection<String>) = items.joinToString(", ").ifEmpty { context.getString(R.string.import_none) }
    val labels = (old.folders + review.settings.folders)
        .distinct()
        .mapIndexed { index, uri ->
            uri to SelectedFolder(uri, true, index + 1).label(context)
        }.toMap()
    val duplicates = labels.values.groupingBy { it }.eachCount()

    fun paths(uris: List<String>) = uris
        .joinToString("\n") { uri ->
            val label = labels.getValue(uri)
            if (duplicates.getValue(label) == 1) label else "$label · ${Uri.parse(uri).authority}"
        }.ifEmpty { context.getString(R.string.import_none) }

    fun aliases(items: List<String>?) = items.orEmpty().joinToString("\n").ifEmpty { context.getString(R.string.import_none) }

    fun <T> compare(
        title: Int,
        before: T,
        after: T,
        format: (T) -> String = { it.toString() },
    ) {
        if (before != after) changes += ImportChange(context.getString(title), format(before), format(after))
    }

    fun toggle(
        title: Int,
        before: Boolean,
        after: Boolean,
    ) = compare(title, before, after, ::flag)

    fun animations(types: Set<AnimationType>) = names(
        types.sorted().map {
            context.getString(
                when (it) {
                    AnimationType.SEARCH_RESULTS -> R.string.settings_animation_search_results
                    AnimationType.TEXT -> R.string.settings_animation_text
                    AnimationType.PANELS -> R.string.settings_animation_panels
                    AnimationType.PAGE_TRANSITIONS -> R.string.settings_animation_page_transitions
                    AnimationType.BACK_PREVIEW -> R.string.settings_animation_back_preview
                    AnimationType.APPEARANCE -> R.string.settings_animation_appearance
                },
            )
        },
    )

    fun serviceValue(service: SearchService?): String {
        if (service == null) return context.getString(R.string.import_none)
        val target = when (service.destination) {
            is SearchServiceDestination.App -> service.destination.componentId.orEmpty()

            is SearchServiceDestination.Url -> when (service.destination.kind) {
                SearchUrlKind.WEBSITE -> service.destination.template
                SearchUrlKind.PLAY_STORE -> "Play Store · ${service.destination.template}"
                SearchUrlKind.RUSTORE -> "RuStore · ${service.destination.template}"
            }

            is SearchServiceDestination.Assistant -> service.destination.website
        }
        return buildList {
            add(service.title)
            add(target)
            add(flag(service.enabled))
            service.badge?.let(::add)
            service.localizedTitles.toSortedMap().forEach { (language, title) -> add("$language · $title") }
        }.joinToString("\n")
    }

    fun services(
        title: Int,
        before: List<SearchService>,
        after: List<SearchService>,
    ) {
        if (before == after) return
        val current = before.associateBy { it.id }
        val replacement = after.associateBy { it.id }
        if (current.keys.toList() != replacement.keys.toList()) {
            val titles = (before + after).groupBy { it.title }

            fun order(list: List<SearchService>) = names(
                list.map { service ->
                    if (titles.getValue(service.title).distinctBy { it.id }.size > 1) "${service.title} · ${service.id}" else service.title
                },
            )
            changes += ImportChange(context.getString(title), order(before), order(after))
        }
        for (id in current.keys + replacement.keys) {
            val a = current[id]
            val b = replacement[id]
            if (a != b) changes += ImportChange("${context.getString(title)} · ${b?.title ?: a?.title}", serviceValue(a), serviceValue(b))
        }
    }
    val released = old.folders - new.folders.toSet()
    if (released.isNotEmpty()) warnings += context.getString(R.string.import_released, paths(released))
    val excluded = review.settings.folders.distinct() - new.folders.toSet()
    val (overLimit, invalid) = excluded.partition(::isImportFolder)
    if (overLimit.isNotEmpty()) warnings += context.getString(R.string.import_folder_limit, paths(overLimit))
    if (invalid.isNotEmpty()) warnings += context.getString(R.string.import_skipped, paths(invalid))
    compare(R.string.file_access_folders, old.folders, new.folders, ::paths)
    compare(R.string.file_sources, old.fileAccessMode, new.fileAccessMode) { context.getString(if (it == FileAccessMode.FOLDERS) R.string.file_access_folders else R.string.file_access_shared) }
    toggle(R.string.search_document_contents, old.fileContents, new.fileContents)
    compare(R.string.import_sources, old.enabled, new.enabled) { names(it.sorted().map { source -> context.getString(source.title) }) }
    compare(R.string.settings_source_order, old.order, new.order) { names(it.map { source -> context.getString(source.title) }) }
    compare(R.string.settings_appearance, old.appearance, new.appearance) { context.getString(it.title) }
    compare(R.string.color_palette, old.palette, new.palette) { context.getString(it.title) }
    toggle(R.string.settings_handedness, old.leftHanded, new.leftHanded)
    compare(R.string.icon_size, old.iconSize, new.iconSize) { context.getString(R.string.dimension_dp, it.toString()) }
    compare(R.string.icon_corners, old.iconCornerRadius, new.iconCornerRadius) { context.getString(R.string.dimension_dp, it.toString()) }
    toggle(R.string.show_settings_on_home, old.showSettingsOnHome, new.showSettingsOnHome)
    compare(R.string.settings_app_rows, old.appRows, new.appRows)
    compare(R.string.settings_web_rows, old.webRows, new.webRows)
    compare(R.string.expanded_results, old.expandedResultLimit, new.expandedResultLimit) { context.resources.getQuantityString(R.plurals.expansion_rows, it, it) }
    for (source in ResultColumns.editableSources) {
        val a = old.resultColumns.forSource(source)
        val b = new.resultColumns.forSource(source)
        if (a != b) changes += ImportChange(context.getString(R.string.import_columns, context.getString(source.title)), a.toString(), b.toString())
    }
    toggle(R.string.import_column_hint, !old.columnSuggestionDismissed, !new.columnSuggestionDismissed)
    toggle(R.string.prioritize_calculations, old.prioritizeCalculations, new.prioritizeCalculations)
    compare(R.string.search_languages, old.languages, new.languages) { names(it.sorted().map { lang -> context.getString(lang.title) }) }
    compare(R.string.typo_tolerance, old.fuzzy, new.fuzzy) { context.getString(it.title) }
    toggle(R.string.import_transliteration, old.transliteration, new.transliteration)
    toggle(R.string.search_history, old.historyEnabled, new.historyEnabled)
    toggle(R.string.usage_ranking, old.usageRanking, new.usageRanking)
    for (app in old.aliases.keys + new.aliases.keys) {
        val a = old.aliases[app]
        val b = new.aliases[app]
        if (a != b) changes += ImportChange("${context.getString(R.string.settings_aliases)} · $app", aliases(a), aliases(b))
    }
    services(R.string.settings_services, old.searchServices, new.searchServices)
    services(R.string.previous_search_services, old.previousSearchServices, new.previousSearchServices)
    toggle(R.string.contact_actions, old.contactActions, new.contactActions)
    compare(R.string.contact_messengers, old.contactMessengers, new.contactMessengers) { names(it.sorted().map { messenger -> context.getString(messenger.title) }) }
    toggle(R.string.show_calendar, old.calendarWidgetEnabled, new.calendarWidgetEnabled)
    compare(R.string.settings_calendar, old.calendarIds, new.calendarIds) { ids ->
        if (ids == null) {
            context.getString(R.string.import_all_calendars)
        } else {
            names(
                ids.sorted().map { id ->
                    device.calendars.find { it.id == id }?.let { "${it.name} · ${it.account}" } ?: "#$id"
                },
            )
        }
    }
    compare(R.string.look_ahead, old.calendarDays, new.calendarDays) { context.resources.getQuantityString(R.plurals.calendar_days, it, it) }
    compare(R.string.upcoming_events, old.upcomingCount, new.upcomingCount)
    toggle(R.string.calendar_all_today, old.calendarDisplay.allToday, new.calendarDisplay.allToday)
    toggle(R.string.calendar_countdown_setting, old.calendarDisplay.countdown, new.calendarDisplay.countdown)
    toggle(R.string.calendar_highlight_ongoing, old.calendarDisplay.highlightOngoing, new.calendarDisplay.highlightOngoing)
    toggle(R.string.calendar_show_name, old.calendarDisplay.showCalendarName, new.calendarDisplay.showCalendarName)
    compare(R.string.calendar_event_colors, old.calendarDisplay.colorSource, new.calendarDisplay.colorSource) { context.getString(it.title) }
    compare(R.string.calendar_past, old.calendarDisplay.pastMinutes, new.calendarDisplay.pastMinutes) {
        context.resources.getQuantityString(R.plurals.calendar_minutes, it, it)
    }
    compare(R.string.calendar_soon, old.calendarDisplay.soonMinutes, new.calendarDisplay.soonMinutes) {
        context.resources.getQuantityString(R.plurals.calendar_minutes, it, it)
    }
    compare(R.string.calendar_countdown_window, old.calendarDisplay.countdownHours, new.calendarDisplay.countdownHours) {
        context.resources.getQuantityString(R.plurals.calendar_hours, it, it)
    }
    compare(R.string.import_rate_source, old.rateSource, new.rateSource) { it.name }
    toggle(R.string.quick_currency, old.quickCurrencyEnabled, new.quickCurrencyEnabled)
    compare(R.string.import_pair, old.quickCurrencyPair, new.quickCurrencyPair) { "${it.from} → ${it.to}" }
    compare(R.string.suggested_currencies, old.suggestedCurrencies, new.suggestedCurrencies) { names(it.sorted().map { currency -> currency.name }) }
    toggle(R.string.date_calculations, old.dateCalculations, new.dateCalculations)
    toggle(R.string.settings_animations, old.animation.enabled, new.animation.enabled)
    compare(R.string.import_animation_types, old.animation.manualTypes, new.animation.manualTypes, ::animations)
    compare(R.string.settings_animation_automatic_types, old.animation.automaticTypes, new.animation.automaticTypes, ::animations)
    toggle(R.string.settings_animation_low_battery, old.animation.lowBattery, new.animation.lowBattery)
    toggle(R.string.settings_animation_power_saver, old.animation.powerSaver, new.animation.powerSaver)
    toggle(R.string.settings_animation_while_plugged_in, old.animation.applyWhilePluggedIn, new.animation.applyWhilePluggedIn)
    compare(R.string.settings_animation_threshold, old.animation.batteryThreshold, new.animation.batteryThreshold) {
        context.getString(R.string.settings_animation_threshold_percent, it)
    }
    return SettingsImportSummary(changes, warnings)
}
