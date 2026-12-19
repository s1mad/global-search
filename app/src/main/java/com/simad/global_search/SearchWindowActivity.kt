package com.simad.global_search

import android.app.SearchManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager.LayoutParams
import android.window.SplashScreenView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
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
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
import com.simad.global_search.feature.search.model.SearchReset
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
class SearchWindowActivity : ComponentActivity() {
    @Inject lateinit var preferences: PreferencesRepository

    @Inject lateinit var initialDraw: InitialDraw

    @Inject lateinit var device: AndroidDeviceDataRepository

    @Inject internal lateinit var accessHistory: SearchAccessHistory

    @Inject lateinit var indexedFolders: IndexedFolders

    private lateinit var access: SearchAccessCoordinator
    private lateinit var launch: MutableState<SystemLaunch>
    private var resetSearch: SearchReset? = null
    private var previousKeyboardHeight = 0
    private var stopped = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        access = SearchAccessCoordinator(this, preferences, device, accessHistory, indexedFolders)
        fullyDrawnReporter.addOnReportDrawnListener(initialDraw::complete)
        enableEdgeToEdge()
        launch = mutableStateOf(systemLaunch(intent, savedInstanceState))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && launch.value.reveal != null) {
            setKeyboardState(LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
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
                            onSearchResetAvailable = { resetSearch = it },
                        )
                        SearchAccessDialogHost(access)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        stopped = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) launch.value.reveal?.resume(window.decorView)
    }

    override fun onStop() {
        stopped = true
        super.onStop()
    }

    override fun onPause() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val current = launch.value
            val insets = window.decorView.rootWindowInsets
            val ime = WindowInsets.Type.ime()
            val visible = insets?.isVisible(ime) == true
            val reserved = current.initialKeyboard?.layoutHeight ?: 0
            val opening = current.reveal?.finished == false || reserved > 0
            val height = maxOf(insets?.getInsets(ime)?.bottom ?: 0, reserved, if (opening) previousKeyboardHeight else 0)
            previousKeyboardHeight = if (visible || opening) height else 0
            val keepHidden = !visible && !opening && !current.opensSettings
            if (keepHidden) setKeyboardState(LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
            current.initialKeyboard?.pause(keepHidden, if (visible || opening) height else 0)
            current.reveal?.interrupt(window.decorView)
        }
        super.onPause()
    }

    private fun setKeyboardState(state: Int) {
        val mode = window.attributes.softInputMode
        if (mode and LayoutParams.SOFT_INPUT_MASK_STATE != state) {
            window.setSoftInputMode((mode and LayoutParams.SOFT_INPUT_MASK_STATE.inv()) or state)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        setIntent(intent)
        val deferKeyboard = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasWindowFocus()
        setKeyboardState(if (deferKeyboard) LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN else LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        val previous = launch.value
        val query = intent.getStringExtra(SearchManager.QUERY)?.take(MAX_SEARCH_QUERY_LENGTH)
        val opensSettings = intent.action == SearchManager.INTENT_ACTION_SEARCH_SETTINGS
        val keyboardOnScreen = !stopped && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
        val editor = resetSearch
        val reuse = editor?.tryReuse(
            keyboardHeight = previousKeyboardHeight,
            opensSettings = opensSettings,
            query = query,
            visible = keyboardOnScreen && hasWindowFocus() && previous.reveal?.finished != false && intent.getBooleanExtra(EXTRA_SEARCH_VISIBLE, true),
            select = intent.getBooleanExtra(SearchManager.EXTRA_SELECT_QUERY, false),
        ) == true
        val keepKeyboard = reuse && (!editor.pristine || (keyboardOnScreen && (!query.isNullOrEmpty() || hasWindowFocus())))
        launch.value = systemLaunch(
            intent = intent,
            id = if (reuse) previous.search.id else previous.search.id + 1,
            keyboardHeight = if (keepKeyboard) previousKeyboardHeight else 0,
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val request = launch.value
        outState.putBoolean(KEY_KEYBOARD_VISIBLE, previousKeyboardHeight > 0)
        outState.putInt(KEY_LAUNCH_ID, request.search.id)
        outState.putString(KEY_QUERY, request.search.query)
        outState.putBoolean(KEY_SELECT_QUERY, request.search.selectQuery)
        outState.putBoolean(KEY_OPENS_SETTINGS, request.opensSettings)
    }

    private fun systemLaunch(
        intent: Intent,
        savedState: Bundle? = null,
        id: Int = 1,
        keyboardHeight: Int = 0,
    ): SystemLaunch {
        val query = savedState?.getString(KEY_QUERY) ?: intent.getStringExtra(SearchManager.QUERY).orEmpty()
        val selectQuery = intent.getBooleanExtra(SearchManager.EXTRA_SELECT_QUERY, false)
        val intentOpensSettings = intent.action == SearchManager.INTENT_ACTION_SEARCH_SETTINGS
        val opensSettings = savedState?.getBoolean(KEY_OPENS_SETTINGS, intentOpensSettings) ?: intentOpensSettings
        val showKeyboard = savedState?.getBoolean(KEY_KEYBOARD_VISIBLE) ?: true
        val keyboard = if (!opensSettings && showKeyboard && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            InitialSearchKeyboard(keyboardHeight)
        } else {
            null
        }
        return SystemLaunch(
            search = SearchLaunchRequest(
                id = savedState?.getInt(KEY_LAUNCH_ID, id) ?: id,
                query = query.take(MAX_SEARCH_QUERY_LENGTH),
                selectQuery = savedState?.getBoolean(KEY_SELECT_QUERY, selectQuery) ?: selectQuery,
            ),
            opensSettings = opensSettings,
            initialKeyboard = keyboard,
            reveal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && keyboardHeight == 0 && keyboard != null) SearchReveal(keyboard) else null,
        )
    }

    private data class SystemLaunch(
        val search: SearchLaunchRequest,
        val opensSettings: Boolean,
        val initialKeyboard: InitialSearchKeyboard?,
        val reveal: SearchReveal?,
    )

    private companion object {
        const val KEY_KEYBOARD_VISIBLE = "launchKeyboardVisible"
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

    private var interrupted by mutableStateOf(false)

    fun resume(view: View) {
        if (!interrupted) return
        view.windowInsetsController?.show(WindowInsets.Type.ime())
        interrupted = false
        finished = true
    }

    fun interrupt(view: View) {
        if (finished) return
        interrupted = true
        view.windowInsetsController?.hide(WindowInsets.Type.ime())
        splash?.remove()
        splash = null
    }

    fun attach(view: SplashScreenView) {
        if (finished || interrupted) {
            view.remove()
            return
        }
        splash = view
        updateSplash()
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    fun contentModifier(): Modifier {
        if (finished) return Modifier
        val animated = animationsEnabled(AnimationType.PAGE_TRANSITIONS)
        val view = LocalView.current
        val ime = ComposeWindowInsets.ime
        val target = ComposeWindowInsets.imeAnimationTarget
        val density = LocalDensity.current
        LaunchedEffect(keyboard, interrupted) {
            if (interrupted) return@LaunchedEffect
            try {
                withFrameNanos {}
                keyboard.awaitInitialContent(view, ime, target, density)
                if (animated) {
                    val scale = coroutineContext[MotionDurationScale]
                    var fraction = 0f
                    var previous = withFrameNanos { it }
                    while (fraction < 1f && !interrupted) {
                        withFrameNanos { now ->
                            fraction = AppMotion.searchRevealStep(fraction, now - previous, scale?.scaleFactor ?: 1f)
                            previous = now
                            progress = AppMotion.searchReveal(fraction)
                            updateSplash()
                            keyboard.updateAlpha(progress)
                        }
                    }
                }
            } finally {
                keyboard.finishReveal()
                if (!interrupted) {
                    finished = true
                    progress = 1f
                }
                splash?.remove()
                splash = null
            }
        }
        val background = MaterialTheme.colorScheme.surface
        return Modifier.drawWithContent {
            val fraction = progress
            drawContent()
            if (fraction < 1f) {
                val keyboardHeight = maxOf(ime.getBottom(this), keyboard.layoutHeight)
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
