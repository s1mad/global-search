package com.simad.global_search.feature.search.ui.input

import android.content.ContentResolver
import android.content.res.Configuration
import android.graphics.Insets
import android.os.Build
import android.os.CancellationSignal
import android.provider.Settings
import android.view.View
import android.view.WindowInsetsAnimationControlListener
import android.view.WindowInsetsAnimationController
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.animationsEnabled
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import android.view.WindowInsets as PlatformWindowInsets

private const val IME_CONTROL_TIMEOUT_MS = 150L
private const val IME_OPENING_TIMEOUT_MS = 300L
private const val SHOW_IME_WITH_HARD_KEYBOARD = "show_ime_with_hard_keyboard"
private val ImeDismissalDistance = 96.dp
private val ImeFlingDistance = 24.dp
private val ImeFlingVelocity = 800.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberSearchImeDismissal(active: Boolean): SearchImeDismissal {
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val animateSettle by rememberUpdatedState(animationsEnabled(AnimationType.PANELS))
    val ime = WindowInsets.ime
    val target = WindowInsets.imeAnimationTarget
    val configuration = LocalConfiguration.current
    val keyboardType = configuration.keyboard
    val hardwareKeyboard = configuration.hardKeyboardHidden != Configuration.HARDKEYBOARDHIDDEN_YES &&
        (keyboardType == Configuration.KEYBOARD_QWERTY || keyboardType == Configuration.KEYBOARD_12KEY)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var showImeWithHardware by remember(view, hardwareKeyboard, keyboardType) { mutableStateOf(false) }
    val expectsSoftKeyboard by rememberUpdatedState(!hardwareKeyboard || showImeWithHardware)
    LaunchedEffect(active, view, lifecycle, hardwareKeyboard, keyboardType) {
        if (active && hardwareKeyboard) {
            val resolver = view.context.contentResolver
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                showImeWithHardware = withContext(Dispatchers.IO) { showsImeWithHardwareKeyboard(resolver) }
            }
        }
    }
    val dismissal = remember(view, density, scope, keyboard, ime, target) {
        SearchImeDismissal(
            scope = scope,
            density = density,
            readInsets = {
                if (view.hasWindowFocus()) {
                    SearchImeInsets(
                        bottom = ime.getBottom(density),
                        target = target.getBottom(density),
                        visible = ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.ime()) == true,
                        expectsSoftKeyboard = expectsSoftKeyboard,
                    )
                } else {
                    null
                }
            },
            control = { session ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) controlSearchIme(view, session, animateSettle = { animateSettle }) else null
            },
            showKeyboard = { keyboard?.show() },
            hideKeyboard = { keyboard?.hide() },
        )
    }
    DisposableEffect(dismissal, active) {
        onDispose { dismissal.cancel() }
    }
    return dismissal
}

private fun showsImeWithHardwareKeyboard(resolver: ContentResolver): Boolean = try {
    Settings.Secure.getInt(resolver, SHOW_IME_WITH_HARD_KEYBOARD, 0) != 0
} catch (_: SecurityException) {
    false
}

internal data class SearchImeInsets(
    val bottom: Int,
    val target: Int,
    val visible: Boolean,
    val expectsSoftKeyboard: Boolean,
) {
    val hasIme: Boolean get() = bottom > 0 || target > 0 || visible
}

