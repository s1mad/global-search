package com.simad.global_search

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.AnimationPreferences
import com.simad.global_search.core.settings.AnimationType
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.ui.components.ColumnPreviewSetting
import com.simad.global_search.ui.theme.AppMotion
import com.simad.global_search.ui.theme.LocalAnimationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ColumnPreviewMotionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun previewResizesKeepsOneDescriptionAndHandlesReversal() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = SearchSource.FILES
        val title = context.getString(source.title)
        val one = compose.onNodeWithContentDescription(context.getString(R.string.column_preview_one, title))
        val two = compose.onNodeWithContentDescription(context.getString(R.string.column_preview_two, title))
        val count = mutableStateOf(2)
        val enabled = mutableStateOf(true)
        compose.setContent {
            val types = if (enabled.value) AnimationType.entries.toSet() else AnimationType.entries.toSet() - AnimationType.PANELS
            CompositionLocalProvider(LocalAnimationPolicy provides AnimationPreferences(manualTypes = types).resolve(null, false, false)) {
                MaterialTheme {
                    ColumnPreviewSetting(SettingsCatalog.item(SettingId.FILE_COLUMNS.id), source, count.value, onChange = {})
                }
            }
        }
        val compact = two.fetchSemanticsNode().boundsInRoot.height
        compose.mainClock.autoAdvance = false
        try {
            count.value = 1
            compose.mainClock.advanceTimeBy(AppMotion.SPATIAL_DURATION / 2L)
            two.assertDoesNotExist()
            val middle = one.fetchSemanticsNode().boundsInRoot.height
            assertTrue(middle > compact)
            count.value = 2
            compose.mainClock.advanceTimeBy(AppMotion.SPATIAL_DURATION * 2L)
            one.assertDoesNotExist()
            assertEquals(compact, two.fetchSemanticsNode().boundsInRoot.height, 1f)
            enabled.value = false
            count.value = 1
            compose.mainClock.advanceTimeByFrame()
            two.assertDoesNotExist()
            val expanded = one.fetchSemanticsNode().boundsInRoot.height
            assertTrue(expanded > middle)
            compose.mainClock.advanceTimeBy(AppMotion.SPATIAL_DURATION * 2L)
            assertEquals(expanded, one.fetchSemanticsNode().boundsInRoot.height, 1f)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }
}
