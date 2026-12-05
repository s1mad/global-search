package com.simad.global_search.core.search

import java.text.Normalizer
import java.util.Locale

object SearchNormalizer {
    private val cyrillic = mapOf(
        'а' to "a",
        'б' to "b",
        'в' to "v",
        'г' to "g",
        'д' to "d",
        'е' to "e",
        'ж' to "zh",
        'з' to "z",
        'и' to "i",
        'й' to "y",
        'к' to "k",
        'л' to "l",
        'м' to "m",
        'н' to "n",
        'о' to "o",
        'п' to "p",
        'р' to "r",
        'с' to "s",
        'т' to "t",
        'у' to "u",
        'ф' to "f",
        'х' to "kh",
        'ц' to "ts",
        'ч' to "ch",
        'ш' to "sh",
        'щ' to "shch",
        'ъ' to "",
        'ы' to "y",
        'ь' to "",
        'э' to "e",
        'ю' to "yu",
        'я' to "ya",
    )
    private val combining = Regex("\\p{M}+")
    private val separators = Regex("[^\\p{L}\\p{N}]+")

    fun normalize(input: String): NormalizedTerm {
        val compatible = Normalizer
            .normalize(
                input,
                Normalizer.Form.NFKC,
            ).lowercase(Locale.ROOT)
        val decomposed = Normalizer
            .normalize(
                compatible,
                Normalizer.Form.NFD,
            ).replace(
                "и\u0306",
                "й",
            )
        val plain = combining.replace(
            decomposed,
            "",
        )
        val normalized = separators
            .replace(
                plain,
                " ",
            ).trim()
            .replace(
                Regex("\\s+"),
                " ",
            )
        val latin = buildString { normalized.forEach { append(cyrillic[it] ?: it.toString()) } }
        val variants = setOf(
            latin,
            phonetic(latin),
        ).filter { it.isNotBlank() }.toSet()
        return NormalizedTerm(
            original = input,
            normalized = normalized,
            transliterations = variants,
            tokens = normalized.split(' ').filter { it.isNotEmpty() },
        )
    }

    private fun phonetic(value: String): String = value
        .replace(
            "ks",
            "x",
        ).replace(
            "iy",
            "i",
        ).replace(
            "yi",
            "i",
        ).replace(
            "j",
            "y",
        ).replace(
            "kh",
            "h",
        ).replace(
            "you",
            "yu",
        )
}
