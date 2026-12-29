package com.simad.global_search.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import com.simad.global_search.R
import com.simad.global_search.presentation.ServiceArtwork
import com.simad.global_search.presentation.ServiceIcon
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.theme.AppDimensions
import com.simad.global_search.ui.theme.searchResultColor

internal fun ServiceArtwork.background(colors: ColorScheme) = if (component == null) colors.surfaceContainerHigh else colors.searchResultColor()

@Composable
internal fun SearchServiceIcon(
    artwork: ServiceArtwork,
    size: Dp,
    modifier: Modifier = Modifier,
    appIcon: ImageBitmap? = null,
    websiteIcon: Bitmap? = null,
) = SearchServiceIcon(
    artwork = artwork,
    size = size,
    shape = appTileIconShape(size),
    settingsBadge = false,
    modifier = modifier,
    appIcon = appIcon,
    websiteIcon = websiteIcon,
)

@Composable
internal fun SearchServiceBadge(
    icon: ServiceIcon,
    modifier: Modifier = Modifier,
) = SearchServiceIcon(
    artwork = icon.artwork,
    modifier = modifier,
    websiteIcon = icon.websiteIcon,
    size = scaledIconSize(AppDimensions.SearchServiceBadgeSize, AppDimensions.BadgeSize),
    shape = RoundedCornerShape(AppDimensions.SearchServiceBadgeCorner),
    settingsBadge = true,
)

@Composable
private fun SearchServiceIcon(
    artwork: ServiceArtwork,
    size: Dp,
    shape: Shape,
    settingsBadge: Boolean,
    modifier: Modifier = Modifier,
    appIcon: ImageBitmap? = null,
    websiteIcon: Bitmap? = null,
) {
    when {
        artwork.component != null -> {
            if (appIcon != null) {
                AppIconArtwork(bitmap = appIcon, size = size, modifier = modifier, shape = shape)
            } else {
                key(artwork.component) {
                    AppIcon(component = artwork.component, size = size, modifier = modifier, shape = shape)
                }
            }
        }

        artwork.brand != null -> {
            Image(
                painter = painterResource(artwork.brand.image),
                contentDescription = null,
                modifier = modifier.size(size).clip(shape),
            )
        }

        else -> {
            val label = artwork.label(LocalConfiguration.current.locales[0].language)
            Surface(
                modifier = modifier,
                shape = shape,
                color = if (settingsBadge) MaterialTheme.colorScheme.primaryContainer else artwork.background(MaterialTheme.colorScheme),
                contentColor = if (settingsBadge) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                    when {
                        websiteIcon != null -> {
                            val favicon = remember(websiteIcon) { websiteIcon.asImageBitmap() }
                            Image(bitmap = favicon, contentDescription = null, modifier = Modifier.size(size).padding(size / 6))
                        }

                        label != null -> {
                            AnimatedText(
                                text = label,
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = with(LocalDensity.current) { (size / 2).toSp() }, lineHeight = 1.2.em, fontWeight = FontWeight.SemiBold),
                            )
                        }

                        else -> {
                            Icon(painter = painterResource(R.drawable.symbol_public), contentDescription = null, modifier = Modifier.size(size * 0.58f))
                        }
                    }
                }
            }
        }
    }
}
