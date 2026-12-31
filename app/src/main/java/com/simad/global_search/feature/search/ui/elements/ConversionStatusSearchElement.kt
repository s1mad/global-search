package com.simad.global_search.feature.search.ui.elements

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.feature.search.presentation.SearchConversionStatus
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.animationsEnabled
import com.simad.global_search.ui.withCompactLineSpacing

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ConversionStatusSearchElement(
    status: SearchConversionStatus,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(AppDimensions.ActionOuterCorner)
    Surface(
        modifier = modifier
            .then(if (selected == null) Modifier else Modifier.semantics { this.selected = selected })
            .fillMaxWidth()
            .clip(shape)
            .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)),
        shape = shape,
        color = if (status.loading) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.errorContainer,
        contentColor = if (status.loading) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier.heightIn(min = AppDimensions.ActionMinHeight).padding(horizontal = AppDimensions.CardInset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.CardInset),
        ) {
            if (status.loading && animationsEnabled(AnimationType.TEXT)) {
                ContainedLoadingIndicator(modifier = Modifier.size(24.dp))
            } else {
                AppSymbol(painter = painterResource(R.drawable.symbol_info), contentDescription = null)
            }
            ResultTextSpacing(
                title = status.title,
                titleStyle = MaterialTheme.typography.bodyMedium,
                availableHeight = AppDimensions.ActionMinHeight,
                details = listOfNotNull(status.detail),
                detailStyle = MaterialTheme.typography.bodySmall,
            ) { tight ->
                Column {
                    AnimatedText(text = status.title, style = MaterialTheme.typography.bodyMedium.withCompactLineSpacing(tight))
                    status.detail?.let { AnimatedText(text = it, style = MaterialTheme.typography.bodySmall.withCompactLineSpacing(tight)) }
                }
            }
        }
    }
}
