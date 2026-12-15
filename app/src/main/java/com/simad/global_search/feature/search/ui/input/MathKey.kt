package com.simad.global_search.feature.search.ui.input

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.ui.components.animatedGroupedRowShape
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.animationsEnabled

@Composable
internal fun MathKey(
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val appearance = animateMathKeyAppearance(shape = shape, selected = selected == true, colors = MaterialTheme.colorScheme)
    val action = if (selected == null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier.toggleable(value = selected, role = Role.Button, onValueChange = { onClick() })
    }
    Surface(
        modifier = modifier.clip(appearance.shape).then(action),
        shape = appearance.shape,
        color = appearance.background,
        contentColor = appearance.foreground,
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                .padding(horizontal = AppDimensions.MathKeyGap, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

private data class BlendCorner(
    val restingSize: CornerSize,
    val fraction: Float,
) : CornerSize {
    override fun toPx(
        shapeSize: Size,
        density: Density,
    ): Float {
        val round = shapeSize.minDimension / 2
        val resting = restingSize.toPx(shapeSize, density)
        return resting + (round - resting) * fraction
    }
}

internal data class MathKeyAppearance(
    val shape: RoundedCornerShape,
    val background: Color,
    val foreground: Color,
)

@Composable
internal fun animateMathKeyAppearance(
    shape: RoundedCornerShape,
    selected: Boolean,
    colors: ColorScheme,
): MathKeyAppearance {
    val animated = animationsEnabled(AnimationType.PANELS)
    val restingShape = animatedGroupedRowShape(shape = shape, type = AnimationType.PANELS)
    if (!animated) {
        return MathKeyAppearance(
            shape = if (selected) RoundedCornerShape(percent = 50) else restingShape,
            background = if (selected) colors.primaryContainer else colors.surfaceContainer,
            foreground = if (selected) colors.onPrimaryContainer else colors.onSurface,
        )
    }
    val selection = updateTransition(targetState = selected, label = "mathKeySelection")
    val fraction by selection.animateFloat(
        transitionSpec = { AppMotion.spatial() },
        label = "mathKeyCorners",
    ) {
        if (it) 1f else 0f
    }
    val background by selection.animateColor(transitionSpec = {
        AppMotion.spatial()
    }, label = "mathKeyBackground") {
        if (it) colors.primaryContainer else colors.surfaceContainer
    }
    val foreground by selection.animateColor(transitionSpec = {
        AppMotion.spatial()
    }, label = "mathKeyContent") {
        if (it) colors.onPrimaryContainer else colors.onSurface
    }
    val animatedShape = RoundedCornerShape(
        topStart = BlendCorner(restingSize = restingShape.topStart, fraction = fraction),
        topEnd = BlendCorner(restingSize = restingShape.topEnd, fraction = fraction),
        bottomEnd = BlendCorner(restingSize = restingShape.bottomEnd, fraction = fraction),
        bottomStart = BlendCorner(restingSize = restingShape.bottomStart, fraction = fraction),
    )
    return MathKeyAppearance(shape = animatedShape, background = background, foreground = foreground)
}
