package com.simad.global_search

import com.simad.global_search.core.search.FuzzyMode
import com.simad.global_search.core.search.MatchOptions
import com.simad.global_search.core.search.SearchDocument
import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.feature.search.providers.contacts.ContactNameSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactNameSearchTest {
    @Test
    fun findsMisspelledEnglishFamilyNamesWithRussianQueries() {
        val query = listOf(SearchNormalizer.normalize("мама"))
        val mother = SearchDocument.create(id = "mother", labels = listOf("mather"))
        val literal = SearchDocument.create(id = "literal", labels = listOf("Мама"))
        val unrelated = SearchDocument.create(id = "unrelated", labels = listOf("Matthew Smith"))
        val search = ContactNameSearch(queries = query, options = MatchOptions())
        assertTrue(search.score(mother) > 0)
        assertTrue(search.score(literal) > search.score(mother))
        assertEquals(0, search.score(unrelated))
        assertEquals(0, ContactNameSearch(queries = query, options = MatchOptions(fuzzy = FuzzyMode.OFF)).score(mother))
    }
}
