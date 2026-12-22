package com.simad.global_search.feature.settings.navigation

import androidx.navigation3.runtime.NavKey
import com.simad.global_search.core.settings.SettingsSection
import kotlinx.serialization.Serializable

@Serializable
internal sealed interface SettingsDestination : NavKey {
    @Serializable
    data class Page(val section: SettingsSection) : SettingsDestination

    @Serializable
    data object ImportReview : SettingsDestination

    @Serializable
    data object ImportAccess : SettingsDestination

    @Serializable
    data class EditAliases(
        val componentId: String,
        val label: String,
    ) : SettingsDestination

    @Serializable
    data object NewWebsiteService : ServiceEditorDestination

    @Serializable
    data class EditService(val id: String) : ServiceEditorDestination

    @Serializable
    data class ServiceDetails(val id: String) : SettingsDestination

    @Serializable
    data class PickServiceApp(val editor: EditService? = null) : SettingsDestination
}

@Serializable
internal sealed interface ServiceEditorDestination : SettingsDestination
