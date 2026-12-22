package com.simad.global_search

import android.graphics.Rect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simad.global_search.ui.AnimatedText
import com.simad.global_search.ui.components.TileSearchElement
import com.simad.global_search.ui.theme.AppMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.ceil
import kotlin.math.floor

@OptIn(ExperimentalTestApi::class)
class TileLabelMorphTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun scaledLabelsHaveRoomForDescendersWithoutResizingIcons() {
        val scale = mutableStateOf(1f)
        val direction = mutableStateOf(LayoutDirection.Ltr)
        val title = "Settings"
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, scale.value),
                LocalLayoutDirection provides direction.value,
            ) {
                Box(Modifier.width(100.dp)) {
                    TileSearchElement(title, onClick = {}, icon = { Box(Modifier.size(it).testTag("icon")) })
                }
            }
        }
        val icon = compose.onNodeWithTag("icon", useUnmergedTree = true)
        val initialSize = icon.fetchSemanticsNode().boundsInRoot.size
        val label = compose.onNodeWithText(title, useUnmergedTree = true)
        for (layout in LayoutDirection.entries) {
            for (size in listOf(1f, 1.5f, 2f)) {
                compose.runOnIdle {
                    direction.value = layout
                    scale.value = size
                }
                val layouts = mutableListOf<TextLayoutResult>()
                label.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                val text = layouts.single()
                assertEquals(1, text.lineCount)
                assertTrue("Clipped label at $size in $layout", text.getLineBottom(0) <= text.size.height + 1f)
                assertEquals(initialSize, icon.fetchSemanticsNode().boundsInRoot.size)
            }
        }
    }

    @Test
    fun selectionAnimatesTheLabelInBothDirectionsWithoutResizingTheTile() {
        val selected = mutableStateOf(false)
        val title = "Long application name"
        compose.setContent {
            Box(Modifier.width(90.dp)) {
                TileSearchElement(title, selected.value, onClick = {}, icon = {})
            }
        }
        val tile = compose.onNodeWithText(title)
        val bounds = tile.fetchSemanticsNode().boundsInRoot

        fun weight(): Int {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(title, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals(bounds, tile.fetchSemanticsNode().boundsInRoot)
            return checkNotNull(
                layouts
                    .single()
                    .layoutInput.style.fontWeight,
            ).weight
        }
        assertEquals(500, weight())
        compose.mainClock.autoAdvance = false
        try {
            for (value in listOf(true, false)) {
                compose.runOnIdle { selected.value = value }
                compose.mainClock.advanceTimeBy(AppMotion.SPATIAL_DURATION / 2L)
                assertTrue(weight() in 501..599)
                compose.mainClock.advanceTimeBy(AppMotion.SPATIAL_DURATION.toLong())
                assertEquals(if (value) 600 else 500, weight())
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun capitalRingShrinksIntoFirstLowercaseRingWithoutJoiningItsNeighbor() {
        val title = mutableStateOf("Outlook")
        lateinit var layout: TextLayoutResult
        compose.setContent {
            AnimatedText(
                text = title.value,
                modifier = Modifier.width(92.dp).background(Color.White).testTag("tile-label"),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = Color.Black,
                onTextLayout = { layout = it },
            )
        }
        val label = compose.onNodeWithTag("tile-label")
        val before = label.captureToImage().toPixelMap()

        fun slot(offset: Int) = layout.getBoundingBox(offset).let { floor(it.left).toInt() until ceil(it.right).toInt() }
        val capital = before.inkComponents(slot(0)).maxBy { it.width() }
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { title.value = "Погода" }
            val frames = List(12) {
                compose.mainClock.advanceTimeByFrame()
                label.captureToImage().toPixelMap()
            }
            compose.mainClock.advanceTimeBy(240)
            val lower = label
                .captureToImage()
                .toPixelMap()
                .inkComponents(slot(1))
                .maxBy { it.width() }
            assertTrue(lower.height() < capital.height() && lower.left > capital.left)
            val path = capital.left - 1..lower.right + 1
            var sawSmallerMovingRing = false
            for ((index, frame) in frames.withIndex()) {
                val shapes = frame.inkComponents(path)
                for (shape in shapes) {
                    assertTrue("Frame $index merged strokes across ${shape.width()} px, capital width ${capital.width()} px", shape.width() <= capital.width() + 2)
                    if (shape.left in capital.left + 1 until lower.left && shape.height() in lower.height() + 1 until capital.height() &&
                        shape.width() >= lower.width() - 1 && frame[shape.centerX(), shape.centerY()].red > 0.8f
                    ) {
                        sawSmallerMovingRing = true
                    }
                }
            }
            assertTrue("A smaller ring must move between the two native ink positions", sawSmallerMovingRing)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun PixelMap.inkComponents(columns: IntRange): List<Rect> {
        val dark = mutableSetOf<Int>()
        for (x in columns) {
            for (y in 0 until height) {
                if (this[x, y].red < 0.6f) dark.add(y * width + x)
            }
        }
        return buildList {
            while (dark.isNotEmpty()) {
                val seed = dark.first()
                dark.remove(seed)
                val queue = ArrayDeque(listOf(seed))
                val bounds = Rect(seed % width, seed / width, seed % width + 1, seed / width + 1)
                while (queue.isNotEmpty()) {
                    val pixel = queue.removeFirst()
                    val x = pixel % width
                    val y = pixel / width
                    bounds.union(x, y, x + 1, y + 1)
                    for (neighbor in intArrayOf(pixel - 1, pixel + 1, pixel - width, pixel + width)) {
                        if (dark.remove(neighbor)) queue.addLast(neighbor)
                    }
                }
                add(bounds)
            }
        }
    }
}
