package com.simad.global_search.feature.search.ui.animations

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.ui.layout.SearchGridItem
import com.simad.global_search.feature.search.ui.layout.SearchItemGeometry
import com.simad.global_search.feature.search.ui.layout.SearchSectionLayout
import com.simad.global_search.feature.search.ui.layout.geometry
import com.simad.global_search.ui.theme.AppMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val DISPLACEMENT_WEIGHT_THRESHOLD = 0.0005f
private const val VELOCITY_WEIGHT_THRESHOLD = 0.00005f

internal data class SearchPlacementLayout(
    val sectionByKey: Map<Any, SearchSource>,
    val firstKeyBySection: Map<SearchSource, Any>,
    val items: List<PlacementItem>,
    val headings: Set<Any>,
    val cards: Set<Any>,
    val tiles: Set<Any>,
    val expansionCounts: Map<SearchSource, Int>,
    private val contentInsets: Map<Any, IntOffset>,
) {
    internal data class PlacementItem(
        val key: Any,
        val geometry: SearchItemGeometry,
    )

    fun matches(layout: LazyGridLayoutInfo): Boolean = layout.totalItemsCount == items.size &&
        layout.visibleItemsInfo.all { item ->
            item.row == LazyGridItemInfo.UnknownRow || items.getOrNull(item.index)?.key == item.key
        }

    fun motionBounds(item: LazyGridItemInfo): IntRect {
        val slot = IntRect(item.offset, item.size)
        if (item.key !in headings) return slot
        val insets = contentInsets[item.key] ?: return slot
        return IntRect(slot.left, slot.top + insets.y, slot.right, slot.bottom - insets.x)
    }

    fun collisionBounds(
        key: Any,
        slot: IntRect,
    ): IntRect {
        if (key in headings) return slot
        val insets = contentInsets[key] ?: return slot
        return IntRect(slot.left, slot.top + insets.y, slot.right, slot.bottom - insets.x)
    }

    fun intersectsViewport(
        item: LazyGridItemInfo,
        layout: LazyGridLayoutInfo,
    ): Boolean {
        val content = collisionBounds(item.key, motionBounds(item))
        return content.bottom > layout.searchViewportStart && content.top < layout.viewportEndOffset
    }
}

internal fun searchPlacementLayout(
    sections: List<SearchSectionLayout>,
    entries: List<SearchGridItem>,
    density: Density,
    keyOf: (SearchGridItem) -> Any,
): SearchPlacementLayout = SearchPlacementLayout(
    sectionByKey = buildMap {
        for (section in sections) {
            for (item in section.visualItems) {
                if (item !is SearchGridItem.EmptyCells) put(keyOf(item), section.header.source)
            }
        }
    },
    firstKeyBySection = sections.associate { section ->
        section.header.source to keyOf(section.visualItems.first { it !is SearchGridItem.EmptyCells })
    },
    items = entries.map { SearchPlacementLayout.PlacementItem(keyOf(it), it.geometry()) },
    headings = entries.filterIsInstance<SearchGridItem.Header>().mapTo(mutableSetOf(), keyOf),
    cards = entries
        .filter { item ->
            when (item) {
                is SearchGridItem.Result, is SearchGridItem.CalendarEvent, is SearchGridItem.Draft, is SearchGridItem.Problem -> true
                else -> false
            }
        }.mapTo(mutableSetOf(), keyOf),
    tiles = entries
        .filterIsInstance<SearchGridItem.Result>()
        .filter { it.value.source == SearchSource.APPS || it.value.source == SearchSource.WEB }
        .mapTo(mutableSetOf(), keyOf),
    expansionCounts = sections.associate { it.section.source to it.section.expansionCount },
    contentInsets = with(density) {
        entries.associate { entry ->
            val geometry = entry.geometry()
            keyOf(entry) to IntOffset(geometry.top.roundToPx(), geometry.bottom.roundToPx())
        }
    },
)

