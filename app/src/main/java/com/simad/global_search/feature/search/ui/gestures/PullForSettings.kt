package com.simad.global_search.feature.search.ui.gestures

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.feature.search.ui.animations.PullRestFrame
import com.simad.global_search.feature.search.ui.animations.animateSettingsPulse
import com.simad.global_search.feature.search.ui.animations.settingsRevealDistance
import com.simad.global_search.feature.search.ui.elements.SettingsPullIndicator
import com.simad.global_search.feature.search.ui.input.SearchImeDismissal
import com.simad.global_search.feature.search.ui.input.SearchImeDrag
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.TrackLayoutReflow
import com.simad.global_search.ui.theme.animationsEnabled
import kotlin.math.abs
import kotlin.math.roundToInt

private val SettingsPullThreshold = 256.dp
private const val SETTINGS_PANEL_FULL_REVEAL = 0.9f
private const val SETTINGS_PULL_KEEP_SELECTION = 0.90f

internal class SettingsPullState(private val threshold: Float) {
    var distance by mutableFloatStateOf(0f)
        private set
    var completion by mutableStateOf<Any?>(null)
        private set
    var confirmed by mutableStateOf(false)
        private set

    val travel: Float get() = distance / threshold
    val progress: Float get() = if (completion != null) 1f else travel

    fun dragBy(pixels: Float) {
        distance = (distance + pixels).coerceIn(0f, threshold)
        when {
            travel < SETTINGS_PULL_KEEP_SELECTION -> completion = null
            distance == threshold && completion == null -> completion = Any()
        }
    }

    fun begin() {
        completion = null
    }

    fun confirm() {
        confirmed = completion != null
    }

    fun reset() {
        distance = 0f
        confirmed = false
    }

    fun cancel() {
        completion = null
        reset()
    }
}

@Composable
internal fun PullForSettings(
    grid: LazyGridState,
    enabled: Boolean,
    resultLabelInset: Dp,
    keyboardDismissal: SearchImeDismissal,
    onDragStart: () -> Unit,
    onOpenSettings: () -> Unit,
    content: @Composable (Modifier, (@Composable () -> Unit)?) -> Unit,
) {
    val threshold = with(LocalDensity.current) { SettingsPullThreshold.toPx() }
    val state = remember(grid, threshold) { SettingsPullState(threshold = threshold) }
    val latestOnOpenSettings by rememberUpdatedState(onOpenSettings)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val label = stringResource(R.string.settings_open)
    val animated = animationsEnabled(AnimationType.PANELS)
    val revealDistance = if (animated) settingsRevealDistance(state.distance).value else state.distance
    var frame by remember(state) { mutableStateOf(PullRestFrame) }
    var settledCompletion by remember(state) { mutableStateOf<Any?>(null) }
    LaunchedEffect(state, state.completion, animated) {
        val completion = state.completion
        if (animated) {
            animateSettingsPulse(start = frame, completed = completion != null) { frame = it }
        } else {
            frame = PullRestFrame
        }
        settledCompletion = completion
    }
    LaunchedEffect(state, enabled, state.confirmed, settledCompletion) {
        if (enabled && state.confirmed && settledCompletion != null &&
            settledCompletion === state.completion
        ) {
            state.reset()
            keyboardDismissal.cancel()
            latestOnOpenSettings()
        }
    }
    val gesture = if (enabled) {
        Modifier
            .pointerInput(grid, state, keyboardDismissal) {
                var keyboardDrag: SearchImeDrag? = null
                try {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        val canStartSettingsPull = !state.confirmed && !grid.canScrollBackward && !grid.isScrollInProgress
                        val slop = viewConfiguration.touchSlop
                        var dragging = false
                        val velocity = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
                        while (true) {
                            val changes = awaitPointerEvent(pass = PointerEventPass.Initial).changes
                            val pointer = changes.firstOrNull { it.id == down.id }
                            if (pointer == null || pointer.isConsumed ||
                                changes.any { it.id != down.id && it.pressed }
                            ) {
                                break
                            }
                            val displacement = pointer.position - down.position
                            velocity.addPosition(pointer.uptimeMillis, pointer.position)
                            if (!pointer.pressed) {
                                if (dragging) {
                                    pointer.consume()
                                    val ime = keyboardDrag
                                    if (ime != null) {
                                        ime.release(downwardVelocity = velocity.calculateVelocity().y)
                                    } else {
                                        state.confirm()
                                    }
                                }
                                break
                            }
                            val starting = !dragging
                            if (starting) {
                                if (maxOf(abs(displacement.x), abs(displacement.y)) <= slop) continue
                                when {
                                    displacement.y > abs(displacement.x) -> keyboardDrag = keyboardDismissal.begin() ?: break

                                    displacement.y < -abs(displacement.x) && canStartSettingsPull &&
                                        !grid.canScrollBackward -> state.begin()

                                    else -> break
                                }
                                dragging = true
                                latestOnDragStart()
                            }
                            val ime = keyboardDrag
                            if (ime != null) {
                                ime.moveTo(displacement.y - slop)
                            } else {
                                val delta = if (starting) -displacement.y - slop else pointer.previousPosition.y - pointer.position.y
                                state.dragBy(pixels = delta)
                            }
                            pointer.consume()
                        }
                        keyboardDrag?.cancel()
                        keyboardDrag = null
                        if (!state.confirmed) state.cancel()
                    }
                } finally {
                    keyboardDrag?.cancel()
                    state.reset()
                }
            }.semantics {
                customActions = listOf(
                    CustomAccessibilityAction(label) {
                        keyboardDismissal.cancel()
                        latestOnOpenSettings()
                        true
                    },
                )
            }
    } else {
        Modifier
    }
    val panelVisible = revealDistance > 0f || state.distance > 0f
    TrackLayoutReflow(running = panelVisible || keyboardDismissal.isRunning)
    val indicator: (@Composable () -> Unit)? = if (panelVisible) {
        {
            val revealedFraction = (revealDistance / (threshold * SETTINGS_PANEL_FULL_REVEAL)).coerceAtMost(1f)
            SettingsPullIndicator(
                progress = if (state.distance > 0f || state.completion != null) state.progress else revealDistance / threshold,
                frame = { frame },
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (revealedFraction < 1f) Modifier.clipToBounds() else Modifier)
                    .layout { measurable, constraints ->
                        val panel = measurable.measure(constraints)
                        layout(panel.width, (panel.height * revealedFraction).roundToInt()) {
                            panel.placeRelative(x = 0, y = 0)
                        }
                    }.padding(bottom = AppDimensions.SearchResultGap + resultLabelInset),
            )
        }
    } else {
        null
    }
    content(gesture, indicator)
}
