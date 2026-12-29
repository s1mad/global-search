package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.data.device.DeviceData
import com.simad.global_search.data.device.DeviceDataRepository
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.data.preferences.SearchActivityHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : TestWatcher() {
    val dispatcher = StandardTestDispatcher()

    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

internal class FakePreferences(initial: SearchPreferences = SearchPreferences()) : PreferencesRepository {
    override val state = MutableStateFlow(initial)
    override val activity = MutableStateFlow(SearchActivityHistory())
    val launches = mutableListOf<Triple<String, SearchSource, String>>()

    override fun update(transform: (SearchPreferences) -> SearchPreferences) {
        state.value = transform(state.value)
    }

    override fun clearHistory() {
        activity.value = activity.value.copy(history = emptyList())
    }

    override fun clearLaunchStatistics() {
        activity.value = activity.value.copy(usage = emptyMap())
    }

    override fun record(
        id: String,
        title: String,
        source: SearchSource,
        query: String,
    ) {
        launches += Triple(id, source, query)
    }
}

internal class FakeDeviceData(initial: DeviceData = DeviceData()) : DeviceDataRepository {
    override val state = MutableStateFlow(initial)
    var accessRefreshes = 0

    override suspend fun refreshAccess() {
        accessRefreshes++
    }
}
