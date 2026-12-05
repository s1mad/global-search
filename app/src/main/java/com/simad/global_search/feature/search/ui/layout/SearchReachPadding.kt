package com.simad.global_search.feature.search.ui.layout

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.simad.global_search.ui.theme.AppDimensions

private val PreferredHeaderReach = 530.dp
private const val MAXIMUM_REACH_FRACTION = 0.60f

@Composable
internal fun searchReachPadding(
    viewportHeight: Dp,
    overlap: Dp,
    enabled: Boolean,
): PaddingValues {
    val normalPadding = AppDimensions.SearchResultGap
    if (!enabled) return PaddingValues(top = normalPadding, bottom = overlap)
    val density = LocalDensity.current
    val windowHeight = LocalWindowInfo.current.containerDpSize.height
    val safeDrawing = WindowInsets.safeDrawing
    return remember(viewportHeight, overlap, density, windowHeight, safeDrawing) {
        object : PaddingValues {
            override fun calculateTopPadding(): Dp {
                val topInset = with(density) { safeDrawing.getTop(density).toDp() }
                val reachFromBottom = minOf(PreferredHeaderReach, windowHeight * MAXIMUM_REACH_FRACTION)
                val reachFromGridTop = windowHeight - topInset - reachFromBottom
                val headerAndGap = ResultHeaderHeight + AppDimensions.SearchHeaderGap + ResultRowSpacing
                return (minOf(viewportHeight, reachFromGridTop) - headerAndGap)
                    .coerceAtLeast(normalPadding)
            }

            override fun calculateBottomPadding(): Dp = overlap

            override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = 0.dp

            override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = 0.dp
        }
    }
}
