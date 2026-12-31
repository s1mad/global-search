package com.simad.global_search.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule val profile = BaselineProfileRule()

    @Test
    fun startup() = profile.collect(
        BuildConfig.SEARCH_PACKAGE,
        includeInStartupProfile = true,
    ) {
        pressHome()
        openSearch()
    }

    @Test
    fun searchAndSettings() = profile.collect(BuildConfig.SEARCH_PACKAGE) {
        pressHome()
        openSearch()
        device.searchAndNavigate()
    }
}
