package com.simad.global_search.feature.search.ui.layout

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.simad.global_search.ui.theme.AppDimensions

private val PreferredHeaderReach = 530.dp
private const val MAXIMUM_REACH_FRACTION = 0.60f

@Composable
internal fun searchReachPadding(
    viewportHeight: Dp,
    topInset: Dp,
    overlap: Dp,
    enabled: Boolean,
): PaddingValues {
    val normalPadding = topInset + AppDimensions.SearchResultGap
    if (!enabled) return PaddingValues(top = normalPadding, bottom = overlap)
    val windowHeight = LocalWindowInfo.current.containerDpSize.height
    val reachFromBottom = minOf(PreferredHeaderReach, windowHeight * MAXIMUM_REACH_FRACTION)
    val headerAndGap = ResultHeaderHeight + AppDimensions.SearchHeaderGap + ResultRowSpacing
    val reachPadding = minOf(viewportHeight, windowHeight - reachFromBottom) - headerAndGap
    return PaddingValues(top = reachPadding.coerceAtLeast(normalPadding), bottom = overlap)
}
