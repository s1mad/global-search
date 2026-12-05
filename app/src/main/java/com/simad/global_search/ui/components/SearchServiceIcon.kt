package com.simad.global_search.ui.components

import android.content.ComponentName
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.simad.global_search.R
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.LocalIconCornerRadius
import java.util.Locale

internal data class SearchServiceArtwork(
    val brand: Int?,
    val component: ComponentName?,
    val label: String?,
) {
    fun background(colors: ColorScheme): Color = if (brand != null) Color(0xFFF4F4F4) else colors.surfaceContainerHigh
}

@Composable
internal fun rememberSearchServiceArtwork(service: SearchService?): SearchServiceArtwork {
    val destination = service?.destination
    val badge = service?.badge
    return remember(destination, badge) {
        val brand = destination?.brandIcon()
        val component = (destination as? SearchServiceDestination.App)?.componentId?.let(ComponentName::unflattenFromString)
        val label = badge?.takeIf { brand == null && component == null && it.isNotBlank() }
        SearchServiceArtwork(brand, component, label)
    }
}

@Composable
internal fun SearchServiceIcon(
    service: SearchService?,
    size: Dp,
) = SearchServiceIcon(artwork = rememberSearchServiceArtwork(service), size = size)

@Composable
internal fun SearchServiceIcon(
    artwork: SearchServiceArtwork,
    size: Dp,
    modifier: Modifier = Modifier,
    appIcon: ImageBitmap? = null,
) = SearchServiceIcon(artwork = artwork, size = size, badgeTitle = null, modifier = modifier, appIcon = appIcon)

@Composable
internal fun SearchServiceBadge(
    service: SearchService,
    title: String,
) = SearchServiceIcon(artwork = rememberSearchServiceArtwork(service), size = AppDimensions.SearchServiceBadgeSize, badgeTitle = title)

@Composable
private fun SearchServiceIcon(
    artwork: SearchServiceArtwork,
    size: Dp,
    badgeTitle: String?,
    modifier: Modifier = Modifier,
    appIcon: ImageBitmap? = null,
) {
    val themedBadge = badgeTitle != null
    val (brand, component, badge) = artwork
    val corner = if (themedBadge) AppDimensions.SearchServiceBadgeCorner else LocalIconCornerRadius.current.dp
    val colors = MaterialTheme.colorScheme
    val background = if (themedBadge) colors.primaryContainer else artwork.background(colors)
    val foreground = if (themedBadge) colors.onPrimaryContainer else colors.onSurfaceVariant
    val label = badge ?: badgeTitle?.firstOrNull(Char::isLetterOrDigit)?.uppercase()
    Surface(modifier = modifier, shape = RoundedCornerShape(corner), color = background, contentColor = foreground) {
        Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
            val markSize = if (themedBadge) AppDimensions.SearchServiceArtworkSize else size * 0.64f
            when {
                brand != null -> {
                    val artwork = Modifier.size(markSize)
                    Image(
                        painter = painterResource(brand),
                        contentDescription = null,
                        modifier = if (brand == R.drawable.search_brand_yandex) artwork.clip(RoundedCornerShape(corner * 0.64f)) else artwork,
                    )
                }

                component != null -> {
                    if (appIcon != null) {
                        AppIconArtwork(bitmap = appIcon, size = markSize, modifier = Modifier)
                    } else {
                        AppIcon(component = component, size = markSize)
                    }
                }

                label != null -> {
                    val typography = MaterialTheme.typography
                    AnimatedText(
                        text = label,
                        style = when {
                            themedBadge -> typography.titleLarge.copy(fontWeight = FontWeight.Medium)
                            size >= 48.dp -> typography.headlineSmall
                            else -> typography.labelLarge
                        },
                    )
                }

                themedBadge -> {
                    Icon(painter = painterResource(R.drawable.symbol_open_in_new), contentDescription = null)
                }

                else -> {
                    Icon(painter = painterResource(R.drawable.symbol_public), contentDescription = null, modifier = Modifier.size(markSize))
                }
            }
        }
    }
}

private fun SearchServiceDestination.brandIcon(): Int? = when (this) {
    SearchServiceDestination.ChatGpt -> R.drawable.search_brand_chatgpt

    is SearchServiceDestination.App -> null

    is SearchServiceDestination.Url -> when (
        template
            .toUri()
            .host
            ?.lowercase(Locale.ROOT)
            ?.removePrefix("www.")
    ) {
        "google.com", "google.ru" -> R.drawable.search_brand_google
        "yandex.ru", "yandex.com", "ya.ru" -> R.drawable.search_brand_yandex
        "duckduckgo.com" -> R.drawable.search_brand_duckduckgo
        "bing.com" -> R.drawable.search_brand_bing
        "play.google.com" -> R.drawable.search_brand_play
        "rustore.ru" -> R.drawable.search_brand_rustore
        "chatgpt.com" -> R.drawable.search_brand_chatgpt
        "search.brave.com" -> R.drawable.search_brand_brave
        "youtube.com", "m.youtube.com" -> R.drawable.search_brand_youtube
        "wikipedia.org", "en.wikipedia.org", "ru.wikipedia.org" -> R.drawable.search_brand_wikipedia
        "github.com" -> R.drawable.search_brand_github
        "ecosia.org" -> R.drawable.search_brand_ecosia
        "startpage.com" -> R.drawable.search_brand_startpage
        else -> null
    }
}
