package com.simad.global_search.feature.settings.ui.pages

import androidx.annotation.StringRes
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import com.simad.global_search.feature.settings.ui.components.SettingsBindings
import com.simad.global_search.feature.settings.ui.components.SettingsListScope

internal sealed interface SettingsPage {
    @get:StringRes val title: Int

    class ListPage(
        override val title: Int,
        @get:StringRes val help: Int?,
        private val declaration: SettingsListScope,
    ) : SettingsPage {
        fun bind(bindings: SettingsBindings): List<SettingsListScope.Item> = declaration.bind(bindings)
    }

    class AppPicker(
        override val title: Int,
        val destinationFor: (AppEntry) -> SettingsDestination,
    ) : SettingsPage
}

internal fun listPage(
    section: SettingsSection,
    @StringRes help: Int? = null,
    content: SettingsListScope.() -> Unit,
): SettingsPage.ListPage {
    val title = SettingsCatalog.title(section)
    return SettingsPage.ListPage(title, help, SettingsListScope().apply(content))
}
