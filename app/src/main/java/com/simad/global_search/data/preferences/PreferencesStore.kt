package com.simad.global_search.data.preferences

import android.annotation.SuppressLint
import android.content.Context
import com.simad.global_search.core.search.MAX_SEARCH_QUERY_LENGTH
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.LaunchRecord
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.core.settings.Usage
import com.simad.global_search.data.preferences.PreferencesCodec
import com.simad.global_search.di.ApplicationScope
import com.simad.global_search.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class PreferencesStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val timeSource: Clock,
        @ApplicationScope scope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : PreferencesRepository,
        FolderSelectionStore {
        private data class SettingsWrite(
            val settings: SearchPreferences,
            val folderConfirmation: CompletableDeferred<Unit>? = null,
        )

        private val storage = context.getSharedPreferences(
            "search_preferences",
            Context.MODE_PRIVATE,
        )
        private val storedSettings = storage.getString("data", null)
        private val storedActivity = storage.getString("activity", null)
        private val initialSettings = PreferencesCodec.readSettings(storedSettings)
        private val initialActivity = PreferencesCodec.decodeActivity(storedActivity)
        private val _state = MutableStateFlow(initialSettings.preferences)
        private val settingsWrite = MutableStateFlow(SettingsWrite(initialSettings.preferences))
        private val _activity = MutableStateFlow(initialActivity)
        override val state = _state.asStateFlow()
        override val activity = _activity.asStateFlow()

        init {
            scope.launch(ioDispatcher) {
                var format = initialSettings.format
                var persistedSettings = initialSettings.preferences
                var persistedActivity = initialActivity.takeIf { storedActivity == null && storedSettings == null }
                combine(settingsWrite, _activity, ::Pair).collect { (write, recorded) ->
                    val settings = write.settings
                    val folderConfirmation = write.folderConfirmation?.takeUnless { it.isCompleted }
                    val previousSettings = persistedSettings
                    val storedFormat = format
                    val patched = if (storedFormat is SettingsFormat.Patch && settings != previousSettings) {
                        PreferencesCodec.patchSettings(storedFormat.document, previousSettings, settings)
                    } else {
                        null
                    }
                    val settingsJson = when {
                        settings == previousSettings -> null
                        patched != null -> PreferencesCodec.encodeDocument(patched)
                        else -> PreferencesCodec.encodeSettings(settings)
                    }
                    val activityJson = if (recorded != persistedActivity) PreferencesCodec.encodeActivity(recorded) else null
                    if (settingsJson != null || activityJson != null || folderConfirmation != null) {
                        while (true) {
                            val edit = storage.edit()
                            if (settingsJson != null) {
                                edit.putString(
                                    "data",
                                    settingsJson,
                                )
                                if (storedFormat is SettingsFormat.Recover) {
                                    edit.putString("data_recovery", storedFormat.original)
                                }
                            }
                            if (activityJson != null) {
                                edit.putString(
                                    "activity",
                                    activityJson,
                                )
                            }
                            if (folderConfirmation != null) edit.remove(PENDING_FOLDER)
                            if (edit.commit()) break
                            delay(1000)
                        }
                    }
                    if (settingsJson != null) {
                        format = patched?.let(SettingsFormat::Patch) ?: SettingsFormat.Canonical
                    }
                    persistedSettings = settings
                    persistedActivity = recorded
                    folderConfirmation?.complete(Unit)
                }
            }
        }

        @Synchronized
        override fun update(transform: (SearchPreferences) -> SearchPreferences) {
            publishSettings(transform(_state.value), settingsWrite.value.folderConfirmation?.takeUnless { it.isCompleted })
        }

        override fun pendingFolderSelection(): FolderSelection? {
            val raw = storage.getString(PENDING_FOLDER, null) ?: return null
            return runCatching {
                val data = JSONObject(raw)
                FolderSelection(
                    id = data.getString("id"),
                    uri = data.getString("uri"),
                    effect = FolderSelectionEffect.valueOf(data.getString("effect")),
                )
            }.getOrNull()
        }

        @SuppressLint("UseKtx")
        override suspend fun recordFolderSelection(selection: FolderSelection) {
            val data = JSONObject()
                .put("id", selection.id)
                .put("uri", selection.uri)
                .put("effect", selection.effect.name)
                .toString()
            while (!storage.edit().putString(PENDING_FOLDER, data).commit()) delay(1000)
        }

        override suspend fun finishFolderSelection(transform: (SearchPreferences) -> SearchPreferences) {
            val confirmation = CompletableDeferred<Unit>()
            synchronized(this) {
                publishSettings(transform(_state.value), confirmation)
            }
            confirmation.await()
        }

        private fun publishSettings(
            settings: SearchPreferences,
            folderConfirmation: CompletableDeferred<Unit>?,
        ) {
            _state.value = settings
            settingsWrite.value = SettingsWrite(settings, folderConfirmation)
        }

        @Synchronized
        override fun clearHistory() {
            _activity.value = _activity.value.copy(history = emptyList())
        }

        @Synchronized
        override fun clearLaunchStatistics() {
            _activity.value = _activity.value.copy(usage = emptyMap())
        }

        @Synchronized
        override fun record(
            id: String,
            title: String,
            source: SearchSource,
            query: String,
        ) {
            val prefs = _state.value
            val activity = _activity.value
            val now = timeSource.millis()
            val usage = activity.usage[id] ?: Usage(
                count = 0,
                lastLaunch = 0,
            )
            _activity.value = activity.copy(
                usage = if (prefs.usageRanking && source == SearchSource.APPS) {
                    activity.usage + (
                        id to
                            Usage(
                                count = (usage.count + 1).coerceAtMost(1_000_000),
                                lastLaunch = now,
                            )
                    )
                } else {
                    activity.usage
                },
                history = if (prefs.historyEnabled) {
                    (
                        listOf(
                            LaunchRecord(
                                id = id,
                                title = title,
                                query = query.take(MAX_SEARCH_QUERY_LENGTH),
                                time = now,
                            ),
                        ) +
                            activity.history.filter { it.id != id }
                    ).take(50)
                } else {
                    activity.history
                },
            )
        }

        private companion object {
            const val PENDING_FOLDER = "pending_folder_selection"
        }
    }
