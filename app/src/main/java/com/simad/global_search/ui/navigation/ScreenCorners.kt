package com.simad.global_search.ui.navigation

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView

internal data class ScreenCorners(
    val topLeft: Float = 0f,
    val topRight: Float = 0f,
    val bottomRight: Float = 0f,
    val bottomLeft: Float = 0f,
) {
    fun shape(scale: Float) = AbsoluteRoundedCornerShape(
        topLeft = CornerSize(topLeft / scale),
        topRight = CornerSize(topRight / scale),
        bottomRight = CornerSize(bottomRight / scale),
        bottomLeft = CornerSize(bottomLeft / scale),
    )
}

private fun readScreenCorners(view: View): ScreenCorners {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return ScreenCorners()
    val insets = view.rootWindowInsets ?: return ScreenCorners()

    fun radiusAt(position: Int) = insets.getRoundedCorner(position)?.radius?.toFloat() ?: 0f
    return ScreenCorners(
        topLeft = radiusAt(position = RoundedCorner.POSITION_TOP_LEFT),
        topRight = radiusAt(position = RoundedCorner.POSITION_TOP_RIGHT),
        bottomRight = radiusAt(position = RoundedCorner.POSITION_BOTTOM_RIGHT),
        bottomLeft = radiusAt(position = RoundedCorner.POSITION_BOTTOM_LEFT),
    )
}

@Composable
internal fun rememberScreenCorners(): ScreenCorners {
    val view = LocalView.current
    var corners by remember(view) { mutableStateOf(readScreenCorners(view)) }
    DisposableEffect(view) {
        val listener = ViewTreeObserver.OnGlobalLayoutListener { corners = readScreenCorners(view) }
        corners = readScreenCorners(view)
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        onDispose { view.viewTreeObserver.removeOnGlobalLayoutListener(listener) }
    }
    return corners
}
