package com.simad.global_search

import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.search.SourceQuery
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class SourceQueryTest(
    private val input: String,
    private val expected: SourceQuery.Parsed,
) {
    @Test
    fun recognizesOnlyExplicitSourcePrefixesAndPreservesThePayload() {
        assertEquals(
            input,
            expected,
            SourceQuery.parse(input),
        )
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{index}: {0}")
        fun cases(): Collection<Array<Any>> {
            val aliases = mapOf(
                "calc" to SearchSource.CALCULATOR,
                "calculator" to SearchSource.CALCULATOR,
                "калькулятор" to SearchSource.CALCULATOR,
                "apps" to SearchSource.APPS,
                "приложения" to SearchSource.APPS,
                "calendar" to SearchSource.CALENDAR,
                "календарь" to SearchSource.CALENDAR,
                "contacts" to SearchSource.CONTACTS,
                "контакты" to SearchSource.CONTACTS,
                "files" to SearchSource.FILES,
                "файлы" to SearchSource.FILES,
                "settings" to SearchSource.SETTINGS,
                "настройки" to SearchSource.SETTINGS,
                "convert" to SearchSource.CONVERTER,
                "конвертер" to SearchSource.CONVERTER,
            )
            val cases = mutableListOf<Array<Any>>()
            for ((alias, source) in aliases) {
                for (name in listOf(
                    alias,
                    alias.uppercase(),
                    " $alias ",
                )) {
                    for (
                    (payload, expected) in
                    listOf(
                        "query" to "query",
                        "  query  " to "query  ",
                        "\tquery" to "query",
                        "https://example.com/a:b?q=c:d" to "https://example.com/a:b?q=c:d",
                        "contacts: Ada" to "contacts: Ada",
                        "" to "",
                    )
                    ) {
                        cases += arrayOf<Any>(
                            "$name:$payload",
                            SourceQuery.Parsed(
                                expected,
                                source,
                            ),
                        )
                    }
                }
            }
            for (
            query in
            listOf(
                "",
                ":query",
                "apps",
                "apps query",
                "application:query",
                "unknown:query",
                "https://example.com",
                "mailto:name@example.com",
                "12:30",
                "1:2",
                " C:\\documents\\file.txt ",
                "x".repeat(17) + ":query",
                " ".repeat(13) + "apps:query",
            )
            ) {
                cases += arrayOf<Any>(
                    query,
                    SourceQuery.Parsed(
                        query,
                        null,
                    ),
                )
            }
            cases += arrayOf<Any>(
                " ".repeat(12) + "apps:query",
                SourceQuery.Parsed(
                    "query",
                    SearchSource.APPS,
                ),
            )
            return cases
        }
    }
}
