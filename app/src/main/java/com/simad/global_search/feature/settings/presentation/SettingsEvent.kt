package com.simad.global_search.feature.settings.presentation

import com.simad.global_search.core.math.currency.CurrencyPair
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.math.currency.RateSource
import com.simad.global_search.core.search.FuzzyMode
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.Appearance
import com.simad.global_search.core.settings.CalendarColorSource
import com.simad.global_search.core.settings.ContactMessenger
import com.simad.global_search.core.settings.SearchLanguage
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.data.preferences.SettingsImport
import java.util.UUID

sealed interface SettingsEvent {
    data object Opened : SettingsEvent

    data class PreviewIconSize(val value: Float) : SettingsEvent

    data class PreviewIconCornerRadius(val value: Float) : SettingsEvent

    data object CommitIconSize : SettingsEvent

    data object CommitIconCornerRadius : SettingsEvent

    data class PreviewAnimationBatteryThreshold(val value: Float) : SettingsEvent

    data object CommitAnimationBatteryThreshold : SettingsEvent

    data class SkipImportedAccess(val item: ImportedAccessItem) : SettingsEvent

    data object FinishImportedAccess : SettingsEvent

    data object DismissSettingsImport : SettingsEvent

    data class ImportSettings(val review: SettingsImport.Ready) : SettingsEvent

    data object SettingsImportResultShown : SettingsEvent

    sealed interface PreferenceChange : SettingsEvent

    data class LeftHanded(val enabled: Boolean) : PreferenceChange

    data class CurrencySource(val source: RateSource) : PreferenceChange

    data class QuickCurrencyPair(val pair: CurrencyPair) : PreferenceChange

    data class DateCalculations(val enabled: Boolean) : PreferenceChange

    data class QuickCurrencyEnabled(val enabled: Boolean) : PreferenceChange

    data class SuggestedCurrency(
        val currency: QuickCurrency,
        val enabled: Boolean,
    ) : PreferenceChange

    data class Fuzzy(val mode: FuzzyMode) : PreferenceChange

    data class CalendarFlag(
        val flag: CalendarDisplayFlag,
        val enabled: Boolean,
    ) : PreferenceChange

    data class CalendarColors(val source: CalendarColorSource) : PreferenceChange

    data class CalendarPastMinutes(val minutes: Int) : PreferenceChange

    data class CalendarCountdownHours(val hours: Int) : PreferenceChange

    data class CalendarSoonMinutes(val minutes: Int) : PreferenceChange

    data class CalendarWidget(val enabled: Boolean) : PreferenceChange

    data class History(val enabled: Boolean) : PreferenceChange

    data class UsageRanking(val enabled: Boolean) : PreferenceChange

    data object ClearActivity : SettingsEvent

    data class PrioritizeCalculations(val enabled: Boolean) : PreferenceChange

    data class SourceOrder(val sources: List<SearchSource>) : PreferenceChange

    data class MoveSource(
        val source: SearchSource,
        val delta: Int,
    ) : PreferenceChange

    data class SourceEnabled(
        val source: SearchSource,
        val enabled: Boolean,
    ) : PreferenceChange

    data class ExpandedResultLimit(val limit: Int) : PreferenceChange

    data class AppRows(val count: Int) : PreferenceChange

    data class WebRows(val count: Int) : PreferenceChange

    data class AllColumns(val count: Int) : PreferenceChange

    data class Columns(
        val source: SearchSource,
        val count: Int,
    ) : PreferenceChange

    data class ShowSettingsOnHome(val enabled: Boolean) : PreferenceChange

    data class Language(
        val language: SearchLanguage,
        val enabled: Boolean,
    ) : PreferenceChange

    data class IconSize(val size: Int) : PreferenceChange

    data class IconCornerRadius(val radius: Float) : PreferenceChange

    data object ResetIcons : PreferenceChange

    data class Palette(val palette: ThemePalette) : PreferenceChange

    data class Theme(val appearance: Appearance) : PreferenceChange

    data class AnimationsEnabled(val enabled: Boolean) : PreferenceChange

    data class ManualAnimation(
        val type: AnimationType,
        val enabled: Boolean,
    ) : PreferenceChange

    data class AutomaticAnimation(
        val type: AnimationType,
        val enabled: Boolean,
    ) : PreferenceChange

    data class LowBatteryAnimations(val enabled: Boolean) : PreferenceChange

    data class PowerSaverAnimations(val enabled: Boolean) : PreferenceChange

    data class AnimationsWhilePluggedIn(val enabled: Boolean) : PreferenceChange

    data class AnimationBatteryThreshold(val percent: Int) : PreferenceChange

    data class AddServicePreset(val id: String) : PreferenceChange

    data class AddAppService(
        val target: SearchServiceDestination.App,
        val id: String = UUID.randomUUID().toString(),
    ) : PreferenceChange

    data class ServiceOrder(val ids: List<String>) : PreferenceChange

    data class MoveService(
        val id: String,
        val direction: Int,
    ) : PreferenceChange

    data class RestoreService(val id: String) : PreferenceChange

    data class ForgetService(val id: String) : PreferenceChange

    data class SaveService(val service: SearchService) : PreferenceChange

    data class RemoveService(val id: String) : PreferenceChange

    data class Aliases(
        val packageName: String,
        val names: List<String>,
    ) : PreferenceChange

    data class UpcomingCount(val count: Int) : PreferenceChange

    data class CalendarHorizon(val days: Int) : PreferenceChange

    data class AllCalendars(val enabled: Boolean) : PreferenceChange

    data class CalendarEnabled(
        val id: Long,
        val enabled: Boolean,
    ) : PreferenceChange

    data class ContactMessengerEnabled(
        val messenger: ContactMessenger,
        val enabled: Boolean,
    ) : PreferenceChange

    data class ContactActions(val enabled: Boolean) : PreferenceChange

    data class FileContents(val enabled: Boolean) : PreferenceChange

    data class FolderRemoved(val uri: String) : SettingsEvent
}

enum class CalendarDisplayFlag { AllToday, Countdown, Ongoing, Name }
