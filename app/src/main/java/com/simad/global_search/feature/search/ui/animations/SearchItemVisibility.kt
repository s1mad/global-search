package com.simad.global_search.feature.search.ui.animations

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.ui.theme.AppMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal val LocalSearchTileReplacement = staticCompositionLocalOf<(() -> Unit)?> { null }

internal class SearchItemVisibility(private val scope: CoroutineScope) {
    private val tracks = mutableMapOf<Any, SearchVisibilityTrack>()
    private var currentKeys = emptySet<Any>()
    private var expansionCounts = emptyMap<SearchSource, Int>()
    private var ready = false

    fun arrivals(
        keys: Set<Any>,
        enabled: Boolean,
    ): Set<Any> = if (ready && enabled) keys - currentKeys else emptySet()

    fun expanding(counts: Map<SearchSource, Int>): Set<SearchSource> = counts
        .filter { (source, count) ->
            count > expansionCounts.getOrDefault(source, 0)
        }.keys

    fun resuming(arrivals: Set<Any>): Set<Any> = arrivals.filterTo(mutableSetOf()) { tracks[it]?.exit != null }

    fun paints(key: Any): Boolean = tracks[key]?.let { track ->
        track.alpha.value > 0f && (key in currentKeys || track.exitPaints)
    } == true

    fun track(
        key: Any,
        arrives: Boolean,
        cohort: Set<Any>,
        tile: Boolean,
    ) = tracks.getOrPut(key) {
        SearchVisibilityTrack(if (arrives) 0f else 1f, cohort, tile)
    }

    fun pulseTileReplacement(key: Any) {
        val track = tracks[key] ?: return
        if (track.alpha.value == 1f && track.scale?.value == 1f) {
            revealTile(track, initialVelocity = AppMotion.APP_TILE_REPLACEMENT_VELOCITY)
        }
    }

    fun revealTile(
        track: SearchVisibilityTrack,
        initialVelocity: Float = 0f,
    ) {
        val scale = track.scale ?: return
        if (scale.value == 1f && initialVelocity == 0f) return
        if (track.scaleAnimation?.isActive == true) return
        track.scaleAnimation = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            scale.animateTo(1f, AppMotion.appTileReveal(), initialVelocity = initialVelocity)
        }
    }

    fun update(
        placement: SearchPlacementLayout,
        enabled: Boolean,
    ) {
        ready = enabled
        expansionCounts = placement.expansionCounts
        if (!enabled) {
            tracks.values.forEach {
                it.scaleAnimation?.cancel()
                it.exit?.cancel()
            }
            tracks.clear()
            currentKeys = placement.sectionByKey.keys
            return
        }
        if (currentKeys == placement.sectionByKey.keys) return
        currentKeys = placement.sectionByKey.keys
        for ((key, track) in tracks.toMap()) {
            if (key in placement.sectionByKey.keys) {
                track.exit?.cancel()
                track.exit = null
                track.exitPaints = false
            } else if (track.exit == null) {
                track.exitPaints = true
                track.exit = scope.launch {
                    track.alpha.stop()
                    track.scaleAnimation?.cancel()
                    track.scale?.stop()
                    animate(1f, 0f, animationSpec = searchFadeOut(track.appEdge)) { alpha, _ -> track.exitPaints = alpha > 0f }
                    if (tracks[key] === track) tracks.remove(key)
                }
            }
        }
    }
}

internal class SearchVisibilityTrack(
    initial: Float,
    val cohort: Set<Any>,
    tile: Boolean,
) {
    val alpha = Animatable(initial)
    val scale = if (tile) Animatable(if (initial == 0f) AppMotion.APP_TILE_REVEAL_SCALE else 1f) else null
    var scaleAnimation: Job? = null
    var exit: Job? = null
    var exitPaints by mutableStateOf(false)
    var enteringFromOutside by mutableStateOf<Any?>(null)
    var appEdge = false
}

internal class SearchVisibilityFrame(
    val state: SearchItemVisibility,
    private val arrivals: Set<Any>,
    private val placement: SearchPlacementLayout,
    previousLayout: LazyGridLayoutInfo,
) {
    private val resuming = state.resuming(arrivals)
    private val expanding = state.expanding(placement.expansionCounts)
    private val cohorts = (arrivals - resuming)
        .filter { key -> key in placement.tiles || (key in placement.cards && placement.sectionByKey[key] in expanding) }
        .groupBy { placement.sectionByKey[it] }
        .mapValues { (_, keys) -> keys.toSet() }
    private var previous: LazyGridLayoutInfo? = previousLayout.takeIf { arrivals.isNotEmpty() }
    private var pending by mutableStateOf(arrivals)
    private var entering by mutableStateOf(emptySet<Any>())

    fun isArrival(key: Any): Boolean = key in pending || key in entering

    fun resumesExit(key: Any): Boolean = key in resuming

    fun awaitsPlacement(key: Any): Boolean = key in pending

    fun cohort(key: Any): Set<Any> = cohorts[placement.sectionByKey[key]].orEmpty().takeIf { key in it && isArrival(key) }.orEmpty()

    fun revealGroups(
        layout: LazyGridLayoutInfo,
        motion: SearchPlacementMotion,
    ): SearchRevealGroups {
        fun enters(key: Any): Boolean = key in arrivals || motion.isEnteringViewport(key)
        val visible = layout.visibleItemsInfo
            .asSequence()
            .filter { placement.intersectsViewport(it, layout) }
            .mapTo(mutableSetOf()) { it.key }
        val arrivingSections = visible
            .asSequence()
            .filter { it in placement.headings && enters(it) }
            .mapNotNullTo(mutableSetOf()) { placement.sectionByKey[it] }
        val groupedArrivals = if (arrivingSections.isEmpty()) {
            emptyList()
        } else {
            visible.filter { placement.sectionByKey[it] in arrivingSections && enters(it) }
        }
        return SearchRevealGroups(visible, arrivingSections, groupedArrivals, placement.sectionByKey)
    }

    suspend fun measure(grid: LazyGridState) {
        val previous = previous ?: return
        val layout = snapshotFlow { grid.layoutInfo }.first { it !== previous && placement.matches(it) }
        entering = buildSet {
            for (item in layout.visibleItemsInfo) {
                if (item.key in pending && item.intersectsSearchViewport(layout)) {
                    add(item.key)
                }
            }
        }
        pending = emptySet()
        this.previous = null
    }
}

