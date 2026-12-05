package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.feature.search.model.SearchInput
import org.junit.Assert.*
import org.junit.Test

class SearchInputTest {
    @Test
    fun editingThePrefixUpdatesTheParsedSourceAndQuery() {
        val input = SearchInput.start("calc: 2+2")
        assertEquals(SearchSource.CALCULATOR, input.parsed.source)
        assertEquals("2+2", input.parsed.query)

        val edited = input.changeQuery("calendar: tomorrow")
        assertEquals("calendar: tomorrow", edited.text)
        assertEquals(SearchSource.CALENDAR, edited.parsed.source)
        assertEquals("tomorrow", edited.parsed.query)

        val unscoped = edited.changeQuery("tomorrow")
        assertNull(unscoped.parsed.source)
        assertEquals("tomorrow", unscoped.parsed.query)
    }

    @Test
    fun newAndEditedQueriesHaveTheSameLengthLimit() {
        val long = "x".repeat(600)
        val expected = "x".repeat(512)
        assertEquals(
            expected,
            SearchInput.start(long).text,
        )
        assertEquals(
            expected,
            SearchInput().changeQuery(long).text,
        )
        assertEquals(
            expected,
            SearchInput.start(long).parsed.query,
        )
    }
}
