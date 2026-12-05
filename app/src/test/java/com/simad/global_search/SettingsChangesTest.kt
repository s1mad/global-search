package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchPreferences
import com.simad.global_search.feature.settings.presentation.SettingsChanges
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import org.junit.Assert.*
import org.junit.Test

class SettingsChangesTest {
    @Test
    fun aliasEditingNormalizesLimitsAndRemovesOnlyTheEditedApplication() {
        val original = SearchPreferences(aliases = mapOf("other" to listOf("keep")))
        val entered = listOf(
            "  телега  ",
            "",
            "телега",
            "x".repeat(80),
        ) + (1..30).map { "name$it" }
        val saved = SettingsChanges.apply(
            original,
            SettingsEvent.Aliases(
                "app",
                entered,
            ),
        )
        val ordered = saved.aliases.getValue("app")
        assertTrue(ordered.indexOf("name1") < ordered.indexOf("name2"))
        assertEquals(
            16,
            saved.aliases.getValue("app").size,
        )
        assertEquals(
            "x".repeat(64),
            saved.aliases.getValue("app").single { it.startsWith("x") },
        )
        assertEquals(
            16,
            saved.aliases
                .getValue("app")
                .distinct()
                .size,
        )
        assertTrue("телега" in saved.aliases.getValue("app"))
        val cleared = SettingsChanges.apply(
            saved,
            SettingsEvent.Aliases(
                "app",
                listOf(
                    " ",
                    "",
                ),
            ),
        )
        assertEquals(
            original.aliases,
            cleared.aliases,
        )
    }

    @Test
    fun sourceReorderingPreservesEverySourceAndIgnoresIncompleteOrRepeatedLists() {
        val original = SearchPreferences()
        assertEquals(
            original,
            SettingsChanges.apply(
                original,
                SettingsEvent.SourceOrder(listOf(SearchSource.APPS)),
            ),
        )
        assertEquals(
            original,
            SettingsChanges.apply(
                original,
                SettingsEvent.SourceOrder(original.order.dropLast(1) + SearchSource.APPS),
            ),
        )
        val reversed = SettingsChanges.apply(
            original,
            SettingsEvent.SourceOrder(original.order.reversed()),
        )
        assertEquals(
            original.order.reversed(),
            reversed.order,
        )
        val clamped = SettingsChanges.apply(
            original,
            SettingsEvent.MoveSource(
                original.order.first(),
                -1,
            ),
        )
        assertEquals(
            original.order,
            clamped.order,
        )
        val moved = SettingsChanges.apply(
            original,
            SettingsEvent.MoveSource(
                original.order.first(),
                original.order.size,
            ),
        )
        assertEquals(
            original.order.drop(1) + original.order.first(),
            moved.order,
        )
        assertEquals(
            original.enabled,
            moved.enabled,
        )
    }
}
