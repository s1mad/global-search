package com.simad.global_search

import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.simad.global_search.core.search.MAX_SEARCH_QUERY_LENGTH
import com.simad.global_search.core.startup.InitialDraw
import com.simad.global_search.data.device.AndroidDeviceDataRepository
import com.simad.global_search.data.device.SearchAccessHistory
import com.simad.global_search.data.files.IndexedFolders
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.feature.search.model.SearchLaunchRequest
import com.simad.global_search.navigation.AppNavigation
import com.simad.global_search.platform.access.SearchAccessCoordinator
import com.simad.global_search.ui.access.SearchAccessDialogHost
import com.simad.global_search.ui.theme.AppTheme
import com.simad.global_search.ui.theme.appearanceState
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class SearchActivity : ComponentActivity() {
    @Inject lateinit var preferences: PreferencesRepository

    @Inject lateinit var initialDraw: InitialDraw

    @Inject lateinit var device: AndroidDeviceDataRepository

    @Inject internal lateinit var accessHistory: SearchAccessHistory

    @Inject lateinit var indexedFolders: IndexedFolders

    private lateinit var access: SearchAccessCoordinator
    private lateinit var launch: MutableState<SystemLaunch>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        access = SearchAccessCoordinator(this, preferences, device, accessHistory, indexedFolders)
        fullyDrawnReporter.addOnReportDrawnListener(initialDraw::complete)
        enableEdgeToEdge()
        launch = mutableStateOf(systemLaunch(intent = intent, savedState = savedInstanceState))

        val appearance = preferences.state.appearanceState(scope = lifecycleScope)
        setContent {
            val request by launch
            AppTheme(appearanceState = appearance) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    AppNavigation(
                        launch = request.search,
                        opensSettings = request.opensSettings,
                        onAccessRequest = access::request,
                    )
                    SearchAccessDialogHost(access)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launch.value = systemLaunch(intent = intent, id = launch.value.search.id + 1)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val request = launch.value
        outState.putInt(KEY_LAUNCH_ID, request.search.id)
        outState.putString(KEY_QUERY, request.search.query)
        outState.putBoolean(KEY_SELECT_QUERY, request.search.selectQuery)
        outState.putBoolean(KEY_OPENS_SETTINGS, request.opensSettings)
    }

    private fun systemLaunch(
        intent: Intent,
        savedState: Bundle? = null,
        id: Int = 1,
    ): SystemLaunch {
        val query = savedState?.getString(KEY_QUERY) ?: intent.getStringExtra(SearchManager.QUERY).orEmpty()
        val selectQuery = intent.getBooleanExtra(SearchManager.EXTRA_SELECT_QUERY, false)
        val opensSettings = intent.action == SearchManager.INTENT_ACTION_SEARCH_SETTINGS
        return SystemLaunch(
            search = SearchLaunchRequest(
                id = savedState?.getInt(KEY_LAUNCH_ID, id) ?: id,
                query = query.take(MAX_SEARCH_QUERY_LENGTH),
                selectQuery = savedState?.getBoolean(KEY_SELECT_QUERY, selectQuery) ?: selectQuery,
            ),
            opensSettings = savedState?.getBoolean(KEY_OPENS_SETTINGS, opensSettings) ?: opensSettings,
        )
    }

    private data class SystemLaunch(
        val search: SearchLaunchRequest,
        val opensSettings: Boolean,
    )

    private companion object {
        const val KEY_LAUNCH_ID = "launchCount"
        const val KEY_QUERY = "launchQuery"
        const val KEY_SELECT_QUERY = "launchSelectQuery"
        const val KEY_OPENS_SETTINGS = "launchSettings"
    }
}
