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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
private const val INITIAL_CONTENT_TIMEOUT_MS = 300L

internal val LocalInitialSearchKeyboard = staticCompositionLocalOf<InitialSearchKeyboard?> { null }

internal class InitialSearchKeyboard(
    private val waitForPlatformShow: Boolean = false,
    private val finishInLayout: Boolean = false,
) {
    private val openingFinished = if (finishInLayout) CompletableDeferred<Unit>() else null
    var initialContentVisible by mutableStateOf(!finishInLayout)
        private set
    var pending = true
        private set
    var focusedBeforeDraw = false
        private set

    fun requestFocusBeforeDraw(requestFocus: () -> Boolean) {
        if (finishInLayout && pending && !focusedBeforeDraw) {
            focusedBeforeDraw = requestFocus()
        }
    }

    suspend fun showInitialContentWhenReady(awaitInitialResults: suspend () -> Unit) {
        val opening = openingFinished ?: return
        withTimeoutOrNull(INITIAL_CONTENT_TIMEOUT_MS) {
            opening.await()
            awaitInitialResults()
        }
        Trace.beginSection("GlobalSearch.search.reveal")
        try {
            initialContentVisible = true
        } finally {
            Trace.endSection()
        }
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
                    if (!initialContentVisible) {
                        withTimeoutOrNull(CONTROL_TIMEOUT_MS) { awaitKeyboardLayout(view, ime, target, density) }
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
        val opening = withTimeoutOrNull(FIRST_SHOW_TIMEOUT_MS) { awaitOpening(view, ime, target, density) }
        if (opening != true || !view.hasWindowFocus()) return
        if (!waitForPlatformShow && ime.getBottom(density) >= target.getBottom(density)) return
        if (!finishImmediately(view) && view.hasWindowFocus() && ime.getBottom(density) < target.getBottom(density)) showKeyboard()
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
        val launcherOpening = if (finishInLayout) CompletableDeferred<Unit>() else null
        var preparedIme: WindowInsetsAnimation? = null
        val observer = root.viewTreeObserver
        val layoutListener = launcherOpening?.let { opening ->
            ViewTreeObserver.OnGlobalLayoutListener {
                if (preparedIme != null && opening.isActive && root.hasWindowFocus() && root.rootWindowInsets?.isVisible(imeType) == true) {
                    opening.complete(Unit)
                }
            }
        }
        layoutListener?.let(observer::addOnGlobalLayoutListener)
        root.setWindowInsetsAnimationCallback(object : WindowInsetsAnimation.Callback(WindowInsetsAnimation.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
            override fun onPrepare(animation: WindowInsetsAnimation) {
                if (launcherOpening != null && animation.typeMask and imeType != 0) {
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
                if (animation.typeMask and imeType != 0 && (!waitForPlatformShow || root.rootWindowInsets?.isVisible(imeType) == true)) {
                    root.post {
                        if (launcherOpening != null) launcherOpening.complete(Unit) else animationStarted.value = true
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
            if (launcherOpening != null) {
                launcherOpening.await()
                true
            } else {
                snapshotFlow {
                    if (waitForPlatformShow) return@snapshotFlow true.takeIf { animationStarted.value }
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
    private suspend fun awaitKeyboardLayout(
        view: View,
        ime: WindowInsets,
        target: WindowInsets,
        density: Density,
    ) {
        val root = view.rootView
        val observer = root.viewTreeObserver
        val imeType = PlatformWindowInsets.Type.ime()
        var onDraw: ViewTreeObserver.OnPreDrawListener? = null
        var onCommit: Runnable? = null
        try {
            suspendCancellableCoroutine { continuation ->
                onDraw = object : ViewTreeObserver.OnPreDrawListener {
                    override fun onPreDraw(): Boolean {
                        if (root.rootWindowInsets?.isVisible(imeType) != true) return true
                        if (ime.getBottom(density) < target.getBottom(density)) return true
                        observer.removeOnPreDrawListener(this)
                        onDraw = null
                        val commit = Runnable { if (continuation.isActive) continuation.resume(Unit) }
                        onCommit = commit
                        if (root.isHardwareAccelerated) {
                            observer.registerFrameCommitCallback(commit)
                        } else {
                            root.post(commit)
                        }
                        return true
                    }
                }.also(observer::addOnPreDrawListener)
                root.invalidate()
            }
        } finally {
            if (observer.isAlive) {
                onDraw?.let(observer::removeOnPreDrawListener)
                onCommit?.let(observer::unregisterFrameCommitCallback)
            }
            onCommit?.let(root::removeCallbacks)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun finishImmediately(view: View): Boolean {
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
