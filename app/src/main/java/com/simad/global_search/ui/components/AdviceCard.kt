package com.simad.global_search.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions

internal class AdviceAction(
    val label: String,
    val onClick: () -> Unit,
)

@Composable
internal fun AdviceCard(
    text: String,
    modifier: Modifier = Modifier,
    primary: AdviceAction? = null,
    secondary: AdviceAction? = null,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    var actionHeight by remember { mutableIntStateOf(0) }
    val color = MaterialTheme.colorScheme.surfaceContainer
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val bottom = if (primary == null) AppDimensions.GroupOuterCorner else AppDimensions.SettingsControlInset + (actionHeight / 2f).toDp()
                val shape = RoundedCornerShape(AppDimensions.GroupOuterCorner, AppDimensions.GroupOuterCorner, bottom, bottom)
                drawOutline(shape.createOutline(size, layoutDirection, this), color)
            }.padding(AppDimensions.SettingsControlInset),
    ) {
        AnimatedText(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = textColor,
            modifier = Modifier
                .padding(if (primary == null) AppDimensions.ScreenInset - AppDimensions.SettingsControlInset else AppDimensions.CardInset)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (primary != null) {
            AdviceActions(primary, secondary, Modifier.onSizeChanged { actionHeight = it.height })
        }
    }
}

@Composable
private fun AdviceActions(
    primary: AdviceAction,
    secondary: AdviceAction?,
    bottomModifier: Modifier,
) {
    val padding = PaddingValues(horizontal = AppDimensions.CardInset, vertical = AppDimensions.SettingsControlInset)
    val fullWidth = Modifier.fillMaxWidth().heightIn(min = AppDimensions.ActionMinHeight)
    if (secondary == null) {
        FilledTonalButton(
            onClick = primary.onClick,
            shape = CircleShape,
            modifier = fullWidth.then(bottomModifier),
            contentPadding = padding,
        ) {
            AnimatedText(primary.label, textAlign = TextAlign.Center)
        }
        return
    }

    val measurer = rememberTextMeasurer()
    BoxWithConstraints {
        val available = with(LocalDensity.current) {
            (constraints.maxWidth - AppDimensions.ItemGap.roundToPx()) / 2 - AppDimensions.CardInset.roundToPx() * 2
        }
        if (measurer.measure(primary.label, MaterialTheme.typography.labelLarge).size.width <= available &&
            measurer.measure(secondary.label, MaterialTheme.typography.labelLarge).size.width <= available
        ) {
            SettingsActions(
                secondary = secondary.label,
                primary = primary.label,
                onSecondary = secondary.onClick,
                onPrimary = primary.onClick,
                modifier = bottomModifier,
            )
        } else {
            val outer = CornerSize(50)
            val inner = CornerSize(AppDimensions.ActionInnerCorner)
            Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.ItemGap)) {
                FilledTonalButton(
                    onClick = secondary.onClick,
                    shape = RoundedCornerShape(outer, outer, inner, inner),
                    modifier = fullWidth,
                    contentPadding = padding,
                ) {
                    AnimatedText(secondary.label, textAlign = TextAlign.Center)
                }
                Button(
                    onClick = primary.onClick,
                    shape = RoundedCornerShape(inner, inner, outer, outer),
                    modifier = fullWidth.then(bottomModifier),
                    contentPadding = padding,
                ) {
                    AnimatedText(primary.label, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
