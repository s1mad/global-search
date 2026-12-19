package com.simad.global_search.feature.settings.presentation

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.IconCorners
import com.simad.global_search.data.device.DeviceDataRepository
import com.simad.global_search.data.files.IndexedFolders
import com.simad.global_search.data.preferences.PreferencesRepository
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

        internal suspend fun reviewSettingsImport(uri: Uri): Boolean {
            val imported = transfer.read(uri) ?: return false
            editor.update { it.copy(pendingImport = imported) }
            return true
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

                SettingsEvent.DismissSettingsImport -> {
                    editor.update { it.copy(pendingImport = null) }
                }

                is SettingsEvent.ImportSettings -> {
                    viewModelScope.launch {
                        val needsFolderAccess = folders.restoreSettings(event.settings)
                        editor.update {
                            it.copy(
                                iconSize = null,
                                iconCornerRadius = null,
                                animationBatteryThreshold = null,
                                importNeedsFolderAccess = needsFolderAccess,
                            )
                        }
                    }
                }

                SettingsEvent.SettingsImportResultShown -> {
                    editor.update { it.copy(importNeedsFolderAccess = null) }
                }

                SettingsEvent.ClearActivity -> {
                    preferences.clearActivity()
                }

                SettingsEvent.RefreshFiles -> {
                    viewModelScope.launch { device.refreshFiles() }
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
