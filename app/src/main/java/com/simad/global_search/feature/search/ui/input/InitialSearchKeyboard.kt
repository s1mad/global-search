package com.simad.global_search.feature.search.ui.input

import android.os.Build
import android.os.CancellationSignal
import android.os.Trace
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowInsetsAnimation
import android.view.WindowInsetsAnimationControlListener
import android.view.WindowInsetsAnimationController
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import android.view.WindowInsets as PlatformWindowInsets

private const val FIRST_SHOW_TIMEOUT_MS = 1_500L
private const val CONTROL_TIMEOUT_MS = 100L
private const val INITIAL_CONTENT_TIMEOUT_MS = 600L

internal val LocalInitialSearchKeyboard = staticCompositionLocalOf<InitialSearchKeyboard?> { null }

internal class InitialSearchKeyboard(keyboardHeight: Int) {
    var reservedHeight by mutableIntStateOf(keyboardHeight)
        private set
    private var keepHidden = false
    private var paused = false
    private var reservationId = 0
    private var controlSignal: CancellationSignal? = null
    private val finishInLayout = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    private val resultsReady = CompletableDeferred<Unit>()
    private val openingFinished = if (finishInLayout) CompletableDeferred<Unit>() else null
    private var revealStarted = !finishInLayout || keyboardHeight > 0
    val controlsInitialShow: Boolean get() = pending && !revealStarted

