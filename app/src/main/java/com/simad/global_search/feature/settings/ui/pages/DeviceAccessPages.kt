package com.simad.global_search.feature.settings.ui.pages

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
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
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.requestAccess
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.platform.access.AccessPurpose
import com.simad.global_search.platform.access.SearchAccessRequest
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions

internal fun accessPage(): SettingsPage = listPage(SettingsSection.ACCESS) {
    settingsGroup {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.AppPermissions.name),
            subtitle = { stringResource(R.string.manage_or_revoke_calendar_and_contacts_access) },
            action = {
                SettingsElementAction.Chevron {
                    requestAccess(SearchSource.CONTACTS, AccessPurpose.ManagePermission)
                }
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.CONTACT_ACTIONS.id),
            action = {
                SettingsElementAction.Switch(preferences.contactActions) { enabled ->
                    onEvent(SettingsEvent.ContactActions(enabled))
                }
            },
        )
        this += SettingsRow(SettingsCatalog.item(SettingId.CONTACT_MESSENGERS.id))
    }
}

internal fun filesPage(): SettingsPage = listPage(SettingsSection.FILES) {
    settingsGroup {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.FileSources.name),
            subtitle = { stringResource(if (state.usesSharedStorage) R.string.file_access_shared else R.string.file_access_folders) },
        )
        this += SettingsRow(SettingsCatalog.item(SettingId.FILE_FOLDERS.id))
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.FILE_CONTENTS.id),
            help = R.string.search_file_contents_help,
            action = {
                SettingsElementAction.Switch(state.fileContentsChecked) { enabled ->
                    onEvent(SettingsEvent.FileContents(enabled))
                }
            },
        )
    }
}

internal fun fileSourcesPage(): SettingsPage = listPage(SettingsSection.FILE_SOURCES, help = R.string.files_access_limits) {
    settingsGroup(singleChoice = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(FileAccessMode.FOLDERS.name),
            action = { SettingsElementAction.Radio(selected = !state.usesSharedStorage, onClick = { requestAccess(SearchSource.FILES, AccessPurpose.SelectedFolders) }) },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(FileAccessMode.SHARED_STORAGE.name),
            action = { SettingsElementAction.Radio(selected = state.usesSharedStorage, onClick = { requestAccess(SearchSource.FILES, AccessPurpose.SharedStorage) }) },
        )
    }
}

internal fun fileFoldersPage(): SettingsPage = listPage(SettingsSection.FILE_FOLDERS) {
    settingsBlock(key = SettingsSlot.FileFolderHeading.name) {
        AnimatedText(
            text = stringResource(R.string.folder_list_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(AppDimensions.CardInset),
        )
    }
    dynamicBlock { bindings ->
        val folders = bindings.state.selectedFolders
        if (folders.isEmpty()) {
            settingsBlock(key = SettingsSlot.FileFoldersEmpty.name) {
                AnimatedText(
                    text = stringResource(R.string.folder_list_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(AppDimensions.CardInset),
                )
            }
        } else {
            folders.forEachIndexed { index, folder ->
                settingsBlock(key = folder.uri) {
                    val label = folder.label(LocalContext.current)
                    SettingsElement(
                        title = label,
                        shape = SettingsElementShape.inGroup(index, folders.size),
                        subtitle = stringResource(if (folder.readable) R.string.folder_access_granted else R.string.folder_access_lost),
                        action = if (folder.readable) {
                            null
                        } else {
                            SettingsElementAction.Chevron {
                                onSystemAction(SettingsSystemAction.Access(SearchAccessRequest(SearchSource.FILES, AccessPurpose.AddFolder, folder.uri)))
                            }
                        },
                        help = {
                            IconButton(onClick = { onFolderRemoveClick(folder.uri) }) {
                                Icon(
                                    painter = painterResource(R.drawable.symbol_playlist_remove),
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
            settingsBlock(key = SettingsSlot.FolderError.name) {
                AnimatedText(
                    text = stringResource(R.string.files_index_unavailable),
                    modifier = Modifier.padding(AppDimensions.CardInset),
                    color = MaterialTheme.colorScheme.error,
                )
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
                    SettingsElementAction.Switch(messenger in preferences.contactMessengers) {
                        onEvent(SettingsEvent.ContactMessengerEnabled(messenger, it))
                    }
                },
            )
        }
    }
}
