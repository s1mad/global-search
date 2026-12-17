package com.simad.global_search.feature.search.di

import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.providers.actions.ActionsSearchProvider
import com.simad.global_search.feature.search.providers.apps.AppsSearchProvider
import com.simad.global_search.feature.search.providers.calculator.CalculatorSearchProvider
import com.simad.global_search.feature.search.providers.calendar.CalendarSearchProvider
import com.simad.global_search.feature.search.providers.contacts.ContactsSearchProvider
import com.simad.global_search.feature.search.providers.converter.ConverterSearchProvider
import com.simad.global_search.feature.search.providers.files.FilesSearchProvider
import com.simad.global_search.feature.search.providers.settings.SettingsSearchProvider
import com.simad.global_search.feature.search.providers.sms.SmsSearchProvider
import com.simad.global_search.feature.search.providers.web.WebSearchProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class SearchProviderModule {
    @Binds @IntoSet
    abstract fun apps(provider: AppsSearchProvider): SearchProvider

    @Binds @IntoSet
    abstract fun settings(provider: SettingsSearchProvider): SearchProvider

    @Binds @IntoSet
    abstract fun actions(provider: ActionsSearchProvider): SearchProvider

    @Binds @IntoSet
    abstract fun calculator(provider: CalculatorSearchProvider): SearchProvider

    @Binds @IntoSet
    abstract fun contacts(provider: ContactsSearchProvider): SearchProvider

    @Binds @IntoSet
    internal abstract fun sms(provider: SmsSearchProvider): SearchProvider

    @Binds @IntoSet
    abstract fun files(provider: FilesSearchProvider): SearchProvider

    @Binds @IntoSet
    abstract fun calendar(provider: CalendarSearchProvider): SearchProvider

    @Binds @IntoSet
    abstract fun converter(provider: ConverterSearchProvider): SearchProvider

    @Binds @IntoSet
    abstract fun web(provider: WebSearchProvider): SearchProvider
}
