package com.simad.global_search.core.settings

import java.text.Collator

internal const val MAX_ALIAS_COUNT = 16
internal const val MAX_ALIAS_LENGTH = 64

internal fun List<String>.alphabeticalAliases(): List<String> = sortedWith(Collator.getInstance())

internal fun List<String>.normalizedAliases(): List<String> = asSequence()
    .map { it.trim().take(MAX_ALIAS_LENGTH).trimEnd() }
    .filter(String::isNotEmpty)
    .distinct()
    .take(MAX_ALIAS_COUNT)
    .toList()
    .alphabeticalAliases()
