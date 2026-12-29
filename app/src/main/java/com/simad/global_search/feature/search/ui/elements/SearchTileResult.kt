package com.simad.global_search.feature.search.ui.elements

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.simad.global_search.R
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.feature.search.model.ResultChoice
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.selection
import com.simad.global_search.feature.search.presentation.SearchResultCard
import com.simad.global_search.feature.search.ui.animations.LocalSearchTileReplacement
import com.simad.global_search.platform.AppIcons
import com.simad.global_search.platform.SearchBrowser
import com.simad.global_search.presentation.ServiceArtwork
import com.simad.global_search.presentation.ServiceIcon
import com.simad.global_search.ui.components.AppIcon
import com.simad.global_search.ui.components.ContextMenuDialog
import com.simad.global_search.ui.components.ContextMenuOption
import com.simad.global_search.ui.components.SearchServiceBadge
import com.simad.global_search.ui.components.SearchServiceIcon
import com.simad.global_search.ui.components.TileSearchElement
import com.simad.global_search.ui.components.background
import com.simad.global_search.ui.components.scaledIconSize
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.LocalIconGeneration
import com.simad.global_search.ui.theme.animationsEnabled

@Composable
internal fun SearchAppTile(
    result: SearchResult,
    app: SearchResultCard.App,
    selected: Boolean,
    actions: SearchResultActions,
    resultQuery: String?,
) {
    var expanded by remember(app.component) { mutableStateOf(false) }
    TileSearchElement(
        title = result.title,
        selected = selected,
        titleCrossfadeKey = resultQuery,
        icon = { size -> SearchAppArtwork(component = app.component, size = size) },
        onClick = { actions.execute(result.selection()) },
        onLongClick = { expanded = true },
        onLongClickLabel = stringResource(R.string.app_actions),
    )
    key(app.component) {
        ContextMenuDialog(
            expanded = expanded,
            options = listOf(
                ContextMenuOption(title = stringResource(R.string.app_info), icon = R.drawable.symbol_settings) {
                    actions.appInfo(app.component)
                },
                ContextMenuOption(title = stringResource(R.string.add_to_home_screen), icon = R.drawable.symbol_add_to_home_screen) {
                    actions.shortcut(app.component, result.title)
                },
                ContextMenuOption(title = stringResource(R.string.alternative_names), icon = R.drawable.symbol_edit) {
                    actions.aliases(app.aliases)
                },
            ),
            onDismiss = { expanded = false },
            title = result.title,
            titleLeading = {
                SearchServiceBadge(
                    icon = ServiceIcon(artwork = ServiceArtwork(component = app.component), websiteIcon = null),
                    modifier = Modifier.heightIn(min = AppDimensions.GroupedLinkMinHeight - AppDimensions.CardInset * 2).wrapContentHeight(),
                )
            },
        )
    }
}

@Composable
internal fun SearchWebTile(
    result: SearchResult,
    web: SearchResultCard.Web,
    selected: Boolean,
    actions: SearchResultActions,
    resultQuery: String?,
) {
    val title = web.titleFor(LocalConfiguration.current.locales[0].language)
    val url = web.browserUrl
    val menuTitle = url?.let { stringResource(R.string.choose_browser) }
    var browsers by remember(url) { mutableStateOf(emptyList<SearchBrowser>()) }
    TileSearchElement(
        title = title,
        selected = selected,
        titleCrossfadeKey = resultQuery,
        icon = { size -> SearchWebArtwork(icon = web.icon, size = size) },
        onClick = { actions.execute(result.selection()) },
        onLongClick = url?.let { { browsers = actions.browsers(it) } },
        onLongClickLabel = menuTitle,
    )
    if (menuTitle != null) {
        ContextMenuDialog(
            expanded = browsers.isNotEmpty(),
            options = browsers.map { browser ->
                ContextMenuOption(
                    title = browser.label,
                    leadingIcon = { AppIcon(component = browser.component, size = scaledIconSize()) },
                ) { actions.execute(result.selection(ResultChoice.Browser(browser.component.packageName))) }
            },
            onDismiss = { browsers = emptyList() },
            title = menuTitle,
        )
    }
}

@Composable
private fun SearchWebArtwork(
    icon: ServiceIcon,
    size: Dp,
) {
    val serviceArtwork = icon.artwork
    if (!animationsEnabled(AnimationType.SEARCH_RESULTS)) {
        SearchServiceIcon(artwork = serviceArtwork, size = size, websiteIcon = icon.websiteIcon)
        return
    }
    val artwork = remember { TileArtworkBlend(serviceArtwork) }
    val iconGeneration = LocalIconGeneration.current
    if (artwork.layers.singleOrNull()?.key != serviceArtwork) {
        val ownPackage = LocalContext.current.packageName
        val colors = MaterialTheme.colorScheme
        val latestIconGeneration by rememberUpdatedState(iconGeneration)
        val onReplacement by rememberUpdatedState(LocalSearchTileReplacement.current)
        LaunchedEffect(artwork, serviceArtwork) {
            val incoming = serviceArtwork.component
                ?.takeUnless { it.packageName == ownPackage }
                ?.let(AppIcons::cached)
                ?.let { LoadedTileIcon(it, iconGeneration) }
            artwork.blendTo(serviceArtwork, incoming, latestIconGeneration, onReplacement) { key, loaded ->
                val background = loaded?.bitmap?.sampleBackground()?.takeIf { it.isSpecified } ?: key.background(colors)
                background.convert(ColorSpaces.Srgb)
            }
        }
    }
    TileArtworkLayers(artwork, size, iconGeneration) { key, loaded, blend ->
        val current = key == serviceArtwork
        var retainedWebsiteIcon by remember { mutableStateOf(icon.websiteIcon.takeIf { current }) }
        if (current) SideEffect { retainedWebsiteIcon = icon.websiteIcon }
        SearchServiceIcon(
            artwork = key,
            size = size,
            modifier = blend,
            appIcon = loaded?.image,
            websiteIcon = if (current) icon.websiteIcon else retainedWebsiteIcon,
        )
    }
}
