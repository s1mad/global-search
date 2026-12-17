package com.simad.global_search.feature.search.ui.elements

import android.content.ComponentName
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.get
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.feature.search.ui.animations.LocalSearchTileReplacement
import com.simad.global_search.platform.AppIcons
import com.simad.global_search.ui.components.AppTileIcon
import com.simad.global_search.ui.components.AppTileIconArtwork
import com.simad.global_search.ui.theme.LocalIconGeneration
import com.simad.global_search.ui.theme.animationsEnabled
import com.simad.global_search.ui.theme.searchResultColor

@Composable
internal fun SearchAppArtwork(
    component: ComponentName,
    size: Dp,
) {
    if (!animationsEnabled(AnimationType.SEARCH_RESULTS)) {
        key(component) { AppTileIcon(component = component, size = size) }
        return
    }
    val artwork = remember { TileArtworkBlend(component) }
    val context = LocalContext.current
    val iconGeneration = LocalIconGeneration.current
    if (artwork.layers.singleOrNull()?.key != component) {
        val ownBackground = MaterialTheme.colorScheme.primaryContainer.convert(ColorSpaces.Srgb)
        val fallbackBackground = MaterialTheme.colorScheme.searchResultColor().convert(ColorSpaces.Srgb)
        val latestIconGeneration by rememberUpdatedState(iconGeneration)
        val onReplacement by rememberUpdatedState(LocalSearchTileReplacement.current)
        LaunchedEffect(artwork, component) {
            val incoming = if (component.packageName != context.packageName && artwork.layers.none { it.key == component }) {
                AppIcons.cached(component)?.let { LoadedTileIcon(it, iconGeneration) }
            } else {
                null
            }
            artwork.blendTo(component, incoming, latestIconGeneration, onReplacement) { art, loaded ->
                if (art.packageName == context.packageName) {
                    ownBackground
                } else {
                    val bitmap = if (loaded == null) AppIcons.cached(art) else loaded.bitmap
                    bitmap?.sampleBackground()?.takeIf { it.isSpecified } ?: fallbackBackground
                }
            }
        }
    }
    TileArtworkLayers(artwork, size, iconGeneration) { name, loaded, blend ->
        if (loaded != null) {
            AppTileIconArtwork(bitmap = loaded.image, size = size, modifier = blend)
        } else {
            AppTileIcon(component = name, size = size, modifier = blend)
        }
    }
}

internal fun Bitmap.sampleBackground(): Color {
    if (config == Bitmap.Config.HARDWARE || isRecycled) return Color.Unspecified
    val left = width / 8
    val right = width - 1 - left
    val top = height / 8
    val bottom = height - 1 - top
    val samples = intArrayOf(
        this[left, top],
        this[right, top],
        this[left, bottom],
        this[right, bottom],
        this[width / 2, top],
        this[width / 2, bottom],
        this[left, height / 2],
        this[right, height / 2],
    )
    var red = 0f
    var green = 0f
    var blue = 0f
    var count = 0
    for (sample in samples) {
        val color = Color(sample)
        if (color.alpha < 0.95f) continue
        red += color.red
        green += color.green
        blue += color.blue
        count++
    }
    return if (count > 0) Color(red / count, green / count, blue / count) else Color.Unspecified
}
