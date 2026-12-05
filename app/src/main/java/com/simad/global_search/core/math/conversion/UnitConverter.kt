package com.simad.global_search.core.math.conversion

import com.simad.global_search.core.math.calculator.Calculator
import com.simad.global_search.core.math.calculator.MathInput
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.Locale

object UnitConverter {
    private val freezingCelsiusInKelvin = BigDecimal("273.15")
    private val freezingFahrenheit = BigDecimal("32")
    private val fahrenheitScaleNumerator = BigDecimal("5")
    private val fahrenheitScaleDenominator = BigDecimal("9")

    private data class UnitSpec(
        val dimension: String,
        val symbol: String,
        val scale: BigDecimal,
        val offset: BigDecimal = BigDecimal.ZERO,
    )

    data class Conversion(
        val value: String,
        val unit: String,
        val interpretation: String = "",
        val id: String = unit,
        val amount: String,
        val from: String,
        val dimension: String,
        val preciseValue: String = value,
    )

    private val units = mutableMapOf<String, MutableList<UnitSpec>>().apply {
        fun unit(
            dimension: String,
            symbol: String,
            scale: Double,
            aliases: String,
            offset: Double = 0.0,
        ) {
            val spec = UnitSpec(
                dimension,
                symbol,
                BigDecimal.valueOf(scale),
                BigDecimal.valueOf(offset),
            )
            val names = mutableSetOf<String>()
            aliases.split('|').forEach { alias ->
                names += alias
                getOrPut(alias) { mutableListOf() }.add(spec)
                if (
                    alias.endsWith("метр") ||
                    alias.endsWith("грамм") ||
                    alias == "час" ||
                    alias == "литр" ||
                    alias == "паскаль" ||
                    alias == "кельвин"
                ) {
                    val stem = if (alias.endsWith("ь")) alias.dropLast(1) else alias
                    listOf(
                        "а",
                        "у",
                        "ом",
                        "е",
                        "ы",
                        "ов",
                        "ам",
                        "ами",
                        "ах",
                    ).forEach { suffix ->
                        names += stem + suffix
                        getOrPut(stem + suffix) { mutableListOf() }.add(spec)
                    }
                }
            }
            if (dimension == "length") {
                listOf(
                    2,
                    3,
                ).forEach { power ->
                    val powered = UnitSpec(
                        if (power == 2) "area" else "volume",
                        symbol + if (power == 2) "²" else "³",
                        spec.scale.pow(power),
                    )
                    names.forEach { alias ->
                        getOrPut(alias + power) { mutableListOf() }.add(powered)
                    }
                }
            }
        }
        unit(
            "length",
            "m",
            1.0,
            "m|метр|метры|метров|м|meter|meters|metre|metres",
        )
        unit(
            "length",
            "km",
            1000.0,
            "km|км|километр|километры|километров|kilometer|kilometers|kilometre|kilometres",
        )
        unit(
            "length",
            "cm",
            0.01,
            "cm|см|сантиметр|сантиметры|сантиметров|centimeter|centimeters|centimetre|centimetres",
        )
        unit(
            "length",
            "dm",
            0.1,
            "dm|дм|дециметр|дециметры|дециметров|decimeter|decimeters|decimetre|decimetres",
        )
        unit(
            "length",
            "mm",
            0.001,
            "mm|мм|миллиметр|миллиметры|миллиметров|millimeter|millimeters|millimetre|millimetres",
        )
        unit(
            "length",
            "mi",
            1609.344,
            "mi|mile|miles|миля|мили|миль",
        )
        unit(
            "length",
            "ft",
            0.3048,
            "ft|foot|feet|фут|футы|футов",
        )
        unit(
            "length",
            "in",
            0.0254,
            "in|inch|inches|дюйм|дюймы|дюймов",
        )
        unit(
            "mass",
            "kg",
            1.0,
            "kg|кг|килограмм|килограммы|килограммов|kilogram|kilograms",
        )
        unit(
            "mass",
            "g",
            0.001,
            "g|г|грамм|граммы|граммов|gram|grams",
        )
        unit(
            "mass",
            "mg",
            0.000001,
            "mg|мг|миллиграмм|миллиграммов|milligram|milligrams",
        )
        unit(
            "mass",
            "t",
            1000.0,
            "t|т|тонна|тонны|тонн|tonne|tonnes",
        )
        unit(
            "mass",
            "lb",
            0.45359237,
            "lb|lbs|pound|pounds|фунт|фунты|фунтов",
        )
        unit(
            "mass",
            "oz",
            0.028349523125,
            "oz|ounce|ounces|унция|унции|унций",
        )
        unit(
            "temperature",
            "°C",
            1.0,
            "c|°c|с|°с|цельсий|цельсия|celsius",
            273.15,
        )
        unit(
            "temperature",
            "°F",
            5.0 / 9,
            "f|°f|фаренгейт|фаренгейты|фаренгейта|fahrenheit",
            273.15 - 32 * 5.0 / 9,
        )
        unit(
            "temperature",
            "K",
            1.0,
            "k|к|кельвин|кельвины|кельвинов|kelvin",
        )
        unit(
            "volume",
            "L",
            0.001,
            "l|л|литр|литры|литров|liter|liters|litre|litres",
        )
        unit(
            "volume",
            "mL",
            0.000001,
            "ml|мл|миллилитр|миллилитры|миллилитров|milliliter|milliliters|millilitre|millilitres",
        )
        unit(
            "volume",
            "US gal",
            0.003785411784,
            "us gal|usgal|галлон сша|галлоны сша|галлонов сша",
        )
        unit(
            "area",
            "ha",
            10000.0,
            "ha|га|гектар|гектары|гектаров",
        )
        unit(
            "area",
            "acre",
            4046.8564224,
            "acre|acres|акр|акры|акров",
        )
        unit(
            "speed",
            "m/s",
            1.0,
            "m/s|м/с",
        )
        unit(
            "speed",
            "km/h",
            1.0 / 3.6,
            "km/h|км/ч",
        )
        unit(
            "speed",
            "mph",
            0.44704,
            "mph|mi/h|миль/ч",
        )
        unit(
            "time",
            "s",
            1.0,
            "s|sec|second|seconds|с|сек|секунда|секунды|секунд",
        )
        unit(
            "time",
            "min",
            60.0,
            "min|minute|minutes|мин|минута|минуты|минут",
        )
        unit(
            "time",
            "h",
            3600.0,
            "h|hr|hour|hours|ч|час|часы|часов",
        )
        unit(
            "time",
            "d",
            86400.0,
            "d|day|days|день|дня|дней|сутки|суток",
        )
        unit(
            "pressure",
            "Pa",
            1.0,
            "pa|па|паскаль|паскали|паскалей",
        )
        unit(
            "pressure",
            "kPa",
            1000.0,
            "kpa|кпа",
        )
        unit(
            "pressure",
            "bar",
            100000.0,
            "bar|бар|бары|баров",
        )
        unit(
            "data",
            "B",
            1.0,
            "byte|bytes|байт|байта|байтов|b",
        )
        unit(
            "data",
            "b",
            0.125,
            "b|bit|bits|бит|бита|битов",
        )
        unit(
            "data",
            "kB",
            1000.0,
            "kb|kbyte|kilobyte|kilobytes|кб|килобайт|килобайта|килобайтов",
        )
        unit(
            "data",
            "MB",
            1000000.0,
            "mb|megabyte|megabytes|мб|мегабайт|мегабайта|мегабайтов",
        )
        unit(
            "data",
            "GB",
            1000000000.0,
            "gb|gigabyte|gigabytes|гб|гигабайт|гигабайта|гигабайтов",
        )
        unit(
            "data",
            "Mb",
            125000.0,
            "mb|mbit|megabit|megabits|мбит|мегабит|мегабита|мегабитов",
        )
        unit(
            "data",
            "Gb",
            125000000.0,
            "gb|gbit|gigabit|gigabits|гбит|гигабит|гигабита|гигабитов",
        )
        unit(
            "time",
            "ms",
            0.001,
            "ms|мс|миллисекунда|миллисекунды|миллисекунд|milliseconds|millisecond",
        )
        unit(
            "data",
            "KiB",
            1024.0,
            "kib|киб|кибибайт|кибибайтов",
        )
        unit(
            "data",
            "MiB",
            1048576.0,
            "mib|миб|мебибайт|мебибайтов",
        )
        unit(
            "data",
            "GiB",
            1073741824.0,
            "gib|гиб|гибибайт|гибибайтов",
        )
        unit(
            "volume",
            "US tsp",
            0.00000492892159375,
            "tsp|teaspoon|teaspoons|чайная ложка|чайные ложки|чайных ложек",
        )
        unit(
            "volume",
            "US tbsp",
            0.00001478676478125,
            "tbsp|tablespoon|tablespoons|столовая ложка|столовые ложки|столовых ложек",
        )
        unit(
            "volume",
            "US gal",
            0.003785411784,
            "gal|gallon|gallons|галлон|галлоны|галлонов",
        )
        unit(
            "volume",
            "UK gal",
            0.00454609,
            "gal|gallon|gallons|галлон|галлоны|галлонов|uk gal",
        )
        unit(
            "pressure",
            "atm",
            101325.0,
            "atm|атм|атмосфера|атмосферы|атмосфер",
        )
    }
    private val literalDataUnits = units.values
        .flatten()
        .filter { it.dimension == "data" }
        .distinct()
        .associateBy { it.symbol }

