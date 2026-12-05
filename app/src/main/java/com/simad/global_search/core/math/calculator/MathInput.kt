package com.simad.global_search.core.math.calculator

import java.util.Locale

object MathInput {
    data class Variant(
        val expression: String,
        val interpretation: String = "",
    )

    private val words = linkedMapOf(
        "square root of" to "sqrt",
        "квадратный корень из" to "sqrt",
        "корень из" to "sqrt",
        "умножить на" to "*",
        "разделить на" to "/",
        "в степени" to "^",
        "power" to "^",
        "plus" to "+",
        "плюс" to "+",
        "minus" to "-",
        "минус" to "-",
        "times" to "*",
        "divided by" to "/",
        "percent" to "%",
        "процентов" to "%",
        "процента" to "%",
        "процент" to "%",
    ).map { (word, symbol) ->
        Regex("(?<![\\p{L}])${Regex.escape(word)}(?![\\p{L}])") to symbol
    }
    private val functions = setOf(
        "abs",
        "sqrt",
        "cbrt",
        "sin",
        "cos",
        "tan",
        "ln",
        "log",
        "log10",
        "exp",
        "rad",
        "floor",
        "ceil",
        "round",
        "min",
        "max",
    )
    private val namedOperation = Regex("\\b(?:pi|p|e|${functions.joinToString("|")})\\b|π")
    private val numericExpression = Regex("[0-9\\s.,eE_+xXхХ*×·/÷^%!()√π−–-]+")
    private val equationCharacters = Regex("[\\p{L}\\d_\\s.,+*×·/÷^%!()√−–=;-]+")
    private val phoneLike = Regex("^\\+?[0-9]{1,4}(?:[ -][0-9]{2,4}){2,}$")
    private val functionInput = Regex("^(?:${functions.joinToString("|")})\\s*[(\\d]")
    private val recognizedSymbols = Regex("[+*/×·÷^%!()√−–-]")
    private val groupedNumber = Regex("(?<![\\p{L}\\d_.,])\\d+(?:[ _\\u00a0\\u202f]+\\d+)+")
    private val symbolicVariable = Regex("(?<![\\p{L}_])(?:\\p{L}(?![\\p{L}\\d_])|\\d+[\\p{L}]+)")
    private val scientificLiteral = Regex("[+−-]?[0-9]+(?:[.,][0-9]+)?[eE][+−-]?[0-9]+")

    fun hasNamedOperation(input: String): Boolean = namedOperation.containsMatchIn(input)

    fun isFunction(name: String): Boolean = name in functions

    internal fun hasDigitGrouping(input: String): Boolean = groupedNumber.matches(input.trim())

    fun isPhoneNumber(input: String): Boolean = phoneLike.matches(input.trim()) && input.count { it.isDigit() } >= 10

    internal fun looksLikeSymbolicExpression(input: String): Boolean = recognizedSymbols.containsMatchIn(input) && symbolicVariable.containsMatchIn(input) &&
        equationCharacters.matches(input)

    fun looksLikeCalculation(input: String): Boolean {
        val text = input
            .trim()
            .lowercase(Locale.ROOT)
            .replace('\u00a0', ' ')
            .replace('\u202f', ' ')
        if (text.length > 512 || text.isEmpty() || isPhoneNumber(text)) return false
        if (text in setOf("pi", "π", "e") ||
            scientificLiteral.matches(text)
        ) {
            return true
        }
        if ('=' in text && equationCharacters.matches(text) &&
            text.any { it.isLetter() }
        ) {
            return true
        }
        if (functionInput.containsMatchIn(text) || looksLikeSymbolicExpression(text)) return true
        if (text.none { it.isDigit() }) return false
        if (numericExpression.matches(text)) {
            return recognizedSymbols.containsMatchIn(text) || text.any { it in "xх" }
        }
        return words.any { (pattern, _) -> pattern.containsMatchIn(text) }
    }

