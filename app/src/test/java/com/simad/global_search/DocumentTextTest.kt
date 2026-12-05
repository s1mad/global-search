package com.simad.global_search

import com.simad.global_search.data.files.DocumentText
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

class DocumentTextTest {
    @Test
    fun acceptsEmptyTextAndRemovesOnlyLeadingUtf8Bom() {
        assertEquals(
            "",
            DocumentText.read(byteArrayOf().inputStream()),
        )
        assertEquals(
            "Привет\uFEFF мир",
            DocumentText.read("\uFEFFПривет\uFEFF мир".byteInputStream()),
        )
        assertEquals(
            "",
            DocumentText.read("\uFEFF".byteInputStream()),
        )
    }

    @Test
    fun readsUnicodeWhenCharactersAreSplitBetweenTinyChunks() {
        val expected = "Русский текст 日本語 café\nsecond line"
        for (chunkSize in 1..17) {
            val stream = object : ByteArrayInputStream(expected.toByteArray()) {
                override fun read(
                    bytes: ByteArray,
                    offset: Int,
                    length: Int,
                ) = super.read(
                    bytes,
                    offset,
                    minOf(
                        length,
                        chunkSize,
                    ),
                )

                override fun available() = 0
            }
            assertEquals(
                "chunk=$chunkSize",
                expected,
                DocumentText.read(stream),
            )
        }
    }

    @Test
    fun byteLimitAppliesToEncodedSizeRatherThanCharacterCount() {
        val exact = "я".repeat(DocumentText.MAX_BYTES / 2)
        assertEquals(
            exact,
            DocumentText.read(exact.byteInputStream()),
        )
        assertNull(DocumentText.read((exact + "a").byteInputStream()))
        assertNull(
            DocumentText.read(("a".repeat(DocumentText.MAX_BYTES - 1) + "я").byteInputStream()),
        )
    }

    @Test
    fun malformedUtf8IsRejectedInsteadOfSilentlyReplacingCharacters() {
        val malformed = listOf(
            byteArrayOf(0xc3.toByte()),
            byteArrayOf(0x80.toByte()),
            byteArrayOf(0xff.toByte()),
            byteArrayOf(
                0xc0.toByte(),
                0xaf.toByte(),
            ),
            byteArrayOf(
                0xed.toByte(),
                0xa0.toByte(),
                0x80.toByte(),
            ),
            byteArrayOf(
                0xf4.toByte(),
                0x90.toByte(),
                0x80.toByte(),
                0x80.toByte(),
            ),
        )
        for ((index, bytes) in malformed.withIndex()) {
            assertNull(
                "malformed=$index",
                DocumentText.read(bytes.inputStream()),
            )
        }
    }

    @Test
    fun rejectsEmbeddedNullEvenAfterValidUtf8OrBom() {
        for (text in listOf(
            "\u0000",
            "before\u0000after",
            "\uFEFFtext\u0000",
        )) {
            assertNull(
                DocumentText.read(text.byteInputStream()),
            )
        }
    }

    @Test
    fun oversizedStreamIsBoundedWithoutReadingItsRemainder() {
        var consumed = 0
        val stream = object : InputStream() {
            override fun read(): Int {
                consumed++
                return 65
            }

            override fun read(
                bytes: ByteArray,
                offset: Int,
                length: Int,
            ): Int {
                bytes.fill(
                    65.toByte(),
                    offset,
                    offset + length,
                )
                consumed += length
                return length
            }
        }
        assertNull(DocumentText.read(stream))
        assertEquals(
            DocumentText.MAX_BYTES + 1,
            consumed,
        )
    }

    @Test
    fun zeroProgressStreamStopsAndIoErrorsReachTheCaller() {
        var calls = 0
        val stalled = object : InputStream() {
            override fun read() = 0

            override fun read(
                bytes: ByteArray,
                offset: Int,
                length: Int,
            ): Int {
                calls++
                return 0
            }
        }
        assertNull(DocumentText.read(stalled))
        assertEquals(
            1,
            calls,
        )
        val failing = object : InputStream() {
            override fun read(): Int = throw IOException("read failed")
        }
        val error = assertThrows(IOException::class.java) { DocumentText.read(failing) }
        assertEquals(
            "read failed",
            error.message,
        )
    }

    @Test
    fun readerLeavesStreamOwnershipWithTheCaller() {
        var closed = false
        val stream = object : ByteArrayInputStream("content".toByteArray()) {
            override fun close() {
                closed = true
                super.close()
            }
        }
        assertEquals(
            "content",
            DocumentText.read(stream),
        )
        assertFalse(closed)
        stream.close()
        assertTrue(closed)
    }

    @Test
    fun supportsOnlyTheConfiguredTextFormats() {
        listOf(
            "text/plain",
            "text/markdown",
            "text/html",
            "application/json",
            "application/xml",
        ).forEach {
            assertTrue(
                it,
                DocumentText.supported(it),
            )
        }
        listOf(
            "application/pdf",
            "image/png",
            "application/zip",
            "application/octet-stream",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "",
            "textish/plain",
        ).forEach {
            assertFalse(
                it,
                DocumentText.supported(it),
            )
        }
    }

    @Test
    fun snippetsFindCaseInsensitiveMatchesAndKeepBoundedContext() {
        val text = "prefix ".repeat(100) + "MEETING\n\t address" + " trailing".repeat(100)
        val excerpt = DocumentText.snippet(
            text,
            "  meeting  ",
        )
        assertTrue(excerpt.startsWith("…"))
        assertTrue(excerpt.contains("MEETING address"))
        assertTrue(excerpt.length <= 181)
        assertFalse(excerpt.contains('\n'))
        assertFalse(excerpt.contains('\t'))
    }

    @Test
    fun snippetsHandleAbsentEmptyAndEndOfDocumentMatches() {
        assertEquals(
            "",
            DocumentText.snippet(
                "",
                "query",
            ),
        )
        assertEquals(
            "short text",
            DocumentText.snippet(
                "short text",
                "missing",
            ),
        )
        assertEquals(
            "short text",
            DocumentText.snippet(
                "short text",
                "",
            ),
        )
        val text = "a".repeat(500) + "needle"
        val snippet = DocumentText.snippet(
            text,
            "needle",
        )
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("needle"))
    }
}
