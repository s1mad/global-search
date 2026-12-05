package com.simad.global_search.feature.search.providers.converter

import android.content.Context
import com.simad.global_search.R
import com.simad.global_search.core.math.conversion.ConversionAssessment
import com.simad.global_search.core.math.conversion.CurrencyConverter
import com.simad.global_search.core.math.conversion.UnitConverter
import com.simad.global_search.core.math.conversion.formatConversionResult
import com.simad.global_search.core.math.currency.CurrencyPair
import com.simad.global_search.core.math.currency.QuickCurrency
import com.simad.global_search.core.math.currency.RateSnapshot
import com.simad.global_search.core.math.currency.RateSource
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.data.preferences.currencyOptions
import com.simad.global_search.data.rates.CurrencyRepository
import com.simad.global_search.feature.search.model.ConversionSide
import com.simad.global_search.feature.search.model.CurrencyResolution
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.SearchAnalysis
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchProviderUpdate
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.SearchResultDetails
import com.simad.global_search.feature.search.model.toSearchResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
class ConverterSearchProvider
    @Inject
    constructor(
        private val currencies: CurrencyRepository,
        private val preferences: PreferencesRepository,
        @ApplicationContext private val context: Context,
    ) : SearchProvider {
        override val source = SearchSource.CONVERTER

        override fun search(request: SearchRequest) = updates(request).map { it.results }

        override fun updates(request: SearchRequest) = preferences.state
            .map { it.currencyOptions }
            .distinctUntilChanged()
            .flatMapLatest { options ->
                convert(request, options.source, options.pair, options.quickConversionEnabled)
            }

        private fun convert(
            request: SearchRequest,
            fiatSource: RateSource,
            pair: CurrencyPair,
            quickEnabled: Boolean,
        ) = flow {
            val unitAssessment = UnitConverter.assess(request.query)
            val units = unitAssessment.results.map { converted ->
                converted.toSearchResult(
                    id = "converter:${converted.id}",
                    expression = request.query,
                )
            }
            val quick = CurrencyConverter.quickRequest(request.query, pair).takeIf { quickEnabled }
            val queries = if (quick == null) {
                CurrencyConverter.requests(request.query, preferred = pair)
            } else {
                listOf(quick)
            }
            val analysis = SearchAnalysis.Converter(
                explicitCurrency = quick == null && queries.isNotEmpty(),
                unit = units.isNotEmpty() || unitAssessment.amountTooLarge,
            )
            val unitResults = if (units.isEmpty() && unitAssessment.amountTooLarge) listOf(amountTooLarge("unit")) else units
            if (queries.isEmpty()) {
                emit(SearchProviderUpdate(results = unitResults, analysis = analysis))
                return@flow
            }
            if (queries.all(CurrencyConverter.Request::amountTooLarge)) {
                emit(SearchProviderUpdate(results = unitResults + amountTooLarge("currency"), analysis = analysis))
                return@flow
            }
            val rateSource = if (queries.any { QuickCurrency.isCrypto(it.from) || QuickCurrency.isCrypto(it.to) }) {
                RateSource.COINBASE
            } else {
                fiatSource
            }

            fun results(snapshot: RateSnapshot): ConversionAssessment<SearchResult> {
                val assessment = CurrencyConverter.assess(requests = queries, snapshot = snapshot)
                val results = assessment.results.map { value ->
                    val output = "${formatConversionResult(value.preciseValue)} ${value.unit}"
                    SearchResult(
                        id = if (quick != null) "currency:quick" else "currency:${value.interpretation}",
                        title = output,
                        subtitle = "",
                        source = source,
                        score = 1100,
                        action = ResultAction.Copy(text = output, conversionSide = ConversionSide.TO),
                        details = SearchResultDetails.Currency(
                            request = value.request,
                            quick = quick != null,
                            resolution = CurrencyResolution.Ready(value.preciseValue),
                        ),
                    )
                }
                return ConversionAssessment(results, assessment.amountTooLarge)
            }

            fun status(resolution: CurrencyResolution.Status): SearchResult {
                val (stage, title, subtitle) = when (resolution) {
                    CurrencyResolution.Loading -> Triple("loading", R.string.currency_loading, "")

                    is CurrencyResolution.Unavailable -> when (resolution.reason) {
                        CurrencyResolution.Unavailable.Reason.MISSING_RATE -> Triple("unavailable", R.string.currency_rate_missing, "")

                        CurrencyResolution.Unavailable.Reason.DOWNLOAD_FAILED -> Triple(
                            "unavailable",
                            R.string.currency_unavailable,
                            context.getString(R.string.currency_download_failed),
                        )
                    }
                }
                return SearchResult(
                    id = if (quick != null) "currency:quick" else "currency:$stage",
                    title = context.getString(title),
                    subtitle = subtitle,
                    source = source,
                    score = 1000,
                    action = ResultAction.OpenUrl(url = rateSource.url),
                    details = queries.singleOrNull()?.let {
                        SearchResultDetails.Currency(request = it, quick = quick != null, resolution = resolution)
                    } ?: SearchResultDetails.CurrencyStatus(resolution),
                )
            }

            val cached = currencies.cached(rateSource)?.let(::results)
            emit(
                SearchProviderUpdate(
                    results = unitResults + when {
                        cached == null -> listOf(status(CurrencyResolution.Loading))
                        cached.results.isNotEmpty() -> cached.results
                        cached.amountTooLarge -> listOf(amountTooLarge("currency"))
                        else -> listOf(status(CurrencyResolution.Loading))
                    },
                    analysis = analysis,
                ),
            )
            val updated = currencies.refresh(rateSource)
            val snapshot = updated.snapshot
            val converted = snapshot?.let(::results)
            emit(
                SearchProviderUpdate(
                    results = unitResults + when {
                        converted == null -> listOf(status(CurrencyResolution.Unavailable(CurrencyResolution.Unavailable.Reason.DOWNLOAD_FAILED)))
                        converted.results.isNotEmpty() -> converted.results
                        converted.amountTooLarge -> listOf(amountTooLarge("currency"))
                        else -> listOf(status(CurrencyResolution.Unavailable(CurrencyResolution.Unavailable.Reason.MISSING_RATE)))
                    },
                    analysis = analysis,
                ),
            )
        }

        private fun amountTooLarge(kind: String) = SearchResult(
            id = "$kind:amount-too-large",
            title = context.getString(R.string.conversion_amount_too_large),
            subtitle = "",
            source = source,
            score = 1000,
            action = ResultAction.None,
            details = SearchResultDetails.ConversionLimit,
        )
    }
