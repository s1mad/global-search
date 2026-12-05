package com.simad.global_search.core.search

import java.util.Locale

enum class FileCategory {
    Pdf,
    Document,
    Image,
    Video,
    Audio,
    Archive,
    Other,
    ;

    companion object {
        private val extensions = mapOf(
            Pdf to setOf("pdf"),
            Document to setOf("txt", "md", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "odt", "ods", "rtf", "json", "xml"),
            Image to setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "tif", "tiff", "svg", "avif"),
            Video to setOf("mp4", "mkv", "mov", "avi", "webm", "m4v", "mpeg", "mpg", "3gp"),
            Audio to setOf("mp3", "aac", "wav", "ogg", "oga", "m4a", "flac", "opus", "amr"),
            Archive to setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz"),
        )

        private val documentTypes = setOf("application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint", "application/json", "application/xml", "application/rtf")
        private val archiveTypes = setOf("application/vnd.rar", "application/x-tar", "application/x-rar")

        fun classify(
            name: String,
            mime: String,
        ): FileCategory {
            val type = mime.substringBefore(';').trim().lowercase(Locale.ROOT)
            return when {
                type == "application/pdf" -> {
                    Pdf
                }

                type.startsWith("image/") -> {
                    Image
                }

                type.startsWith("video/") -> {
                    Video
                }

                type.startsWith("audio/") -> {
                    Audio
                }

                type.startsWith("text/") || "document" in type || "spreadsheet" in type || "presentation" in type ||
                    type in documentTypes -> {
                    Document
                }

                "zip" in type || "compressed" in type || "archive" in type || type in archiveTypes -> {
                    Archive
                }

                else -> {
                    val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    extensions.entries.firstOrNull { extension in it.value }?.key ?: Other
                }
            }
        }
    }
}
