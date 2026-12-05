package com.simad.global_search.data.files

import kotlinx.coroutines.CancellationException
import java.io.InputStream

internal class FileContentBudget {
    private var files = 0
    private var bytes = 0
    var limited = false
        private set

    fun read(
        mime: String,
        open: () -> InputStream?,
    ): String {
        if (!DocumentText.supported(mime)) return ""
        if (files >= 200 || bytes + DocumentText.MAX_BYTES > 4_194_304) {
            limited = true
            return ""
        }
        files++
        val content = try {
            open()?.use(DocumentText::read)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (content == null) {
            limited = true
            return ""
        }
        bytes += content.toByteArray(Charsets.UTF_8).size
        return content
    }
}
