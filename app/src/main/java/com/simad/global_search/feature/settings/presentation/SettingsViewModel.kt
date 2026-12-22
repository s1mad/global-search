package com.simad.global_search.feature.settings.presentation

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.IconCorners
import com.simad.global_search.data.device.DeviceDataRepository
import com.simad.global_search.data.files.IndexedFolders
import com.simad.global_search.data.files.MAX_INDEXED_FOLDERS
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

        internal fun reviewImportFolder(
            requested: String,
            selected: String?,
        ) {
            if (selected == null) return
            editor.update { state ->
                val review = state.pendingImport as? SettingsImport.Ready ?: return@update state
                val available = review.availableFolders
                if (requested !in review.eligibleSettings.folders || requested in available || available.size >= MAX_INDEXED_FOLDERS) return@update state
                val next = if (requested == selected) {
                    review.copy(
                        availableFolders = review.settings.folders
                            .distinct()
                            .filter { it in available || it == selected },
                        selectedFolders = review.selectedFolders + selected,
                        mismatchedFolder = null,
                    )
                } else {
                    review.copy(mismatchedFolder = requested)
                }
                state.copy(pendingImport = next)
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

                is SettingsEvent.SkipImportFolder -> {
                    editor.update { state ->
                        val review = state.pendingImport as? SettingsImport.Ready ?: return@update state
                        if (event.uri !in review.eligibleSettings.folders || event.uri in review.availableFolders) return@update state
                        state.copy(
                            pendingImport = review.copy(
                                skippedFolders = review.skippedFolders + event.uri,
                                mismatchedFolder = review.mismatchedFolder.takeUnless { it == event.uri },
                            ),
                        )
                    }
                }

                SettingsEvent.DismissSettingsImport -> {
                    editor.update { it.copy(pendingImport = null) }
                }

                is SettingsEvent.ImportSettings -> {
                    viewModelScope.launch {
                        val review = event.review
                        if (review != editor.value.pendingImport) return@launch
                        val needsFolderAccess = folders.restoreSettings(review.eligibleSettings, review.availableFolders, review.selectedFolders)
                        if (needsFolderAccess == null) {
                            val available = folders.previewFolders(review.eligibleSettings)
                            val refreshed = review.copy(
                                availableFolders = available,
                                revision = review.revision + 1,
                                selectedFolders = emptySet(),
                                mismatchedFolder = null,
                            )
                            editor.update { if (it.pendingImport == review) it.copy(pendingImport = refreshed) else it }
                            return@launch
                        }
                        editor.update {
                            it.copy(
                                iconSize = null,
                                iconCornerRadius = null,
                                animationBatteryThreshold = null,
                                pendingImport = null,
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
