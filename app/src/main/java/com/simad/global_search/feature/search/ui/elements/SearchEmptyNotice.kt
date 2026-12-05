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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.simad.global_search.R
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun SearchEmptyNotice(
    @StringRes message: Int,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth().heightIn(min = AppDimensions.SearchEmptyHeight).padding(horizontal = AppDimensions.ScreenInset),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SearchEmptyContentGap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(R.drawable.symbol_playlist_remove),
            contentDescription = null,
            modifier = Modifier.size(AppDimensions.SearchEmptyIconSize),
            tint = colors.onSurfaceVariant,
        )
        AnimatedText(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}
