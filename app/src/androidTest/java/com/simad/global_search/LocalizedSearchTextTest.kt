package com.simad.global_search

import android.content.res.Configuration
import androidx.test.platform.app.InstrumentationRegistry
import com.simad.global_search.core.date.DateAnswer
import com.simad.global_search.feature.search.providers.calculator.toResult
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class LocalizedSearchTextTest {
    @Test
    fun contextualSettingsResultUsesTheActiveLocale() {
        val source = SettingsCatalog.searchItems(supportsSharedStorage = true).single { it.item.id == "source:APPS" }

        assertEquals("Sources & order · Apps", source.title(context(Locale.ENGLISH)))
        assertEquals("Источники и порядок · Приложения", source.title(context(Locale.forLanguageTag("ru"))))
    }

    @Test
    fun dateDistanceKeepsLocalizedQuantitiesAndTheCopiedText() {
        val answer = DateAnswer.Distance(days = -9, inWeeks = true)
        val english = answer.toResult(context(Locale.ENGLISH))
        val russian = answer.toResult(context(Locale.forLanguageTag("ru")))

        assertEquals("−1 week 2 days (−9 days)", english.title)
        assertEquals("−1 неделя 2 дня (−9 дней)", russian.title)
        assertEquals(
            com.simad.global_search.feature.search.model.ResultAction
                .Copy(russian.title),
            russian.action,
        )
    }

    private fun context(locale: Locale) = InstrumentationRegistry.getInstrumentation().targetContext.let { app ->
        app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(locale) })
    }
}
