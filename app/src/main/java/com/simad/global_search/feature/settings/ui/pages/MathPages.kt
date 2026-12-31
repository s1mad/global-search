package com.simad.global_search.feature.settings.ui.pages

import androidx.compose.ui.res.stringResource
import com.simad.global_search.R
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.math.currency.RateSource
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.core.settings.SettingsSection
import com.simad.global_search.feature.settings.catalog.SettingsCatalog
import com.simad.global_search.feature.settings.catalog.SettingsSlot
import com.simad.global_search.feature.settings.presentation.SettingsEvent
import com.simad.global_search.feature.settings.ui.components.SettingsElementAction
import com.simad.global_search.feature.settings.ui.components.SettingsRow
import com.simad.global_search.feature.settings.ui.components.settingsGroup
import com.simad.global_search.feature.settings.ui.components.settingsHeading
import com.simad.global_search.ui.components.rememberCurrencyMenu

internal fun mathPage(): SettingsPage = listPage(SettingsSection.MATH, help = R.string.currency_settings_help) {
    settingsHeading(R.string.calculator)
    settingsGroup {
        this += sourceSwitchRow(SearchSource.CALCULATOR, R.string.settings_show_calculator)
        this += SettingsRow(
            item = SettingsCatalog.item(SettingId.DATE_CALCULATIONS.id),
            help = R.string.date_calculations_help,
            action = {
                SettingsElementAction.Switch(state.preferences.dateCalculations) { enabled ->
                    onEvent(SettingsEvent.DateCalculations(enabled))
                }
            },
        )
    }
    settingsHeading(R.string.unit_converter, separated = true)
    settingsGroup {
        this += sourceSwitchRow(SearchSource.CONVERTER, R.string.settings_show_converter)
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.QuickCurrency.name),
            action = {
                SettingsElementAction.Switch(state.preferences.quickCurrencyEnabled) { enabled ->
                    onEvent(SettingsEvent.QuickCurrencyEnabled(enabled))
                }
            },
        )
    }
    settingsGroup(separated = true) {
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.QuickCurrencyFrom.name),
            subtitle = { state.preferences.quickCurrencyPair.from.name },
            action = {
                val open = rememberCurrencyMenu(
                    current = state.preferences.quickCurrencyPair.from.name,
                    onChange = { onEvent(SettingsEvent.QuickCurrencyPair(state.preferences.quickCurrencyPair.withFrom(it))) },
                )
                SettingsElementAction.Chevron(onClick = open)
            },
        )
        this += SettingsRow(
            item = SettingsCatalog.item(SettingsSlot.QuickCurrencyTo.name),
            subtitle = { state.preferences.quickCurrencyPair.to.name },
            action = {
                val open = rememberCurrencyMenu(
                    current = state.preferences.quickCurrencyPair.to.name,
                    onChange = { onEvent(SettingsEvent.QuickCurrencyPair(state.preferences.quickCurrencyPair.withTo(it))) },
                )
                SettingsElementAction.Chevron(onClick = open)
            },
        )
        this += SettingsRow(SettingsCatalog.item(SettingId.SUGGESTED_CURRENCIES.id))
    }
    settingsGroup(separated = true, singleChoice = true) {
        RateSource.fiatSources.forEach { rate ->
            this += SettingsRow(
                item = SettingsCatalog.item(SettingsSlot.FiatRate.option(rate)),
                action = { SettingsElementAction.Radio(selected = state.preferences.rateSource == rate, onClick = { onEvent(SettingsEvent.CurrencySource(rate)) }) },
            )
        }
    }
    relatedSettings()
}

internal fun suggestedCurrenciesPage(): SettingsPage = listPage(SettingsSection.SUGGESTED_CURRENCIES, help = R.string.suggested_currencies_help) {
    QuickCurrency.entries.groupBy { it.crypto }.values.forEachIndexed { index, currencies ->
        settingsGroup(separated = index > 0) {
            currencies.forEach { currency ->
                this += SettingsRow(
                    item = SettingsCatalog.item(SettingsSlot.SuggestedCurrency.option(currency)),
                    subtitle = { if (currency.name == currency.symbol) currency.name else stringResource(R.string.suggested_currency_code_and_symbol, currency.name, currency.symbol) },
                    action = {
                        SettingsElementAction.Switch(currency in state.preferences.suggestedCurrencies) { enabled ->
                            onEvent(SettingsEvent.SuggestedCurrency(currency = currency, enabled = enabled))
                        }
                    },
                )
            }
        }
    }
}
