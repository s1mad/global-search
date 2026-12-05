package com.simad.global_search.core.settings

import androidx.annotation.StringRes
import com.simad.global_search.R
import kotlinx.serialization.Serializable

@Serializable
enum class ContactMessenger(
    @StringRes val title: Int,
) {
    TELEGRAM(R.string.contact_telegram),
    WHATSAPP(R.string.contact_whatsapp),
    MAX(R.string.messenger_max),
}
