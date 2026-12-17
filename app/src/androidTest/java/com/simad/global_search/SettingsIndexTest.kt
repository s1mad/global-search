package com.simad.global_search

import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.simad.global_search.core.search.MatchOptions
import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.feature.search.model.OpenAppSetting
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.providers.settings.SettingsSearchProvider
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsIndexTest {
    @Test
    fun findsLinksAndFixedOptionsInBothSupportedLanguages() = runBlocking {
        val provider = SettingsSearchProvider(ApplicationProvider.getApplicationContext())
        val queries = mapOf(
            "Appearance" to SettingId.APPEARANCE.id,
            "Оформление" to SettingId.APPEARANCE.id,
            "Event colors" to SettingId.CALENDAR_COLORS.id,
            "Цвет событий" to SettingId.CALENDAR_COLORS.id,
            "Countdown window 1 hour" to "calendarCountdownHours:1",
            "Период обратного отсчёта 1 час" to "calendarCountdownHours:1",
        )
        queries.forEach { (query, expected) ->
            val request = SearchRequest(query, SearchNormalizer.normalize(query), MatchOptions())
            val ids = provider.search(request).first().mapNotNull { (it.action as? OpenAppSetting)?.setting }
            assertTrue("$query returned $ids", expected in ids)
        }
    }

    @Test
    fun cancellingSettingsSearchStopsFurtherSystemLookups() = runBlocking {
        val request = SearchRequest("a", SearchNormalizer.normalize("a"), MatchOptions())
        var lookups = 0
        val search = launch {
            val searchScope = this
            val context = object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
                override fun getPackageManager(): PackageManager {
                    lookups++
                    if (lookups == 1) searchScope.cancel()
                    return super.getPackageManager()
                }
            }
            SettingsSearchProvider(context).search(request).first()
        }
        search.join()
        assertEquals(1, lookups)
    }
}
