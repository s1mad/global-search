package com.simad.global_search.feature.search.ui.animations

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.TrackLayoutReflow
import com.simad.global_search.ui.theme.animationsEnabled

@Composable
internal fun rememberExpressionReveal(hasAnswer: Boolean): Float {
    if (!animationsEnabled(AnimationType.TEXT)) return if (hasAnswer) 1f else 0f
    val join = updateTransition(
        targetState = hasAnswer,
        label = "Expression and answer",
    )
    val reveal by join.animateFloat(
        transitionSpec = { tween(durationMillis = AppMotion.SPATIAL_DURATION, easing = LinearEasing) },
        label = "Answer reveal",
    ) {
        if (it) 1f else 0f
    }
    TrackLayoutReflow(running = join.isRunning || join.currentState != join.targetState)
    return reveal
}

internal data class ExpressionConnection(
    val answerHeight: Float,
    val fieldBottomCorner: Dp,
    val answerTopCorner: Dp,
    val gap: Dp,
    val separation: Float,
)

internal fun expressionConnection(reveal: Float): ExpressionConnection {
    val inner = AppDimensions.GroupInnerCorner
    val separation = expressionStage(fraction = reveal, start = 0.84f, end = 1f)
    val joint = inner * expressionStage(fraction = reveal, start = 0.66f, end = 0.84f)
    return ExpressionConnection(
        answerHeight = expressionStage(fraction = reveal, start = 0f, end = 0.66f),
        fieldBottomCorner = joint,
        answerTopCorner = joint,
        gap = AppDimensions.ItemGap * separation,
        separation = separation,
    )
}

private fun expressionStage(
    fraction: Float,
    start: Float,
    end: Float,
): Float = AppMotion.spatialEasing.transform(((fraction - start) / (end - start)).coerceIn(0f, 1f))
