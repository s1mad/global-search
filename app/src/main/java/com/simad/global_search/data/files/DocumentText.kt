package com.simad.global_search.data.files

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

object DocumentText {
    const val MAX_BYTES = 131072

    fun supported(mime: String) = mime.startsWith("text/") || mime in
        setOf(
            "application/json",
            "application/xml",
        )

    fun read(input: InputStream): String? {
        val bytes = ByteArray(MAX_BYTES + 1)
        var count = 0
        while (count < bytes.size) {
            val read = input.read(
                bytes,
                count,
                bytes.size - count,
            )
            if (read < 0) break
            if (read == 0) return null
            count += read
        }
        if (count > MAX_BYTES) return null
        val text = try {
            Charsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(
                    ByteBuffer.wrap(
                        bytes,
                        0,
                        count,
                    ),
                ).toString()
        } catch (_: java.nio.charset.CharacterCodingException) {
            return null
        }
        if ('\u0000' in text) return null
        return text.removePrefix("\uFEFF")
    }

    fun snippet(
        text: String,
        query: String,
    ): String {
        val position = text
            .indexOf(
                query.trim(),
                ignoreCase = true,
            ).coerceAtLeast(0)
        val start = (position - 40).coerceAtLeast(0)
        return (if (start > 0) "…" else "") +
            text
                .substring(
                    start,
                    (start + 180).coerceAtMost(text.length),
                ).replace(
                    Regex("\\s+"),
                    " ",
                )
    }
}
