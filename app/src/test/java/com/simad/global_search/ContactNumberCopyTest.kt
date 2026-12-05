package com.simad.global_search

import com.simad.global_search.feature.search.model.ContactNumber
import org.junit.Assert.assertEquals
import org.junit.Test

class ContactNumberCopyTest {
    @Test
    fun copiesTheCanonicalDigitsWithoutDisplaySeparators() {
        assertEquals("+79991234567", ContactNumber.from(display = "+7 (999) 123-45-67")?.copyText)
        assertEquals("+79991234567", ContactNumber.from(display = "8 999 123-45-67", normalized = "+79991234567")?.copyText)
        assertEquals("5550123", ContactNumber.from(display = "555-0123")?.copyText)
    }
}
