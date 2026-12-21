package com.simad.global_search.feature.search.ui.elements

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.feature.search.ui.animations.SettingsPulseFrame
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.scaledIconSize
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.LocalIconSize
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun SettingsPullIndicator(
    progress: Float,
    frame: () -> SettingsPulseFrame,
    modifier: Modifier = Modifier,
) {
    val iconSize = scaledIconSize(LocalIconSize.current.dp, LocalIconSize.current.dp + AppDimensions.CardInset)
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier.size(iconSize).graphicsLayer {
                val scale = frame().scale
                scaleX = scale
                scaleY = scale
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier.matchParentSize().semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(current = progress, range = 0f..1f)
                },
            ) {
                val amplitude = 2.dp.toPx() * frame().amplitude
                val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                val radius = size.minDimension / 2f - 4.dp.toPx()
                drawCircle(color = colors.surfaceContainerHigh)
                val diameter = Size(radius * 2f, radius * 2f)
                val bounds = center - Offset(radius, radius)
                val remaining = (1f - progress) * 360f
                if (remaining > 12f) {
                    drawArc(
                        color = colors.outlineVariant,
                        startAngle = -90f + progress * 360f + 6f,
                        sweepAngle = remaining - 12f,
                        useCenter = false,
                        topLeft = bounds,
                        size = diameter,
                        style = stroke,
                    )
                }
                if (progress == 1f && amplitude == 0f) {
                    drawCircle(color = colors.primary, radius = radius, style = stroke)
                } else if (amplitude == 0f) {
                    drawArc(
                        color = colors.primary,
                        startAngle = -90f,
                        sweepAngle = progress * 360f,
                        useCenter = false,
                        topLeft = bounds,
                        size = diameter,
                        style = stroke,
                    )
                } else {
                    val path = Path()
                    val steps = ceil(progress * 144).toInt().coerceAtLeast(1)
                    for (step in 0..steps) {
                        val angle = 2 * PI * progress * step / steps
                        val wave = radius + amplitude * sin(angle * 8).toFloat()
                        val x = center.x + wave * sin(angle).toFloat()
                        val y = center.y - wave * cos(angle).toFloat()
                        if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    if (progress == 1f) path.close()
                    drawPath(path = path, color = colors.primary, style = stroke)
                }
            }
            Icon(
                painter = painterResource(R.drawable.symbol_settings),
                contentDescription = null,
                modifier = Modifier.size(iconSize * 0.52f),
                tint = colors.primary,
            )
        }
        AnimatedText(
            text = stringResource(R.string.settings_pull_open),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurface,
        )
    }
}
