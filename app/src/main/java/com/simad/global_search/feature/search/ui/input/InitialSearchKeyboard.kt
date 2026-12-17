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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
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

internal class InitialSearchKeyboard(val continueSearch: Boolean) {
    private val finishInLayout = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    private val resultsReady = CompletableDeferred<Unit>()
    private val openingFinished = if (finishInLayout) CompletableDeferred<Unit>() else null
    private var revealStarted = !finishInLayout || continueSearch
    private var controlledIme: WindowInsetsAnimationController? = null
    var pending = true
        private set
    var focusedBeforeDraw = false
        private set

    fun requestFocusBeforeDraw(requestFocus: () -> Boolean) {
        if (finishInLayout && pending && !focusedBeforeDraw) {
            focusedBeforeDraw = requestFocus()
        }
    }

    fun onResultsReady() {
        resultsReady.complete(Unit)
    }

    suspend fun awaitInitialContent() {
        val opening = openingFinished ?: return
        withTimeoutOrNull(INITIAL_CONTENT_TIMEOUT_MS) {
            opening.await()
            resultsReady.await()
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
        controlledIme?.takeIf { it.isReady }?.finish(true)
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
        pending = false
        if (finishInLayout) {
            try {
                withContext(Dispatchers.Main.immediate) {
                    finishFirstOpening(view, ime, target, density, showKeyboard)
                    if (!revealStarted) {
                        val shown = controlledIme?.shownStateInsets?.bottom ?: 0
                        withTimeoutOrNull(CONTROL_TIMEOUT_MS) {
                            snapshotFlow {
                                val bottom = ime.getBottom(density)
                                bottom > 0 && bottom >= maxOf(shown, target.getBottom(density))
                            }.first { it }
                        }
                    }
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
        val bottom = ime.getBottom(density)
        if (bottom > 0 && bottom >= target.getBottom(density) && view.rootWindowInsets?.isVisible(PlatformWindowInsets.Type.ime()) == true) return
        val opening = withTimeoutOrNull(FIRST_SHOW_TIMEOUT_MS) { awaitOpening(view, ime, target, density) }
        if (opening != true || !view.hasWindowFocus()) return
        if (!finishInLayout && ime.getBottom(density) >= target.getBottom(density)) return
        if (!controlOpening(view) && view.hasWindowFocus() && ime.getBottom(density) < target.getBottom(density)) showKeyboard()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun awaitOpening(
        view: View,
        ime: WindowInsets,
        target: WindowInsets,
        density: Density,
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
                layoutOpening.await()
                true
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
        }
    }
}
