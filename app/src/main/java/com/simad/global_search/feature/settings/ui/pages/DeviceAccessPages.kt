package com.simad.global_search.feature.settings.ui.pages

import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.ContactMessenger
import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.catalog.SettingsSlot
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.presentation.SettingsSystemAction
import com.simad.global_search.feature.settings.presentation.selectedFolders
import com.simad.global_search.feature.settings.ui.components.SettingsElement
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsElementShape
import com.simad.global_search.feature.settings.ui.components.SettingsMessage
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.requestAccess
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.feature.settings.ui.components.settingsHeading
import com.simad.global_search.platform.access.AccessPurpose
import com.simad.global_search.platform.access.SearchAccessRequest
import com.simad.global_search.ui.components.AdviceCard
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.theme.AppDimensions

internal fun accessPage(): SettingsPage = listPage(SettingsSection.ACCESS) {
    settingsGroup { this += sourceSwitchRow(SearchSource.CONTACTS) }
    settingsGroup(separated = true) {
        this += sourceAccessRow(SearchSource.CONTACTS, "contactsAccess")
    }
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.CONTACT_ACTIONS.id),
            action = {
                SettingsElementAction.Switch(state.preferences.contactActions) { enabled ->
                    onEvent(SettingsEvent.ContactActions(enabled))
                }
            },
        )
        this += SettingsRow(SettingsCatalog.item(SettingId.CONTACT_MESSENGERS.id))
    }
    sourceColumns(SearchSource.CONTACTS)
    relatedSettings()
}

internal fun smsPage(): SettingsPage = listPage(SettingsSection.SMS) {
    settingsGroup { this += sourceSwitchRow(SearchSource.SMS) }
    settingsGroup(separated = true) {
        this += sourceAccessRow(SearchSource.SMS, "smsAccess")
    }
    sourceColumns(SearchSource.SMS)
    relatedSettings(contacts = true)
}

internal fun filesPage(): SettingsPage = listPage(SettingsSection.FILES) {
    settingsGroup { this += sourceSwitchRow(SearchSource.FILES) }
    settingsGroup(separated = true, singleChoice = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.FileSources.name),
            help = R.string.files_access_limits,
            action = { null },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(FileAccessMode.FOLDERS.name),
            action = { SettingsElementAction.Radio(selected = !state.usesSharedStorage, onClick = { requestAccess(SearchSource.FILES, AccessPurpose.SelectedFolders) }) },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(FileAccessMode.SHARED_STORAGE.name),
            action = { SettingsElementAction.Radio(selected = state.usesSharedStorage, onClick = { requestAccess(SearchSource.FILES, AccessPurpose.SharedStorage) }) },
        )
    }
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.FILE_FOLDERS.id),
            subtitle = {
                if (!state.usesSharedStorage && state.selectedFolders.isEmpty()) {
                    stringResource(R.string.settings_add_folder_hint)
                } else {
                    null
                }
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.FILE_CONTENTS.id),
            help = R.string.search_file_contents_help,
            action = {
                SettingsElementAction.Switch(state.preferences.fileContents) { enabled ->
                    onEvent(SettingsEvent.FileContents(enabled))
                }
            },
        )
    }
    sourceColumns(SearchSource.FILES)
    relatedSettings()
}

internal fun fileFoldersPage(): SettingsPage = listPage(SettingsSection.FILE_FOLDERS) {
    dynamicBlock { bindings ->
        if (bindings.state.usesSharedStorage) {
            settingsBlock(key = "sharedStorageNotice") {
                SettingsMessage(R.string.settings_folders_shared_description)
            }
        }
        settingsHeading(R.string.folder_list_title, separated = bindings.state.usesSharedStorage)
        val folders = bindings.state.selectedFolders
        if (folders.isEmpty()) {
            settingsBlock(key = SettingsSlot.FileFoldersEmpty.name) {
                SettingsMessage(R.string.folder_list_empty)
            }
        } else {
            folders.forEachIndexed { index, folder ->
                settingsBlock(key = folder.uri) {
                    val label = folder.label(LocalContext.current)
                    SettingsElement(
                        title = label,
                        shape = SettingsElementShape.inGroup(index, folders.size),
                        subtitle = if (folder.readable) null else stringResource(R.string.folder_access_lost),
                        action = if (folder.readable) {
                            null
                        } else {
                            SettingsElementAction.Chevron {
                                onSystemAction(SettingsSystemAction.Access(SearchAccessRequest(SearchSource.FILES, AccessPurpose.AddFolder, folder.uri)))
                            }
                        },
                        trailing = {
                            IconButton(
                                onClick = { onFolderRemoveClick(folder.uri) },
                                modifier = Modifier.width(AppDimensions.SettingsAccessoryWidth),
                            ) {
                                AppSymbol(
                                    painter = painterResource(R.drawable.symbol_close),
                                    contentDescription = stringResource(R.string.folder_remove_label, label),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
    actions(
        key = SettingsSlot.AddFolder.name,
        onPrimary = { requestAccess(SearchSource.FILES, AccessPurpose.AddFolder) },
        separated = true,
    )
    dynamicBlock { bindings ->
        if (bindings.state.device.status.filesError != null) {
            settingsBlock(key = SettingsSlot.FolderError.name, separated = true) {
                AdviceCard(text = stringResource(R.string.files_index_unavailable), textColor = MaterialTheme.colorScheme.error)
            }
        }
    }
}

internal fun messengersPage(): SettingsPage = listPage(SettingsSection.MESSENGERS) {
    settingsGroup {
        ContactMessenger.entries.forEach { messenger ->
            this += SettingsRow(
                item = SettingsCatalog.item("messenger:${messenger.name}"),
                action = {
                    SettingsElementAction.Switch(messenger in state.preferences.contactMessengers) {
                        onEvent(SettingsEvent.ContactMessengerEnabled(messenger, it))
                    }
                },
            )
        }
    }
}
