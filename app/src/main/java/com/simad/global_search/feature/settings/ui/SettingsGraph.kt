package com.simad.global_search.feature.settings.ui

import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.ui.pages.SettingsPage
import com.simad.global_search.feature.settings.ui.pages.accessPage
import com.simad.global_search.feature.settings.ui.pages.aliasesPage
import com.simad.global_search.feature.settings.ui.pages.appearancePage
import com.simad.global_search.feature.settings.ui.pages.appsPage
import com.simad.global_search.feature.settings.ui.pages.calendarColorsPage
import com.simad.global_search.feature.settings.ui.pages.calendarCountdownPage
import com.simad.global_search.feature.settings.ui.pages.calendarHorizonPage
import com.simad.global_search.feature.settings.ui.pages.calendarPage
import com.simad.global_search.feature.settings.ui.pages.calendarPastPage
import com.simad.global_search.feature.settings.ui.pages.calendarPreviewPage
import com.simad.global_search.feature.settings.ui.pages.calendarSoonPage
import com.simad.global_search.feature.settings.ui.pages.commandsPage
import com.simad.global_search.feature.settings.ui.pages.expandedResultsPage
import com.simad.global_search.feature.settings.ui.pages.fileFoldersPage
import com.simad.global_search.feature.settings.ui.pages.filesPage
import com.simad.global_search.feature.settings.ui.pages.fuzzyPage
import com.simad.global_search.feature.settings.ui.pages.languagesPage
import com.simad.global_search.feature.settings.ui.pages.mainPage
import com.simad.global_search.feature.settings.ui.pages.mathPage
import com.simad.global_search.feature.settings.ui.pages.messengersPage
import com.simad.global_search.feature.settings.ui.pages.previousServicesPage
import com.simad.global_search.feature.settings.ui.pages.searchPage
import com.simad.global_search.feature.settings.ui.pages.serviceCatalogPage
import com.simad.global_search.feature.settings.ui.pages.servicesPage
import com.simad.global_search.feature.settings.ui.pages.settingsResultsPage
import com.simad.global_search.feature.settings.ui.pages.smsPage
import com.simad.global_search.feature.settings.ui.pages.sourceOrderPage
import com.simad.global_search.feature.settings.ui.pages.sourcesPage
import com.simad.global_search.feature.settings.ui.pages.suggestedCurrenciesPage
import com.simad.global_search.feature.settings.ui.pages.transferPage

internal object SettingsGraph {
    private val pages = SettingsSection.entries.associateWith { section -> lazy { createPage(section) } }

    fun definition(section: SettingsSection): SettingsPage = pages.getValue(section).value

    private fun createPage(section: SettingsSection): SettingsPage = when (section) {
        SettingsSection.MAIN -> mainPage()
        SettingsSection.ALIASES -> aliasesPage()
        SettingsSection.SOURCES -> sourcesPage()
        SettingsSection.SOURCE_ORDER -> sourceOrderPage()
        SettingsSection.APPS -> appsPage()
        SettingsSection.SMS -> smsPage()
        SettingsSection.COMMANDS -> commandsPage()
        SettingsSection.SETTINGS_RESULTS -> settingsResultsPage()
        SettingsSection.TRANSFER -> transferPage()
        SettingsSection.SEARCH -> searchPage()
        SettingsSection.EXPANDED_RESULTS -> expandedResultsPage()
        SettingsSection.LANGUAGES -> languagesPage()
        SettingsSection.FUZZY -> fuzzyPage()
        SettingsSection.APPEARANCE -> appearancePage()
        SettingsSection.SERVICES -> servicesPage()
        SettingsSection.SERVICE_CATALOG -> serviceCatalogPage()
        SettingsSection.PREVIOUS_SERVICES -> previousServicesPage()
        SettingsSection.MATH -> mathPage()
        SettingsSection.SUGGESTED_CURRENCIES -> suggestedCurrenciesPage()
        SettingsSection.CALENDAR -> calendarPage()
        SettingsSection.CALENDAR_PAST -> calendarPastPage()
        SettingsSection.CALENDAR_PREVIEW -> calendarPreviewPage()
        SettingsSection.CALENDAR_HORIZON -> calendarHorizonPage()
        SettingsSection.CALENDAR_COLORS -> calendarColorsPage()
        SettingsSection.CALENDAR_COUNTDOWN -> calendarCountdownPage()
        SettingsSection.CALENDAR_SOON -> calendarSoonPage()
        SettingsSection.ACCESS -> accessPage()
        SettingsSection.FILES -> filesPage()
        SettingsSection.FILE_FOLDERS -> fileFoldersPage()
        SettingsSection.MESSENGERS -> messengersPage()
    }
}
