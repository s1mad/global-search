package com.simad.global_search

import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.feature.search.model.ContactNumber
import com.simad.global_search.feature.search.providers.contacts.MessageContactQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactActionsTest {
    @Test
    fun understandsMessageCommandsAndCommonInflectedNames() {
        val target = requireNotNull(MessageContactQuery.target("Написать Маше"))
        assertTrue(SearchNormalizer.normalize("Маша") in MessageContactQuery.names(target))
        assertEquals("Masha", MessageContactQuery.target("message Masha"))
        assertNull(MessageContactQuery.target("позвонить Маше"))
        assertNull(MessageContactQuery.target("message"))
    }

    @Test
    fun providesAnInternationalNumberOnlyWhenItIsKnown() {
        val known = ContactNumber.from(display = "(415) 555-0001", normalized = "+14155550001")
        assertEquals(ContactNumber("(415) 555-0001", "4155550001", "+14155550001"), known)
        assertEquals("+14155550001", ContactNumber.from(display = "+1 (415) 555-0001")?.international)
        assertNull(ContactNumber.from(display = "4155550001")?.international)
        assertNull(ContactNumber.from(display = "phone +14155550001"))
    }
}