internal class SearchPlacementMotion(
    beforeLayout: LazyGridLayoutInfo,
    private val before: Map<Any, IntRect>,
    private val beforeVelocity: Map<Any, Offset>,
    private val inheritedDepartures: Map<Any, DepartingItem>,
    private val oldPlacement: SearchPlacementLayout,
    newPlacement: SearchPlacementLayout,
    private val collapsingSource: SearchSource?,
    private val stiffness: Float,
) {
    val token = Any()
    private val collapse: Boolean get() = collapsingSource != null
    private val reflowFrequency = sqrt(stiffness)
    private val spring = Animatable(Offset(1f, 0f), Offset.VectorConverter)
    private val blockedSpring = Animatable(Offset(1f, 0f), Offset.VectorConverter)
    private var blockedHeadings by mutableStateOf(emptySet<Any>())
    private var blockedSections by mutableStateOf(emptySet<SearchSource>())
    private var newPlacement by mutableStateOf(newPlacement)
    private var finished by mutableStateOf(false)
    private var previousLayout: LazyGridLayoutInfo? = beforeLayout
    private val beforeViewportStart = beforeLayout.searchViewportStart
    private val beforeViewportEnd = beforeLayout.viewportEndOffset
    private var departingItems by mutableStateOf(departuresFor(newPlacement))
    private var running = false
    private var measuredLayout: LazyGridLayoutInfo? = null
    private var sectionOffsets = emptyMap<SearchSource, SearchReflowDisplacement>()
    private var attachedSectionOffsets = emptyMap<SearchSource, SearchReflowDisplacement>()
    private var collapsePreviewOffset: SearchReflowDisplacement? = null
    private var itemOffsets = emptyMap<Any, SearchReflowDisplacement>()
    private val lastPlaced = mutableMapOf<Any, PlacedOffset>()
    private val pinnedRects = mutableStateMapOf<Any, IntRect>()

    fun placedOffset(key: Any): IntOffset = lastPlaced[key]?.offset ?: IntOffset.Zero

    fun placedVelocity(key: Any): Offset = lastPlaced[key]?.velocity ?: Offset.Zero

    fun keepsUpperEdgeItem(key: Any): Boolean = !finished && key in newPlacement.cards && before[key]?.let { wasVisible(it) && it.bottom > beforeViewportEnd } == true

    fun pinnedRects(): Map<Any, IntRect> = pinnedRects.toMap()

    fun paintedDepartures(stillPainted: (Any) -> Boolean): Map<Any, DepartingItem> = departingItems.filterKeys(stillPainted)

    fun place(
        key: Any,
        layout: LazyGridLayoutInfo,
        positioned: Boolean,
        pinnedSlot: IntRect? = null,
    ): IntOffset {
        if (finished) return IntOffset.Zero
        val awaitingDestination = positioned && !ensureMeasured(layout)
        if (positioned && !awaitingDestination && pinnedSlot != null && key !in currentSlots(layout)) {
            return placeBeyondUpperEdge(key, pinnedSlot, layout.viewportEndOffset)
        }
        pinnedRects.remove(key)
        val displacement = if (positioned && !awaitingDestination) displacement(key) else null
        val track = springFor(displacement)
        val offset = if (awaitingDestination) capturedOffset(key, layout) else displacement?.at(track.value)?.rounded() ?: IntOffset.Zero
        val velocity = if (awaitingDestination) beforeVelocity[key] ?: Offset.Zero else displacement?.at(track.velocity) ?: Offset.Zero
        if (offset == IntOffset.Zero && velocity == Offset.Zero) {
            lastPlaced.remove(key)
        } else {
            lastPlaced[key] = PlacedOffset(offset, velocity)
        }
        return offset
    }

    private fun placeBeyondUpperEdge(
        key: Any,
        slot: IntRect,
        viewportEnd: Int,
    ): IntOffset {
        val old = before[key] ?: return IntOffset.Zero
        if (!keepsUpperEdgeItem(key)) return IntOffset.Zero
        val edgeOffset = slot.top - viewportEnd
        val target = slot.translate(0, -edgeOffset)
        val vertical = verticalDisplacement(key, old, target)
        val track = springFor(vertical)
        val horizontal = old.left - slot.left
        val offset = IntOffset(
            x = horizontal,
            y = edgeOffset + vertical.at(track.value).y.roundToInt(),
        )
        val velocity = vertical.at(track.velocity)
        pinnedRects[key] = slot.translate(horizontal, -offset.y)
        lastPlaced[key] = PlacedOffset(offset, velocity)
        return offset
    }

    private fun capturedOffset(
        key: Any,
        layout: LazyGridLayoutInfo,
    ): IntOffset {
        val captured = before[key] ?: return IntOffset.Zero
        val raw = currentSlots(layout)[key] ?: return IntOffset.Zero
        return IntOffset(captured.left - raw.left, raw.bottom - captured.bottom)
    }

    private var visibleLayout: LazyGridLayoutInfo? = null
    private var slots = emptyMap<Any, IntRect>()
    private var collisionSlots: Map<Any, IntRect>? = null

    private fun currentSlots(layout: LazyGridLayoutInfo): Map<Any, IntRect> {
        if (visibleLayout !== layout) {
            visibleLayout = layout
            slots = layout.visibleItemsInfo.associate { item -> item.key to newPlacement.motionBounds(item) }
            collisionSlots = null
        }
        return slots
    }

    private var blockerKeys = emptyList<Any>()

    private fun wasVisible(rect: IntRect): Boolean = rect.bottom > beforeViewportStart && rect.top < beforeViewportEnd

    private fun wasOutsideViewport(key: Any): Boolean = (key in oldPlacement.cards || key in oldPlacement.headings) && before[key]?.let(::wasVisible) != true

    private var initialViewport: Set<Any>? = null

    fun isEnteringViewport(key: Any): Boolean = !collapse && !finished &&
        (key in newPlacement.cards || key in newPlacement.headings) && wasOutsideViewport(key) &&
        initialViewport?.contains(key) != false

    fun returnsOnCollapse(key: Any): Boolean = collapse && key in newPlacement.cards && wasOutsideViewport(key)

    fun acceptsViewportArrival(
        key: Any,
        layout: LazyGridLayoutInfo,
    ): Boolean? = when {
        initialViewport != null || finished -> key in initialViewport.orEmpty()
        ensureMeasured(layout) -> key in initialViewport.orEmpty()
        else -> null
    }

    fun updateDestination(placement: SearchPlacementLayout) {
        if (!collapse || running || newPlacement == placement) return
        newPlacement = placement
        departingItems = departuresFor(placement)
        measuredLayout = null
        visibleLayout = null
        initialViewport = null
    }

    fun revealSpace(
        layout: LazyGridLayoutInfo,
        positioned: Boolean,
        visibility: SearchVisibilityFrame,
    ): SearchRevealSpace {
        if (finished) return SearchRevealSpace { true }
        if (!ensureMeasured(layout)) return SearchRevealSpace { false }
        val current = currentSlots(layout)
        val slots = collisionSlots ?: current.mapValues { (key, slot) -> newPlacement.collisionBounds(key, slot) }.also { collisionSlots = it }
        val cards = if (positioned) slots.mapValues { (key, slot) -> slot.offsetBy(offset(key)) } else slots
        val stillPainted = visibility.state::paints
        val blockers = blockerKeys.filter { it in newPlacement.headings || stillPainted(it) }
        val pinned = pinnedRects.mapNotNull { (key, rect) ->
            if (stillPainted(key)) key to newPlacement.collisionBounds(key, rect) else null
        }
        val departures = departingItems.filterKeys(stillPainted).values
        val sections = newPlacement.sectionByKey
        val groups = lazy(LazyThreadSafetyMode.NONE) { visibility.revealGroups(layout, this) }
        return SearchRevealSpace(groups) { key ->
            val slot = slots[key] ?: return@SearchRevealSpace false
            val card = cards.getValue(key)
            if (card.bottom <= layout.searchViewportStart || card.top >= layout.viewportEndOffset) return@SearchRevealSpace false
            if (layout.contains(slot) && !layout.contains(card)) return@SearchRevealSpace false
            if (pinned.any { (pinnedKey, rect) -> pinnedKey != key && rect.overlaps(card) }) return@SearchRevealSpace false
            for (blockerKey in blockers) {
                if (blockerKey == key) continue
                val target = slots[blockerKey] ?: continue
                val blocker = cards.getValue(blockerKey)
                if (blocker.overlaps(card)) return@SearchRevealSpace false
                if (slot.left >= target.right || slot.right <= target.left) continue
                if (slot.bottom <= target.top && card.bottom > blocker.top) return@SearchRevealSpace false
                if (slot.top >= target.bottom && card.top < blocker.bottom) return@SearchRevealSpace false
            }
            departures.none { old -> old.rect.overlaps(card) && (old.rect != card || old.section != sections[key]) }
        }
    }

    private fun departuresFor(placement: SearchPlacementLayout): Map<Any, DepartingItem> = buildMap {
        for ((key, item) in inheritedDepartures) {
            if (key !in placement.sectionByKey) put(key, item)
        }
        for ((key, rect) in before) {
            val section = oldPlacement.sectionByKey[key] ?: continue
            if (key in placement.sectionByKey || !wasVisible(rect)) continue
            if (key in oldPlacement.cards || key in oldPlacement.headings) {
                put(key, DepartingItem(oldPlacement.collisionBounds(key, rect), section))
            }
        }
    }

    private fun blockedHeadingPaths(
        layout: LazyGridLayoutInfo,
        stillPainted: (Any) -> Boolean,
    ): Map<Any, Set<Any>> = buildMap {
        if (departingItems.isEmpty() || !ensureMeasured(layout)) return@buildMap
        val current = currentSlots(layout)
        for (heading in newPlacement.headings) {
            val old = before[heading]?.takeIf(::wasVisible) ?: continue
            val target = current[heading] ?: continue
            if (old == target) continue
            val sweep = IntRect(
                left = minOf(old.left, target.left),
                top = minOf(old.top, target.top),
                right = maxOf(old.right, target.right),
                bottom = maxOf(old.bottom, target.bottom),
            )
            val blockers = departingItems.keys.filterTo(mutableSetOf()) { key ->
                val item = departingItems.getValue(key)
                item.rect.overlaps(sweep) && stillPainted(key)
            }
            if (blockers.isNotEmpty()) put(heading, blockers)
        }
    }

    private fun sectionsFollowingBlockedHeadings(layout: LazyGridLayoutInfo): Set<SearchSource> {
        val current = currentSlots(layout)
        val retained = current.mapNotNull { (key, target) ->
            val section = newPlacement.sectionByKey[key] ?: return@mapNotNull null
            val old = before[key]?.takeIf(::wasVisible) ?: return@mapNotNull null
            RetainedPath(section, old, target)
        }
        val bySection = retained.groupBy { it.section }
        val held = ArrayDeque(blockedHeadings.mapNotNull(before::get))
        return buildSet {
            while (held.isNotEmpty()) {
                val obstacle = held.removeFirst()
                for (path in retained) {
                    if (path.section in this || !path.canPass(obstacle)) continue
                    add(path.section)
                    bySection.getValue(path.section).mapTo(held) { it.old }
                }
            }
        }
    }

    private fun ensureMeasured(layout: LazyGridLayoutInfo): Boolean {
        if (measuredLayout !== layout && (measuredLayout == null || !running)) {
            if (layout === previousLayout || !newPlacement.matches(layout)) return false
            measure(layout)
        }
        return true
    }

    private fun offset(key: Any): IntOffset {
        val displacement = displacement(key) ?: return IntOffset.Zero
        return displacement.at(springFor(displacement).value).rounded()
    }

    private fun springFor(displacement: SearchReflowDisplacement?): Animatable<Offset, AnimationVector2D> {
        val key = displacement?.anchorKey ?: return spring
        val section = newPlacement.sectionByKey[key] ?: oldPlacement.sectionByKey[key]
        return if (key in blockedHeadings || section in blockedSections) blockedSpring else spring
    }

    private fun displacement(key: Any): SearchReflowDisplacement? {
        val section = newPlacement.sectionByKey[key]
        val attached = attachedSectionOffsets[section]
        if (wasOutsideViewport(key)) {
            if (!collapse) return attached
            if (section == collapsingSource) return collapsePreviewOffset
        }
        return itemOffsets[key] ?: sectionOffsets[section] ?: attached
    }

    private fun measure(layout: LazyGridLayoutInfo) {
        previousLayout = null
        measuredLayout = layout
        val current = currentSlots(layout)
        if (initialViewport == null) {
            initialViewport = current.keys.filterTo(mutableSetOf()) { key ->
                val slot = current.getValue(key)
                slot.bottom > layout.searchViewportStart && slot.top < layout.viewportEndOffset
            }
        }
        blockerKeys = current.keys.filter { it in newPlacement.headings || (it in newPlacement.cards && it in before) }
        val sections = buildMap {
            for ((section, newKey) in newPlacement.firstKeyBySection) {
                val oldKey = oldPlacement.firstKeyBySection[section] ?: continue
                val old = before[oldKey] ?: continue
                val next = current[newKey] ?: continue
                if (!wasVisible(old)) continue
                put(section, verticalDisplacement(oldKey, old, next))
            }
            for ((key, next) in current) {
                val section = newPlacement.sectionByKey[key] ?: continue
                val old = before[key] ?: continue
                if (!wasVisible(old)) continue
                putIfAbsent(section, verticalDisplacement(key, old, next))
            }
        }
        itemOffsets = buildMap {
            for ((key, next) in current) {
                val old = before[key] ?: continue
                if (!wasVisible(old)) continue
                put(
                    key,
                    SearchReflowDisplacement(
                        anchorKey = key,
                        offset = Offset((old.left - next.left).toFloat(), (next.bottom - old.bottom).toFloat()),
                        velocity = beforeVelocity[key] ?: Offset.Zero,
                        reflowFrequency = reflowFrequency,
                    ),
                )
            }
        }
        sectionOffsets = sections
        val headings = newPlacement.headings.associateBy { newPlacement.sectionByKey[it] }
        collapsePreviewOffset = collapsingSource?.let { section ->
            val anchor = itemOffsets[headings[section]] ?: itemOffsets.entries.firstOrNull { (key, _) -> newPlacement.sectionByKey[key] == section }?.value
            anchor?.vertical()
        }
        attachedSectionOffsets = attachIncomingSections(sections, headings)
    }

    private fun attachIncomingSections(
        anchored: Map<SearchSource, SearchReflowDisplacement>,
        headings: Map<SearchSource?, Any>,
    ): Map<SearchSource, SearchReflowDisplacement> = buildMap {
        var precedingHeading: SearchReflowDisplacement? = null
        for (section in newPlacement.firstKeyBySection.keys) {
            val retainedOnCollapse = !collapse || section in oldPlacement.firstKeyBySection
            if (section != collapsingSource && retainedOnCollapse && section !in anchored) {
                precedingHeading?.takeIf { it.startsAboveTarget }?.let { put(section, it) }
            }
            precedingHeading = itemOffsets[headings[section]] ?: anchored[section] ?: get(section)
        }
    }

    private fun verticalDisplacement(
        key: Any,
        old: IntRect,
        next: IntRect,
    ) = SearchReflowDisplacement(
        anchorKey = key,
        offset = Offset(0f, (next.bottom - old.bottom).toFloat()),
        velocity = Offset(0f, beforeVelocity[key]?.y ?: 0f),
        reflowFrequency = reflowFrequency,
    )

    suspend fun run(
        grid: LazyGridState,
        stillPainted: (Any) -> Boolean = { false },
    ) {
        snapshotFlow { if (finished) null else grid.layoutInfo }.first { it == null || ensureMeasured(it) }
        if (finished) return
        val layout = grid.layoutInfo
        val blockers = blockedHeadingPaths(layout, stillPainted)
        val departures = blockers.values.flatten().toSet()
        if (departures.isNotEmpty()) {
            blockedHeadings = blockers.keys
            blockedSections = sectionsFollowingBlockedHeadings(layout)
        }
        running = true
        val spec = AppMotion.reflow(visibilityThreshold = Offset(DISPLACEMENT_WEIGHT_THRESHOLD, VELOCITY_WEIGHT_THRESHOLD), stiffness = stiffness)
        coroutineScope {
            if (departures.isNotEmpty()) {
                launch {
                    snapshotFlow { finished || departures.none(stillPainted) }.first { it }
                    if (!finished) blockedSpring.animateTo(Offset.Zero, spec, initialVelocity = Offset.Zero)
                }
            }
            spring.animateTo(Offset.Zero, spec, initialVelocity = Offset(0f, 1f))
        }
        complete()
    }

    suspend fun finish() {
        spring.snapTo(Offset.Zero)
        blockedSpring.snapTo(Offset.Zero)
        complete()
    }

    private fun complete() {
        finished = true
        previousLayout = null
        measuredLayout = null
        visibleLayout = null
        slots = emptyMap()
        collisionSlots = null
        lastPlaced.clear()
        pinnedRects.clear()
        blockedHeadings = emptySet()
        blockedSections = emptySet()
    }

    private data class PlacedOffset(
        val offset: IntOffset,
        val velocity: Offset,
    )

    private data class RetainedPath(
        val section: SearchSource,
        val old: IntRect,
        val target: IntRect,
    ) {
        fun canPass(rect: IntRect): Boolean = target.left < rect.right && target.right > rect.left &&
            (
                (old.top >= rect.bottom && target.top < rect.bottom) ||
                    (old.bottom <= rect.top && target.bottom > rect.top)
            )
    }

    internal data class DepartingItem(
        val rect: IntRect,
        val section: SearchSource,
    )
}