    private var controlledIme by mutableStateOf<WindowInsetsAnimationController?>(null)
    val layoutHeight: Int
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            maxOf(reservedHeight, controlledIme?.shownStateInsets?.bottom ?: 0)
        } else {
            reservedHeight
        }

    var pending = true
        private set
    var focusedBeforeDraw = false
        private set

    fun pause(
        keepHidden: Boolean,
        height: Int,
    ) {
        paused = true
        reservationId++
        reservedHeight = height
        this.keepHidden = keepHidden
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) controlledIme?.takeIf { it.isReady }?.finish(false)
        revealStarted = true
        controlSignal?.cancel()
        controlSignal = null
        controlledIme = null
    }

    fun consumeHiddenRestore(): Boolean = keepHidden.also { keepHidden = false }

    suspend fun releaseReservation(
        view: View,
        ime: WindowInsets,
        density: Density,
    ) {
        if (reservedHeight == 0) return
        val reservation = reservationId
        withTimeoutOrNull(INITIAL_CONTENT_TIMEOUT_MS) {
            do {
                withFrameNanos {}
            } while (!view.hasWindowFocus() || ime.getBottom(density) < reservedHeight)
            withFrameNanos {}
        }
        if (reservationId == reservation) reservedHeight = 0
    }

    fun requestFocusBeforeDraw(requestFocus: () -> Boolean) {
        if (finishInLayout && pending && !focusedBeforeDraw) {
            focusedBeforeDraw = requestFocus()
        }
    }

    fun onResultsReady() {
        resultsReady.complete(Unit)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    suspend fun awaitInitialContent(
        view: View,
        ime: WindowInsets,
        target: WindowInsets,
        density: Density,
    ) {
        val opening = openingFinished ?: return
        withTimeoutOrNull(FIRST_SHOW_TIMEOUT_MS) {
            val type = PlatformWindowInsets.Type.ime()
            if (withTimeoutOrNull(INITIAL_CONTENT_TIMEOUT_MS) { opening.await() } == null &&
                !paused && view.hasWindowFocus() && view.rootWindowInsets?.isVisible(type) != true
            ) {
                view.windowInsetsController?.show(type)
            }
            opening.await()
            withTimeoutOrNull(INITIAL_CONTENT_TIMEOUT_MS) { resultsReady.await() }
            var previous = 0
            var retried = false
            while (!paused) {
                withFrameNanos {}
                val root = view.rootWindowInsets
                val control = controlledIme?.takeIf { it.isReady }
                val rootHeight = root?.getInsets(type)?.bottom ?: 0
                val bottom = control?.currentInsets?.bottom ?: ime.getBottom(density).takeIf { it > 0 } ?: rootHeight
                val shown = control?.shownStateInsets?.bottom ?: 0
                val expected = if (shown > 0) shown else maxOf(target.getBottom(density), rootHeight)
                val visible = shown > 0 || root?.isVisible(type) == true
                if (!visible && !retried && view.hasWindowFocus()) {
                    retried = true
                    view.windowInsetsController?.show(type)
                }
                val ready = view.hasWindowFocus() && visible && bottom > 0 && bottom >= expected
                if (ready && previous == bottom) break
                previous = if (ready) bottom else 0
            }
        }
        revealStarted = true
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun updateAlpha(alpha: Float) {
        val animation = controlledIme ?: return
        if (animation.isReady) animation.setInsetsAndAlpha(animation.shownStateInsets, alpha, alpha)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun finishReveal() {
        revealStarted = true
        updateAlpha(1f)
        controlledIme?.takeIf { it.isReady }?.finish(true)
        controlSignal = null
        controlledIme = null
    }

    suspend fun finishOpening(
        view: View,
        ime: WindowInsets,
        target: WindowInsets,
        density: Density,
        showKeyboard: () -> Unit,
    ) {
        if (!pending || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        paused = false
        pending = false
        if (finishInLayout) {
            try {
                withContext(Dispatchers.Main.immediate) {
                    finishFirstOpening(view, ime, target, density, showKeyboard)
                }
            } finally {
                openingFinished?.complete(Unit)
            }
        } else {
            finishFirstOpening(view, ime, target, density, showKeyboard)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun finishFirstOpening(
        view: View,
        ime: WindowInsets,
        target: WindowInsets,
        density: Density,
        showKeyboard: () -> Unit,
    ) {
        if (!finishInLayout && ime.getBottom(density) > 0 && ime.getBottom(density) >= target.getBottom(density)) return
        val opening = withTimeoutOrNull(FIRST_SHOW_TIMEOUT_MS) { awaitOpening(view, ime, target, density, showKeyboard) }
        if (opening == null && !paused && !view.hasWindowFocus()) {
            view.awaitWindowFocus()
            withFrameNanos {}
            if (!paused && view.hasWindowFocus() && view.rootWindowInsets?.isVisible(PlatformWindowInsets.Type.ime()) != true) {
                showKeyboard()
                view.windowInsetsController?.show(PlatformWindowInsets.Type.ime())
            }
            return
        }
        if (opening != true || paused || !view.hasWindowFocus()) return
        if (!finishInLayout && ime.getBottom(density) >= target.getBottom(density)) return
        if (!controlOpening(view) && !paused && view.hasWindowFocus() &&
            (view.rootWindowInsets?.isVisible(PlatformWindowInsets.Type.ime()) != true || ime.getBottom(density) < target.getBottom(density))
        ) {
            showKeyboard()
        }
    }

    private suspend fun View.awaitWindowFocus() {
        if (hasWindowFocus()) return
        suspendCancellableCoroutine { continuation ->
            val observer = viewTreeObserver
            val listener = object : ViewTreeObserver.OnWindowFocusChangeListener {
                override fun onWindowFocusChanged(hasFocus: Boolean) {
                    if (!hasFocus) return
                    if (observer.isAlive) observer.removeOnWindowFocusChangeListener(this)
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
            observer.addOnWindowFocusChangeListener(listener)
            continuation.invokeOnCancellation {
                if (observer.isAlive) observer.removeOnWindowFocusChangeListener(listener)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun awaitOpening(
        view: View,
        ime: WindowInsets,
        target: WindowInsets,
        density: Density,
        showKeyboard: () -> Unit,
    ): Boolean {
        val root = view.rootView
        val imeType = PlatformWindowInsets.Type.ime()
        val animationStarted = mutableStateOf(false)
        val layoutOpening = if (finishInLayout) CompletableDeferred<Unit>() else null
        var preparedIme: WindowInsetsAnimation? = null
        val observer = root.viewTreeObserver
        val layoutListener = layoutOpening?.let { opening ->
            ViewTreeObserver.OnGlobalLayoutListener {
                if (preparedIme != null && opening.isActive && root.hasWindowFocus() && root.rootWindowInsets?.isVisible(imeType) == true) {
                    opening.complete(Unit)
                }
            }
        }
        layoutListener?.let(observer::addOnGlobalLayoutListener)
        root.setWindowInsetsAnimationCallback(object : WindowInsetsAnimation.Callback(WindowInsetsAnimation.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
            override fun onPrepare(animation: WindowInsetsAnimation) {
                if (layoutOpening != null && animation.typeMask and imeType != 0) {
                    preparedIme = animation
                    if (root.hasWindowFocus() && !root.isLayoutRequested) root.requestLayout()
                }
            }

            override fun onEnd(animation: WindowInsetsAnimation) {
                if (preparedIme === animation) preparedIme = null
            }

            override fun onStart(
                animation: WindowInsetsAnimation,
                bounds: WindowInsetsAnimation.Bounds,
            ): WindowInsetsAnimation.Bounds {
                if (animation.typeMask and imeType != 0 && (!finishInLayout || root.rootWindowInsets?.isVisible(imeType) == true)) {
                    root.post {
                        if (layoutOpening != null) layoutOpening.complete(Unit) else animationStarted.value = true
                    }
                }
                return bounds
            }

            override fun onProgress(
                insets: PlatformWindowInsets,
                runningAnimations: List<WindowInsetsAnimation>,
            ): PlatformWindowInsets = insets
        })
        return try {
            if (layoutOpening != null) {
                while (!view.hasWindowFocus() && !paused) withFrameNanos {}
                if (paused) return false
                if (!layoutOpening.isCompleted) {
                    if (root.rootWindowInsets?.isVisible(imeType) != true) {
                        showKeyboard()
                    } else if (ime.getBottom(density) > 0 && ime.getBottom(density) >= target.getBottom(density)) {
                        return !revealStarted
                    }
                }
                if (!layoutOpening.isCompleted && withTimeoutOrNull(CONTROL_TIMEOUT_MS) { layoutOpening.await() } == null) {
                    if (paused || !view.hasWindowFocus()) return false
                    if (root.rootWindowInsets?.isVisible(imeType) != true) {
                        view.windowInsetsController?.show(imeType)
                    }
                }
                while (!layoutOpening.isCompleted && !paused && view.hasWindowFocus()) {
                    if (root.rootWindowInsets?.isVisible(imeType) == true) {
                        return !revealStarted || ime.getBottom(density) < target.getBottom(density)
                    }
                    withFrameNanos {}
                }
                !paused && root.rootWindowInsets?.isVisible(imeType) == true
            } else {
                snapshotFlow {
                    val bottom = ime.getBottom(density)
                    val end = target.getBottom(density)
                    when {
                        bottom > 0 -> bottom < end
                        animationStarted.value && end > 0 -> true
                        else -> null
                    }
                }.filterNotNull().first()
            }
        } finally {
            if (observer.isAlive) layoutListener?.let(observer::removeOnGlobalLayoutListener)
            root.setWindowInsetsAnimationCallback(null)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun controlOpening(view: View): Boolean {
        val controller = view.windowInsetsController ?: return false
        val ime = PlatformWindowInsets.Type.ime()

        val cancellation = CancellationSignal()
        controlSignal = cancellation
        var completed = false
        return try {
            withTimeoutOrNull(CONTROL_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    controller.controlWindowInsetsAnimation(
                        ime,
                        0,
                        null,
                        cancellation,
                        object : WindowInsetsAnimationControlListener {
                            override fun onReady(
                                animation: WindowInsetsAnimationController,
                                types: Int,
                            ) {
                                if (!continuation.isActive) return
                                if (!revealStarted && animation.shownStateInsets.bottom > 0) {
                                    controlledIme = animation
                                    updateAlpha(0f)
                                    continuation.resume(true)
                                    return
                                }
                                Trace.beginSection("GlobalSearch.ime.finish")
                                try {
                                    animation.finish(true)
                                } finally {
                                    Trace.endSection()
                                }
                            }

                            override fun onFinished(animation: WindowInsetsAnimationController) {
                                if (continuation.isActive) continuation.resume(true)
                            }

                            override fun onCancelled(animation: WindowInsetsAnimationController?) {
                                if (continuation.isActive) continuation.resume(false)
                            }
                        },
                    )
                }
            }?.also { completed = true } ?: false
        } finally {
            if (!completed) cancellation.cancel()
            if (controlledIme == null && controlSignal === cancellation) controlSignal = null
        }
    }
}