    private fun key(text: String): String {
        var normalized = text
            .trim()
            .removeSuffix(".")
            .lowercase(Locale.ROOT)
            .replace(
                'ё',
                'е',
            ).replace(
                Regex("[\\s\\u00a0\\u202f]+"),
                " ",
            )
        val prefix = Regex(
            "^(square\\s+|cubic\\s+|квадрат(?:ный|ного|ному|ным|ном|ные|ных|ными|ная|ной|ную)\\s+|кубическ(?:ий|ого|ому|им|ом|ие|их|ими|ая|ой|ую)\\s+|sq(?:\\.\\s*|\\s+)|cu(?:\\.\\s*|\\s+)|кв(?:\\.\\s*|\\s+)|куб(?:\\.\\s*|\\s+))",
        ).find(normalized)
        if (prefix != null) {
            val power = if (prefix.value.startsWith("sq") ||
                prefix.value.startsWith("кв")
            ) {
                "2"
            } else {
                "3"
            }
            normalized = normalized.substring(prefix.range.last + 1).trim() + power
        } else {
            val suffix = Regex(
                "\\s+(squared|cubed|квадрат(?:ный|ного|ному|ным|ном|ные|ных|ными|ная|ной|ную)|кубическ(?:ий|ого|ому|им|ом|ие|их|ими|ая|ой|ую))$",
            ).find(normalized)
            if (suffix != null) {
                val power = if (suffix.groupValues[1] == "squared" ||
                    suffix.groupValues[1].startsWith("квадрат")
                ) {
                    "2"
                } else {
                    "3"
                }
                normalized = normalized
                    .substring(
                        0,
                        suffix.range.first,
                    ).trim() + power
            }
        }
        return normalized.replace(Regex("(?<=[\\p{L}])\\s*(?:\\^|\\*\\*)?\\s*([23²³])$")) { match ->
            when (val power = match.groupValues[1]) {
                "²" -> "2"
                "³" -> "3"
                else -> power
            }
        }
    }

