package com.simad.global_search.feature.settings.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.ui.components.AppSymbol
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

internal class ReorderViewport(
    val listState: LazyListState,
    private val bottomInset: Float,
) {
    var coordinates: LayoutCoordinates? = null

    fun scrollFraction(
        pointerY: Float,
        edge: Float,
    ): Float {
        val layout = coordinates?.takeIf { it.isAttached } ?: return 0f
        val top = layout.positionInRoot().y
        val bottom = top + layout.size.height - bottomInset
        val threshold = minOf(edge, (bottom - top) / 2f)
        if (threshold <= 0f) return 0f
        return when {
            pointerY < top + threshold -> -((top + threshold - pointerY) / threshold).coerceIn(0f, 1f)
            pointerY > bottom - threshold -> ((pointerY - bottom + threshold) / threshold).coerceIn(0f, 1f)
            else -> 0f
        }
    }
}

internal val LocalReorderViewport = staticCompositionLocalOf<ReorderViewport?> { null }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T : Any> ReorderRows(
    ids: List<T>,
    reorder: (List<T>) -> Unit,
    handleSize: Dp = AppDimensions.BadgeSize,
    label: @Composable (T) -> String = { it.toString() },
    content: @Composable (T, SettingsElementShape, @Composable () -> Unit) -> Unit,
) {
    val animated = animationsEnabled(AnimationType.APPEARANCE)
    val viewport = LocalReorderViewport.current
    val density = LocalDensity.current
    var order by remember { mutableStateOf(ids) }
    var dragging by remember { mutableStateOf<T?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var pointerY by remember { mutableFloatStateOf(Float.NaN) }
    var lifted by remember { mutableStateOf<T?>(null) }
    val heights = remember { mutableStateMapOf<T, Int>() }
    val latestReorder by rememberUpdatedState(reorder)
    val latestIds by rememberUpdatedState(ids)
    LaunchedEffect(ids) {
        if (dragging == null || ids.toSet() != order.toSet()) {
            dragging = null
            offset = 0f
            order = ids
        }
    }
    LaunchedEffect(dragging, lifted, animated) {
        if (dragging == null && lifted != null) {
            if (animated) delay(AppMotion.SPATIAL_DURATION.toLong())
            lifted = null
        }
    }
    val gap = with(density) { AppDimensions.SettingsRowGap.toPx() }

    fun moveBy(
        id: T,
        deltaY: Float,
    ) {
        offset += deltaY
        while (true) {
            val current = order.indexOf(id)
            val direction = if (offset > 0) 1 else -1
            val next = current + direction
            if (current < 0 || next !in order.indices) break
            val distance = (heights[order[next]] ?: heights[id] ?: 1) + gap
            if (abs(offset) <= distance / 2) break
            order = moveReorderItem(order, id, direction)
            offset -= distance * direction
        }
        val index = order.indexOf(id)
        if (index >= 0) {
            val preceding = order.subList(0, index).sumOf { heights[it] ?: 0 } + gap * index
            val followingCount = order.lastIndex - index
            val following = order.subList(index + 1, order.size).sumOf { heights[it] ?: 0 } + gap * followingCount
            offset = offset.coerceIn(-preceding, following)
        }
    }
    LaunchedEffect(dragging, viewport, density) {
        val id = dragging ?: return@LaunchedEffect
        if (viewport == null) return@LaunchedEffect
        val edge = with(density) { AppDimensions.SettingsDragScrollEdge.toPx() }
        val speed = with(density) { AppMotion.settingsDragScrollSpeed.toPx() }
        var previousFrame = withFrameNanos { it }
        while (dragging == id) {
            val frame = withFrameNanos { it }
            val seconds = ((frame - previousFrame) / 1_000_000_000f).coerceAtMost(0.05f)
            previousFrame = frame
            val delta = viewport.scrollFraction(pointerY, edge) * speed * seconds
            if (delta != 0f) {
                viewport.listState.scroll {
                    val consumed = scrollBy(delta)
                    if (dragging == id && consumed != 0f) moveBy(id, consumed)
                }
            }
        }
    }
    val visibleIds = ids.toSet()
    val visibleOrder = order.filter { it in visibleIds }
    Column(
        modifier = Modifier.clipToBounds(),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SettingsRowGap),
    ) {
        var nextTop = 0f
        visibleOrder.forEachIndexed { index, id ->
            val top = nextTop
            nextTop += (heights[id] ?: 0) + gap
            key(id) {
                val dragTop = if (viewport != null && dragging == id) top + offset else top
                val animatedTop = if (animated) {
                    animateFloatAsState(dragTop, if (lifted != null && dragging != id) AppMotion.spatial() else snap(), label = "reorder:$id").value
                } else {
                    top
                }
                val rowShape = SettingsElementShape.inGroup(index = index, count = visibleOrder.size)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { heights[id] = it.height }
                        .zIndex(if (dragging == id || lifted == id) 1f else 0f)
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
                    content(id, rowShape) {
                        var handleCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
                        var menuOpen by remember { mutableStateOf(false) }
                        var focused by remember { mutableStateOf(false) }
                        val description = stringResource(R.string.reorder_item, label(id))
                        val handleShape = RoundedCornerShape(AppDimensions.BadgeCorner)
                        val handleInteraction = if (ids.size > 1) {
                            Modifier
                                .onFocusChanged { focused = it.isFocused }
                                .semantics { contentDescription = description }
                                .clickable(role = Role.Button) { menuOpen = true }
                        } else {
                            Modifier.pointerInput(id) { detectTapGestures {} }
                        }
                        Box(
                            modifier = Modifier
                                .size(handleSize)
                                .testTag("reorder_handle")
                                .clip(handleShape)
                                .background(if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer)
                                .then(
                                    if (viewport != null) Modifier.onGloballyPositioned { handleCoordinates = it } else Modifier,
                                ).pointerInput(id, viewport, gap) {
                                    detectDragGestures(
                                        onDragStart = {
                                            dragging = id
                                            lifted = id
                                            pointerY = Float.NaN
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
                                        handleCoordinates?.takeIf { it.isAttached }?.let {
                                            pointerY = it.localToRoot(change.position).y
                                        }
                                        moveBy(id, delta.y)
                                    }
                                }.then(handleInteraction),
                            contentAlignment = Alignment.Center,
                        ) {
                            AppSymbol(
                                painter = painterResource(R.drawable.symbol_drag_handle),
                                contentDescription = null,
                                tint = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            val menuInset = AppDimensions.SettingsGroupGap / 2
                            DropdownMenuPopup(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                            ) {
                                Surface(
                                    modifier = Modifier.padding(vertical = AppDimensions.ItemGap),
                                    shape = handleShape,
                                    color = MenuDefaults.containerColor,
                                    tonalElevation = MenuDefaults.TonalElevation,
                                    shadowElevation = MenuDefaults.ShadowElevation,
                                ) {
                                    val itemShape = RoundedCornerShape(AppDimensions.BadgeCorner - menuInset)
                                    Column(
                                        modifier = Modifier
                                            .padding(menuInset)
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(AppDimensions.SettingsRowGap),
                                    ) {
                                        for ((direction, title) in listOf(-1 to R.string.reorder_move_up, 1 to R.string.reorder_move_down)) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(title)) },
                                                modifier = Modifier.clip(itemShape),
                                                enabled = ids.indexOf(id) + direction in ids.indices,
                                                onClick = {
                                                    menuOpen = false
                                                    val moved = moveReorderItem(latestIds, id, direction)
                                                    if (moved != latestIds) latestReorder(moved)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
