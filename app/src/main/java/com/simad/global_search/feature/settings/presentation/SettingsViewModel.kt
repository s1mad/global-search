package com.simad.global_search.feature.settings.presentation

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.IconCorners
import com.simad.global_search.data.device.DeviceDataRepository
import com.simad.global_search.data.files.IndexedFolders
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.data.preferences.SettingsImport
import com.simad.global_search.data.preferences.SettingsTransfer
import com.simad.global_search.data.web.WebsiteArtwork
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val preferences: PreferencesRepository,
        private val device: DeviceDataRepository,
        private val folders: IndexedFolders,
        private val transfer: SettingsTransfer,
        websiteArtwork: WebsiteArtwork,
    ) : ViewModel() {
        private val editor = MutableStateFlow(SettingsEditorState())
        private var applyingImport = false
        private val websiteIcons = websiteArtwork.observe()
        val uiState = combine(
            preferences.state,
            device.state,
            editor,
            websiteIcons,
        ) { preferences, device, editor, icons ->
            SettingsUiState(
                preferences = preferences,
                device = device,
                editor = editor,
                websiteIcons = icons,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            SettingsUiState(
                preferences = preferences.state.value,
                device = device.state.value,
                websiteIcons = websiteIcons.value,
            ),
        )

        internal suspend fun exportSettings(uri: Uri): Boolean {
            val snapshot = preferences.state.value
            return transfer.write(uri, snapshot)
        }

        internal suspend fun reviewSettingsImport(uri: Uri) {
            reviewSettingsImport(transfer.read(uri))
        }

        internal suspend fun reviewSettingsImport(imported: SettingsImport) {
            val review = if (imported is SettingsImport.Ready) {
                imported.copy(availableFolders = folders.previewFolders(imported.settings))
            } else {
                imported
            }
            editor.update { it.copy(pendingImport = review) }
        }

        internal fun requestImportedAccess(item: ImportedAccessItem) {
            updateImportedAccess(item, status = ImportedAccessStatus.NotGranted)
        }

        internal fun completeImportedFolder(
            requested: String,
            selected: String?,
        ) {
            val item = ImportedAccessItem.Folder(requested)
            val access = editor.value.importAccess ?: return
            if (item !in access.items) return
            viewModelScope.launch {
                val status = when {
                    selected == null -> ImportedAccessStatus.NotGranted
                    requested != selected -> ImportedAccessStatus.WrongFolder
                    folders.grantImportedFolder(requested) -> ImportedAccessStatus.Granted
                    else -> ImportedAccessStatus.NotGranted
                }
                updateImportedAccess(item, status)
                device.refreshAccess()
            }
        }

        private fun updateImportedAccess(
            item: ImportedAccessItem,
            status: ImportedAccessStatus,
        ) {
            editor.update { state ->
                val access = state.importAccess ?: return@update state
                if (item !in access.items) return@update state
                state.copy(importAccess = access.copy(statuses = access.statuses + (item to status)))
            }
        }

        fun onEvent(event: SettingsEvent) {
            when (event) {
                SettingsEvent.Opened -> {
                    editor.value = SettingsEditorState()
                }

                is SettingsEvent.PreviewIconSize -> {
                    if (event.value.isFinite()) {
                        editor.update {
                            it.copy(
                                iconSize = IconCorners.clampSize(event.value),
                            )
                        }
                    }
                }

                is SettingsEvent.PreviewIconCornerRadius -> {
                    if (event.value.isFinite()) {
                        editor.update {
                            it.copy(
                                iconCornerRadius = IconCorners.clampRadius(event.value),
                            )
                        }
                    }
                }

                SettingsEvent.CommitIconSize -> {
                    save(
                        SettingsEvent.IconSize(
                            (
                                editor.value.iconSize ?: preferences.state.value.iconSize
                                    .toFloat()
                            ).toInt(),
                        ),
                    )
                    editor.update { it.copy(iconSize = null) }
                }

                SettingsEvent.CommitIconCornerRadius -> {
                    save(
                        SettingsEvent.IconCornerRadius(
                            editor.value.iconCornerRadius
                                ?: preferences.state.value.iconCornerRadius,
                        ),
                    )
                    editor.update { it.copy(iconCornerRadius = null) }
                }

                is SettingsEvent.PreviewAnimationBatteryThreshold -> {
                    if (event.value.isFinite()) {
                        val threshold = AnimationPreferences.normalizeThreshold(event.value.roundToInt())
                        editor.update { it.copy(animationBatteryThreshold = threshold) }
                    }
                }

                SettingsEvent.CommitAnimationBatteryThreshold -> {
                    editor.value.animationBatteryThreshold?.let {
                        save(SettingsEvent.AnimationBatteryThreshold(it))
                    }
                    editor.update { it.copy(animationBatteryThreshold = null) }
                }

                is SettingsEvent.SkipImportedAccess -> {
                    updateImportedAccess(event.item, ImportedAccessStatus.NotGranted)
                }

                SettingsEvent.FinishImportedAccess -> {
                    editor.update { it.copy(importAccess = null) }
                }

                SettingsEvent.DismissSettingsImport -> {
                    editor.update { it.copy(pendingImport = null) }
                }

                is SettingsEvent.ImportSettings -> {
                    viewModelScope.launch {
                        val review = event.review
                        if (review != editor.value.pendingImport || applyingImport) return@launch
                        applyingImport = true
                        try {
                            applyImport(review)
                        } finally {
                            applyingImport = false
                        }
                    }
                }

                SettingsEvent.SettingsImportResultShown -> {
                    editor.update { it.copy(importComplete = false) }
                }

                SettingsEvent.ClearActivity -> {
                    preferences.clearActivity()
                }

                is SettingsEvent.FolderRemoved -> {
                    viewModelScope.launch { folders.remove(event.uri) }
                }

                is SettingsEvent.PreferenceChange -> {
                    save(event)
                    if (event == SettingsEvent.ResetIcons) {
                        editor.update {
                            it.copy(
                                iconSize = null,
                                iconCornerRadius = null,
                            )
                        }
                    }
                }
            }
        }

        private suspend fun applyImport(review: SettingsImport.Ready) {
            if (!folders.restoreSettings(review.settings, review.availableFolders)) {
                val refreshed = review.copy(
                    availableFolders = folders.previewFolders(review.settings),
                    revision = review.revision + 1,
                )
                editor.update { if (it.pendingImport == review) it.copy(pendingImport = refreshed) else it }
                return
            }
            device.refreshAccess()
            val access = review.neededAccess(device.state.value.permissions)
            editor.update {
                it.copy(
                    iconSize = null,
                    iconCornerRadius = null,
                    animationBatteryThreshold = null,
                    pendingImport = null,
                    importAccess = access,
                    importComplete = access == null,
                )
            }
        }

        private fun save(change: SettingsEvent.PreferenceChange) {
            val calendars = device.state.value.calendars
                .map { it.id }
                .toSet()
            preferences.update {
                SettingsChanges.apply(
                    value = it,
                    change = change,
                    availableCalendars = calendars,
                )
            }
        }
    }
