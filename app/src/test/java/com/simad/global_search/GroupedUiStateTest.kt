package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.data.preferences.PreferencesCodec
import com.simad.global_search.feature.settings.ui.components.moveReorderItem
import com.simad.global_search.ui.theme.fixedPalette
import com.simad.global_search.feature.settings.ui.components.sourceMoveActions
import org.junit.Assert.*
import org.junit.Test

class GroupedUiStateTest {
    @Test
    fun wallpaperColorsAreAvailableFromAndroid12() {
        val default = PreferencesCodec.decodeSettings(settings = null).palette
        assertEquals(ThemePalette.SYSTEM, default)
        assertEquals(ThemePalette.BLUE, default.effective(30))
        assertEquals(ThemePalette.SYSTEM, default.effective(31))
        assertEquals(ThemePalette.entries - ThemePalette.SYSTEM, ThemePalette.available(30))
        assertEquals(ThemePalette.entries, ThemePalette.available(31))
    }

    @Test
    fun fixedWallpaperFallbackUsesBlueInBothModes() {
        listOf(false, true).forEach { dark ->
            assertEquals(fixedPalette(ThemePalette.BLUE, dark).primary, fixedPalette(ThemePalette.SYSTEM, dark).primary)
        }
    }

    @Test
    fun savedPalettesRemainSelected() {
        ThemePalette.entries.forEach { palette ->
            val saved = palette("""{"schemaVersion":2,"palette":"${palette.name}"}""")
            assertEquals(palette, saved)
            assertEquals(palette, saved.effective(31))
            assertEquals(if (palette == ThemePalette.SYSTEM) ThemePalette.BLUE else palette, saved.effective(30))
        }
        assertEquals(ThemePalette.SYSTEM, palette("""{"schemaVersion":2,"palette":"unknown"}"""))
    }

    private fun palette(settings: String): ThemePalette = PreferencesCodec
        .decodeSettings(
            settings = settings,
        ).palette

    @Test
    fun sourceActionsOfferOnlyMovesWithinTheCurrentOrder() {
        val order = listOf(SearchSource.CALENDAR, SearchSource.APPS, SearchSource.SETTINGS)
        val moves = mutableListOf<Pair<SearchSource, Int>>()

        fun actions(
            source: SearchSource,
            sources: List<SearchSource> = order,
        ) = sourceMoveActions(sources, source, "farther", "closer") { item, delta ->
            moves += item to delta
        }

        val first = actions(SearchSource.CALENDAR)
        val middle = actions(SearchSource.APPS)
        val last = actions(SearchSource.SETTINGS)
        assertEquals("farther", first.single().label)
        assertEquals(listOf("farther", "closer"), middle.map { it.label })
        assertEquals("closer", last.single().label)
        assertTrue(actions(SearchSource.APPS, listOf(SearchSource.APPS)).isEmpty())
        assertTrue(actions(SearchSource.APPS, emptyList()).isEmpty())

        (first + middle + last).forEach { assertTrue(it.action()) }
        assertEquals(
            listOf(
                SearchSource.CALENDAR to 1,
                SearchSource.APPS to 1,
                SearchSource.APPS to -1,
                SearchSource.SETTINGS to -1,
            ),
            moves,
        )
    }

    @Test
    fun draggingMovesOnlyTheRequestedRowAndPreservesAllItems() {
        val original = listOf(
            "apps",
            "calendar",
            "settings",
            "contacts",
        )
        assertEquals(
            listOf(
                "calendar",
                "apps",
                "settings",
                "contacts",
            ),
            moveReorderItem(
                original,
                "apps",
                1,
            ),
        )
        assertEquals(
            listOf(
                "apps",
                "settings",
                "calendar",
                "contacts",
            ),
            moveReorderItem(
                original,
                "settings",
                -1,
            ),
        )
        assertEquals(
            listOf(
                "calendar",
                "settings",
                "contacts",
                "apps",
            ),
            moveReorderItem(
                original,
                "apps",
                3,
            ),
        )
        assertEquals(
            listOf(
                "apps",
                "calendar",
                "settings",
                "contacts",
            ),
            original,
        )
    }

    @Test
    fun draggingAtBoundariesAndUnknownRowsLeavesOrderUnchanged() {
        val original = listOf(
            "apps",
            "calendar",
        )
        assertSame(
            original,
            moveReorderItem(
                original,
                "apps",
                -1,
            ),
        )
        assertSame(
            original,
            moveReorderItem(
                original,
                "calendar",
                1,
            ),
        )
        assertSame(
            original,
            moveReorderItem(
                original,
                "missing",
                1,
            ),
        )
        assertSame(
            original,
            moveReorderItem(
                original,
                "apps",
                2,
            ),
        )
        assertEquals(
            emptyList<String>(),
            moveReorderItem(
                emptyList(),
                "apps",
                1,
            ),
        )
    }
}
