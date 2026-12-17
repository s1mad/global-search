package com.simad.global_search

import android.app.SearchManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.core.view.doOnAttach
import androidx.lifecycle.lifecycleScope
import com.simad.global_search.core.search.MAX_SEARCH_QUERY_LENGTH
import com.simad.global_search.core.startup.InitialDraw
import com.simad.global_search.data.device.AndroidDeviceDataRepository
import com.simad.global_search.data.device.SearchAccessHistory
import com.simad.global_search.data.files.IndexedFolders
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.feature.defaultsearch.DefaultSearchViewModel
import com.simad.global_search.feature.defaultsearch.openDefaultSearchSettings
import com.simad.global_search.feature.search.model.SearchLaunchRequest
import com.simad.global_search.feature.search.ui.input.InitialSearchKeyboard
import com.simad.global_search.feature.search.ui.input.LocalInitialSearchKeyboard
import com.simad.global_search.navigation.AppNavigation
import com.simad.global_search.platform.access.SearchAccessCoordinator
import com.simad.global_search.ui.access.SearchAccessDialogHost
import com.simad.global_search.ui.theme.AppTheme
import com.simad.global_search.ui.theme.appearanceState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SearchActivity : ComponentActivity() {
    @Inject lateinit var preferences: PreferencesRepository

    @Inject lateinit var initialDraw: InitialDraw

    @Inject lateinit var device: AndroidDeviceDataRepository

    @Inject internal lateinit var accessHistory: SearchAccessHistory

    @Inject lateinit var indexedFolders: IndexedFolders

    private val defaultSearch by viewModels<DefaultSearchViewModel>()
    private lateinit var access: SearchAccessCoordinator
    private lateinit var launch: MutableState<SystemLaunch>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        access = SearchAccessCoordinator(this, preferences, device, accessHistory, indexedFolders)
        fullyDrawnReporter.addOnReportDrawnListener(initialDraw::complete)
        enableEdgeToEdge()
        val fromLauncher = intent.isLauncherEntry()
        val initialLaunch = systemLaunch(
            intent = intent,
            savedState = savedInstanceState,
            initialKeyboard = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && savedInstanceState == null) {
                InitialSearchKeyboard(
                    waitForPlatformShow = fromLauncher,
                    finishInLayout = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && fromLauncher,
                )
            } else {
                null
            },
        )
        launch = mutableStateOf(initialLaunch)
        defaultSearch.startSession(id = initialLaunch.search.id, restored = savedInstanceState != null)
        initialLaunch.initialKeyboard?.let { keyboard ->
            lifecycleScope.launch { keyboard.showInitialContentWhenReady(initialDraw::await) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && savedInstanceState == null && fromLauncher) {
            window.decorView.skipOneUnfocusedRedraw()
        }
        val appearance = preferences.state.appearanceState(scope = lifecycleScope)
        setContent {
            val request by launch
            CompositionLocalProvider(LocalInitialSearchKeyboard provides request.initialKeyboard) {
                AppTheme(appearanceState = appearance) {
                    Surface(
                        modifier = Modifier.fillMaxSize().drawWithContent {
                            if (request.initialKeyboard?.initialContentVisible != false) drawContent()
                        },
                    ) {
                        AppNavigation(
                            launch = request.search,
                            opensSettings = request.opensSettings,
                            onAccessRequest = access::request,
                            defaultSearch = defaultSearch,
                            onOpenDefaultSearchSettings = ::openDefaultSearchSettings,
                        )
                        SearchAccessDialogHost(access)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val fromLauncher = intent.isLauncherEntry()
        val request = systemLaunch(
            intent = intent,
            id = launch.value.search.id + 1,
            initialKeyboard = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && fromLauncher) {
                InitialSearchKeyboard(waitForPlatformShow = true)
            } else {
                null
            },
        )
        defaultSearch.startSession(id = request.search.id, restored = false)
        launch.value = request
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val request = launch.value
        outState.putInt(KEY_LAUNCH_ID, request.search.id)
        outState.putString(KEY_QUERY, request.search.query)
        outState.putBoolean(KEY_SELECT_QUERY, request.search.selectQuery)
        outState.putBoolean(KEY_OPENS_SETTINGS, request.opensSettings)
    }

    private fun Intent.isLauncherEntry() = action == Intent.ACTION_MAIN && hasCategory(Intent.CATEGORY_LAUNCHER)

    private fun systemLaunch(
        intent: Intent,
        savedState: Bundle? = null,
        id: Int = 1,
        initialKeyboard: InitialSearchKeyboard? = null,
    ): SystemLaunch {
        val query = savedState?.getString(KEY_QUERY) ?: intent.getStringExtra(SearchManager.QUERY).orEmpty()
        val selectQuery = intent.getBooleanExtra(SearchManager.EXTRA_SELECT_QUERY, false)
        val intentOpensSettings = intent.action == SearchManager.INTENT_ACTION_SEARCH_SETTINGS
        val opensSettings = savedState?.getBoolean(KEY_OPENS_SETTINGS, intentOpensSettings) ?: intentOpensSettings
        return SystemLaunch(
            search = SearchLaunchRequest(
                id = savedState?.getInt(KEY_LAUNCH_ID, id) ?: id,
                query = query.take(MAX_SEARCH_QUERY_LENGTH),
                selectQuery = savedState?.getBoolean(KEY_SELECT_QUERY, selectQuery) ?: selectQuery,
            ),
            opensSettings = opensSettings,
            initialKeyboard = initialKeyboard.takeUnless { opensSettings },
        )
    }

    private data class SystemLaunch(
        val search: SearchLaunchRequest,
        val opensSettings: Boolean,
        val initialKeyboard: InitialSearchKeyboard?,
    )

    private companion object {
        const val KEY_LAUNCH_ID = "launchCount"
        const val KEY_QUERY = "launchQuery"
        const val KEY_SELECT_QUERY = "launchSelectQuery"
        const val KEY_OPENS_SETTINGS = "launchSettings"
    }
}

@RequiresApi(Build.VERSION_CODES.Q)
private fun View.skipOneUnfocusedRedraw() {
    doOnAttach { decor ->
        decor.viewTreeObserver.registerFrameCommitCallback {
            if (decor.isAttachedToWindow && !decor.hasWindowFocus()) {
                decor.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                    override fun onPreDraw(): Boolean {
                        decor.viewTreeObserver.removeOnPreDrawListener(this)
                        return decor.hasWindowFocus()
                    }
                })
            }
        }
    }
}
