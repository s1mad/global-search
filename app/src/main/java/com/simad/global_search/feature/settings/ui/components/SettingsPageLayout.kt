package com.simad.global_search.feature.settings.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simad.global_search.R
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.AppSymbol
import com.simad.global_search.ui.components.inputBottomInsets
import com.simad.global_search.ui.theme.AppDimensions

@Composable
internal fun SettingsPageLayout(
    title: String,
    onBack: () -> Unit,
    inputPage: Boolean = false,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .semantics { paneTitle = title }
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(safeInsets.only(WindowInsetsSides.Horizontal))
            .then(if (inputPage) Modifier.inputBottomInsets() else Modifier.imePadding()),
    ) {
        SettingsHeader(
            title = title,
            onBack = onBack,
            actions = actions,
            modifier = Modifier
                .windowInsetsPadding(safeInsets.only(WindowInsetsSides.Top))
                .padding(horizontal = AppDimensions.SettingsSideInset),
        )
        content()
    }
}

@Composable
fun SettingsHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconButton(onClick = onBack) {
            AppSymbol(
                painter = painterResource(R.drawable.symbol_arrow_back),
                contentDescription = stringResource(R.string.back),
            )
        }
        AnimatedText(
            text = title,
            modifier = Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 22.sp,
                lineHeight = 30.sp,
            ),
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}