internal class SearchImeDismissal(
    private val scope: CoroutineScope,
    private val density: Density,
    private val readInsets: () -> SearchImeInsets?,
    private val control: suspend (SearchImeDragSession) -> Boolean?,
    private val showKeyboard: () -> Unit,
    private val hideKeyboard: () -> Unit,
) {
    private var session by mutableStateOf<SearchImeDragSession?>(null)
    private var dragJob: Job? = null
    private var openingJob: Job? = null
    private var pendingInsetsJob: Job? = null

    val isRunning: Boolean get() = session != null

    suspend fun openAutomatically(open: suspend () -> Unit) = coroutineScope {
        if (isRunning) return@coroutineScope
        val opening = coroutineContext.job
        openingJob = opening
        try {
            open()
            expectKeyboardOpening()
        } finally {
            if (openingJob === opening) openingJob = null
        }
    }

    fun expectKeyboardOpening() {
        val insets = readInsets() ?: return
        if (insets.hasIme || !insets.expectsSoftKeyboard || isRunning) return
        pendingInsetsJob?.cancel()
        pendingInsetsJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            withTimeoutOrNull(IME_OPENING_TIMEOUT_MS) {
                snapshotFlow { readInsets()?.let { it.hasIme || !it.expectsSoftKeyboard } ?: true }.first { it }
            }
        }
    }

    fun begin(): SearchImeDrag? {
        val insets = readInsets() ?: return null
        val opening = openingJob?.takeIf { it.isActive }
        val current = session?.takeUnless { it.settled }
        val imeExpected = insets.expectsSoftKeyboard && (opening != null || pendingInsetsJob?.isActive == true)
        if (current == null && !imeExpected && !insets.hasIme) return null
        pendingInsetsJob?.cancel()
        val height = maxOf(insets.bottom, insets.target)
        val gesture = with(density) {
            SearchImeDrag(
                keyboardHeight = height.takeIf { it > 0 }?.toFloat(),
                dismissDistance = ImeDismissalDistance.toPx(),
                flingDistance = ImeFlingDistance.toPx(),
                flingVelocity = ImeFlingVelocity.toPx(),
                startingBottom = insets.bottom.toFloat(),
            )
        }
        if (current != null) {
            current.drag.value = gesture
            return gesture
        }
        val active = SearchImeDragSession(gesture)
        session = active
        val previous = dragJob
        opening?.cancel()
        dragJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                previous?.cancelAndJoin()
                opening?.join()
                val controlled = if (height > 0 || !insets.visible) control(active) else null
                val hide = controlled ?: active.awaitSettled { drag -> active.settle(drag, drag.released.await()) }
                if (session === active && readInsets() != null) {
                    if (hide) {
                        hideKeyboard()
                    } else if (controlled == null && (imeExpected || height > 0)) {
                        showKeyboard()
                    }
                }
            } finally {
                if (session === active) session = null
            }
        }
        return gesture
    }

    fun cancel() {
        val active = session
        session = null
        openingJob?.cancel()
        pendingInsetsJob?.cancel()
        dragJob?.cancel()
        active?.cancelControl?.invoke()
    }
}

internal class SearchImeDragSession(initialDrag: SearchImeDrag) {
    val drag = MutableStateFlow(initialDrag)
    private val finished = CompletableDeferred<Boolean>()
    var cancelControl: (() -> Unit)? = null
    val settled: Boolean get() = finished.isCompleted

    fun settle(
        gesture: SearchImeDrag,
        hide: Boolean,
    ) {
        if (drag.value === gesture) finished.complete(hide)
    }

    suspend fun awaitSettled(settle: suspend (SearchImeDrag) -> Unit): Boolean = coroutineScope {
        val updates = launch(start = CoroutineStart.UNDISPATCHED) { drag.collectLatest(settle) }
        try {
            finished.await()
        } finally {
            updates.cancel()
        }
    }
}

internal class SearchImeDrag(
    private val keyboardHeight: Float?,
    private val dismissDistance: Float,
    private val flingDistance: Float,
    private val flingVelocity: Float,
    private val startingBottom: Float = 0f,
) {
    var distance by mutableFloatStateOf(0f)
        private set
    val released = CompletableDeferred<Boolean>()
    val bottom: Float get() = startingBottom - distance

    fun moveTo(pixels: Float) {
        distance = if (keyboardHeight == null) pixels.coerceAtLeast(0f) else pixels.coerceIn(0f, keyboardHeight)
    }

    fun release(downwardVelocity: Float) {
        val threshold = if (keyboardHeight == null) dismissDistance else minOf(keyboardHeight / 2f, dismissDistance)
        released.complete(distance >= threshold || (distance >= flingDistance && downwardVelocity >= flingVelocity))
    }

    fun cancel() {
        released.complete(false)
    }
}

