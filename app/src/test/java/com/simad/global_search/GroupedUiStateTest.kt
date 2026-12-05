package com.simad.global_search

import com.simad.global_search.core.settings.ThemePalette
import com.simad.global_search.data.preferences.PreferencesCodec
import com.simad.global_search.feature.settings.ui.components.moveReorderItem
import org.junit.Assert.*
import org.junit.Test

class GroupedUiStateTest {
    @Test
    fun freshPreferencesUseWallpaperColors() {
        assertEquals(ThemePalette.SYSTEM, PreferencesCodec.decodeSettings(settings = null).palette)
    }

    @Test
    fun legacyWallpaperPreferenceKeepsItsPalette() {
        assertEquals(ThemePalette.SYSTEM, palette("""{"dynamicColor":true}"""))
        assertEquals(ThemePalette.BLUE, palette("""{"dynamicColor":false}"""))
        assertEquals(ThemePalette.SYSTEM, palette("""{"palette":"unknown","dynamicColor":true}"""))
        assertEquals(ThemePalette.BLUE, palette("""{"palette":"","dynamicColor":false}"""))
    }

    @Test
    fun savedPalettesTakePrecedenceOverLegacyPreference() {
        ThemePalette.entries.forEach { palette ->
            assertEquals(palette, palette("""{"palette":"${palette.name}","dynamicColor":true}"""))
            assertEquals(palette, palette("""{"palette":"${palette.name}","dynamicColor":false}"""))
        }
    }

    private fun palette(settings: String): ThemePalette = PreferencesCodec
        .decodeSettings(
            settings = settings,
        ).palette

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
