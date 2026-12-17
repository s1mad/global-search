package com.simad.global_search.data.sms

internal data class SmsMatch(
    val id: Long,
    val address: String,
    val timestamp: Long,
    val contactName: String?,
    val excerpt: String,
    val matches: List<IntRange>,
)

internal data class SmsExcerpt(
    val text: String,
    val matches: List<IntRange>,
)

internal class SmsSearch(query: String) {
    private val phrase = query.singleLine()
    private val number = phrase.phoneAddress()?.removePrefix("+")

    fun excerpt(
        body: String,
        address: String,
        contactName: String?,
    ): SmsExcerpt? {
        if (phrase.isEmpty()) return null
        val text = body.singleLine()
        val position = text.indexOf(phrase, ignoreCase = true)
        val addressMatches = address.contains(phrase, ignoreCase = true) ||
            (number != null && address.phoneAddress()?.contains(number) == true)
        if (position < 0 && !addressMatches && contactName?.contains(phrase, ignoreCase = true) != true) return null

        val start = (position - 12).coerceAtLeast(0)
        val end = (start + 160).coerceAtMost(text.length)
        val excerpt = (if (start > 0) "…" else "") + text.substring(start, end) + (if (end < text.length) "…" else "")
        val prefixLength = if (start > 0) 1 else 0
        val matches = buildList {
            var match = position
            while (match >= 0 && match < end) {
                val matchEnd = match + phrase.length
                val visibleStart = maxOf(match, start) - start + prefixLength
                val visibleEnd = minOf(matchEnd, end) - start + prefixLength
                if (visibleStart < visibleEnd) {
                    add(visibleStart until (visibleEnd + if (matchEnd > end) 1 else 0))
                }
                match = text.indexOf(phrase, startIndex = match + 1, ignoreCase = true)
            }
        }
        return SmsExcerpt(excerpt, matches)
    }
}

private val SmsWhitespace = Regex("\\s+")
private val SmsNumber = Regex("""[+0-9().\s\u00A0\u202F‐‑-]+""")

private fun String.singleLine(): String = trim().replace(SmsWhitespace, " ")

internal fun String.phoneAddress(): String? {
    if (!SmsNumber.matches(this)) return null
    val digits = filter(Char::isDigit).takeIf(String::isNotEmpty) ?: return null
    return if (trimStart().startsWith('+')) "+$digits" else digits
}
