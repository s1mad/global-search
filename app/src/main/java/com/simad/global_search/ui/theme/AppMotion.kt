package com.simad.global_search.ui.theme

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.simad.global_search.core.settings.AnimationType

internal object AppMotion {
    const val SPATIAL_DURATION = 240
    val settingsDragScrollSpeed = 640.dp
    const val REFLOW_STIFFNESS = Spring.StiffnessMedium
    const val SEARCH_QUERY_REFLOW_STIFFNESS = 6000f
    const val APP_TILE_REVEAL_SCALE = 0.89f
    const val APP_TILE_REPLACEMENT_VELOCITY = -6f
    private val searchRevealEasing = CubicBezierEasing(0.26f, 0.26f, 0.38f, 1f)
    val spatialEasing = FastOutSlowInEasing

    fun <T> spatial(): FiniteAnimationSpec<T> = tween(durationMillis = SPATIAL_DURATION, easing = spatialEasing)

    fun searchRevealStep(
        fraction: Float,
        elapsedNanos: Long,
        durationScale: Float,
    ): Float {
        if (durationScale <= 0f) return 1f
        val step = elapsedNanos.coerceIn(0L, 32_000_000L) / (280_000_000f * durationScale)
        return (fraction + step).coerceAtMost(1f)
    }

    fun searchReveal(fraction: Float): Float = searchRevealEasing.transform(fraction)

    fun searchSplashExit(progress: Float): Float = (progress / 0.45f).coerceIn(0f, 1f)

    fun searchWaveRadius(progress: Float): Float = 0.28f + 0.62f * progress

    fun searchWaveEdge(progress: Float): Float = progress * (0.35f + 0.65f * progress)

    fun editorResize(): FiniteAnimationSpec<IntSize> = tween(durationMillis = 168, easing = LinearOutSlowInEasing)

    fun <T> reflow(
        visibilityThreshold: T,
        stiffness: Float,
    ): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = stiffness,
        visibilityThreshold = visibilityThreshold,
    )

    fun appTileReveal(): FiniteAnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMedium,
        visibilityThreshold = 0.001f,
    )
}

internal class LayoutReflow {
    private val active = mutableStateMapOf<Any, Unit>()

    val isRunning: Boolean get() = active.isNotEmpty()

    fun update(
        key: Any,
        running: Boolean,
    ) {
        if (running) active[key] = Unit else active.remove(key)
    }
}

internal val LocalLayoutReflow = staticCompositionLocalOf<LayoutReflow?> { null }

@Composable
internal fun MotionBox(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val reflow = remember { LayoutReflow() }
    CompositionLocalProvider(LocalLayoutReflow provides reflow) {
        Box(modifier = modifier, content = content)
    }
}

@Composable
internal fun TrackLayoutReflow(running: Boolean) {
    val reflow = LocalLayoutReflow.current ?: return
    val key = remember { Any() }
    DisposableEffect(reflow, key) {
        onDispose { reflow.update(key = key, running = false) }
    }
    SideEffect { reflow.update(key = key, running = running) }
}

@Composable
internal fun rememberLayoutVisibility(visible: Boolean): MutableTransitionState<Boolean> {
    val animated = animationsEnabled(AnimationType.PANELS)
    val stableVisibility = if (animated) null else visible
    val transition = remember(animated, stableVisibility) { MutableTransitionState(visible) }
    transition.targetState = visible
    TrackLayoutReflow(running = !transition.isIdle)
    return transition
}

private class ResizeObservation(private val reflow: LayoutReflow?) {
    var visual: IntSize? = null
        set(value) {
            field = value
            update()
        }
    var target: IntSize? = null
        set(value) {
            field = value
            update()
        }

    private fun update() {
        reflow?.update(key = this, running = visual != null && target != null && visual != target)
    }

    fun clear() {
        reflow?.update(key = this, running = false)
    }
}

@Composable
internal fun Modifier.animateLayoutSize(
    alignment: Alignment,
    animationSpec: FiniteAnimationSpec<IntSize> = AppMotion.spatial(),
    type: AnimationType = AnimationType.PANELS,
): Modifier {
    if (!animationsEnabled(type)) return this
    val reflow = LocalLayoutReflow.current
    val observation = remember(reflow) { ResizeObservation(reflow = reflow) }
    DisposableEffect(observation) {
        onDispose { observation.clear() }
    }
    return onSizeChanged { observation.visual = it }
        .animateContentSize(animationSpec = animationSpec, alignment = alignment)
        .onSizeChanged { observation.target = it }
}
