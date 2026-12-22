package com.simad.global_search.feature.search.presentation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.simad.global_search.R
import com.simad.global_search.core.search.FileCategory
import com.simad.global_search.core.search.SearchSource
import com.simad.global_search.core.settings.SettingId
import com.simad.global_search.feature.search.model.ContactNumber
import com.simad.global_search.feature.search.model.OpenAppSetting
import com.simad.global_search.feature.search.model.ResultAction
import com.simad.global_search.feature.search.model.ResultChoice
import com.simad.global_search.feature.search.model.SearchResult
import java.util.Locale

internal data class SearchRowCard(
    val title: SearchCardText,
    val subtitle: SearchCardText?,
    val badge: SearchRowBadge,
    val shrinkSubtitleToFit: Boolean = false,
    val preserveGridShape: Boolean = false,
    val subtitleMatches: List<IntRange> = emptyList(),
    val menu: SearchRowMenu? = null,
    val caption: SearchCardText? = null,
) : SearchResultCard

internal sealed interface SearchCardText {
    data class Plain(val text: String) : SearchCardText

    data class FilePath(val path: String) : SearchCardText

    data class Localized(
        @StringRes val id: Int,
    ) : SearchCardText

    data class Timestamp(val epochMillis: Long) : SearchCardText

    data class Phone(
        val number: ContactNumber,
        @StringRes val format: Int? = null,
    ) : SearchCardText
}

internal sealed interface SearchRowBadge {
    data class File(
        val category: FileCategory,
        val extension: String?,
    ) : SearchRowBadge

    data class Icon(
        @DrawableRes val id: Int,
    ) : SearchRowBadge

    data class Text(val text: String) : SearchRowBadge

    data object Copied : SearchRowBadge

    data object GlobalSearch : SearchRowBadge
}

internal data class SearchRowMenu(
    @StringRes val label: Int,
    val badge: SearchRowBadge,
    val options: List<SearchMenuChoice>,
)

internal data class SearchMenuChoice(
    val title: SearchCardText,
    @DrawableRes val icon: Int,
    val choice: ResultChoice,
)

internal fun SearchResult.fileCard(
    copied: Boolean,
    showPath: Boolean,
): SearchRowCard? {
    val location = when (action) {
        is ResultAction.OpenSharedFile -> R.string.copy_file_path
        is ResultAction.OpenDocument -> R.string.copy_document_uri
        else -> return null
    }
    val badge = SearchRowBadge.File(
        category = file?.category ?: FileCategory.Other,
        extension = title
            .substringAfterLast('.', "")
            .takeIf { title.lastIndexOf('.') in 1 until title.lastIndex }
            ?.uppercase(Locale.ROOT),
    )
    val excerpt = fileExcerpt
    val path = file?.parentPath?.takeIf { showPath && it.isNotBlank() }
    val subtitle = path ?: excerpt?.takeIf(String::isNotBlank)
    return SearchRowCard(
        title = SearchCardText.Plain(title),
        subtitle = path?.let(SearchCardText::FilePath) ?: subtitle?.let(SearchCardText::Plain),
        badge = if (copied) SearchRowBadge.Copied else badge,
        subtitleMatches = if (path == null && subtitle != null) subtitleMatchRanges(subtitle, file?.excerpt?.query) else emptyList(),
        menu = SearchRowMenu(
            label = R.string.file_actions,
            badge = badge.copy(extension = null),
            options = buildList {
                add(searchMenuChoice(R.string.open_file, R.drawable.symbol_open_in_new, ResultChoice.Default))
                add(searchMenuChoice(location, R.drawable.symbol_content_copy, ResultChoice.CopyFileLocation))
                if (excerpt != null) add(searchMenuChoice(R.string.copy_file_excerpt, R.drawable.symbol_article, ResultChoice.CopyFileExcerpt))
            },
        ),
    )
}