internal class SearchRevealGroups(
    private val visible: Set<Any>,
    private val arrivingSections: Set<SearchSource>,
    private val groupedArrivals: List<Any>,
    private val sections: Map<Any, SearchSource>,
) {
    fun isClear(
        key: Any,
        cohort: Set<Any>,
        isClear: (Any) -> Boolean,
    ): Boolean = cohort.all { it == key || it !in visible || isClear(it) } &&
        (sections[key] !in arrivingSections || groupedArrivals.all { it == key || isClear(it) })
}

@Composable
internal fun rememberSearchItemVisibility(
    grid: LazyGridState,
    placement: SearchPlacementLayout,
    enabled: Boolean,
): SearchVisibilityFrame {
    val scope = rememberCoroutineScope()
    val state = remember(scope, grid) { SearchItemVisibility(scope) }
    val frame = remember(state, placement, enabled) {
        SearchVisibilityFrame(state, state.arrivals(placement.sectionByKey.keys, enabled), placement, Snapshot.withoutReadObservation { grid.layoutInfo })
    }
    SideEffect { state.update(placement, enabled) }
    LaunchedEffect(frame) { if (enabled) frame.measure(grid) }
    return frame
}

@Composable
internal fun Modifier.revealSearchItem(
    key: Any,
    grid: LazyGridState,
    visibility: SearchVisibilityFrame,
    motion: SearchPlacementMotion?,
    appEdge: Boolean,
    tile: Boolean,
    revealSpace: State<SearchRevealSpace>?,
): Modifier {
    val returnsImmediately = motion?.returnsOnCollapse(key) == true
    val fromOutside = motion?.takeIf { it.isEnteringViewport(key) }
    val track = remember(visibility.state, key) {
        visibility.state.track(
            key = key,
            arrives = visibility.isArrival(key) || fromOutside != null,
            cohort = visibility.cohort(key),
            tile = tile,
        )
    }
    SideEffect {
        track.appEdge = appEdge
    }

    fun alpha(): Float = if (returnsImmediately) {
        1f
    } else if (fromOutside != null && track.enteringFromOutside !== fromOutside.token) {
        0f
    } else {
        track.alpha.value
    }

    LaunchedEffect(track, motion, visibility, revealSpace) {
        if (returnsImmediately) {
            track.alpha.snapTo(1f)
            track.scale?.snapTo(1f)
            return@LaunchedEffect
        }
        if (fromOutside != null && track.enteringFromOutside !== fromOutside.token) {
            val wasInViewport = snapshotFlow { fromOutside.acceptsViewportArrival(key, grid.layoutInfo) }.first { it != null } == true
            if (wasInViewport) {
                track.alpha.snapTo(0f)
                track.scaleAnimation?.cancel()
                track.scale?.snapTo(AppMotion.APP_TILE_REVEAL_SCALE)
            }
            track.enteringFromOutside = fromOutside.token
            if (!wasInViewport && !visibility.isArrival(key)) {
                track.alpha.snapTo(1f)
                return@LaunchedEffect
            }
        }
        if (track.alpha.value < 1f) {
            if (visibility.awaitsPlacement(key)) {
                snapshotFlow { visibility.awaitsPlacement(key) }.first { !it }
                if (!visibility.isArrival(key) && fromOutside == null) {
                    track.alpha.snapTo(1f)
                    track.scale?.snapTo(1f)
                    return@LaunchedEffect
                }
            }
            if (motion != null && revealSpace != null) {
                snapshotFlow { revealSpace.value.canReveal(key, track.cohort) }.first { it }
            }
        }
        visibility.state.revealTile(track)
        if (track.alpha.value < 1f) track.alpha.animateTo(1f, SearchFadeIn)
    }
    val actionable by remember(track, motion, visibility) { derivedStateOf { alpha() > 0f } }
    val interaction = if (actionable) {
        Modifier
    } else {
        Modifier.zIndex(-4f).semantics { hideFromAccessibility() }.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                waitForUpOrCancellation(pass = PointerEventPass.Initial)?.consume()
            }
        }
    }
    val faded = this.then(interaction).graphicsLayer {
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = alpha()
    }
    val scale = track.scale ?: return faded
    return faded.drawWithContent {
        val currentScale = scale.value
        if (currentScale == 1f) {
            drawContent()
        } else {
            scale(scale = currentScale) { this@drawWithContent.drawContent() }
        }
    }
}