    private fun resolve(text: String): List<UnitSpec> {
        val literal = text.trim().removeSuffix(".")
        literalDataUnits[literal]?.let {
            return listOf(it)
        }
        val normalized = key(text).removeSuffix(".")
        units[normalized]?.let {
            return it.distinct()
        }
        val power = Regex("(\\d+)$").find(normalized)?.value
        if (power != null && power !in
            listOf(
                "2",
                "3",
            )
        ) {
            return emptyList()
        }
        if (power != null &&
            !normalized.removeSuffix(power).matches(Regex("[\\p{L} ]+"))
        ) {
            return emptyList()
        }
        if (normalized.length < 4) return emptyList()
        val closest = units.keys.filter {
            it.length >= 4 &&
                (if (power == null) !it.last().isDigit() else it.endsWith(power)) &&
                FuzzyUnits.distance(
                    a = normalized,
                    b = it,
                ) <= 1
        }
        return closest.flatMap { units.getValue(it) }.distinct().take(4)
    }

    private val unitChoices by lazy {
        units.values
            .flatten()
            .groupBy { it.dimension }
            .mapValues { (_, specs) -> specs.map { it.symbol }.distinct() }
    }

    fun choices(dimension: String): List<String> = unitChoices[dimension].orEmpty()

    fun convert(query: String): Conversion? = convertAll(query).firstOrNull()

