package com.simad.global_search.core.search

import com.simad.global_search.core.search.SearchNormalizer

object SearchVocabulary {
    private val concepts = listOf(
        listOf(
            "settings",
            "настройки",
            "параметры",
        ),
        listOf(
            "camera",
            "камера",
        ),
        listOf(
            "photos",
            "photo",
            "gallery",
            "фото",
            "галерея",
        ),
        listOf(
            "clock",
            "часы",
            "будильник",
        ),
        listOf(
            "contacts",
            "контакты",
        ),
        listOf(
            "phone",
            "телефон",
            "звонки",
        ),
        listOf(
            "messages",
            "сообщения",
            "смс",
        ),
        listOf(
            "calculator",
            "калькулятор",
        ),
        listOf(
            "files",
            "файлы",
        ),
        listOf(
            "maps",
            "карты",
        ),
        listOf(
            "youtube",
            "ютуб",
            "ютюб",
        ),
    )

    fun aliases(labels: List<String>): List<String> {
        val terms = labels.map { SearchNormalizer.normalize(it).normalized }.toSet()
        return concepts.filter { group -> group.any { it in terms } }.flatten().distinct()
    }
}
