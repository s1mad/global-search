package com.simad.global_search.feature.search.providers.files

import com.simad.global_search.core.search.FileCategory
import com.simad.global_search.core.search.NormalizedTerm
import com.simad.global_search.core.search.SearchNormalizer
import java.time.LocalDate
import java.time.ZoneId

internal data class FileQuery(
    val text: String,
    val type: FileType? = null,
    val extension: String? = null,
    val changed: ClosedRange<LocalDate>? = null,
) {
    fun matches(
        name: String,
        category: FileCategory,
        modified: Long?,
        zone: ZoneId,
    ): Boolean = (type == null || type.matches(category)) &&
        (extension == null || name.substringAfterLast('.', "").equals(extension, ignoreCase = true)) &&
        (
            changed == null || modified?.let {
                java.time.Instant
                    .ofEpochMilli(it)
                    .atZone(zone)
                    .toLocalDate() in changed
            } == true
        )

    companion object {
        private val dateSuffix = Regex(
            """(?:^|\s+)(за\s+(?:последнюю\s+)?неделю|за\s+7\s+дней|(?:in\s+the\s+)?last\s+(?:week|7\s+days)|вчера|yesterday|сегодня|today|за\s+месяц|this\s+month)\s*$""",
            RegexOption.IGNORE_CASE,
        )
        private val extensionToken = Regex("""\.[a-z0-9]{1,12}""")
        private val commonExtensions = setOf("pdf", "txt", "md", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "zip", "jpg", "jpeg", "png", "mp4", "mp3")
        private val whitespace = Regex("\\s+")

        fun parse(
            query: String,
            today: LocalDate,
        ): FileQuery {
            val date = dateSuffix.find(query)
            val changed = when (
                date
                    ?.groupValues
                    ?.get(1)
                    ?.lowercase()
                    ?.replace(whitespace, " ")
            ) {
                "вчера", "yesterday" -> today.minusDays(1).let { it..it }
                "сегодня", "today" -> today..today
                "за месяц", "this month" -> today.withDayOfMonth(1)..today
                null -> null
                else -> today.minusDays(6)..today
            }
            val terms = query
                .take(date?.range?.first ?: query.length)
                .trim()
                .split(whitespace)
                .toMutableList()
            val type = FileType.entries.firstOrNull { terms.firstOrNull()?.lowercase() in it.labels }
            if (type != null) terms.removeAt(0)
            val extIndex = terms.indexOfFirst {
                val term = it.lowercase()
                extensionToken.matches(term) || term in commonExtensions
            }
            val extension = if (extIndex >= 0) terms.removeAt(extIndex).lowercase().removePrefix(".") else null
            return FileQuery(text = terms.joinToString(" "), type = type, extension = extension, changed = changed)
        }
    }
}

internal enum class FileType(val labels: Set<String>) {
    IMAGE(setOf("фото", "изображения", "photo", "photos", "images")),
    VIDEO(setOf("видео", "video", "videos")),
    AUDIO(setOf("аудио", "audio", "music", "музыка")),
    DOCUMENT(setOf("документ", "документы", "document", "documents")),
    ARCHIVE(setOf("архивы", "архив", "archive", "archives")),
    ;

    fun matches(category: FileCategory): Boolean = when (this) {
        IMAGE -> category == FileCategory.Image
        VIDEO -> category == FileCategory.Video
        AUDIO -> category == FileCategory.Audio
        DOCUMENT -> category == FileCategory.Document || category == FileCategory.Pdf
        ARCHIVE -> category == FileCategory.Archive
    }
}

internal fun shortFilenameScore(
    name: String,
    term: NormalizedTerm,
): Int {
    val stem = SearchNormalizer.normalize(name.substringBeforeLast('.'))
    return when {
        stem.normalized == term.normalized -> 9000
        term.normalized in stem.tokens -> 7500
        else -> 0
    }
}
