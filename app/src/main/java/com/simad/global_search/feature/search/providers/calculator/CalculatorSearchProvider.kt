package com.simad.global_search.feature.search.providers.calculator

import android.content.Context
import com.simad.global_search.core.date.DateCalculator
import com.simad.global_search.core.math.calculator.MathInput
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.feature.search.model.PRIMARY_CALCULATION_RESULT_ID
import com.simad.global_search.feature.search.model.SearchAnalysis
import com.simad.global_search.feature.search.model.SearchMathAnalyzer
import com.simad.global_search.feature.search.model.SearchProvider
import com.simad.global_search.feature.search.model.SearchProviderUpdate
import com.simad.global_search.feature.search.model.SearchRequest
import com.simad.global_search.feature.search.model.toSearchResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

class CalculatorSearchProvider
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val preferences: PreferencesRepository,
        private val clock: Clock,
    ) : SearchProvider {
        override val source = SearchSource.CALCULATOR

        override fun search(request: SearchRequest) = updates(request).map { it.results }

        override fun updates(request: SearchRequest) = preferences.state.map { it.dateCalculations }.distinctUntilChanged().map { datesEnabled ->
            val date = if (datesEnabled) {
                DateCalculator.evaluate(input = request.query, today = LocalDate.now(clock.withZone(ZoneId.systemDefault())))
            } else {
                null
            }
            when {
                date != null -> {
                    SearchProviderUpdate(results = listOf(date.toResult(context = context)), analysis = SearchAnalysis.Calculator(true, null))
                }

                request.sourceFilter != source && MathInput.isPhoneNumber(request.query) -> {
                    SearchProviderUpdate(results = emptyList(), analysis = SearchAnalysis.Calculator(false, null))
                }

                else -> {
                    val calculation = SearchMathAnalyzer.arithmetic(
                        expression = request.query,
                        includePlainNumbers = request.sourceFilter == source &&
                            (request.query.any { it in ".," } || MathInput.hasDigitGrouping(request.query)),
                    )
                    val evaluations = calculation.assessment.results
                    SearchProviderUpdate(
                        results = evaluations.mapIndexed { index, result ->
                            result.toSearchResult(
                                id = if (index == 0) PRIMARY_CALCULATION_RESULT_ID else "calculator:$index",
                                showInterpretation = evaluations.size > 1,
                            )
                        },
                        analysis = SearchAnalysis.Calculator(
                            recognized = calculation.recognized,
                            problem = calculation.assessment.problem.takeIf { calculation.recognized },
                        ),
                    )
                }
            }
        }
    }
