package com.simad.global_search.benchmark

import android.app.SearchManager
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReleaseSmokeTest {
    @Test
    fun optimizedReleaseSearchesNavigatesAndLaunchesAnApp() {
        val instrument = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrument)
        instrument.context.startActivity(
            Intent(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
                .setClassName(
                    SEARCH_PACKAGE,
                    "$SEARCH_PACKAGE.SearchActivity",
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        device.searchInput()
        device.searchAndNavigate()
        val tile = device.enterAppQuery(
            "settings",
            "Settings",
        )
        val input = device.searchInput().visibleBounds
        assertTrue(
            "The app is not above the search input",
            tile.visibleBounds.bottom <= input.top,
        )
        tile.click()
        assertTrue(
            "The Settings app was not launched",
            device.wait(
                Until.hasObject(By.pkg("com.android.settings")),
                5_000,
            ),
        )
        device.waitForIdle()
        device.pressBack()
        assertEquals(
            "settings",
            device.searchInput().text,
        )
    }
}
