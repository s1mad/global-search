package com.simad.global_search.ui.components

import android.content.ComponentName
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.simad.global_search.R
import com.simad.global_search.platform.AppIcons
import com.simad.global_search.ui.theme.LocalIconCornerRadius
import com.simad.global_search.ui.theme.LocalIconGeneration
import com.simad.global_search.ui.theme.LocalIconSize
import com.simad.global_search.ui.theme.searchResultColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AppTileIcon(
    component: ComponentName,
    size: Dp,
    modifier: Modifier = Modifier,
) = AppIcon(component = component, size = size, modifier = modifier, shape = appTileIconShape(size))

@Composable
internal fun AppTileIconArtwork(
    bitmap: ImageBitmap?,
    size: Dp,
    modifier: Modifier = Modifier,
) = AppIconArtwork(bitmap, size, modifier, appTileIconShape(size))

@Composable
internal fun appTileIconShape(size: Dp): Shape {
    val tileSize = LocalIconSize.current.dp
    val radius = LocalIconCornerRadius.current.dp.coerceAtMost(tileSize / 2)
    return RoundedCornerShape(radius * (size / tileSize))
}

@Composable
internal fun AppIcon(
    component: ComponentName,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(LocalIconCornerRadius.current.dp),
) {
    val context = LocalContext.current
    if (component.packageName == context.packageName) {
        SearchAppIcon(modifier = modifier.size(size).clip(shape))
        return
    }
    val iconGeneration = LocalIconGeneration.current
    val icon by
        produceState(
            AppIcons.cached(component)?.asImageBitmap(),
            component,
            iconGeneration,
        ) {
            value = withContext(Dispatchers.IO) {
                AppIcons
                    .load(
                        context = context,
                        component = component,
                    )?.asImageBitmap()
            }
        }
    AppIconArtwork(icon, size, modifier, shape)
}

@Composable
internal fun AppIconArtwork(
    bitmap: ImageBitmap?,
    size: Dp,
    modifier: Modifier,
    shape: Shape = RoundedCornerShape(LocalIconCornerRadius.current.dp),
) {
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = modifier.size(size).clip(shape),
        )
    } else {
        Box(
            modifier = modifier.size(size).background(
                color = MaterialTheme.colorScheme.searchResultColor(),
                shape = shape,
            ),
        )
    }
}

@Composable
private fun SearchAppIcon(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier = modifier.background(colors.primaryContainer)) {
        GlobalSearchMark(
            modifier = Modifier.fillMaxSize().scale(ADAPTIVE_LAYER_SIZE / VISIBLE_ICON_SIZE),
            tint = colors.onPrimaryContainer,
        )
    }
}

@Composable
internal fun GlobalSearchMark(
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Icon(
        painter = painterResource(R.drawable.ic_search_mark),
        contentDescription = null,
        modifier = modifier,
        tint = tint,
    )
}

private const val ADAPTIVE_LAYER_SIZE = 108f
private const val VISIBLE_ICON_SIZE = 72f
