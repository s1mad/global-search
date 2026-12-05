package com.simad.global_search.ui.components

import android.graphics.Color
import android.os.Build
import android.view.WindowManager.LayoutParams
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.ComponentDialog
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.ComposeView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat

@Composable
internal fun KeyboardOverlayDialog(
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val activity = LocalActivity.current ?: return
    val composition = rememberCompositionContext()
    val currentBack by rememberUpdatedState(onBack)
    val currentContent by rememberUpdatedState(content)
    BackHandler(enabled = Build.VERSION.SDK_INT < 33, onBack = onBack)
    DisposableEffect(activity, composition) {
        val dialog = ComponentDialog(activity)
        val window = requireNotNull(dialog.window).apply {
            setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
            clearFlags(
                LayoutParams.FLAG_ALT_FOCUSABLE_IM or LayoutParams.FLAG_DIM_BEHIND or
                    LayoutParams.FLAG_TRANSLUCENT_STATUS or LayoutParams.FLAG_TRANSLUCENT_NAVIGATION,
            )
            addFlags(LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            setWindowAnimations(0)
            setSoftInputMode(LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
            WindowCompat.setDecorFitsSystemWindows(this, false)
            if (Build.VERSION.SDK_INT >= 30) {
                attributes = attributes.apply {
                    setFitInsetsTypes(0)
                    layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            } else {
                addFlags(LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            }
            if (Build.VERSION.SDK_INT < 35) {
                statusBarColor = Color.TRANSPARENT
                navigationBarColor = Color.TRANSPARENT
            }
            if (Build.VERSION.SDK_INT >= 29) {
                isNavigationBarContrastEnforced = false
                isStatusBarContrastEnforced = false
            }
            val underlyingBars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            WindowCompat.getInsetsController(this, decorView).apply {
                isAppearanceLightStatusBars = underlyingBars.isAppearanceLightStatusBars
                isAppearanceLightNavigationBars = underlyingBars.isAppearanceLightNavigationBars
            }
        }
        val view = ComposeView(dialog.context).apply {
            setParentCompositionContext(composition)
            setContent { currentContent() }
        }
        dialog.setContentView(view)
        dialog.show()
        window.setLayout(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        val backCallback = if (Build.VERSION.SDK_INT >= 33) {
            OnBackInvokedCallback { currentBack() }.also { callback ->
                activity.onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback)
            }
        } else {
            null
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= 33 && backCallback != null) {
                activity.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(backCallback)
            }
            view.disposeComposition()
            dialog.dismiss()
        }
    }
}
