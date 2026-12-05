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
    val outer = AppDimensions.GroupOuterCorner
    val inner = AppDimensions.GroupInnerCorner

    fun corners(
        topStart: Dp = inner,
        topEnd: Dp = inner,
        bottomStart: Dp = inner,
        bottomEnd: Dp = inner,
    ) = RoundedCornerShape(topStart = topStart, topEnd = topEnd, bottomStart = bottomStart, bottomEnd = bottomEnd)
    return when (this) {
        SearchElementShape.Single -> RoundedCornerShape(outer)
        SearchElementShape.Middle -> RoundedCornerShape(inner)
        SearchElementShape.TopEdge -> corners(topStart = outer, topEnd = outer)
        SearchElementShape.BottomEdge -> corners(bottomStart = outer, bottomEnd = outer)
        SearchElementShape.StartEdge -> corners(topStart = outer, bottomStart = outer)
        SearchElementShape.EndEdge -> corners(topEnd = outer, bottomEnd = outer)
        SearchElementShape.TopStartEdge -> corners(topStart = outer)
        SearchElementShape.TopEndEdge -> corners(topEnd = outer)
        SearchElementShape.BottomStartEdge -> corners(bottomStart = outer)
        SearchElementShape.BottomEndEdge -> corners(bottomEnd = outer)
    }
}
