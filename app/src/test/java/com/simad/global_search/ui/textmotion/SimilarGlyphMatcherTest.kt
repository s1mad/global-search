package com.simad.global_search.ui.textmotion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SimilarGlyphMatcherTest {
    @Test
    fun usesTheShapeCheckForNewLettersAndDiacritics() {
        val examples = listOf(
            Triple("Q", "Ԛ", OpticalPairKind.Discovered),
            Triple("Y", "Ү", OpticalPairKind.Discovered),
            Triple("Г", "Ғ", OpticalPairKind.Discovered),
            Triple("г", "ғ", OpticalPairKind.Discovered),
            Triple("O", "Ö", OpticalPairKind.Diacritic),
            Triple("n", "n\u0303", OpticalPairKind.Diacritic),
            Triple("S", "Ѕ", OpticalPairKind.Silhouette),
            Triple("s", "ѕ", OpticalPairKind.Silhouette),
        )
        for ((from, to, kind) in examples) {
            val old = positions(from)
            val new = positions(to)
            val withShape = matchOpticalGlyphs(old, new, 10f) { _, _, candidate, _ -> candidate == kind }
            val withoutShape = matchOpticalGlyphs(old, new, 10f) { _, _, _, _ -> false }
            assertEquals("$from / $to", listOf(SimilarGlyphMatch(LetterMatch(0, 0), kind)), withShape.similar)
            assertTrue("$from / $to", withoutShape.similar.isEmpty())
        }
    }

    @Test
    fun usesStructuralGeometryInBothDirections() {
        val examples = listOf(
            Triple("Q", "O", OpticalPairKind.Tail),
            Triple("m", "п", OpticalPairKind.Arch),
            Triple("V", "X", OpticalPairKind.Diagonals),
            Triple("F", "Ϝ", OpticalPairKind.Shelves),
        )
        for ((first, second, kind) in examples) {
            for ((from, to) in listOf(first to second, second to first)) {
                val old = positions(from)
                val new = positions(to)
                val withShape = matchOpticalGlyphs(old, new, 10f) { _, _, candidate, _ -> candidate == kind }
                val withoutShape = matchOpticalGlyphs(old, new, 10f) { _, _, candidate, _ -> candidate != kind }
                assertEquals("$from / $to", listOf(SimilarGlyphMatch(LetterMatch(0, 0), kind)), withShape.similar)
                assertTrue("$from / $to", withoutShape.similar.isEmpty())
                if (kind != OpticalPairKind.Shelves) {
                    assertEquals("$from / $to", from == first, old.single().isShapeReference(new.single(), kind))
                }
            }
        }
    }

    @Test
    fun usesHalfTurnGeometryInBothDirectionsAfterDirectGeometryRejects() {
        for ((from, to) in listOf("d" to "p", "p" to "d")) {
            val old = positions(from)
            val new = positions(to)
            val rotated = matchOpticalGlyphs(old, new, 10f) { _, _, kind, _ -> kind == OpticalPairKind.Rotate }
            val direct = matchOpticalGlyphs(old, new, 10f) { _, _, _, _ -> true }
            val rejected = matchOpticalGlyphs(old, new, 10f) { _, _, _, _ -> false }
            assertEquals("$from / $to", listOf(SimilarGlyphMatch(LetterMatch(0, 0), OpticalPairKind.Rotate)), rotated.similar)
            assertEquals("$from / $to", listOf(SimilarGlyphMatch(LetterMatch(0, 0), OpticalPairKind.Discovered)), direct.similar)
            assertTrue("$from / $to", rejected.similar.isEmpty())
            assertEquals("$from / $to", from < to, old.single().isShapeReference(new.single(), OpticalPairKind.Rotate))
        }
    }

    @Test
    fun keepsLowercaseBAndQInCompactWithoutCheckingTheirShapes() {
        for ((from, to) in listOf("b" to "q", "q" to "b")) {
            var shapeChecks = 0
            val result = matchOpticalGlyphs(positions(from, "i", "x"), positions(to, "i", "x"), 10f) { _, _, _, _ ->
                shapeChecks++
                true
            }

            assertEquals("$from / $to", listOf(LetterMatch(1, 1), LetterMatch(2, 2)), result.exact)
            assertTrue("$from / $to", result.similar.isEmpty())
            assertEquals("$from / $to", 0, shapeChecks)
        }
    }

    @Test
    fun keepsDirectLookalikesBeforeCloserHalfTurns() {
        val result = matchOpticalGlyphs(positions("p"), positions("d", "р"), 10f) { _, _, kind, _ ->
            kind == OpticalPairKind.Silhouette || kind == OpticalPairKind.Rotate
        }
        assertEquals(listOf(SimilarGlyphMatch(LetterMatch(0, 1), OpticalPairKind.Silhouette)), result.similar)

        val discovered = matchOpticalGlyphs(positions("Q"), positions("d", "Ԛ"), 10f) { _, after, kind, _ ->
            kind == OpticalPairKind.Rotate || (kind == OpticalPairKind.Discovered && after == 1)
        }
        assertEquals(listOf(SimilarGlyphMatch(LetterMatch(0, 1), OpticalPairKind.Discovered)), discovered.similar)
    }

    @Test
    fun keepsAnExactOccurrenceWhenItsTravelIsComparable() {
        val result = matchOpticalGlyphs(
            positions("Q", "Q", "Q"),
            positions("Ԛ", "Q", "Ԛ"),
            10f,
        ) { _, _, _, _ -> true }

        assertEquals(listOf(LetterMatch(1, 1)), result.exact)
        assertEquals(listOf(LetterMatch(0, 0), LetterMatch(2, 2)), result.similar.map { it.pair })

        val structural = matchOpticalGlyphs(positions("Q", "O"), positions("O"), 10f) { _, _, _, _ -> true }
        assertEquals(listOf(LetterMatch(1, 0)), structural.exact)
        assertTrue(structural.similar.isEmpty())
    }

    @Test
    fun morphsDistantStructuralExchangesInPlaceInBothDirections() {
        val first = positions("O", "a", "b", "c", "d", "e", "f", "Q")
        val second = positions("Q", "a", "b", "c", "d", "e", "f", "O")
        for ((old, new) in listOf(first to second, second to first)) {
            val result = matchOpticalGlyphs(old, new, 10f) { _, _, kind, _ -> kind == OpticalPairKind.Tail }

            assertEquals((1..6).map { LetterMatch(it, it) }, result.exact)
            assertEquals(listOf(0, 7).map { SimilarGlyphMatch(LetterMatch(it, it), OpticalPairKind.Tail) }, result.similar)
        }
    }

    @Test
    fun favorsACloserVerifiedSilhouetteAtAShorterDistanceThanAStructuralMorph() {
        val latin = positions("p").single()
        val old = listOf(latin.copy(text = "р"), latin.copy(centerX = 9f))
        val accepted = matchOpticalGlyphs(old, listOf(latin), 10f) { _, _, kind, _ ->
            kind == OpticalPairKind.Silhouette
        }
        val rejected = matchOpticalGlyphs(old, listOf(latin), 10f) { _, _, _, _ -> false }

        assertTrue(accepted.exact.isEmpty())
        assertEquals(listOf(SimilarGlyphMatch(LetterMatch(0, 0), OpticalPairKind.Silhouette)), accepted.similar)
        assertEquals(listOf(LetterMatch(1, 0)), rejected.exact)
        assertTrue(rejected.similar.isEmpty())
    }

    @Test
    fun asksForStrongerShapeEvidenceWhenAnApproximatePairCompetesWithExactText() {
        val local = positions("C")
        val new = positions("O")
        val distant = new.single().copy(centerX = 60f)
        val withoutCompetition = matchOpticalGlyphs(local, new, 10f) { _, _, kind, competesWithExact ->
            kind == OpticalPairKind.Approximate && !competesWithExact
        }
        val withCompetition = matchOpticalGlyphs(local + distant, new, 10f) { _, _, kind, competesWithExact ->
            kind == OpticalPairKind.Approximate && !competesWithExact
        }

        assertEquals(listOf(SimilarGlyphMatch(LetterMatch(0, 0), OpticalPairKind.Approximate)), withoutCompetition.similar)
        assertEquals(listOf(LetterMatch(1, 0)), withCompetition.exact)
        assertTrue(withCompetition.similar.isEmpty())
    }

    @Test
    fun usesTheBestCombinationOfExactAndOpticalMatches() {
        val old = positions("p", "р")
        val new = listOf(old[1].copy(centerX = -2f), old[0].copy(centerX = 6f))
        val result = matchOpticalGlyphs(old, new, 10f) { _, _, kind, _ -> kind == OpticalPairKind.Silhouette }

        assertTrue(result.exact.isEmpty())
        assertEquals(listOf(0, 1).map { SimilarGlyphMatch(LetterMatch(it, it), OpticalPairKind.Silhouette) }, result.similar)
    }

    @Test
    fun keepsTheVisualOrderOfEquallyCostlyDuplicateExactMatches() {
        val old = listOf(
            GlyphPosition("p", 0, 0f, 0f),
            GlyphPosition("p", 0, 2f, 0f),
            GlyphPosition("p", 0, 4f, 0f),
            GlyphPosition("р", 0, 4f, 0f),
        )
        val new = listOf(
            GlyphPosition("p", 0, 1f, 0f),
            GlyphPosition("р", 0, 4.1f, 0f),
            GlyphPosition("p", 0, 11f, 0f),
            GlyphPosition("p", 0, 13f, 0f),
        )
        val result = matchOpticalGlyphs(old, new, 10f) { _, _, kind, _ -> kind == OpticalPairKind.Silhouette }

        assertEquals(listOf(LetterMatch(0, 0), LetterMatch(1, 2), LetterMatch(2, 3), LetterMatch(3, 1)), result.exact)
        assertTrue(result.similar.isEmpty())
    }

    @Test
    fun keepsAnUnchangedWordTogetherWhenItSwapsLinesWithAnotherWord() {
        val old = word("Oa", 0, 0) + word("Qa", 1, 1)
        val new = word("Qa", 0, 0) + word("Oa", 1, 1)
        var shapeChecks = 0
        val result = matchOpticalGlyphs(old, new, 10f) { _, _, _, _ ->
            shapeChecks++
            true
        }

        assertEquals(listOf(LetterMatch(0, 2), LetterMatch(1, 3), LetterMatch(2, 0), LetterMatch(3, 1)), result.exact)
        assertTrue(result.similar.isEmpty())
        assertEquals(0, shapeChecks)
    }

    @Test
    fun preservesTheCloserUnchangedWordWhenADuplicateDisappears() {
        val old = word("Oa", 0, 0) + word("Oa", 1, 1)
        val new = word("Oa", 0, 1) + word("Qa", 1, 0)
        val result = matchOpticalGlyphs(old, new, 10f) { _, _, kind, _ -> kind == OpticalPairKind.Tail }

        assertEquals(listOf(LetterMatch(1, 3), LetterMatch(2, 0), LetterMatch(3, 1)), result.exact)
        assertEquals(listOf(SimilarGlyphMatch(LetterMatch(0, 2), OpticalPairKind.Tail)), result.similar)
    }

    @Test
    fun doesNotAnchorADistantExactGlyphInsideAnEditedWord() {
        val old = word("abOcdX", 0, 0) + word("calm", 1, 1)
        val new = word("abQxyyyyOcdZ", 0, 0) + word("calm", 1, 1)
        val result = matchOpticalGlyphs(old, new, 10f) { _, _, kind, _ -> kind == OpticalPairKind.Tail }

        assertEquals(listOf(SimilarGlyphMatch(LetterMatch(2, 2), OpticalPairKind.Tail)), result.similar)
        assertEquals(
            listOf(LetterMatch(0, 0), LetterMatch(1, 1), LetterMatch(3, 9), LetterMatch(4, 10)) +
                (6..9).map { LetterMatch(it, it + 6) },
            result.exact,
        )
    }

    @Test
    fun keepsExcludedPairsAndDistantLettersInCompact() {
        for ((from, to) in listOf("c" to "к", "К" to "С", "0" to "O", "س" to "ش", "rn" to "m", "o\u0301\u0308" to "ö")) {
            val result = matchOpticalGlyphs(positions(from), positions(to), 10f) { _, _, _, _ -> true }
            assertTrue("$from / $to", result.similar.isEmpty())
        }
        val old = positions("F")
        val new = listOf(GlyphPosition("Ϝ", 1, 0f, 20f), GlyphPosition("Ϝ", 0, 20f, 0f))
        val result = matchOpticalGlyphs(old, new, 10f) { _, _, _, _ -> true }
        assertTrue(result.similar.isEmpty())
    }

    @Test
    fun limitsShapeChecksInLongLines() {
        val old = positions(*Array(1_000) { "a" })
        val new = positions(*Array(1_000) { "b" })
        var checks = 0
        val result = matchOpticalGlyphs(old, new, 10f) { _, _, _, _ ->
            checks++
            false
        }

        assertTrue(result.similar.isEmpty())
        assertTrue("shape checks: $checks", checks in 1..384)
    }

    @Test
    fun keepsNearbyExactDuplicatesInALargeGroupWithOneOpticalEdit() {
        val old = positions(*Array(1_000) { "p" })
        val new = old.mapIndexed { index, glyph ->
            glyph.copy(text = if (index == 500) "р" else glyph.text, centerX = glyph.centerX + 1f)
        }
        val result = matchOpticalGlyphs(old, new, 10f) { _, _, kind, _ -> kind == OpticalPairKind.Silhouette }

        assertEquals(old.indices.filter { it != 500 }.map { LetterMatch(it, it) }, result.exact)
        assertEquals(listOf(SimilarGlyphMatch(LetterMatch(500, 500), OpticalPairKind.Silhouette)), result.similar)
    }

    private fun positions(vararg text: String): List<GlyphPosition> = text.mapIndexed { index, glyph ->
        GlyphPosition(glyph, 0, index * 10f, 0f)
    }

    private fun word(
        text: String,
        word: Int,
        line: Int,
    ): List<GlyphPosition> = text.mapIndexed { index, glyph ->
        GlyphPosition(glyph.toString(), line, index * 10f, line * 20f, word)
    }
}
