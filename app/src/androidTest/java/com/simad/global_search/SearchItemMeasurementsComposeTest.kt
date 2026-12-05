package com.simad.global_search

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.simad.global_search.feature.search.presentation.SearchDraft
import com.simad.global_search.feature.search.ui.layout.SearchGridItem
import com.simad.global_search.feature.search.ui.layout.SearchItemMeasurements
import com.simad.global_search.feature.search.ui.layout.geometry
import com.simad.global_search.feature.search.ui.layout.key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class SearchItemMeasurementsComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun measurementsFollowCurrentDraftContentsAndRemoval() {
        val first = SearchGridItem.Draft(SearchDraft(1, "first"))
        val editedFirst = SearchGridItem.Draft(SearchDraft(1, "edited"))
        val second = SearchGridItem.Draft(SearchDraft(2, "second"))
        val editedSecond = SearchGridItem.Draft(SearchDraft(2, "updated"))
        val entries = mutableStateOf(listOf(first, second))
        val measurements = SearchItemMeasurements()
        var firstHeight = 0
        var secondHeight = 0

        compose.setContent {
            val density = LocalDensity.current
            firstHeight = with(density) { 40.dp.roundToPx() }
            secondHeight = with(density) { 64.dp.roundToPx() }
            BoxWithConstraints(Modifier.height(240.dp)) {
                val current = entries.value
                SideEffect { measurements.retain(current) }
                LazyVerticalGrid(columns = GridCells.Fixed(1), modifier = Modifier.width(maxWidth)) {
                    items(current, key = { it.key() }) { entry ->
                        val spacing = with(measurements) { Modifier.measureSearchItem(entry, entry.key(), entry.geometry()) }
                        Text(
                            text = entry.draft.text,
                            modifier = spacing.height(if (entry.id == 1) 40.dp else 64.dp),
                        )
                    }
                }
            }
        }

        compose.runOnIdle {
            assertEquals(firstHeight, measurements.heightOf(first))
            assertEquals(secondHeight, measurements.heightOf(second))
            entries.value = listOf(editedSecond, editedFirst)
        }
        compose.runOnIdle {
            assertEquals(firstHeight, measurements.heightOf(editedFirst))
            assertEquals(secondHeight, measurements.heightOf(editedSecond))
            assertNull(measurements.heightOf(first))
            assertNull(measurements.heightOf(second))
            entries.value = listOf(editedFirst)
        }
        compose.runOnIdle {
            assertEquals(firstHeight, measurements.heightOf(editedFirst))
            assertNull(measurements.heightOf(editedSecond))
            entries.value = listOf(editedSecond, editedFirst)
        }
        compose.runOnIdle {
            assertEquals(firstHeight, measurements.heightOf(editedFirst))
            assertEquals(secondHeight, measurements.heightOf(editedSecond))
        }
    }
}
