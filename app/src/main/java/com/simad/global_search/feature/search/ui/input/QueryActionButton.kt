package com.simad.global_search.feature.search.ui.input

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.components.scaledIconSize
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.animationsEnabled

@Composable
internal fun QueryActionButton(
    undo: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier,
) {
    val description = stringResource(if (undo) R.string.undo_clear_query else R.string.clear_query)
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    if (!animationsEnabled(AnimationType.PANELS)) {
        if (onClick != null) {
            IconButton(modifier = modifier, onClick = onClick) {
                AppSymbol(
                    painter = painterResource(if (undo) R.drawable.symbol_undo else R.drawable.symbol_close),
                    contentDescription = description,
                    tint = color,
                )
            }
        }
        return
    }
    val visible = onClick != null
    val visibility by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(if (visible) 180 else 140, easing = AppMotion.spatialEasing),
    )
    if (!visible && visibility == 0f) return
    val target = if (undo) 1f else 0f
    val morph = remember { Animatable(target) }
    LaunchedEffect(visible, target) {
        if (visible) morph.animateTo(target, AppMotion.spatial())
    }
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    val path = remember { Path() }
    val stroke = remember { Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    IconButton(
        modifier = modifier.then(if (visible) Modifier.semantics { contentDescription = description } else Modifier.clearAndSetSemantics {}),
        enabled = visible,
        onClick = { onClick?.invoke() },
    ) {
        Canvas(
            modifier = Modifier.size(scaledIconSize()).graphicsLayer {
                alpha = visibility
                scaleY = 0.65f + 0.35f * visibility
                scaleX = if (mirrored) -scaleY else scaleY
            },
        ) {
            val unit = size.minDimension / 24f
            scale(unit, pivot = Offset.Zero) {
                path.queryAction(morph.value)
                drawPath(path, color, style = stroke)
            }
        }
    }
}

private fun Path.queryAction(progress: Float) {
    rewind()
    val x = lerp(12f, 4f, progress)
    val y = lerp(12f, 9f, progress)
    val arm = lerp(5.6f, 5f, progress)
    val remaining = 5.6f * (1f - progress)
    moveTo(x - remaining, y - remaining)
    lineTo(x, y)
    lineTo(x + arm, y + arm)
    moveTo(x - remaining, y + remaining)
    lineTo(x, y)
    lineTo(x + arm, y - arm)
    if (progress > 0f) {
        val end = x + 11f * progress
        val radius = 5f * progress
        moveTo(x, y)
        lineTo(end, y)
        arcTo(Rect(Offset(end, y + radius), radius), -90f, 180f, false)
        lineTo(end - 7f * progress, y + radius * 2)
    }
}
