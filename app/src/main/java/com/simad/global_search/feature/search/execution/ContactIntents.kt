package com.simad.global_search.feature.search.execution

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.Uri
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.simad.global_search.feature.search.model.ContactChannel
import com.simad.global_search.feature.search.model.ContactNumber
import com.simad.global_search.feature.search.model.ResultAction
import java.util.Locale

private const val MAX_PACKAGE = "ru.oneme.app"
private val whatsAppPackages = listOf("com.whatsapp", "com.whatsapp.w4b")

internal data class ContactLaunch(
    val intent: Intent,
    val copiedNumber: String? = null,
)

internal data class ContactChoice(
    val number: ContactNumber,
    val copiesNumber: Boolean,
)

internal sealed interface ContactMenuChoices {
    data class Channels(val values: Map<ContactChannel, List<ContactChoice>>) : ContactMenuChoices

    data class Numbers(val values: List<String>) : ContactMenuChoices
}

internal fun Context.canAccessContact(requiresAccess: Boolean): Boolean = !requiresAccess || ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

internal fun Context.contactChannels(menu: ResultAction.ContactMenu): Map<ContactChannel, List<ContactChoice>> = ContactChannel.entries
    .filter { menu.allows(it) }
    .mapNotNull { channel ->
        val choices = menu.numbers.mapNotNull { number ->
            contactLaunch(channel = channel, number = number)?.let { ContactChoice(number = number, copiesNumber = it.copiedNumber != null) }
        }
        if (choices.isEmpty()) null else channel to choices
    }.toMap()

internal fun Context.contactLaunch(
    channel: ContactChannel,
    number: ContactNumber,
): ContactLaunch? = when (channel) {
    ContactChannel.CALL -> {
        resolvedContactIntent(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number.dial, null)))
    }

    ContactChannel.SMS -> {
        resolvedContactIntent(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number.dial, null)))
    }

    ContactChannel.TELEGRAM -> {
        val international = internationalNumber(number)
        val link = Intent(
            Intent.ACTION_VIEW,
            Uri
                .Builder()
                .scheme("tg")
                .authority("resolve")
                .apply { if (international != null) appendQueryParameter("phone", international) }
                .build(),
        )
        val resolved = if (international == null) null else resolvedContactIntent(link)
        resolved ?: copyAndLaunch(
            dial = number.dial,
            packages = packageManager.queryIntentActivities(link, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName },
            preferred = packageManager.resolveActivity(link, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName,
        )
    }

    ContactChannel.MAX -> {
        copyAndLaunch(dial = number.dial, packages = listOf(MAX_PACKAGE))
    }

    ContactChannel.WHATSAPP -> {
        val international = internationalNumber(number)
        val link = international?.let { Intent(Intent.ACTION_VIEW, "https://wa.me/${it.removePrefix("+")}".toUri()) }
        val preferred = link?.resolveActivity(packageManager)?.packageName
        val available = whatsAppPackages.sortedByDescending { it == preferred }
        val resolved = link?.let { intent ->
            available.firstNotNullOfOrNull { resolvedContactIntent(Intent(intent).setPackage(it)) }
        }
        resolved ?: copyAndLaunch(dial = number.dial, packages = available, preferred = preferred)
    }
}

private fun Context.resolvedContactIntent(intent: Intent): ContactLaunch? = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.let { ContactLaunch(intent) }

private fun Context.copyAndLaunch(
    dial: String,
    packages: List<String>,
    preferred: String? = null,
): ContactLaunch? {
    val launches = packages.distinct().mapNotNull { packageManager.getLaunchIntentForPackage(it) }
    if (launches.isEmpty()) return null
    val intent = launches.firstOrNull { it.component?.packageName == preferred }
        ?: if (launches.size == 1) {
            launches.single()
        } else {
            Intent.createChooser(launches.first(), null).putExtra(Intent.EXTRA_INITIAL_INTENTS, launches.drop(1).toTypedArray())
        }
    return ContactLaunch(intent = intent, copiedNumber = dial)
}

private fun Context.internationalNumber(number: ContactNumber): String? {
    number.international?.let { return it }
    val simCountry = runCatching { getSystemService(TelephonyManager::class.java)?.simCountryIso }.getOrNull()
    val country = simCountry?.takeIf { it.length == 2 }
        ?: Resources
            .getSystem()
            .configuration.locales[0]
            .country
    return country.takeIf { it.length == 2 }?.let { PhoneNumberUtils.formatNumberToE164(number.dial, it.uppercase(Locale.ROOT)) }
}
