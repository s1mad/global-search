package com.simad.global_search.feature.search.presentation

import com.simad.global_search.core.math.calculator.CalculationProblem
import com.simad.global_search.core.math.calculator.Calculator
import com.simad.global_search.core.math.conversion.UnitConverter
import com.simad.global_search.feature.search.model.SearchResult
import com.simad.global_search.feature.search.model.toSearchResult

private const val DRAFTS_VERSION = "drafts_v3"
private const val MAX_CALCULATION_DRAFTS = 8

internal data class SearchDrafts(
    val drafts: List<SearchDraft> = emptyList(),
    val focusedId: Int? = null,
    private val nextId: Int = 0,
) {
    val canAdd: Boolean get() = drafts.size < MAX_CALCULATION_DRAFTS

    fun add(): SearchDrafts? {
        if (!canAdd) return null
        val id = maxOf(nextId, (drafts.maxOfOrNull { it.id } ?: -1) + 1)
        return copy(drafts = drafts + SearchDraft(id), focusedId = id, nextId = id + 1)
    }

    fun remove(id: Int) = copy(
        drafts = drafts.filterNot { it.id == id },
        focusedId = focusedId.takeUnless { it == id },
    )

    fun update(
        id: Int,
        transform: (SearchDraft) -> SearchDraft,
    ) = copy(
        drafts = drafts.map { if (it.id == id) transform(it) else it },
    )

    fun save(): ArrayList<String> = ArrayList(
        listOf(DRAFTS_VERSION, nextId.toString(), focusedId?.toString().orEmpty()) +
            drafts.flatMap { listOf(it.id.toString(), it.text) },
    )

    companion object {
        fun restore(saved: List<Any>): SearchDrafts {
            val current = saved.firstOrNull() == DRAFTS_VERSION
            val previous = saved.firstOrNull() == "drafts_v2"
            val rows = when {
                current -> saved.drop(3).chunked(2)
                previous -> saved.drop(1).chunked(4)
                else -> saved.chunked(6)
            }
            val drafts = rows.mapNotNull { row ->
                val id = row.firstOrNull()?.toString()?.toIntOrNull() ?: return@mapNotNull null
                val text = row.getOrNull(1) as? String ?: return@mapNotNull null
                SearchDraft(id, normalizeCalculation(text).text)
            }
            return SearchDrafts(
                drafts = drafts,
                focusedId = if (current) {
                    saved
                        .getOrNull(2)
                        ?.toString()
                        ?.toIntOrNull()
                        ?.takeIf { id -> drafts.any { it.id == id } }
                } else {
                    null
                },
                nextId = if (current) saved.getOrNull(1)?.toString()?.toIntOrNull() ?: 0 else 0,
            )
        }
    }
}

internal data class SearchDraft(
    val id: Int,
    val text: String = "",
    val assessment: DraftAssessment? = null,
)

internal data class DraftAssessment(
    val expression: String,
    val results: List<SearchResult>,
    val problem: CalculationProblem?,
)

internal fun SearchDraft.assess(): DraftAssessment {
    val calculation = Calculator.assess(input = text, includePlainNumbers = true)
    val conversions = UnitConverter.convertAll(text)
    return DraftAssessment(
        expression = text,
        results = calculation.results.mapIndexed { index, answer ->
            answer.toSearchResult(
                id = "draft:$id:math:$index",
                showInterpretation = calculation.results.size > 1,
            )
        } + conversions.map {
            it.toSearchResult(id = "draft:$id:unit:${it.id}", expression = "")
        },
        problem = calculation.problem.takeIf { conversions.isEmpty() },
    )
}
