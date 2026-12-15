package com.simad.global_search.feature.settings.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.animationsEnabled
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun <T> moveReorderItem(
    order: List<T>,
    item: T,
    direction: Int,
): List<T> {
    val index = order.indexOf(item)
    val next = index + direction
    if (index < 0 || next !in order.indices) return order
    return order.toMutableList().apply {
        removeAt(index)
        add(
            next,
            item,
        )
    }
}

@Composable
internal fun <T : Any> ReorderRows(
    ids: List<T>,
    reorder: (List<T>) -> Unit,
    content: @Composable (T, SettingsElementShape, @Composable () -> Unit) -> Unit,
) {
    val animated = animationsEnabled(AnimationType.APPEARANCE)
    var order by remember { mutableStateOf(ids) }
    var dragging by remember { mutableStateOf<T?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf(false) }
    val heights = remember { mutableStateMapOf<T, Int>() }
    val latestReorder by rememberUpdatedState(reorder)
    val latestIds by rememberUpdatedState(ids)
    LaunchedEffect(ids) { if (dragging == null) order = ids }
    LaunchedEffect(dragging, animated) {
        if (dragging == null) {
            if (animated) delay(AppMotion.SPATIAL_DURATION.toLong())
            settling = false
        }
    }
    val gap = with(LocalDensity.current) { AppDimensions.SettingsRowGap.toPx() }
    Column(
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SettingsRowGap),
    ) {
        order.forEachIndexed { index, id ->
            key(id) {
                val top = order.take(index).sumOf { heights[it] ?: 0 }.toFloat() + gap * index
                val animatedTop = if (animated) {
                    animateFloatAsState(top, if (settling && dragging != id) AppMotion.spatial() else snap(), label = "reorder:$id").value
                } else {
                    top
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { heights[id] = it.height }
                        .zIndex(if (dragging == id) 1f else 0f)
                        .offset {
                            IntOffset(
                                0,
                                if (dragging == id) {
                                    offset.roundToInt()
                                } else {
                                    (animatedTop - top).roundToInt()
                                },
                            )
                        },
                ) {
                    content(
                        id,
                        SettingsElementShape.inGroup(index = index, count = order.size),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(AppDimensions.BadgeSize)
                                .background(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(AppDimensions.BadgeCorner),
                                ).pointerInput(id) {
                                    detectDragGestures(
                                        onDragStart = {
                                            settling = true
                                            dragging = id
                                            offset = 0f
                                        },
                                        onDragCancel = {
                                            dragging = null
                                            offset = 0f
                                            order = latestIds
                                        },
                                        onDragEnd = {
                                            if (order != latestIds &&
                                                order.toSet() == latestIds.toSet()
                                            ) {
                                                latestReorder(order)
                                            } else {
                                                order = latestIds
                                            }
                                            dragging = null
                                            offset = 0f
                                        },
                                    ) { change, delta ->
                                        change.consume()
                                        offset += delta.y
                                        while (true) {
                                            val current = order.indexOf(id)
                                            val direction = if (offset > 0) 1 else -1
                                            val next = current + direction
                                            if (current < 0 || next !in order.indices) break
                                            val distance =
                                                (heights[order[next]] ?: heights[id] ?: 1) + gap
                                            if (abs(offset) <= distance / 2) break
                                            order = moveReorderItem(
                                                order = order,
                                                item = id,
                                                direction = direction,
                                            )
                                            offset -= distance * direction
                                        }
                                    }
                                }.pointerInput(id) {
                                    detectTapGestures {}
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.symbol_drag_handle),
                                contentDescription = stringResource(R.string.reorder),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}
