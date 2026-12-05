package com.simad.global_search.feature.search.model

internal sealed interface ConversionAction {
    data object Swap : ConversionAction

    data class ChooseUnit(
        val side: ConversionSide,
        val unit: String,
    ) : ConversionAction
}