    internal fun equations(input: String): List<String> {
        val equations = mutableListOf<String>()
        var depth = 0
        var start = 0
        input.forEachIndexed { index, character ->
            when {
                character == '(' -> {
                    depth++
                }

                character == ')' -> {
                    depth--
                }

                depth == 0 && (character == ';' || character == '\n') -> {
                    input
                        .substring(
                            start,
                            index,
                        ).trim()
                        .takeIf { it.isNotEmpty() }
                        ?.let(equations::add)
                    start = index + 1
                }
            }
        }
        input
            .substring(start)
            .trim()
            .takeIf { it.isNotEmpty() }
            ?.let(equations::add)
        return equations
    }

    fun variants(input: String): List<Variant> {
        if (input.length > 512) return emptyList()
        var text = input
            .lowercase(Locale.ROOT)
            .replace(
                '−',
                '-',
            ).replace(
                '–',
                '-',
            ).replace(
                '×',
                '*',
            ).replace(
                '·',
                '*',
            ).replace(
                Regex("(?<!\\*)\\*\\*(?!\\*)"),
                "^",
            ).replace(
                '÷',
                '/',
            ).replace(
                Regex("(?<![\\p{L}])х(?![\\p{L}\\d])"),
                "x",
            ).replace(
                Regex("(?<=\\d)\\s*[xх]\\s*(?=[\\d(])"),
                "*",
            ).replace(
                Regex("(?<=\\))\\s*[xх]\\s*(?=[\\d(])"),
                "*",
            )
        words.forEach { (pattern, symbol) -> text = text.replace(pattern, symbol) }
        text = text
            .replace(Regex("(?<![\\d.,]),(?=\\d)"), "0,")
            .replace(
                Regex("%\\s*(?:of|от)\\s+"),
                "%*",
            ).replace(
                Regex("sqrt\\s+(.+)"),
                "sqrt($1)",
            ).replace(
                Regex("([+-]?\\d+(?:[.,]\\d+)?)\\s*(?:°|deg|градусов|градуса|градус)"),
                "rad($1)",
            ).replace(groupedNumber) { match -> match.value.filter(Char::isDigit) }
        if (Regex("(?<![\\d.,])\\d{1,3}[.,]\\d{3}(?![\\d.,])").containsMatchIn(text)) {
            val decimal = numericTokens(
                text,
                false,
            ) ?: return emptyList()
            val grouped = numericTokens(
                text,
                true,
            ) ?: return listOf(Variant(decimal))
            return listOf(
                Variant(
                    decimal,
                    decimal,
                ),
                Variant(
                    grouped,
                    grouped,
                ),
            ).distinctBy { it.expression }
        }
        return numericTokens(
            text,
            false,
        )?.let { listOf(Variant(it)) }.orEmpty()
    }

    private fun numericTokens(
        text: String,
        grouping: Boolean,
    ): String? {
        var valid = true
        val result = text.replace(Regex("\\d[\\d.,]*")) { match ->
            val token = match.value
            when {
                ',' in token && '.' in token -> {
                    val decimal = if (token.lastIndexOf(',') > token.lastIndexOf('.')) {
                        ','
                    } else {
                        '.'
                    }
                    val group = if (decimal == ',') '.' else ','
                    val parts = token.split(decimal)
                    if (
                        parts.size != 2 ||
                        !parts[0].matches(
                            Regex("\\d{1,3}(?:${Regex.escape(group.toString())}\\d{3})+"),
                        ) ||
                        !parts[1].matches(Regex("\\d+"))
                    ) {
                        valid = false
                    }
                    token
                        .replace(
                            group.toString(),
                            "",
                        ).replace(
                            decimal,
                            '.',
                        )
                }

                token.count { it == ',' || it == '.' } > 1 -> {
                    if (!token.matches(Regex("\\d{1,3}(?:[.,]\\d{3})+"))) valid = false
                    token
                        .replace(
                            ",",
                            "",
                        ).replace(
                            ".",
                            "",
                        )
                }

                grouping && token.matches(Regex("\\d{1,3}[.,]\\d{3}")) -> {
                    token
                        .replace(
                            ",",
                            "",
                        ).replace(
                            ".",
                            "",
                        )
                }

                else -> {
                    token.replace(
                        ',',
                        '.',
                    )
                }
            }
        }
        return result.takeIf { valid }
    }
}
