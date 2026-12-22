package com.simad.global_search.feature.settings.catalog

import android.content.Context
import com.simad.global_search.R
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.math.currency.RateSource
import com.simad.global_search.core.search.FuzzyMode
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.Appearance
import com.simad.global_search.core.settings.CalendarColorSource
import com.simad.global_search.core.settings.CalendarDisplay
import com.simad.global_search.core.settings.ContactMessenger
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.ResultColumns
import com.simad.global_search.core.settings.ResultExpansion
import com.simad.global_search.core.settings.SearchLanguage
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.feature.settings.catalog.SettingsItem
import com.simad.global_search.feature.settings.catalog.SettingsSlot
import com.simad.global_search.feature.settings.catalog.SettingsText
import com.simad.global_search.feature.settings.catalog.settingsText
import com.simad.global_search.localization.currencyDisplayName

internal object SettingsCatalog {
    data class SearchItem(
        val page: SettingsSection,
        val item: SettingsItem,
    ) {
        fun title(context: Context): String {
            val title = item.title.resolve(context)
            return item.context?.let { context.getString(R.string.settings_search_context_and_title, it.resolve(context), title) } ?: title
        }

        val aliases get() = item.aliases
    }

    val home = SearchItem(SettingsSection.MAIN, SettingsItem(SettingId.MAIN.id, settingsText(R.string.settings_result_type)))

    fun title(section: SettingsSection): Int = when (section) {
        SettingsSection.MAIN -> R.string.settings_title
        SettingsSection.SOURCES -> R.string.settings_sources
        SettingsSection.SERVICES -> R.string.settings_services
        SettingsSection.SERVICE_CATALOG -> R.string.add_service
        SettingsSection.PREVIOUS_SERVICES -> R.string.previous_search_services
        SettingsSection.MATH -> R.string.settings_math
        SettingsSection.SUGGESTED_CURRENCIES -> R.string.suggested_currencies
        SettingsSection.CALENDAR -> R.string.calendar_settings_title
        SettingsSection.ALIASES -> R.string.settings_aliases
        SettingsSection.APPEARANCE -> R.string.settings_appearance
        SettingsSection.SEARCH -> R.string.settings_search
        SettingsSection.EXPANDED_RESULTS -> R.string.expanded_results
        SettingsSection.CALENDAR_PAST -> R.string.calendar_past
        SettingsSection.CALENDAR_PREVIEW -> R.string.upcoming_events
        SettingsSection.CALENDAR_HORIZON -> R.string.look_ahead
        SettingsSection.CALENDAR_COLORS -> R.string.calendar_event_colors
        SettingsSection.ACCESS -> R.string.contacts
        SettingsSection.FILES -> R.string.files
        SettingsSection.FILE_SOURCES -> R.string.file_sources
        SettingsSection.FILE_FOLDERS -> R.string.file_folders
        SettingsSection.MESSENGERS -> R.string.contact_messengers
        SettingsSection.LANGUAGES -> R.string.search_languages
        SettingsSection.FUZZY -> R.string.typo_tolerance
        SettingsSection.CALENDAR_COUNTDOWN -> R.string.calendar_countdown_window
        SettingsSection.CALENDAR_SOON -> R.string.calendar_soon
    }

    val palettes = ThemePalette.available().associateWith { palette ->
        SettingsItem(SettingsSlot.ThemeColors.option(palette), settingsText(palette.title), context = settingsText(R.string.color_palette))
    }