@RequiresApi(Build.VERSION_CODES.R)
private suspend fun controlSearchIme(
    view: View,
    session: SearchImeDragSession,
    animateSettle: () -> Boolean,
): Boolean? = coroutineScope {
    val controller = view.windowInsetsController ?: return@coroutineScope null
    val signal = CancellationSignal()
    val ready = CompletableDeferred<WindowInsetsAnimationController?>()
    val cancelled = CompletableDeferred<Unit>()
    var control: WindowInsetsAnimationController? = null
    val cancelControl = { if (control?.isFinished != true) signal.cancel() }
    session.cancelControl = cancelControl
    try {
        controller.controlWindowInsetsAnimation(
            PlatformWindowInsets.Type.ime(),
            -1L,
            null,
            signal,
            object : WindowInsetsAnimationControlListener {
                override fun onReady(
                    animation: WindowInsetsAnimationController,
                    types: Int,
                ) {
                    if (signal.isCanceled) return
                    control = animation
                    setKeyboardBottom(animation, session.drag.value.bottom)
                    ready.complete(animation)
                }

                override fun onFinished(animation: WindowInsetsAnimationController) = Unit

                override fun onCancelled(animation: WindowInsetsAnimationController?) {
                    ready.complete(null)
                    cancelled.complete(Unit)
                }
            },
        )
        val animation = withTimeoutOrNull(IME_CONTROL_TIMEOUT_MS) { ready.await() } ?: return@coroutineScope null
        if (!animation.isReady || animation.shownStateInsets.bottom <= animation.hiddenStateInsets.bottom) return@coroutineScope null

        val settling = async(start = CoroutineStart.UNDISPATCHED) {
            session.awaitSettled { gesture ->
                val hide = coroutineScope {
                    val updates = launch(start = CoroutineStart.UNDISPATCHED) {
                        snapshotFlow { gesture.bottom }.collect { bottom ->
                            if (session.drag.value === gesture) setKeyboardBottom(animation, bottom)
                        }
                    }
                    try {
                        gesture.released.await()
                    } finally {
                        updates.cancel()
                    }
                }
                if (animateSettle() && animation.isReady) {
                    animate(
                        initialValue = animation.currentInsets.bottom.toFloat(),
                        targetValue = if (hide) animation.hiddenStateInsets.bottom.toFloat() else animation.shownStateInsets.bottom.toFloat(),
                        animationSpec = AppMotion.spatial(),
                    ) { value, _ ->
                        if (session.drag.value === gesture) setKeyboardBottom(animation, value)
                    }
                }
                if (session.drag.value === gesture) {
                    if (animation.isReady) {
                        animation.finish(!hide)
                        session.settle(gesture, hide)
                    } else {
                        cancelled.complete(Unit)
                    }
                }
            }
        }
        try {
            select {
                settling.onAwait { it }
                cancelled.onAwait { null }
            }
        } finally {
            settling.cancel()
        }
    } finally {
        session.cancelControl = null
        cancelControl()
    }
}

@RequiresApi(Build.VERSION_CODES.R)
private fun setKeyboardBottom(
    animation: WindowInsetsAnimationController,
    bottom: Float,
) {
    if (!animation.isReady) return
    val shown = animation.shownStateInsets
    val hidden = animation.hiddenStateInsets
    val travel = shown.bottom - hidden.bottom
    if (travel <= 0) return
    val clamped = bottom.coerceIn(hidden.bottom.toFloat(), shown.bottom.toFloat())
    animation.setInsetsAndAlpha(Insets.of(shown.left, shown.top, shown.right, clamped.roundToInt()), 1f, (clamped - hidden.bottom) / travel)
}
