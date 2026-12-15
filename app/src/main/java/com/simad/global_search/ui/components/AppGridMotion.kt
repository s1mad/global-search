package com.simad.global_search.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.AppGrid
import com.simad.global_search.ui.theme.animationsEnabled
import kotlin.math.abs

internal data class AppGridMotion(
    val key: String,
    val index: Int,
    val replacesVisibleApp: Boolean,
)

private data class AppMotionSnapshot(
    val generation: Int = 0,
    val slots: Map<String, AppGridMotion> = emptyMap(),
)

private class AppMotionHistory {
    var snapshot = AppMotionSnapshot()
}

@Composable
internal fun rememberAppGridMotion(
    appIds: List<String>,
    gridState: LazyGridState,
): Map<String, AppGridMotion> {
    val history = remember(gridState) { AppMotionHistory() }
    val current = remember(history, appIds) {
        val previous = history.snapshot
        val generation = previous.generation + 1
        val visible = Snapshot.withoutReadObservation {
            gridState.layoutInfo.visibleItemsInfo.mapTo(hashSetOf()) { it.key }
        }
        val occupied = previous.slots.values.filter { it.key in visible }.mapTo(
            hashSetOf(),
        ) { it.index }
        val slots = buildMap {
            appIds.forEachIndexed { index, id ->
                val prior = previous.slots[id]
                val key = when {
                    prior == null -> id

                    prior.index == index -> prior.key

                    prior.key in visible &&
                        abs(
                            prior.index / AppGrid.COLUMNS - index / AppGrid.COLUMNS,
                        ) <= 1 -> prior.key

                    else -> "app-arrival:$generation:$id"
                }
                put(
                    id,
                    AppGridMotion(
                        key = key,
                        index = index,
                        replacesVisibleApp = prior?.key != key && index in occupied,
                    ),
                )
            }
        }
        AppMotionSnapshot(generation = generation, slots = slots)
    }
    SideEffect { history.snapshot = current }
    return current.slots
}

@Composable
internal fun Modifier.appArrival(replacing: Boolean): Modifier {
    val animate = remember { replacing }
    if (!animationsEnabled(AnimationType.SEARCH_RESULTS)) return this
    if (!animate) return this
    val size = remember { Animatable(0.89f) }
    LaunchedEffect(size) {
        size.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 136, delayMillis = APP_ARRIVAL_DELAY),
        )
    }
    return drawWithContent {
        scale(scale = size.value) { this@drawWithContent.drawContent() }
    }
}
