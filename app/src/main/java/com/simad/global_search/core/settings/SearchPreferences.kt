package com.simad.global_search.core.settings

import com.simad.global_search.core.math.currency.CurrencyPair
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.math.currency.RateSource
import com.simad.global_search.core.search.FuzzyMode
import com.simad.global_search.core.search.SearchSource
import kotlinx.serialization.Serializable

@Serializable
data class SearchPreferences(
    val enabled: Set<SearchSource> = SearchSource.entries.toSet(),
    val order: List<SearchSource> = SearchSource.entries.toList(),
    val prioritizeCalculations: Boolean = true,
    val languages: Set<SearchLanguage> = SearchLanguage.defaults,
    val fuzzy: FuzzyMode = FuzzyMode.NORMAL,
    val transliteration: Boolean = true,
    val historyEnabled: Boolean = true,
    val usageRanking: Boolean = true,
    val searchServices: List<SearchService> = emptyList(),
    val previousSearchServices: List<SearchService> = emptyList(),
    val webRows: Int = 2,
    val appearance: Appearance = Appearance.SYSTEM,
    val palette: ThemePalette = ThemePalette.SYSTEM,
    val expandedResultLimit: Int = ResultExpansion.DEFAULT,
    val appRows: Int = AppGrid.DEFAULT_ROWS,
    val resultColumns: ResultColumns = ResultColumns(),
    val columnSuggestionDismissed: Boolean = false,
    val hideSettingsButton: Boolean = false,
    val leftHanded: Boolean = false,
    val iconSize: Int = IconCorners.DEFAULT_SIZE,
    val iconCornerRadius: Float = IconCorners.DEFAULT_RADIUS,
    val calendarIds: Set<Long>? = null,
    val calendarDays: Int = 30,
    val upcomingCount: Int = 3,
    val calendarDisplay: CalendarDisplay = CalendarDisplay(),
    val calendarWidgetEnabled: Boolean = true,
    val fileContents: Boolean = true,
    val fileAccessMode: FileAccessMode = FileAccessMode.FOLDERS,
    val aliases: Map<String, List<String>> = emptyMap(),
    val folders: List<String> = emptyList(),
    val rateSource: RateSource = RateSource.CBR,
    val quickCurrencyPair: CurrencyPair = CurrencyPair(),
    val quickCurrencyEnabled: Boolean = true,
    val suggestedCurrencies: Set<QuickCurrency> = QuickCurrency.entries.toSet(),
    val dateCalculations: Boolean = true,
    val contactActions: Boolean = true,
    val contactMessengers: Set<ContactMessenger> = ContactMessenger.entries.toSet(),
    val animation: AnimationPreferences = AnimationPreferences(),
) {
    internal fun canSuggestSingleColumn(source: SearchSource): Boolean = source in ResultColumns.editableSources && resultColumns.forSource(source) == 2 && !columnSuggestionDismissed

    val showSettingsOnHome: Boolean get() = !hideSettingsButton
}
