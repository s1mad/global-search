package com.simad.global_search.feature.search.model

import com.simad.global_search.core.math.conversion.CurrencyConverter
import com.simad.global_search.core.math.conversion.UnitConverter
import com.simad.global_search.core.math.conversion.formatConversionResult
import com.simad.global_search.core.math.currency.CurrencyPair
import com.simad.global_search.core.search.FileCategory
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.data.calendar.CalendarResultDetails
import com.simad.global_search.data.files.DocumentText

data class SearchResult(
    val id: String,
    val title: String,
    val subtitle: String,
    val source: SearchSource,
    val score: Int,
    val action: ResultAction,
    val details: SearchResultDetails? = null,
) {
    val calendar: CalendarResultDetails?
        get() = (details as? SearchResultDetails.Calendar)?.event
    val sms: SearchResultDetails.Sms?
        get() = details as? SearchResultDetails.Sms
    val file: SearchResultDetails.File?
        get() = details as? SearchResultDetails.File
    val fileExcerpt: String?
        get() = file?.excerpt?.text
    val currencyConversion: SearchResultDetails.Currency?
        get() = details as? SearchResultDetails.Currency
    val conversion: ConversionDetails?
        get() = when (val value = details) {
            is SearchResultDetails.Currency -> ConversionDetails(
                from = ConversionValue(amount = value.request.amount, unit = value.request.from),
                to = ConversionValue(amount = (value.resolution as? CurrencyResolution.Ready)?.amount, unit = value.request.to),
            )

            is SearchResultDetails.Unit -> ConversionDetails(
                from = ConversionValue(amount = value.conversion.amount, unit = value.conversion.from),
                to = ConversionValue(amount = value.conversion.preciseValue, unit = value.conversion.unit),
                dimension = value.conversion.dimension,
            )

            else -> null
        }
    val calculation: CalculationDetails?
        get() = details as? CalculationDetails
    val webService: SearchService?
        get() = (details as? SearchResultDetails.Service)?.service
}

sealed interface SearchResultDetails {
    data class Calendar(val event: CalendarResultDetails) : SearchResultDetails

    data class Sms(
        val timestamp: Long,
        val contactName: String?,
        val subtitleMatches: List<IntRange> = emptyList(),
    ) : SearchResultDetails

    data class File(
        val category: FileCategory,
        val excerpt: FileExcerpt? = null,
        val parentPath: String? = null,
    ) : SearchResultDetails

    data class FileExcerpt(
        val content: String,
        val query: String,
    ) {
        val text: String by lazy { DocumentText.snippet(text = content, query = query) }
    }

    data class Currency(
        val request: CurrencyConverter.Request,
        val quick: Boolean,
        val resolution: CurrencyResolution,
    ) : SearchResultDetails {
        fun matchesQuickPair(pair: CurrencyPair): Boolean = !quick || (request.from == pair.from.name && request.to == pair.to.name)
    }

    data class CurrencyStatus(val resolution: CurrencyResolution.Status) : SearchResultDetails

    data object ConversionLimit : SearchResultDetails

    data class Unit(val conversion: UnitConverter.Conversion) : SearchResultDetails

    data class Service(val service: SearchService) : SearchResultDetails
}

sealed interface CurrencyResolution {
    sealed interface Status : CurrencyResolution

    data object Loading : Status

    data class Ready(val amount: String) : CurrencyResolution

    data class Unavailable(val reason: Reason) : Status {
        enum class Reason { MISSING_RATE, DOWNLOAD_FAILED }
    }
}

enum class ConversionSide { FROM, TO }

data class ConversionValue(
    val amount: String?,
    val unit: String,
) {
    val copyText: String? get() = amount?.let { "$it $unit" }
}

data class ConversionDetails(
    val from: ConversionValue,
    val to: ConversionValue,
    val dimension: String? = null,
) {
    operator fun get(side: ConversionSide): ConversionValue = when (side) {
        ConversionSide.FROM -> from
        ConversionSide.TO -> to
    }

    internal fun displayedValue(side: ConversionSide): ConversionValue = when (side) {
        ConversionSide.FROM -> from
        ConversionSide.TO -> to.copy(amount = to.amount?.let(::formatConversionResult))
    }
}

data class CalculationDetails(
    val fraction: String?,
) : SearchResultDetails