    private val pages: Map<SettingsSection, List<SettingsItem>> by lazy {
        linkedMapOf(
            SettingsSection.MAIN to buildList {
                add(SettingsItem(SettingId.SEARCH.id, settingsText(R.string.settings_search), destination = SettingsSection.SEARCH))
                add(SettingsItem(SettingId.SOURCES.id, settingsText(R.string.settings_sources), destination = SettingsSection.SOURCES))
                add(SettingsItem(SettingId.ALIASES.id, settingsText(R.string.settings_aliases), destination = SettingsSection.ALIASES))
                add(SettingsItem(SettingId.APPEARANCE.id, settingsText(R.string.settings_appearance), destination = SettingsSection.APPEARANCE))
                add(SettingsItem(SettingId.HAND.id, settingsText(R.string.settings_handedness)))
                add(SettingsItem(SettingId.SERVICES.id, settingsText(R.string.settings_services), destination = SettingsSection.SERVICES))
                add(SettingsItem(SettingId.MATH.id, settingsText(R.string.settings_math), destination = SettingsSection.MATH))
                add(SettingsItem(SettingId.CALENDAR.id, settingsText(R.string.settings_calendar), destination = SettingsSection.CALENDAR))
                add(SettingsItem(SettingId.CONTACTS.id, settingsText(R.string.contacts), destination = SettingsSection.ACCESS))
                add(SettingsItem(SettingId.FILES.id, settingsText(R.string.files), destination = SettingsSection.FILES))
                add(SettingsItem("SettingsFileActions:secondary", settingsText(R.string.export_settings)))
                add(SettingsItem("SettingsFileActions:primary", settingsText(R.string.import_settings)))
            },
            SettingsSection.SOURCES to buildList {
                SearchSource.entries.forEach { source -> add(SettingsItem("source:${source.name}", settingsText(source.title), context = settingsText(R.string.settings_sources))) }
                add(SettingsItem(SettingsSlot.CommandsHelp.name, settingsText(R.string.commands_help_title)))
                add(SettingsItem(SettingId.PRIORITIZE_CALCULATIONS.id, settingsText(R.string.prioritize_calculations)))
            },
            SettingsSection.SERVICES to listOf(
                SettingsItem("add_service", settingsText(R.string.add_service), destination = SettingsSection.SERVICE_CATALOG),
                SettingsItem("previous_services", settingsText(R.string.previous_search_services), destination = SettingsSection.PREVIOUS_SERVICES),
            ),
            SettingsSection.SERVICE_CATALOG to buildList {
                add(SettingsItem("service_website", settingsText(R.string.add_search_service)))
                add(SettingsItem("service_app", settingsText(R.string.add_app_search_service)))
                SearchServiceCatalog.services.mapTo(this) { serviceItem(it) }
            },
            SettingsSection.PREVIOUS_SERVICES to emptyList(),
            SettingsSection.MATH to buildList {
                val choiceContext = settingsText(title(SettingsSection.MATH))
                add(SettingsItem(SettingId.DATE_CALCULATIONS.id, settingsText(R.string.date_calculations)))
                add(SettingsItem(SettingsSlot.QuickCurrency.name, settingsText(R.string.quick_currency)))
                add(SettingsItem(SettingsSlot.QuickCurrencyFrom.name, settingsText(R.string.currency_from)))
                add(SettingsItem(SettingsSlot.QuickCurrencyTo.name, settingsText(R.string.currency_to)))
                add(SettingsItem(SettingId.SUGGESTED_CURRENCIES.id, settingsText(R.string.suggested_currencies), destination = SettingsSection.SUGGESTED_CURRENCIES))
                RateSource.fiatSources.forEach { rate ->
                    val title = if (rate == RateSource.CBR) R.string.bank_of_russia else R.string.european_central_bank
                    add(SettingsItem(SettingsSlot.FiatRate.option(rate), settingsText(title), context = choiceContext))
                }
            },
            SettingsSection.SUGGESTED_CURRENCIES to buildList {
                val currencies = QuickCurrency.entries
                    .groupBy { it.crypto }
                    .values
                    .flatten()
                currencies.forEach { currency ->
                    val label = SettingsText { currencyDisplayName(currency.name, it.resources) }
                    add(SettingsItem(SettingsSlot.SuggestedCurrency.option(currency), label))
                }
            },
            SettingsSection.CALENDAR to buildList {
                add(SettingsItem(SettingsSlot.CalendarAccess.name, settingsText(R.string.calendar_access)))
                add(SettingsItem(SettingId.CALENDAR_WIDGET.id, settingsText(R.string.show_calendar)))
                add(SettingsItem(SettingsSlot.UpcomingEvents.name, settingsText(R.string.upcoming_events), destination = SettingsSection.CALENDAR_PREVIEW))
                add(SettingsItem(SettingsSlot.CalendarLookAhead.name, settingsText(R.string.look_ahead), destination = SettingsSection.CALENDAR_HORIZON))
                add(SettingsItem(SettingId.CALENDAR_TODAY.id, settingsText(R.string.calendar_all_today)))
                add(SettingsItem(SettingId.CALENDAR_PAST.id, settingsText(R.string.calendar_past), destination = SettingsSection.CALENDAR_PAST))
                add(SettingsItem(SettingId.CALENDAR_COUNTDOWN.id, settingsText(R.string.calendar_countdown_setting)))
                add(SettingsItem(SettingId.CALENDAR_COUNTDOWN_WINDOW.id, settingsText(R.string.calendar_countdown_window), destination = SettingsSection.CALENDAR_COUNTDOWN))
                add(SettingsItem(SettingId.CALENDAR_SOON.id, settingsText(R.string.calendar_soon), destination = SettingsSection.CALENDAR_SOON))
                add(SettingsItem(SettingId.CALENDAR_ONGOING.id, settingsText(R.string.calendar_highlight_ongoing)))
                add(SettingsItem(SettingId.CALENDAR_COLORS.id, settingsText(R.string.calendar_event_colors), destination = SettingsSection.CALENDAR_COLORS))
                add(SettingsItem(SettingId.CALENDAR_NAME.id, settingsText(R.string.calendar_show_name)))
            },
            SettingsSection.ALIASES to emptyList(),
            SettingsSection.APPEARANCE to buildList {
                Appearance.entries.forEach { mode -> add(SettingsItem(SettingsSlot.ThemeMode.option(mode), settingsText(mode.title), context = settingsText(R.string.settings_appearance))) }
                addAll(palettes.values)
                add(SettingsItem(SettingId.ICON_SIZE.id, settingsText(R.string.icon_size)))
                add(SettingsItem(SettingId.ICON_CORNERS.id, settingsText(R.string.icon_corners)))
                add(SettingsItem(SettingsSlot.ResetIcons.name, settingsText(R.string.reset_icons)))
                val manualContext = settingsText(R.string.settings_animations)
                val automaticContext = settingsText(R.string.settings_animation_automation)
                add(SettingsItem(SettingId.ANIMATIONS.id, manualContext))
                add(SettingsItem(SettingId.ANIMATIONS_LOW_BATTERY.id, settingsText(R.string.settings_animation_low_battery), context = automaticContext))
                add(SettingsItem(SettingId.ANIMATIONS_POWER_SAVER.id, settingsText(R.string.settings_animation_power_saver), context = automaticContext))
                add(SettingsItem(SettingId.ANIMATIONS_BATTERY_THRESHOLD.id, settingsText(R.string.settings_animation_threshold), context = automaticContext))
                add(SettingsItem(SettingId.ANIMATIONS_ON_CHARGE.id, settingsText(R.string.settings_animation_while_plugged_in), context = automaticContext))
                AnimationType.entries.forEach { type ->
                    val label = settingsText(
                        when (type) {
                            AnimationType.SEARCH_RESULTS -> R.string.settings_animation_search_results
                            AnimationType.TEXT -> R.string.settings_animation_text
                            AnimationType.PANELS -> R.string.settings_animation_panels
                            AnimationType.PAGE_TRANSITIONS -> R.string.settings_animation_page_transitions
                            AnimationType.BACK_PREVIEW -> R.string.settings_animation_back_preview
                            AnimationType.APPEARANCE -> R.string.settings_animation_appearance
                        },
                    )
                    add(SettingsItem(SettingsSlot.ManualAnimation.option(type), label, context = manualContext))
                    add(SettingsItem(SettingsSlot.AutomaticAnimation.option(type), label, context = automaticContext))
                }
            },
            SettingsSection.SEARCH to buildList {
                add(SettingsItem(SettingId.APP_ROWS.id, settingsText(R.string.settings_app_rows)))
                add(SettingsItem(SettingId.WEB_ROWS.id, settingsText(R.string.settings_web_rows)))
                add(SettingsItem(SettingId.EXPANDED_RESULTS.id, settingsText(R.string.expanded_results), destination = SettingsSection.EXPANDED_RESULTS))
                add(SettingsItem(SettingId.SHOW_SETTINGS_ON_HOME.id, settingsText(R.string.show_settings_on_home)))
                add(SettingsItem(SettingId.ONE_COLUMN.id, settingsText(R.string.all_one_column)))
                add(SettingsItem(SettingId.TWO_COLUMNS.id, settingsText(R.string.all_two_columns)))
                ResultColumns.settingBySource.forEach { (source, setting) ->
                    val title = when (source) {
                        SearchSource.CONTACTS -> R.string.contact_columns
                        SearchSource.FILES -> R.string.file_columns
                        SearchSource.SMS -> R.string.sms_columns
                        SearchSource.SETTINGS -> R.string.setting_columns
                        SearchSource.ACTIONS -> R.string.command_columns
                        else -> return@forEach
                    }
                    add(SettingsItem(setting.id, settingsText(title)))
                }
                add(SettingsItem(SettingId.LANGUAGES.id, settingsText(R.string.search_languages), destination = SettingsSection.LANGUAGES))
                add(SettingsItem(SettingId.FUZZY.id, settingsText(R.string.typo_tolerance), destination = SettingsSection.FUZZY))
                add(SettingsItem(SettingId.SEARCH_HISTORY.id, settingsText(R.string.search_history)))
                add(SettingsItem(SettingId.USAGE_RANKING.id, settingsText(R.string.usage_ranking)))
                add(SettingsItem(SettingsSlot.ClearActivity.name, settingsText(R.string.clear_activity)))
            },
            SettingsSection.EXPANDED_RESULTS to buildList {
                val choiceContext = settingsText(title(SettingsSection.EXPANDED_RESULTS))
                ResultExpansion.options.forEach { limit -> add(SettingsItem("expanded:$limit", SettingsText { limit.toString() }, context = choiceContext)) }
            },
            SettingsSection.CALENDAR_PAST to buildList {
                val choiceContext = settingsText(title(SettingsSection.CALENDAR_PAST))
                CalendarDisplay.pastMinutePresets.forEach { add(SettingsItem("calendarPastMinutes:$it", calendarPastText(it), context = choiceContext)) }
            },
            SettingsSection.CALENDAR_PREVIEW to buildList {
                val choiceContext = settingsText(title(SettingsSection.CALENDAR_PREVIEW))
                CalendarDisplay.upcomingCountRange.forEach { count -> add(SettingsItem("calendarPreviewCount:$count", SettingsText { count.toString() }, context = choiceContext)) }
            },
            SettingsSection.CALENDAR_HORIZON to buildList {
                val choiceContext = settingsText(title(SettingsSection.CALENDAR_HORIZON))
                CalendarDisplay.horizonOptions.forEach { add(SettingsItem("calendarHorizonDays:$it", quantityText(R.plurals.calendar_days, it), context = choiceContext)) }
            },
            SettingsSection.CALENDAR_COLORS to buildList {
                val choiceContext = settingsText(title(SettingsSection.CALENDAR_COLORS))
                CalendarColorSource.entries.forEach { source -> add(SettingsItem("calendarColor:${source.name}", settingsText(source.title), context = choiceContext)) }
            },
            SettingsSection.ACCESS to buildList {
                add(SettingsItem(SettingsSlot.AppPermissions.name, settingsText(R.string.android_app_permissions)))
                add(SettingsItem(SettingId.CONTACT_ACTIONS.id, settingsText(R.string.contact_actions)))
                add(SettingsItem(SettingId.CONTACT_MESSENGERS.id, settingsText(R.string.contact_messengers), destination = SettingsSection.MESSENGERS))
            },
            SettingsSection.FILES to buildList {
                add(SettingsItem(SettingsSlot.FileSources.name, settingsText(R.string.file_sources), destination = SettingsSection.FILE_SOURCES))
                add(SettingsItem(SettingId.FILE_FOLDERS.id, settingsText(R.string.file_folders), destination = SettingsSection.FILE_FOLDERS))
                add(SettingsItem(SettingId.FILE_CONTENTS.id, settingsText(R.string.search_document_contents)))
            },
            SettingsSection.FILE_SOURCES to buildList {
                val choiceContext = settingsText(title(SettingsSection.FILE_SOURCES))
                add(SettingsItem(FileAccessMode.FOLDERS.name, settingsText(R.string.file_access_folders), context = choiceContext))
                add(SettingsItem(FileAccessMode.SHARED_STORAGE.name, settingsText(R.string.file_access_shared), context = choiceContext, requiresSharedStorage = true))
            },
            SettingsSection.FILE_FOLDERS to buildList {
                add(SettingsItem("AddFolder:primary", settingsText(R.string.add_a_folder)))
            },
            SettingsSection.MESSENGERS to buildList {
                ContactMessenger.entries.forEach { messenger -> add(SettingsItem("messenger:${messenger.name}", settingsText(messenger.title))) }
            },
            SettingsSection.LANGUAGES to buildList {
                SearchLanguage.entries.forEach { language -> add(SettingsItem(SettingsSlot.Language.option(language), settingsText(language.title))) }
            },
            SettingsSection.FUZZY to buildList {
                val choiceContext = settingsText(title(SettingsSection.FUZZY))
                FuzzyMode.entries.forEach { mode -> add(SettingsItem(SettingsSlot.FuzzyMode.option(mode), settingsText(mode.title), context = choiceContext)) }
            },
            SettingsSection.CALENDAR_COUNTDOWN to buildList {
                val choiceContext = settingsText(title(SettingsSection.CALENDAR_COUNTDOWN))
                CalendarDisplay.countdownHourOptions.forEach { add(SettingsItem("calendarCountdownHours:$it", quantityText(R.plurals.calendar_hours, it), context = choiceContext)) }
            },
            SettingsSection.CALENDAR_SOON to buildList {
                val choiceContext = settingsText(title(SettingsSection.CALENDAR_SOON))
                CalendarDisplay.soonOptions.forEach { add(SettingsItem("calendarSoonMinutes:$it", calendarSoonText(it), context = choiceContext)) }
            },
        ).also { check(it.keys == SettingsSection.entries.toSet()) }
    }