    fun convertAll(query: String): List<Conversion> = assess(query).results

    internal fun assess(query: String): ConversionAssessment<Conversion> {
        val parts = ConversionInput.split(query) ?: return ConversionAssessment(emptyList())
        var amountTooLarge = false
        val results = ConversionInput
            .amountAndUnit(parts.first)
            .flatMap { amount ->
                val fromUnits = resolve(amount.unit)
                val toUnits = resolve(parts.second)
                ConversionInput.numbers(amount.expression).flatMap { number ->
                    val value = number.value.toBigDecimalOrNull() ?: return@flatMap emptyList()
                    fromUnits.flatMap { from ->
                        toUnits.mapNotNull { to ->
                            if (from.dimension != to.dimension) return@mapNotNull null
                            if (value.exceedsConversionLimit()) {
                                amountTooLarge = true
                                return@mapNotNull null
                            }
                            val base = if (from.symbol == "°F") {
                                ((value - freezingFahrenheit) * fahrenheitScaleNumerator)
                                    .divide(fahrenheitScaleDenominator, MathContext.DECIMAL128) + freezingCelsiusInKelvin
                            } else {
                                value * from.scale + from.offset
                            }
                            if (from.dimension == "temperature" &&
                                base < BigDecimal("-0.000000001")
                            ) {
                                return@mapNotNull null
                            }
                            val result = when {
                                from == to -> value

                                to.symbol == "°F" -> ((base - freezingCelsiusInKelvin) * fahrenheitScaleDenominator)
                                    .divide(fahrenheitScaleNumerator, MathContext.DECIMAL128) + freezingFahrenheit

                                else -> (base - to.offset).divide(to.scale, MathContext.DECIMAL128)
                            }
                            if (result.exceedsConversionLimit()) {
                                amountTooLarge = true
                                return@mapNotNull null
                            }
                            val rounded = if (
                                from.dimension != "temperature" &&
                                result.signum() != 0 &&
                                result.abs() < BigDecimal("0.00000001")
                            ) {
                                result.round(
                                    MathContext(
                                        8,
                                        RoundingMode.HALF_UP,
                                    ),
                                )
                            } else {
                                result.setScale(
                                    8,
                                    RoundingMode.HALF_UP,
                                )
                            }
                            val display = rounded.stripTrailingZeros().toPlainString()
                            val corrected =
                                units[key(amount.unit)] == null || units[key(parts.second)] == null
                            val explanation = if (
                                corrected ||
                                fromUnits.size > 1 ||
                                toUnits.size > 1 ||
                                number.interpretation.isNotEmpty()
                            ) {
                                "${number.interpretation.ifEmpty {
                                    amount.expression
                                }} ${from.symbol} → ${to.symbol}"
                            } else {
                                ""
                            }
                            Conversion(
                                value = display,
                                unit = to.symbol,
                                interpretation = explanation,
                                id = "${from.dimension}:${from.symbol}:${to.symbol}:$display",
                                amount = number.value,
                                from = from.symbol,
                                dimension = from.dimension,
                                preciseValue = result.stripTrailingZeros().toPlainString(),
                            )
                        }
                    }
                }
            }.distinctBy { it.id }
            .take(8)
        return ConversionAssessment(results, amountTooLarge)
    }
}

