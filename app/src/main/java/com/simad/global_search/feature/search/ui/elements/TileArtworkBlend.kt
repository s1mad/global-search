package com.simad.global_search.feature.search.ui.elements

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import com.simad.global_search.platform.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ARTWORK_DURATION_MILLIS = 144
private const val DETAIL_SWITCH_MILLIS = 22f
private const val DETAIL_REVEAL_MILLIS = 80f
private val SearchTileArtworkBlend = tween<Float>(durationMillis = ARTWORK_DURATION_MILLIS, easing = LinearEasing)
private val ArtworkBackgroundEasing = CubicBezierEasing(0.29f, 0.66f, 0f, 1f)

internal class LoadedTileIcon(
    val bitmap: Bitmap?,
    val generation: Int,
) {
    val image = bitmap?.asImageBitmap()
}

@Composable
internal fun <T : Any> TileArtworkLayers(
    artwork: TileArtworkBlend<T>,
    size: Dp,
    iconGeneration: Int,
    content: @Composable (T, LoadedTileIcon?, Modifier) -> Unit,
) {
    val layers = artwork.layers
    val mixing = layers.size > 1
    val isolate = if (mixing) {
        Modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    } else {
        Modifier
    }
    Box(modifier = Modifier.size(size).then(isolate)) {
        for (layer in layers) {
            key(layer.key) {
                val blend = if (mixing) {
                    Modifier.graphicsLayer {
                        artwork.paint(this, layer.key)
                    }
                } else {
                    Modifier
                }
                val loaded = layer.loaded?.takeIf { mixing || it.generation == iconGeneration }
                content(layer.key, loaded, blend)
            }
        }
    }
}

internal class TileArtworkBlend<T : Any>(key: T) {
    data class Layer<T>(
        val key: T,
        val fromWeight: Float,
        val fromDetail: Float,
        val incoming: Boolean,
        val background: Color? = null,
        val loaded: LoadedTileIcon? = null,
    )

    private data class Frame(
        val incomingWeight: Float,
        val outgoingDetail: Float,
        val incomingDetail: Float,
    )

    var layers by mutableStateOf(listOf(Layer(key, 1f, 1f, incoming = true)))
        private set
    private var frame by mutableStateOf(Frame(1f, 0f, 1f))

    suspend fun loadReplacementIcon(
        key: T,
        component: ComponentName?,
        context: Context,
        iconGeneration: Int,
    ): LoadedTileIcon? {
        if (component == null || component.packageName == context.packageName || layers.any { it.key == key && weight(it) > 0f }) return null
        val bitmap = AppIcons.cached(component) ?: withContext(Dispatchers.IO) { AppIcons.load(context, component) }
        return LoadedTileIcon(bitmap, iconGeneration)
    }

    private fun weight(layer: Layer<T>): Float {
        val target = if (layer.incoming) 1f else 0f
        return layer.fromWeight + (target - layer.fromWeight) * frame.incomingWeight
    }

    private fun detail(layer: Layer<T>): Float = if (layer.incoming) {
        layer.fromDetail + (1f - layer.fromDetail) * frame.incomingDetail
    } else {
        layer.fromDetail * frame.outgoingDetail
    }

    fun paint(
        scope: GraphicsLayerScope,
        key: T,
    ) {
        val layer = layers.firstOrNull { it.key == key }
        if (layer == null) {
            scope.alpha = 0f
            return
        }
        val detail = detail(layer)
        scope.alpha = weight(layer)
        scope.blendMode = BlendMode.Plus
        scope.colorFilter = if (layer.background == null || detail == 1f) {
            null
        } else {
            ColorFilter.tint(layer.background.copy(alpha = 1f - detail), BlendMode.SrcAtop)
        }
    }

    suspend fun blendTo(
        key: T,
        incoming: LoadedTileIcon?,
        iconGeneration: Int,
        onReplacement: (() -> Unit)?,
        backgroundFor: (T, LoadedTileIcon?) -> Color,
    ) {
        val visible = layers.associateBy { it.key }.filterValues { weight(it) > 0f }
        val current = visible[key]
        if (current != null && weight(current) == 1f && detail(current) == 1f) {
            layers = listOf(Layer(key, 1f, 1f, incoming = true, loaded = current.loaded))
            return
        }
        val wasMixing = layers.size > 1
        val next = (visible.keys + key).map { name ->
            val layer = visible[name]
            val retained = layer?.loaded?.takeIf { wasMixing || it.generation == iconGeneration }
            val loaded = retained ?: incoming.takeIf { name == key }
            Layer(
                key = name,
                fromWeight = layer?.let(::weight) ?: 0f,
                fromDetail = layer?.let(::detail) ?: 0f,
                incoming = name == key,
                background = layer?.background ?: backgroundFor(name, loaded),
                loaded = loaded,
            )
        }
        Snapshot.withMutableSnapshot {
            frame = Frame(0f, 1f, 0f)
            layers = next
        }
        onReplacement?.invoke()
        animate(0f, 1f, animationSpec = SearchTileArtworkBlend) { progress, _ ->
            val elapsed = progress * ARTWORK_DURATION_MILLIS
            frame = Frame(
                incomingWeight = ArtworkBackgroundEasing.transform(progress),
                outgoingDetail = 1f - smoothStep(elapsed / DETAIL_SWITCH_MILLIS),
                incomingDetail = smoothStep((elapsed - DETAIL_SWITCH_MILLIS) / DETAIL_REVEAL_MILLIS),
            )
        }
        val settled = next.single { it.incoming }
        layers = listOf(Layer(key, 1f, 1f, incoming = true, loaded = settled.loaded))
    }
}

private fun smoothStep(value: Float): Float {
    val progress = value.coerceIn(0f, 1f)
    return progress * progress * (3f - 2f * progress)
}
