package com.simad.global_search.ui.textmotion

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GlyphSilhouetteTest {
    @Test
    fun isolatesDisconnectedNeighborInkWithoutMovingTheRing() {
        val width = 28
        val height = 30
        val pixels = IntArray(width * height) { index ->
            val x = (index % width - 11.5f) / 8f
            val y = (index / width - 12.5f) / 9f
            if (x * x + y * y in 0.55f..1f) -1 else 0
        }
        val contaminated = pixels.copyOf()
        for (y in 18..28) {
            for (x in 25..27) contaminated[y * width + x] = -1
        }
        val clean = requireNotNull(glyphRaster(pixels, width, height, 2f, 2f))
        val raw = requireNotNull(glyphRaster(contaminated, width, height, 2f, 2f))
        val latin = GlyphPosition("o", 0, 0f, 11f)
        val cyrillic = GlyphPosition("о", 0, 0f, 11f)
        val filtered = requireNotNull(raw.forMorph(latin.usesIsolatedRingWith(cyrillic)))

        assertFalse(clean.silhouetteGeometry.matches(raw.silhouetteGeometry, 11f, 11f))
        assertEquals(clean.inkRect, filtered.inkRect)
        assertTrue(clean.silhouetteGeometry.matches(filtered.silhouetteGeometry, 11f, 11f))
        assertSame(clean, clean.forMorph(latin.usesIsolatedRingWith(cyrillic)))
        assertSame(raw, raw.forMorph(latin.usesIsolatedRingWith(latin.copy(text = "o\u0301"))))
        assertSame(raw, raw.forMorph(latin.usesIsolatedRingWith(latin.copy(text = "Q"))))
    }

    @Test
    fun keepsTheNearestCapitalRingEligibleWhenStrokeCoverageDiffers() {
        val capital = ring(innerRadius = 0.81f)
        val lowercase = ring(innerRadius = 0.67f)
        val before = listOf(
            GlyphPosition("O", 0, 49.5f, 48f),
            GlyphPosition("o", 0, 115f, 48f),
            GlyphPosition("o", 0, 135f, 48f),
        )
        val after = listOf(GlyphPosition("о", 0, 75f, 48f), GlyphPosition("о", 0, 110f, 48f))
        val source = listOf(
            GlyphSilhouette(Rect(37f, 20f, 62f, 48f), capital),
            GlyphSilhouette(Rect(106f, 27f, 124f, 48f), lowercase),
            GlyphSilhouette(Rect(126f, 27f, 144f, 48f), lowercase),
        )
        val destination = listOf(
            GlyphSilhouette(Rect(66f, 27f, 84f, 48f), lowercase),
            GlyphSilhouette(Rect(101f, 27f, 119f, 48f), lowercase),
        )
        val expected = listOf(
            SimilarGlyphMatch(LetterMatch(0, 0), OpticalPairKind.Silhouette),
            SimilarGlyphMatch(LetterMatch(1, 1), OpticalPairKind.Silhouette),
        )

        assertTrue(maskDifference(capital, lowercase) > 0.30f)
        val sourceMasks = listOf(capital, lowercase, lowercase)
        val strict = matchOpticalGlyphs(before, after, 38f) { old, _, kind, _ ->
            kind == OpticalPairKind.Silhouette && maskDifference(sourceMasks[old], lowercase) <= 0.30f
        }
        assertEquals(
            listOf(
                SimilarGlyphMatch(LetterMatch(1, 0), OpticalPairKind.Silhouette),
                SimilarGlyphMatch(LetterMatch(2, 1), OpticalPairKind.Silhouette),
            ),
            strict.similar,
        )

        val forward = matchOpticalGlyphs(before, after, 38f) { old, new, kind, _ ->
            kind == OpticalPairKind.Silhouette && source[old].matches(destination[new], 48f, 48f)
        }
        assertEquals(expected, forward.similar)

        val reverse = matchOpticalGlyphs(after, before, 38f) { old, new, kind, _ ->
            kind == OpticalPairKind.Silhouette && destination[old].matches(source[new], 48f, 48f)
        }
        assertEquals(expected, reverse.similar)
    }

    @Test
    fun requiresAnAlignedContourWithASingleEnclosedCounterForTheFallback() {
        val capital = GlyphSilhouette(Rect(0f, 0f, 25f, 28f), ring(innerRadius = 0.81f))
        val lowerBounds = Rect(0f, 7f, 18f, 28f)
        val concentric = GlyphSilhouette(lowerBounds, ring(innerRadius = 0.67f))
        val open = GlyphSilhouette(lowerBounds, ring(innerRadius = 0.67f) { x, y -> x > 0f && abs(y) < 0.14f })
        val split = GlyphSilhouette(lowerBounds, ring(innerRadius = 0.67f, addsBar = true))
        val squared = GlyphSilhouette(lowerBounds, ring(innerRadius = 0.67f, squared = true))
        val sameHeight = GlyphSilhouette(Rect(0f, 0f, 25f, 28f), ring(innerRadius = 0.67f))

        assertTrue(capital.matches(concentric, 28f, 28f))
        assertFalse(capital.matches(concentric, 28f, 33f))
        assertFalse(capital.matches(open, 28f, 28f))
        assertFalse(capital.matches(split, 28f, 28f))
        assertFalse(capital.matches(squared, 28f, 28f))
        assertFalse(capital.matches(sameHeight, 28f, 28f))
    }

    private fun ring(
        innerRadius: Float,
        addsBar: Boolean = false,
        squared: Boolean = false,
        removesInk: (Float, Float) -> Boolean = { _, _ -> false },
    ): FloatArray {
        val width = STRUCTURAL_MASK_SIDE + 2 * STRUCTURAL_MASK_BORDER
        val center = (width - 1) / 2f
        val radius = STRUCTURAL_MASK_SIDE / 2f
        return FloatArray(width * width) { index ->
            val x = (index % width - center) / radius
            val y = (index / width - center) / radius
            val radiusSquared = if (squared) maxOf(x * x, y * y) else x * x + y * y
            if (radiusSquared <= 1f && (radiusSquared >= innerRadius * innerRadius || (addsBar && abs(y) < 0.06f)) &&
                !removesInk(x, y)
            ) {
                1f
            } else {
                0f
            }
        }
    }
}
