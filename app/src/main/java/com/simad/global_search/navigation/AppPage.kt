package com.simad.global_search.navigation

import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.navigation.SettingsDestination
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

@Serializable
@SerialName("com.simad.global_search.app.AppPage")
internal enum class AppPage : NavKey {
    SEARCH,
    SETTINGS,
}

@Serializable
@SerialName("com.simad.global_search.app.navigation.SettingsEntry")
internal data class SettingsEntry(
    val destination: SettingsDestination = SettingsDestination.Page(SettingsSection.MAIN),
    val targetSettingId: String? = null,
) : NavKey

internal val AppNavigationSavedState = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(AppPage::class, AppPage.serializer())
            subclass(SettingsEntry::class, SettingsEntry.serializer())
            defaultDeserializer { previousName ->
                when (previousName) {
                    "com.simad.global_search.app.navigation.AppPage",
                    "com.simad.global_search.navigation.AppPage",
                    -> AppPage.serializer()

                    else -> null
                }
            }
        }
    }
}