internal class SearchRevealSpace(
    private val groups: Lazy<SearchRevealGroups>? = null,
    private val check: (Any) -> Boolean,
) {
    private val ready = mutableMapOf<Any, Boolean>()

    fun canReveal(
        key: Any,
        cohort: Set<Any>,
    ): Boolean = isClear(key) && groups?.value?.isClear(key, cohort, ::isClear) != false

    private fun isClear(key: Any): Boolean = ready.getOrPut(key) { check(key) }
}

private class SearchReflowDisplacement(
    val anchorKey: Any,
    private val offset: Offset,
    velocity: Offset,
    private val reflowFrequency: Float,
) {
    private val velocity = Offset(velocity.x.withoutOvershoot(offset.x, reflowFrequency), velocity.y.withoutOvershoot(offset.y, reflowFrequency))

    val startsAboveTarget: Boolean get() = offset.y < 0f

    fun vertical(): SearchReflowDisplacement = SearchReflowDisplacement(anchorKey, Offset(0f, offset.y), Offset(0f, velocity.y), reflowFrequency)

    fun at(phase: Offset): Offset = offset * phase.x + velocity * phase.y
}

private fun Float.withoutOvershoot(
    displacement: Float,
    reflowFrequency: Float,
): Float = when {
    displacement > 0f -> coerceAtLeast(-reflowFrequency * displacement)
    displacement < 0f -> coerceAtMost(-reflowFrequency * displacement)
    else -> 0f
}

