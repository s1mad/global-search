package com.simad.global_search.presentation

import android.content.ComponentName
import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import com.simad.global_search.R
import com.simad.global_search.core.settings.SearchService
import com.simad.global_search.core.settings.SearchServiceCatalog
import com.simad.global_search.core.settings.SearchServiceDestination
import com.simad.global_search.data.apps.AppEntry
import com.simad.global_search.data.web.WebsiteIconLocation

internal data class ServiceArtwork(
    val brand: SearchBrandArtwork? = null,
    val component: ComponentName? = null,
    private val baseLabel: String? = null,
    private val localizedLabels: Map<String, String?> = emptyMap(),
    private val websiteIdentity: String? = null,
) {
    fun label(language: String): String? = localizedLabels.getOrElse(language) { baseLabel }
}

internal data class ServiceIcon(
    val artwork: ServiceArtwork,
    val websiteIcon: Bitmap?,
)

internal data class ServicePresentation(
    val title: String,
    val localizedTitles: Map<String, String>,
    val icon: ServiceIcon,
) {
    fun titleFor(language: String): String = localizedTitles[language] ?: title
}

internal fun SearchServiceDestination.App.installedApp(apps: List<AppEntry>): AppEntry? {
    if (apps.isEmpty()) return null
    val component = componentId?.takeIf { valid }?.let(ComponentName::unflattenFromString) ?: return null
    return apps.firstOrNull { it.component == component }
}

internal fun presentService(
    service: SearchService,
    websiteIcons: Map<SearchServiceDestination, Bitmap>,
    installedApps: List<AppEntry>,
): ServicePresentation {
    val destination = service.destination
    val brand = SearchServiceCatalog.brandId(destination)?.let(SearchBrandArtwork::valueOf)
    val appDestination = destination as? SearchServiceDestination.App
    val packageName = appDestination?.packageName
    val app = appDestination?.installedApp(installedApps)
    val title = app?.label ?: packageName ?: if (appDestination != null) service.title.ifBlank { service.id } else service.title
    val localizedTitles = when {
        packageName != null -> emptyMap()
        appDestination != null -> service.localizedTitles.filterValues(String::isNotBlank)
        else -> service.localizedTitles
    }
    val component = app?.component ?: brand?.appPackages?.firstNotNullOfOrNull { packageName ->
        installedApps.firstOrNull { it.component.packageName == packageName }?.component
    }
    val artwork = ServiceArtwork(
        brand = brand.takeIf { component == null },
        component = component,
        baseLabel = title.monogram(),
        localizedLabels = localizedTitles.mapValues { (_, label) -> label.monogram() },
        websiteIdentity = if (brand == null && component == null) WebsiteIconLocation.origin(service)?.toString() else null,
    )
    return ServicePresentation(title, localizedTitles, ServiceIcon(artwork, websiteIcons[destination]))
}

internal fun String.monogram(): String? {
    val first = codePoints().filter(Character::isLetterOrDigit).findFirst()
    return if (first.isPresent) String(Character.toChars(Character.toUpperCase(first.asInt))) else null
}

internal enum class SearchBrandArtwork(
    @param:DrawableRes val image: Int,
    vararg val appPackages: String,
) {
    GOOGLE(R.drawable.search_brand_google, "com.google.android.googlequicksearchbox", "com.google.android.apps.searchlite"),
    YANDEX(R.drawable.search_brand_yandex, "com.yandex.searchapp", "ru.yandex.searchplugin", "ru.yandex.searchplugin.beta"),
    DUCKDUCKGO(R.drawable.search_brand_duckduckgo, "com.duckduckgo.mobile.android"),
    BING(R.drawable.search_brand_bing, "com.microsoft.bing"),
    GOOGLE_PLAY(R.drawable.search_brand_play, "com.android.vending"),
    RUSTORE(R.drawable.search_brand_rustore, "ru.vk.store"),
    CHATGPT(R.drawable.search_brand_chatgpt, "com.openai.chatgpt"),
    CLAUDE(R.drawable.search_brand_claude, "com.anthropic.claude"),
    GEMINI(R.drawable.search_brand_gemini, "com.google.android.apps.bard"),
    PERPLEXITY(R.drawable.search_brand_perplexity, "ai.perplexity.app.android"),
    BRAVE(R.drawable.search_brand_brave, "com.brave.browser"),
    WIKIPEDIA(R.drawable.search_brand_wikipedia, "org.wikipedia"),
    YOUTUBE(R.drawable.search_brand_youtube, "com.google.android.youtube"),
    GITHUB(R.drawable.search_brand_github, "com.github.android"),
    ECOSIA(R.drawable.search_brand_ecosia, "com.ecosia.android"),
    STARTPAGE(R.drawable.search_brand_startpage, "com.startpage.app"),
}
