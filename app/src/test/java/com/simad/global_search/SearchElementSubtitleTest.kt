package com.simad.global_search

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.simad.global_search.feature.search.presentation.subtitleMatchRanges
import com.simad.global_search.feature.search.ui.elements.highlightedSubtitle
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchElementSubtitleTest {
    private val highlight = SpanStyle(background = Color.Yellow)

    @Test
    fun findsEveryCaseInsensitiveMatchAndNormalizesQueryWhitespace() {
        assertEquals(
            listOf(0..9, 12..21),
            subtitleMatchRanges(text = "Blue Ocean, blue ocean", query = "  BLUE    ocean "),
        )
    }

    @Test
    fun highlightsAnAvailablePrefixButNotAnUnrelatedFragment() {
        assertEquals(listOf(8..16), subtitleMatchRanges(text = "Report: blue ocea", query = "BLUE OCEAN"))
        assertEquals(listOf(8..17), subtitleMatchRanges(text = "Report: blue ocea…", query = "BLUE OCEAN"))
        assertEquals(emptyList<IntRange>(), subtitleMatchRanges(text = "Report: blueberry", query = "blue ocean"))
    }

    @Test
    fun keepsTheWholeSubtitleAndStylesEachMatch() {
        val text = "Report: blue ocean, BLUE OCEAN forecast"
        val matches = subtitleMatchRanges(text = text, query = "blue ocean")
        val subtitle = highlightedSubtitle(text = text, matches = matches, highlight = highlight)
        assertEquals(text, subtitle.text)
        assertEquals(
            listOf(AnnotatedString.Range(highlight, 8, 18), AnnotatedString.Range(highlight, 20, 30)),
            subtitle.spanStyles,
        )
    }
}
