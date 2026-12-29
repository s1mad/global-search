package com.simad.global_search.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchBenchmarks {
    @get:Rule(order = 0)
    val loopback: TestRule = LoopbackProxyRule()

    @get:Rule(order = 1)
    val benchmark = MacrobenchmarkRule()

    @Test fun startupWithoutCompilation() = startup(CompilationMode.None())

    @Test
    fun startupWithBaselineProfile() = startup(
        CompilationMode.Partial(
            baselineProfileMode = BaselineProfileMode.Require,
            warmupIterations = 0,
        ),
    )

    @Test fun searchWithoutCompilation() = search(CompilationMode.None())

    @Test
    fun searchWithBaselineProfile() = search(
        CompilationMode.Partial(
            baselineProfileMode = BaselineProfileMode.Require,
            warmupIterations = 0,
        ),
    )

    private fun startup(compilation: CompilationMode) = benchmark.measureRepeated(
        packageName = BuildConfig.SEARCH_PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = compilation,
        startupMode = StartupMode.COLD,
        iterations = 10,
        setupBlock = { pressHome() },
    ) {
        openSearch()
    }

    private fun search(compilation: CompilationMode) = benchmark.measureRepeated(
        packageName = BuildConfig.SEARCH_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilation,
        iterations = 5,
        setupBlock = {
            killProcess()
            pressHome()
            openSearch()
        },
    ) {
        device.searchAndNavigate()
    }
}
