package com.simad.global_search

import android.app.SearchManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.window.SplashScreenView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.core.view.doOnAttach
import androidx.lifecycle.lifecycleScope
import com.simad.global_search.core.search.MAX_SEARCH_QUERY_LENGTH
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.startup.InitialDraw
import com.simad.global_search.data.device.AndroidDeviceDataRepository
import com.simad.global_search.data.device.SearchAccessHistory
import com.simad.global_search.data.files.IndexedFolders
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.feature.search.model.SearchLaunchRequest
import com.simad.global_search.feature.search.ui.input.InitialSearchKeyboard
import com.simad.global_search.feature.search.ui.input.LocalInitialSearchKeyboard
import com.simad.global_search.navigation.AppNavigation
import com.simad.global_search.platform.access.SearchAccessCoordinator
import com.simad.global_search.ui.access.SearchAccessDialogHost
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.AppTheme
import com.simad.global_search.ui.theme.animationsEnabled
import com.simad.global_search.ui.theme.appearanceState
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import androidx.compose.foundation.layout.WindowInsets as ComposeWindowInsets

@AndroidEntryPoint
class SearchActivity : ComponentActivity() {
    @Inject lateinit var preferences: PreferencesRepository

    @Inject lateinit var initialDraw: InitialDraw

    @Inject lateinit var device: AndroidDeviceDataRepository

    @Inject internal lateinit var accessHistory: SearchAccessHistory

    @Inject lateinit var indexedFolders: IndexedFolders

    private lateinit var access: SearchAccessCoordinator
    private lateinit var launch: MutableState<SystemLaunch>
    private var searchVisibleAtPause = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        access = SearchAccessCoordinator(this, preferences, device, accessHistory, indexedFolders)
        fullyDrawnReporter.addOnReportDrawnListener(initialDraw::complete)
        enableEdgeToEdge()
        launch = mutableStateOf(systemLaunch(intent, savedInstanceState))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && launch.value.reveal != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) window.decorView.skipOneUnfocusedRedraw()
            splashScreen.setOnExitAnimationListener { view ->
                launch.value.reveal?.attach(view) ?: view.remove()
            }
        }
        val appearance = preferences.state.appearanceState(scope = lifecycleScope)
        setContent {
            val request by launch
            CompositionLocalProvider(LocalInitialSearchKeyboard provides request.initialKeyboard) {
                AppTheme(appearanceState = appearance) {
                    val reveal = request.reveal
                    val content = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && reveal != null) {
                        reveal.contentModifier()
                    } else {
                        Modifier
                    }
                    Surface(modifier = Modifier.fillMaxSize().then(content)) {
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
    }

    override fun onPause() {
        searchVisibleAtPause = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            launch.value.reveal?.finished != false &&
            !launch.value.opensSettings &&
            window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launch.value = systemLaunch(intent, id = launch.value.search.id + 1, continueSearch = searchVisibleAtPause)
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
        continueSearch: Boolean = false,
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
            initialKeyboard = if (!opensSettings && savedState == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                InitialSearchKeyboard(continueSearch)
            } else {
                null
            },
        )
    }

    private data class SystemLaunch(
        val search: SearchLaunchRequest,
        val opensSettings: Boolean,
        val initialKeyboard: InitialSearchKeyboard?,
    ) {
        val reveal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && initialKeyboard != null && !initialKeyboard.continueSearch) {
            SearchReveal(initialKeyboard)
        } else {
            null
        }
    }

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

@RequiresApi(Build.VERSION_CODES.S)
private class SearchReveal(private val keyboard: InitialSearchKeyboard) {
    private var splash: SplashScreenView? = null
    private var progress by mutableFloatStateOf(0f)
    var finished by mutableStateOf(false)
        private set

    fun attach(view: SplashScreenView) {
        if (finished) {
            view.remove()
            return
        }
        splash = view
        updateSplash()
    }

    @Composable
    fun contentModifier(): Modifier {
        if (finished) return Modifier
        val animated = animationsEnabled(AnimationType.PAGE_TRANSITIONS)
        LaunchedEffect(keyboard) {
            try {
                withFrameNanos {}
                keyboard.awaitInitialContent()
                if (animated) {
                    animate(0f, 1f, animationSpec = AppMotion.searchReveal()) { value, _ ->
                        progress = value
                        updateSplash()
                        keyboard.updateAlpha(value)
                    }
                }
            } finally {
                keyboard.finishReveal()
                finished = true
                progress = 1f
                splash?.remove()
                splash = null
            }
        }
        val ime = ComposeWindowInsets.ime
        val background = MaterialTheme.colorScheme.surface
        return Modifier.drawWithContent {
            val fraction = progress
            drawContent()
            if (fraction < 1f) {
                val keyboardHeight = ime.getBottom(this)
                val fieldY = size.height - keyboardHeight - AppDimensions.SearchFieldHeight.toPx() / 2f
                val origin = if (keyboardHeight > 0) Offset(center.x, fieldY.coerceAtLeast(0f)) else center
                val cover = background.copy(alpha = 1f - AppMotion.searchWaveEdge(fraction))
                val inner = background.copy(alpha = 1f - fraction)
                drawRect(
                    brush = Brush.radialGradient(
                        0f to inner,
                        1f to cover,
                        center = origin,
                        radius = (size.maxDimension * AppMotion.searchWaveRadius(fraction)).coerceAtLeast(1f),
                    ),
                )
            }
        }
    }

    private fun updateSplash() {
        val view = splash ?: return
        val exit = AppMotion.searchSplashExit(progress)
        view.alpha = 1f - exit
    }
}
