package com.simad.global_search.feature.settings.catalog

import android.content.Context
import androidx.annotation.StringRes
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection

internal enum class SettingsSlot {
    SettingsFileActions,
    FolderError,
    SourceOrder,
    SourcesHelp,
    CommandsHelp,
    IconPreview,
    ThemeColors,
    ThemeMode,
    ManualAnimation,
    AutomaticAnimation,
    QuickCurrencyFrom,
    QuickCurrencyTo,
    AddFolder,
    FileSources,
    FileFolderHeading,
    FileFoldersEmpty,
    AppPermissions,
    CalendarAccess,
    CalendarLookAhead,
    FiatRate,
    FuzzyMode,
    Language,
    QuickCurrency,
    SuggestedCurrency,
    ResetIcons,
    ClearActivity,
    UpcomingEvents,
    ;

    fun option(value: Enum<*>): String = "$name:${value.name}"
}

internal fun interface SettingsText {
    fun resolve(context: Context): String
}

internal fun settingsText(
    @StringRes resource: Int,
): SettingsText = SettingsText { it.getString(resource) }

private val settingAliases = SettingId.entries.associate { it.id to it.aliases.toList() }

internal data class SettingsItem(
    val id: String,
    val title: SettingsText,
    val destination: SettingsSection? = null,
    val context: SettingsText? = null,
    val aliases: List<String> = settingAliases[id].orEmpty(),
    val requiresSharedStorage: Boolean = false,
) {
    fun isAvailable(supportsSharedStorage: Boolean): Boolean = !requiresSharedStorage || supportsSharedStorage
}
