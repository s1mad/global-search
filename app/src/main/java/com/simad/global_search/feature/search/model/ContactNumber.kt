package com.simad.global_search.feature.search.model

import com.simad.global_search.core.settings.ContactMessenger

data class ContactNumber(
    val display: String,
    val dial: String,
    val international: String?,
) {
    val copyText: String get() = international ?: dial

    companion object {
        private val phone = Regex("""\+?[0-9()\s.  ‐‑-]+""")
        private val e164 = Regex("""\+[1-9][0-9]{6,14}""")

        internal fun from(
            display: String,
            normalized: String? = null,
        ): ContactNumber? {
            val text = display.trim()
            if (!phone.matches(text) || text.count { it in '0'..'9' } !in 3..30) return null
            val dial = text.filter { it == '+' || it in '0'..'9' }
            return ContactNumber(
                display = text,
                dial = dial,
                international = normalized?.takeIf(e164::matches) ?: dial.takeIf(e164::matches),
            )
        }
    }
}

enum class ContactChannel(val messenger: ContactMessenger? = null) {
    CALL,
    SMS,
    TELEGRAM(ContactMessenger.TELEGRAM),
    WHATSAPP(ContactMessenger.WHATSAPP),
    MAX(ContactMessenger.MAX),
}