internal fun SearchResult.contactCard(copied: Boolean): SearchRowCard {
    val contact = action as? ResultAction.ContactMenu
    val numbers = contactNumbers()
    val phone = numbers.singleOrNull()?.let { SearchCardText.Phone(it) }
    val literal = contact?.requiresAccess == false
    val messagesOnly = contact?.messagesOnly == true
    val call = SearchRowBadge.Icon(R.drawable.symbol_call)
    return SearchRowCard(
        title = phone?.takeIf { literal } ?: SearchCardText.Plain(title),
        subtitle = when {
            messagesOnly -> SearchCardText.Localized(R.string.contact_message)
            action is ResultAction.OpenContact -> SearchCardText.Localized(R.string.open_contact)
            literal -> null
            numbers.size > 1 -> SearchCardText.Localized(R.string.choose_phone_number)
            else -> phone ?: subtitle.takeIf(String::isNotBlank)?.let(SearchCardText::Plain)
        },
        badge = when {
            copied -> SearchRowBadge.Copied

            literal -> call

            else -> SearchRowBadge.Text(
                title
                    .split(' ')
                    .asSequence()
                    .filter(String::isNotBlank)
                    .take(2)
                    .joinToString("") { it.take(1).uppercase() },
            )
        },
        shrinkSubtitleToFit = phone != null && !literal && !messagesOnly,
        preserveGridShape = true,
        menu = numbers.takeIf(List<ContactNumber>::isNotEmpty)?.let {
            SearchRowMenu(
                label = R.string.copy_phone,
                badge = call,
                options = numbers.map { number ->
                    SearchMenuChoice(
                        title = if (numbers.size == 1) SearchCardText.Localized(R.string.copy_phone) else SearchCardText.Phone(number, R.string.copy_phone_choice),
                        icon = R.drawable.symbol_content_copy,
                        choice = ResultChoice.CopyContactNumber(number.copyText),
                    )
                },
            )
        },
    )
}

internal fun SearchResult.contactNumbers(): List<ContactNumber> = when (val action = action) {
    is ResultAction.ContactMenu -> action.numbers
    is ResultAction.Dial -> action.numbers.mapNotNull { ContactNumber.from(display = it) }
    else -> emptyList()
}.distinctBy { it.copyText }

internal fun SearchResult.smsCard() = SearchRowCard(
    title = title.takeIf(String::isNotBlank)?.let(SearchCardText::Plain) ?: SearchCardText.Localized(R.string.sms_unknown_sender),
    subtitle = subtitle.takeIf(String::isNotBlank)?.let(SearchCardText::Plain),
    badge = SearchRowBadge.Icon(R.drawable.symbol_sms),
    subtitleMatches = sms?.subtitleMatches.orEmpty(),
    caption = sms?.let { SearchCardText.Timestamp(it.timestamp) },
)

internal fun SearchResult.commandCard(): SearchRowCard {
    val setting = action as? OpenAppSetting
    val systemSetting = source == SearchSource.SETTINGS
    return SearchRowCard(
        title = SearchCardText.Plain(title),
        subtitle = when {
            setting?.setting == SettingId.MAIN.id -> SearchCardText.Localized(R.string.open_search_settings_description)
            setting != null -> SearchCardText.Localized(R.string.app_name)
            systemSetting -> SearchCardText.Localized(R.string.android_name)
            else -> subtitle.takeIf(String::isNotBlank)?.let(SearchCardText::Plain)
        },
        badge = if (setting != null) {
            SearchRowBadge.GlobalSearch
        } else {
            SearchRowBadge.Icon(if (systemSetting) R.drawable.symbol_settings else R.drawable.symbol_arrow_forward)
        },
    )
}

private fun searchMenuChoice(
    @StringRes title: Int,
    @DrawableRes icon: Int,
    choice: ResultChoice,
) = SearchMenuChoice(SearchCardText.Localized(title), icon, choice)

private val MatchWhitespace = Regex("\\s+")

internal fun subtitleMatchRanges(
    text: String,
    query: String?,
): List<IntRange> {
    val phrase = query?.trim()?.replace(MatchWhitespace, " ").orEmpty()
    if (phrase.isEmpty()) return emptyList()
    return buildList {
        var start = text.indexOf(phrase, ignoreCase = true)
        while (start >= 0) {
            val end = start + phrase.length
            add(start until end)
            start = text.indexOf(phrase, startIndex = end, ignoreCase = true)
        }
        val contentEnd = if (text.endsWith('…')) text.lastIndex else text.length
        val partialStart = (maxOf(lastOrNull()?.last?.plus(1) ?: 0, contentEnd - phrase.length + 1) until contentEnd)
            .firstOrNull { index ->
                !text[index].isWhitespace() &&
                    (index == 0 || !text[index - 1].isLetterOrDigit()) &&
                    text.regionMatches(index, phrase, 0, contentEnd - index, ignoreCase = true)
            }
        if (partialStart != null) add(partialStart until text.length)
    }
}
