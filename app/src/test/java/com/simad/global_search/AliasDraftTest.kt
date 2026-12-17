package com.simad.global_search

import com.simad.global_search.feature.settings.ui.pages.AliasDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AliasDraftTest {
    @Test
    fun editingKeepsOrderAndOnlyOneEmptyField() {
        val opened = AliasDraft.open(listOf("Zulu", "Alpha"))
        assertEquals(listOf("Alpha", "Zulu", ""), opened.fields.map { it.text })

        val entered = opened.edit(id = opened.fields.last().id, text = " Beta ", focusedId = opened.fields.last().id)
        assertEquals(listOf("Alpha", "Zulu", " Beta ", ""), entered.fields.map { it.text })

        val earlier = entered.fields[1].id
        val trailing = entered.fields.last().id
        val cleared = entered.edit(id = earlier, text = "", focusedId = earlier)
        assertEquals(listOf("Alpha", "", " Beta "), cleared.fields.map { it.text })
        assertTrue(cleared.fields.none { it.id == trailing })

        val removed = cleared.remove(earlier)
        assertEquals(listOf("Alpha", " Beta "), removed.fields.map { it.text })
        val refilled = removed.edit(id = removed.fields.last().id, text = "Gamma", focusedId = null)
        assertEquals(listOf("Alpha", "Gamma", ""), refilled.fields.map { it.text })
        assertTrue(refilled.fields.last().id > trailing)
    }

    @Test
    fun deletingTheFirstNamePreservesTheOtherFields() {
        val opened = AliasDraft.open(listOf("Zulu", "Alpha", "Beta"))
        val removed = opened.remove(opened.fields.first().id)
        assertEquals(opened.fields.drop(1), removed.fields)
        assertEquals(opened.nextId, removed.nextId)
    }

    @Test
    fun deletingTheOnlyEmptyFieldAllowsAddingItAgain() {
        val opened = AliasDraft.open(emptyList())
        val removed = opened.remove(opened.fields.single().id)
        assertTrue(removed.fields.isEmpty())
        assertTrue(removed.canAddEmpty)
        val added = removed.addEmpty()
        assertEquals("", added.fields.single().text)
        assertTrue(added.fields.single().id > opened.fields.single().id)
    }
}
