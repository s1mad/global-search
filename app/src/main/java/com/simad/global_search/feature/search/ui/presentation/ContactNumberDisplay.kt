package com.simad.global_search.feature.search.ui.presentation

import android.telephony.PhoneNumberUtils
import com.simad.global_search.feature.search.model.ContactNumber

private val groupSeparators = Regex("""[\s().  ]+""")
private val repeatedSeparators = Regex(""" *[-‐‑] *""")

internal fun ContactNumber.formattedForDisplay(region: String): String {
    val national = when {
        copyText.startsWith("+7") && copyText.length == 12 -> "+7" to copyText.drop(2)
        region == "RU" && copyText.startsWith('8') && copyText.length == 11 -> "8" to copyText.drop(1)
        else -> null
    }
    if (national != null) {
        val (prefix, digits) = national
        return "$prefix ${digits.take(3)} ${digits.substring(3, 6)}-${digits.substring(6, 8)}-${digits.takeLast(2)}"
    }
    val platform = PhoneNumberUtils.formatNumber(copyText, region) ?: display
    return platform.replace(groupSeparators, " ").replace(repeatedSeparators, "-").trim()
}
