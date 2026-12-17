package com.simad.global_search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simad.global_search.ui.AnimatedText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

@OptIn(ExperimentalTestApi::class)
class AnimatedTextMotionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun exchangingSimilarLettersAtOppositeEndsKeepsTheMiddleClear() {
        val value = mutableStateOf("OabcdefQ")
        lateinit var layout: TextLayoutResult
        compose.setContent {
            AnimatedText(
                text = value.value,
                modifier = Modifier.width(160.dp).background(Color.White).testTag("word"),
                fontSize = 20.sp,
                color = Color.Black,
                onTextLayout = { layout = it },
            )
        }
        val word = compose.onNodeWithTag("word")
        val initial = word.captureToImage().toPixelMap()
        val middle = compose.runOnIdle {
            layout.getBoundingBox(2).left.toInt() until layout.getBoundingBox(5).right.toInt()
        }
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { value.value = "QabcdefO" }
            val frames = List(12) {
                compose.mainClock.advanceTimeByFrame()
                word.captureToImage().toPixelMap()
            }
            compose.mainClock.advanceTimeBy(240)
            val final = word.captureToImage().toPixelMap()
            for ((index, frame) in frames.withIndex()) {
                var extraInk = 0
                for (y in 0 until frame.height) {
                    for (x in middle) {
                        if (initial[x, y].red > 0.9f && final[x, y].red > 0.9f && frame[x, y].red < 0.35f) extraInk++
                    }
                }
                assertTrue("Frame $index added $extraInk dark pixels between the ends", extraInk <= middle.count() * frame.height / 100)
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun nativeEndpointsAndInterruptedUpdatesExposeTheLatestText() {
        val value = mutableStateOf("100.00")
        val modifier = Modifier.width(160.dp)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(modifier = Modifier.background(Color.White)) {
                    AnimatedText(
                        text = value.value,
                        modifier = modifier.testTag("animated"),
                        fontSize = 24.sp,
                        color = Color.Black,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = value.value,
                        modifier = modifier.testTag("native"),
                        fontSize = 24.sp,
                        color = Color.Black,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        val animated = compose.onNodeWithTag("animated")
        val native = compose.onNodeWithTag("native")
        val start = animated.captureToImage()
        assertTrue(start.samePixels(native.captureToImage()))

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { value.value = "259.75" }
            compose.mainClock.advanceTimeBy(80)
            animated.assertTextEquals("259.75")
            val middle = animated.captureToImage()
            assertFalse(middle.samePixels(start))
            val previousTarget = native.captureToImage()
            assertFalse(middle.samePixels(previousTarget))

            compose.runOnIdle { value.value = "381.40" }
            compose.mainClock.advanceTimeByFrame()
            animated.assertTextEquals("381.40")
            val retarget = animated.captureToImage()
            val distanceToEndpoint = minOf(middle.pixelDistance(start), middle.pixelDistance(previousTarget))
            assertTrue(middle.pixelDistance(retarget) * 2f < distanceToEndpoint)

            compose.mainClock.advanceTimeBy(32)
            val interruptedFade = animated.captureToImage()
            compose.runOnIdle { value.value = "471.69" }
            compose.mainClock.advanceTimeByFrame()
            animated.assertTextEquals("471.69")
            val retargetDuringFade = animated.captureToImage()
            assertTrue(interruptedFade.pixelDistance(retargetDuringFade) * 2f < distanceToEndpoint)

            compose.mainClock.advanceTimeBy(240)
            assertTrue(animated.captureToImage().samePixels(native.captureToImage()))
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun aChangedCrossfadeKeyFadesBothNativeLayoutsAndRetargetsFromThePaintedFrame() {
        val update = mutableStateOf("" to "A")
        compose.setContent {
            val (key, text) = update.value
            AnimatedText(
                text = text,
                crossfadeKey = key,
                modifier = Modifier.width(160.dp).background(Color.White).testTag("result"),
                fontSize = 24.sp,
                color = Color.Black,
            )
        }
        val result = compose.onNodeWithTag("result")

        fun darkestPixel(image: ImageBitmap): Float {
            val pixels = image.toPixelMap()
            return (0 until pixels.height).minOf { y -> (0 until pixels.width).minOf { x -> pixels[x, y].red } }
        }

        val initial = result.captureToImage()
        assertTrue(darkestPixel(initial) < 0.1f)
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { update.value = "a" to "      A" }
            compose.mainClock.advanceTimeBy(96)
            result.assertTextEquals("      A")
            val during = result.captureToImage()
            assertTrue(darkestPixel(during) in 0.1f..0.9f)

            compose.runOnIdle { update.value = "" to "A" }
            compose.mainClock.advanceTimeByFrame()
            result.assertTextEquals("A")
            assertTrue(during.pixelDistance(result.captureToImage()) < during.pixelDistance(initial))

            compose.mainClock.advanceTimeBy(240)
            assertTrue(result.captureToImage().samePixels(initial))
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun ImageBitmap.samePixels(other: ImageBitmap): Boolean {
        if (width != other.width || height != other.height) return false
        val first = toPixelMap()
        val second = other.toPixelMap()
        return (0 until height).all { y -> (0 until width).all { x -> first[x, y] == second[x, y] } }
    }

    private fun ImageBitmap.pixelDistance(other: ImageBitmap): Float {
        require(width == other.width && height == other.height)
        val first = toPixelMap()
        val second = other.toPixelMap()
        var distance = 0f
        for (y in 0 until height) {
            for (x in 0 until width) {
                distance += abs(first[x, y].red - second[x, y].red)
            }
        }
        return distance
    }
}
