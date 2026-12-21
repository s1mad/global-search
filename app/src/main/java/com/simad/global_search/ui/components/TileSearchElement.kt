package com.simad.global_search.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.LocalIconSize
import com.simad.global_search.ui.theme.animationsEnabled
import androidx.compose.ui.semantics.selected as semanticsSelected
import androidx.compose.ui.text.font.lerp as lerpWeight

private val IconTileLabelSize = 12.sp
private val IconTileLineHeight = (16f / 12f).em

internal fun iconTileSize(
    width: Dp,
    preferredSize: Dp,
): Dp = (width - AppDimensions.IconTileGap).coerceIn(0.dp, preferredSize)

internal fun Density.iconTileLineHeight(): Dp = IconTileLabelSize.toDp() * IconTileLineHeight.value

private fun Density.iconTileLabelHeight(): Dp = (iconTileLineHeight() + AppDimensions.ItemGap).coerceAtLeast(AppDimensions.IconTileLabelHeight)

internal fun Density.iconTileHeight(iconSize: Dp): Dp = iconSize + iconTileLabelHeight() + AppDimensions.ItemGap + AppDimensions.IconTileBottomInset

@Composable
internal fun TileSearchElement(
    title: String,
    selected: Boolean = false,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    titleCrossfadeKey: Any? = null,
    icon: @Composable (size: Dp) -> Unit,
) {
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val action = if (onClick == null) {
        Modifier
    } else {
        Modifier
            .combinedClickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            ).semantics { semanticsSelected = selected }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val size = iconTileSize(width = maxWidth, preferredSize = LocalIconSize.current.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(density.iconTileHeight(iconSize = size))
                .then(action)
                .padding(bottom = AppDimensions.IconTileBottomInset),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppDimensions.ItemGap, Alignment.Top),
        ) {
            icon(size)
            val target = if (selected) 1f else 0f
            val selection = if (animationsEnabled(AnimationType.SEARCH_RESULTS)) {
                animateFloatAsState(target, AppMotion.spatial(), label = "tile selection").value
            } else {
                target
            }
            AnimatedText(
                text = title,
                crossfadeKey = titleCrossfadeKey,
                modifier = Modifier.fillMaxWidth().height(density.iconTileLabelHeight()).padding(top = AppDimensions.ItemGap),
                style = MaterialTheme.typography.labelMedium.copy(
                    lineHeight = IconTileLineHeight,
                    fontSize = IconTileLabelSize,
                    fontWeight = lerpWeight(FontWeight.Medium, FontWeight.SemiBold, selection),
                    letterSpacing = 0.sp,
                ),
                color = lerp(colors.onSurface, colors.primary, selection),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
