package com.simad.global_search.feature.search.ui.layout

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import com.simad.global_search.ui.theme.AppDimensions

// Edge означает, что указанные углы получают внешний радиус. Остальные углы получают внутренний.
internal enum class SearchElementShape {
    Single,
    Middle,
    TopEdge,
    BottomEdge,
    StartEdge,
    EndEdge,
    TopStartEdge,
    TopEndEdge,
    BottomStartEdge,
    BottomEndEdge,
}

internal fun SearchElementShape.toComposeShape(): RoundedCornerShape {
    fun corners(
        topStart: Dp = AppDimensions.GroupInnerCorner,
        topEnd: Dp = AppDimensions.GroupInnerCorner,
        bottomStart: Dp = AppDimensions.GroupInnerCorner,
        bottomEnd: Dp = AppDimensions.GroupInnerCorner,
    ) = RoundedCornerShape(topStart = topStart, topEnd = topEnd, bottomStart = bottomStart, bottomEnd = bottomEnd)
    return when (this) {
        SearchElementShape.Single -> RoundedCornerShape(AppDimensions.GroupOuterCorner)
        SearchElementShape.Middle -> RoundedCornerShape(AppDimensions.GroupInnerCorner)
        SearchElementShape.TopEdge -> corners(topStart = AppDimensions.GroupOuterCorner, topEnd = AppDimensions.GroupOuterCorner)
        SearchElementShape.BottomEdge -> corners(bottomStart = AppDimensions.GroupOuterCorner, bottomEnd = AppDimensions.GroupOuterCorner)
        SearchElementShape.StartEdge -> corners(topStart = AppDimensions.GroupOuterCorner, bottomStart = AppDimensions.GroupOuterCorner)
        SearchElementShape.EndEdge -> corners(topEnd = AppDimensions.GroupOuterCorner, bottomEnd = AppDimensions.GroupOuterCorner)
        SearchElementShape.TopStartEdge -> corners(topStart = AppDimensions.GroupOuterCorner)
        SearchElementShape.TopEndEdge -> corners(topEnd = AppDimensions.GroupOuterCorner)
        SearchElementShape.BottomStartEdge -> corners(bottomStart = AppDimensions.GroupOuterCorner)
        SearchElementShape.BottomEndEdge -> corners(bottomEnd = AppDimensions.GroupOuterCorner)
    }
}
