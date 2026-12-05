package com.simad.global_search

import com.simad.global_search.core.search.FileCategory
import com.simad.global_search.core.search.SearchNormalizer
import com.simad.global_search.feature.search.providers.files.FileQuery
import com.simad.global_search.feature.search.providers.files.shortFilenameScore
import com.simad.global_search.feature.search.ui.icons.fileSearchIconResource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class FileQueryTest {
    private val today = LocalDate.of(2026, 3, 29)
    private val zone = ZoneId.of("Europe/Berlin")

    @Test
    fun filtersExtensionsAndKeepsTheSearchText() {
        val query = FileQuery.parse(query = "отчёт PDF за неделю", today = today)
        assertEquals("отчёт", query.text)
        assertTrue(query.matches("Отчёт.PDF", "application/pdf", timestamp(today.minusDays(6)), zone))
        assertFalse(query.matches("Отчёт.PDF", "application/pdf", timestamp(today.minusDays(7)), zone))
        assertFalse(query.matches("Отчёт.docx", "application/pdf", timestamp(today), zone))
        assertFalse(query.matches("Отчёт.PDF", "application/pdf", null, zone))
    }

    @Test
    fun detectsTypesAndLocalDates() {
        val query = FileQuery.parse(query = "photos yesterday", today = today)
        assertTrue(query.matches("beach.jpg", "image/jpeg", timestamp(today.minusDays(1)), zone))
        assertFalse(query.matches("beach.mp4", "video/mp4", timestamp(today.minusDays(1)), zone))
        assertFalse(query.matches("beach.jpg", "image/jpeg", timestamp(today), zone))
    }

    @Test
    fun permitsUnknownModifiedTimesWithoutDateFilter() {
        val query = FileQuery.parse(query = ".pdf", today = today)
        assertEquals("", query.text)
        assertTrue(query.matches("report.pdf", "application/octet-stream", null, zone))
        assertEquals("report.pdf", FileQuery.parse(query = "report.pdf", today = today).text)
    }

    @Test
    fun aPdfWithGenericMimeUsesTheSameCategoryForTheFilterAndBadge() {
        val category = FileCategory.classify("report.PDF", "application/octet-stream")
        assertTrue(FileQuery.parse("documents", today).matches("report.PDF", category, null, zone))
        assertEquals(R.drawable.symbol_picture_as_pdf, category.fileSearchIconResource)
        assertEquals(FileCategory.Image, FileCategory.classify("report.pdf", "image/jpeg"))
    }

    @Test
    fun shortGeneralQueriesRequireALiteralFilenameWord() {
        val query = SearchNormalizer.normalize("оо")
        assertTrue(shortFilenameScore("ОО.xlsx", query) > shortFilenameScore("ОО отчёт.xlsx", query))
        assertTrue(shortFilenameScore("ОО отчёт.xlsx", query) > 0)
        assertEquals(0, shortFilenameScore("Screenshot_com.google.android.youtube.jpg", query))
        assertEquals(0, shortFilenameScore("Полоса.jpg", query))
    }

    private fun FileQuery.matches(
        name: String,
        mime: String,
        modified: Long?,
        zone: ZoneId,
    ): Boolean = matches(name, FileCategory.classify(name, mime), modified, zone)

    private fun timestamp(day: LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()
}
