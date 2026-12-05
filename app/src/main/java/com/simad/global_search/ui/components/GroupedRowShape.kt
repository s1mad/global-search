package com.simad.global_search.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import com.simad.global_search.ui.theme.AppMotion

@Composable
internal fun animatedGroupedRowShape(shape: RoundedCornerShape): RoundedCornerShape {
    val density = LocalDensity.current
    val size = Size.Zero

    fun CornerSize.dpValue() = with(density) {
        toPx(
            size,
            density,
        ).toDp()
    }
    val topStart by animateDpAsState(
        targetValue = shape.topStart.dpValue(),
        animationSpec = AppMotion.spatial(),
        label = "rowTopStart",
    )
    val topEnd by animateDpAsState(
        targetValue = shape.topEnd.dpValue(),
        animationSpec = AppMotion.spatial(),
        label = "rowTopEnd",
    )
    val bottomStart by animateDpAsState(
        targetValue = shape.bottomStart.dpValue(),
        animationSpec = AppMotion.spatial(),
        label = "rowBottomStart",
    )
    val bottomEnd by animateDpAsState(
        targetValue = shape.bottomEnd.dpValue(),
        animationSpec = AppMotion.spatial(),
        label = "rowBottomEnd",
    )
    return RoundedCornerShape(
        topStart,
        topEnd,
        bottomEnd,
        bottomStart,
    )
}