    private val declaredSearchItems by lazy {
        (listOf(home) + pages.flatMap { (page, items) -> items.map { SearchItem(page, it) } })
            .also { items ->
                check(items.map { it.item.id }.toSet().size == items.size) { "Duplicate settings item ID" }
            }
    }
    private val byId by lazy { declaredSearchItems.associateBy { it.item.id } }
    private val parents by lazy {
        buildMap {
            pages.forEach { (parent, items) ->
                items.forEach { item ->
                    item.destination?.let { destination ->
                        check(put(destination, parent) == null) { "Multiple parents for $destination" }
                    }
                }
            }
        }
    }

    fun item(id: String): SettingsItem = byId.getValue(id).item

    fun searchItems(supportsSharedStorage: Boolean): List<SearchItem> = declaredSearchItems.filter {
        it.item.isAvailable(supportsSharedStorage)
    }

    fun pageFor(
        targetId: String?,
        supportsSharedStorage: Boolean,
    ): SettingsSection? = targetId?.let(byId::get)?.takeIf { it.item.isAvailable(supportsSharedStorage) }?.page

    fun pathTo(section: SettingsSection): List<SettingsSection> {
        val path = mutableListOf(section)
        while (path.last() != SettingsSection.MAIN) {
            val parent = parents[path.last()] ?: error("No parent for ${path.last()}")
            check(parent !in path) { "Settings cycle at $parent" }
            path += parent
        }
        return path.asReversed()
    }

    fun quantityText(
        resource: Int,
        value: Int,
    ) = SettingsText { it.resources.getQuantityString(resource, value, value) }

    fun calendarPastText(minutes: Int): SettingsText = if (minutes > 0 && minutes % 60 == 0) {
        quantityText(R.plurals.calendar_hours, minutes / 60)
    } else {
        calendarSoonText(minutes)
    }

    fun calendarSoonText(minutes: Int) = SettingsText { context ->
        if (minutes == 0) {
            context.getString(R.string.calendar_display_off)
        } else {
            context.resources.getQuantityString(R.plurals.calendar_minutes, minutes, minutes)
        }
    }

    fun serviceItem(
        service: SearchService,
        titleFor: (String) -> String = service::titleFor,
    ) = SettingsItem(
        id = "preset:${service.id}",
        title = SettingsText { context ->
            val title = titleFor(
                context.resources.configuration.locales[0]
                    .language,
            )
            if (title.isBlank() && service.destination is SearchServiceDestination.App) context.getString(R.string.copy_and_open_app) else title
        },
    )
}
