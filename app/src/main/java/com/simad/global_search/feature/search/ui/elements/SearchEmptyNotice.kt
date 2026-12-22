package com.simad.global_search.feature.search.ui.elements

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.scaledIconSize
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.MotionCrossfade
import com.simad.global_search.ui.withCompactLineSpacing
import kotlinx.coroutines.delay

private const val SEARCH_NOTICE_DELAY_MS = 120L

@Composable
internal fun SearchEmptyNotice(
    @StringRes message: Int?,
    modifier: Modifier = Modifier,
) {
    val target = if (message == R.string.search_in_progress) {
        var visible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(SEARCH_NOTICE_DELAY_MS)
            visible = true
        }
        message.takeIf { visible }
    } else {
        message
    }
    MotionCrossfade(
        type = AnimationType.SEARCH_RESULTS,
        targetState = target,
        modifier = modifier,
        animationSpec = AppMotion.spatial(),
        label = "SearchEmptyNotice",
    ) { current ->
        if (current != null) {
            EmptyNoticeContent(current, if (current == target) Modifier else Modifier.clearAndSetSemantics {})
        }
    }
}

@Composable
private fun EmptyNoticeContent(
    @StringRes message: Int,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val iconSize = scaledIconSize(AppDimensions.SearchEmptyIconSize, AppDimensions.SearchEmptyHeight)
    Column(
        modifier = modifier.fillMaxWidth().heightIn(min = AppDimensions.SearchEmptyHeight).padding(horizontal = AppDimensions.ScreenInset),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SearchEmptyContentGap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(if (message == R.string.search_in_progress) R.drawable.symbol_playlist_search else R.drawable.symbol_playlist_remove),
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = colors.onSurfaceVariant,
        )
        val text = stringResource(message)
        val style = MaterialTheme.typography.bodyLarge
        ResultTextSpacing(
            title = text,
            titleStyle = style,
            availableHeight = AppDimensions.SearchEmptyHeight - AppDimensions.SearchEmptyContentGap - iconSize,
        ) { tight ->
            AnimatedText(
                text = text,
                modifier = if (message == R.string.search_in_progress) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = style.withCompactLineSpacing(tight),
                color = colors.onSurface,
                textAlign = TextAlign.Center,
            )
        }
    }
}