object FuzzyUnits {
    fun distance(
        a: String,
        b: String,
    ): Int {
        if (kotlin.math.abs(a.length - b.length) > 1) return 2
        if (a == b) return 0
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                i++
                j++
                continue
            }
            if (++edits > 1) return 2
            when {
                a.length > b.length -> {
                    i++
                }

                b.length > a.length -> {
                    j++
                }

                i + 1 < a.length && a[i] == b[j + 1] && a[i + 1] == b[j] -> {
                    i += 2
                    j += 2
                }

                else -> {
                    i++
                    j++
                }
            }
        }
        return edits + if (i < a.length || j < b.length) 1 else 0
    }
}

object ConversionInput {
    private val ambiguousDecimal = Regex("[+-]?[0-9]{1,3}\\.[0-9]{3}")
    private val plainAmount = Regex("[+−–-]?\\d+(?:[ _\u00a0\u202f]+\\d+)*(?:[.,]\\d*)?")

    fun explicitAmount(amount: String): String = if (ambiguousDecimal.matches(amount)) "${amount}0" else amount

    internal fun isPlainAmount(amount: String) = plainAmount.matches(amount)

    internal fun numbers(expression: String): List<Calculator.Evaluation> {
        if (!isPlainAmount(expression)) return Calculator.numbers(expression)
        val text = expression.removeSuffix(".").removeSuffix(",")
        return MathInput
            .variants(text)
            .mapNotNull { variant ->
                val amount = variant.expression.toBigDecimalOrNull() ?: return@mapNotNull null
                Calculator.Evaluation(amount.stripTrailingZeros().toPlainString(), variant.interpretation)
            }.distinctBy { it.value }
    }

    data class Amount(
        val expression: String,
        val unit: String,
    )

    fun split(query: String): Pair<String, String>? {
        if (query.length > 256) return null
        val text = query
            .replace(
                Regex("[\\u00a0\\u202f]"),
                " ",
            ).trim()
            .replace(
                Regex(
                    "^(?:конвертировать|convert)\\s+",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
        val separator = Regex(
            "\\s+(?:to|in|into|в|во|на)(?=\\s)|\\s*(?:->|→|>|=)\\s*",
            RegexOption.IGNORE_CASE,
        ).findAll(text)
            .firstOrNull {
                amountAndUnit(
                    text
                        .substring(
                            0,
                            it.range.first,
                        ).trim(),
                ).isNotEmpty()
            }
        if (separator != null) {
            return text
                .substring(
                    0,
                    separator.range.first,
                ).trim() to text.substring(separator.range.last + 1).trim()
        }
        val poweredCompact = Regex(
            "^(.+[\\d²³])(?:в|to)([\\p{L}°²³/\\d^*]+)$",
            RegexOption.IGNORE_CASE,
        ).matchEntire(text)
        if (poweredCompact != null) {
            return poweredCompact.groupValues[1] to poweredCompact.groupValues[2]
        }
        val compact = Regex(
            "^(.+?)(?:в|to)([\\p{L}°²³/\\d^*]+)$",
            RegexOption.IGNORE_CASE,
        ).matchEntire(text)
        if (compact != null) return compact.groupValues[1] to compact.groupValues[2]
        val last = text.lastIndexOf(' ')
        return if (last > 0) {
            text
                .substring(
                    0,
                    last,
                ).trim() to text.substring(last + 1).trim()
        } else {
            null
        }
    }

    fun amountAndUnit(input: String): List<Amount> {
        val candidates = mutableListOf<Amount>()
        val prefix = Regex("^([\\p{L}\\p{Sc}.◎]+)\\s*([+−–\\d.(-].*)$").matchEntire(input)
        if (prefix != null) {
            candidates += Amount(
                prefix.groupValues[2],
                prefix.groupValues[1],
            )
        }
        input.indices
            .filter {
                val char = input[it]
                it > 0 && (char.isLetter() || char in "°◎" || Character.getType(char) == Character.CURRENCY_SYMBOL.toInt())
            }.forEach { index ->
                val expression = input
                    .substring(
                        0,
                        index,
                    ).trim()
                if (expression.isNotEmpty() &&
                    (expression.last().isDigit() || expression.last() in ")%!" || isPlainAmount(expression))
                ) {
                    candidates += Amount(
                        expression,
                        input.substring(index).trim(),
                    )
                }
            }
        return candidates.distinct().take(8)
    }
}
