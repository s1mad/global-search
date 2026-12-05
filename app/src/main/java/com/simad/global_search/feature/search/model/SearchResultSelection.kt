package com.simad.global_search.feature.search.model

internal data class SearchResultSelection(
    val result: SearchResult,
    val choice: ResultChoice = ResultChoice.Default,
)

internal sealed interface ResultChoice {
    data object Default : ResultChoice

    data class CopyConversion(val side: ConversionSide) : ResultChoice

    data object CopyFileLocation : ResultChoice

    data object CopyFileExcerpt : ResultChoice

    data class CopyContactNumber(val number: String) : ResultChoice

    data class Browser(val packageName: String) : ResultChoice

    data class Contact(
        val number: ContactNumber,
        val channel: ContactChannel,
    ) : ResultChoice

    data class DialNumber(val number: String) : ResultChoice
}

internal fun SearchResult.selection(choice: ResultChoice = ResultChoice.Default) = SearchResultSelection(result = this, choice = choice)