internal fun LazyGridState.captureSearchPlacement(
    oldPlacement: SearchPlacementLayout,
    newPlacement: SearchPlacementLayout,
    previousMotion: SearchPlacementMotion? = null,
    collapsingSource: SearchSource? = null,
    appQueryChanged: Boolean = false,
    stillPainted: (Any) -> Boolean = { true },
): SearchPlacementMotion {
    val oldLayout = layoutInfo
    val before = oldLayout.visibleItemsInfo.associate { item ->
        val animated = previousMotion?.placedOffset(item.key) ?: IntOffset.Zero
        item.key to oldPlacement.motionBounds(item).offsetBy(animated)
    } + previousMotion?.pinnedRects().orEmpty()
    return SearchPlacementMotion(
        beforeLayout = oldLayout,
        before = before,
        beforeVelocity = before.keys.associateWith { key -> previousMotion?.placedVelocity(key) ?: Offset.Zero },
        inheritedDepartures = previousMotion?.paintedDepartures(stillPainted).orEmpty(),
        oldPlacement = oldPlacement,
        newPlacement = newPlacement,
        collapsingSource = collapsingSource,
        stiffness = if (appQueryChanged) AppMotion.SEARCH_QUERY_REFLOW_STIFFNESS else AppMotion.REFLOW_STIFFNESS,
    )
}

private fun IntRect.offsetBy(offset: IntOffset) = translate(offset.x, -offset.y)

private fun Offset.rounded() = IntOffset(x.roundToInt(), y.roundToInt())

private val LazyGridLayoutInfo.searchViewportStart: Int get() = maxOf(0, viewportStartOffset)

internal fun LazyGridItemInfo.intersectsSearchViewport(layout: LazyGridLayoutInfo): Boolean = offset.y + size.height > layout.searchViewportStart &&
    offset.y < layout.viewportEndOffset

private fun LazyGridLayoutInfo.contains(rect: IntRect): Boolean = rect.top >= searchViewportStart && rect.bottom <= viewportEndOffset
