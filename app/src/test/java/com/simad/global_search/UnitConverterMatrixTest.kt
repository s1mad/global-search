package com.simad.global_search

import com.simad.global_search.core.math.conversion.UnitConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

@RunWith(Parameterized::class)
class UnitConverterMatrixTest(private val case: Case) {
    data class Case(
        val query: String,
        val expected: Set<Pair<String, String>>,
    ) {
        override fun toString() = query
    }

    data class Metric(
        val english: String,
        val russian: String,
        val square: String,
        val cube: String,
        val nouns: List<String>,
    )

    @Test
    fun conversionMatchesIndependentReference() {
        val results = UnitConverter.convertAll(case.query)
        assertEquals(
            case.query,
            case.expected,
            results.map { it.value to it.unit }.toSet(),
        )
        assertEquals(
            case.query,
            results.size,
            results.map { it.id }.toSet().size,
        )
        assertTrue(
            case.query,
            results.size <= 8,
        )
    }

    companion object {
        private val metrics = listOf(
            Metric(
                "m",
                "м",
                "1",
                "1",
                listOf(
                    "метр",
                    "метров",
                    "метрах",
                    "meter",
                    "meters",
                    "metre",
                    "metres",
                ),
            ),
            Metric(
                "km",
                "км",
                "1000000",
                "1000000000",
                listOf(
                    "километр",
                    "километров",
                    "километрах",
                    "kilometer",
                    "kilometers",
                    "kilometre",
                    "kilometres",
                ),
            ),
            Metric(
                "dm",
                "дм",
                "0.01",
                "0.001",
                listOf(
                    "дециметр",
                    "дециметров",
                    "дециметрах",
                    "decimeter",
                    "decimeters",
                    "decimetre",
                    "decimetres",
                ),
            ),
            Metric(
                "cm",
                "см",
                "0.0001",
                "0.000001",
                listOf(
                    "сантиметр",
                    "сантиметров",
                    "сантиметрах",
                    "centimeter",
                    "centimeters",
                    "centimetre",
                    "centimetres",
                ),
            ),
            Metric(
                "mm",
                "мм",
                "0.000001",
                "0.000000001",
                listOf(
                    "миллиметр",
                    "миллиметров",
                    "миллиметрах",
                    "millimeter",
                    "millimeters",
                    "millimetre",
                    "millimetres",
                ),
            ),
            Metric(
                "ft",
                "фут",
                "0.09290304",
                "0.028316846592",
                listOf(
                    "фут",
                    "футы",
                    "футов",
                    "foot",
                    "feet",
                ),
            ),
            Metric(
                "in",
                "дюйм",
                "0.00064516",
                "0.000016387064",
                listOf(
                    "дюйм",
                    "дюймы",
                    "дюймов",
                    "inch",
                    "inches",
                ),
            ),
            Metric(
                "mi",
                "миля",
                "2589988.110336",
                "4168181825.440579584",
                listOf(
                    "миля",
                    "мили",
                    "миль",
                    "mile",
                    "miles",
                ),
            ),
        )

        private fun format(value: BigDecimal): String {
            val rounded = if (value.signum() != 0 && value.abs() < BigDecimal("0.00000001")) {
                value.round(
                    MathContext(
                        8,
                        RoundingMode.HALF_UP,
                    ),
                )
            } else {
                value.setScale(
                    8,
                    RoundingMode.HALF_UP,
                )
            }
            return rounded.stripTrailingZeros().toPlainString()
        }

        @JvmStatic
        @Parameterized.Parameters(name = "{index}: {0}")
        fun cases(): Collection<Array<Any>> {
            val cases = linkedMapOf<String, Case>()

            fun add(
                query: String,
                value: String?,
                unit: String = "",
            ) {
                cases[query] = Case(
                    query,
                    if (value == null) emptySet() else setOf(value to unit),
                )
            }
            val separators = listOf(
                " в ",
                " во ",
                " на ",
                " to ",
                " in ",
                " into ",
                " -> ",
                "→",
                "=",
                " TO ",
            )
            for (power in listOf(
                2,
                3,
            )) {
                val superscript = if (power == 2) "²" else "³"
                val notations = listOf(
                    power.toString(),
                    superscript,
                    "^$power",
                    " ^ $power",
                )
                for (from in metrics) {
                    for (to in metrics) {
                        val sourceScale = BigDecimal(if (power == 2) from.square else from.cube)
                        val targetScale = BigDecimal(if (power == 2) to.square else to.cube)
                        val result = sourceScale.divide(
                            targetScale,
                            MathContext.DECIMAL128,
                        )
                        val expected = if (result >
                            BigDecimal("1000000000000000")
                        ) {
                            null
                        } else {
                            format(result)
                        }
                        for ((languageIndex, source) in listOf(
                            from.english,
                            from.russian,
                        ).withIndex()) {
                            for ((targetIndex, target) in listOf(
                                to.english,
                                to.russian,
                            ).withIndex()) {
                                for ((fromIndex, fromNotation) in notations.withIndex()) {
                                    for ((toIndex, toNotation) in notations.withIndex()) {
                                        val separator = separators[
                                            (languageIndex + targetIndex + fromIndex + toIndex) %
                                                separators.size,
                                        ]
                                        add(
                                            "1 $source$fromNotation$separator$target$toNotation",
                                            expected,
                                            to.english + superscript,
                                        )
                                    }
                                }
                            }
                        }
                        for (separator in separators) {
                            for (space in listOf(
                                " ",
                                "  ",
                                "\t",
                                "\u00a0",
                                "\u202f",
                            )) {
                                add(
                                    "${space}1${space}${from.russian}$power${separator.replace(
                                        " ",
                                        space,
                                    )}${to.english}$power$space",
                                    expected,
                                    to.english + superscript,
                                )
                            }
                        }
                    }
                }
                for (metric in metrics) {
                    val canonical = metric.english + superscript
                    for (noun in metric.nouns) {
                        add(
                            "1$noun${power}в${metric.russian}$power",
                            "1",
                            canonical,
                        )
                        add(
                            "1${metric.russian}${power}to$noun$power",
                            "1",
                            canonical,
                        )
                    }
                    val terms = metric.nouns.flatMap { noun ->
                        listOf(
                            noun + power,
                            noun + superscript,
                            "$noun^$power",
                            "$noun ^ $power",
                        ) +
                            if (noun.first() in 'a'..'z') {
                                if (power == 2) {
                                    listOf(
                                        "square $noun",
                                        "sq $noun",
                                        "sq. $noun",
                                        "$noun squared",
                                    )
                                } else {
                                    listOf(
                                        "cubic $noun",
                                        "cu $noun",
                                        "cu. $noun",
                                        "$noun cubed",
                                    )
                                }
                            } else {
                                if (power == 2) {
                                    listOf(
                                        "квадратный $noun",
                                        "квадратных $noun",
                                        "квадратном $noun",
                                        "$noun квадратных",
                                    )
                                } else {
                                    listOf(
                                        "кубический $noun",
                                        "кубических $noun",
                                        "кубическом $noun",
                                        "$noun кубических",
                                    )
                                }
                            }
                    } +
                        if (power == 2) {
                            listOf(
                                "кв ${metric.russian}",
                                "кв.${metric.russian}",
                                "кв. ${metric.russian}.",
                            )
                        } else {
                            listOf(
                                "куб ${metric.russian}",
                                "куб.${metric.russian}",
                                "куб. ${metric.russian}.",
                            )
                        }
                    for (term in terms) {
                        add(
                            "1 $term в $canonical",
                            "1",
                            canonical,
                        )
                        add(
                            "1 $canonical to $term",
                            "1",
                            canonical,
                        )
                        add(
                            "1 ${term.uppercase()} → $canonical",
                            "1",
                            canonical,
                        )
                    }
                    for (separator in listOf(
                        "в",
                        "to",
                        "→",
                        "=",
                    )) {
                        add(
                            "1${metric.russian}$power${separator}${metric.english}$power",
                            "1",
                            canonical,
                        )
                    }
                }
            }
            val references = listOf(
                Triple(
                    "1 м3 в см3",
                    "1000000",
                    "cm³",
                ),
                Triple(
                    "1 м3 в мм3",
                    "1000000000",
                    "mm³",
                ),
                Triple(
                    "1 мм3 в м3",
                    "0.000000001",
                    "m³",
                ),
                Triple(
                    "1 мм3 в км3",
                    "0.000000000000000001",
                    "km³",
                ),
                Triple(
                    "1 cm3 to m3",
                    "0.000001",
                    "m³",
                ),
                Triple(
                    "1 dm3 to l",
                    "1",
                    "L",
                ),
                Triple(
                    "1 cm3 to ml",
                    "1",
                    "mL",
                ),
                Triple(
                    "1 l to dm3",
                    "1",
                    "dm³",
                ),
                Triple(
                    "1 ml to cm3",
                    "1",
                    "cm³",
                ),
                Triple(
                    "1 mm3 to ml",
                    "0.001",
                    "mL",
                ),
                Triple(
                    "1 ft3 to l",
                    "28.31684659",
                    "L",
                ),
                Triple(
                    "1 in3 to cm3",
                    "16.387064",
                    "cm³",
                ),
                Triple(
                    "1 mi2 to km2",
                    "2.58998811",
                    "km²",
                ),
                Triple(
                    "1 ft2 to m2",
                    "0.09290304",
                    "m²",
                ),
                Triple(
                    "1 in2 to cm2",
                    "6.4516",
                    "cm²",
                ),
                Triple(
                    "1 га в км2",
                    "0.01",
                    "km²",
                ),
                Triple(
                    "1 acre to m2",
                    "4046.8564224",
                    "m²",
                ),
                Triple(
                    "1 км в м",
                    "1000",
                    "m",
                ),
                Triple(
                    "1 dm to cm",
                    "10",
                    "cm",
                ),
                Triple(
                    "1 мм в м",
                    "0.001",
                    "m",
                ),
                Triple(
                    "1 mile to m",
                    "1609.344",
                    "m",
                ),
                Triple(
                    "1 ft to m",
                    "0.3048",
                    "m",
                ),
                Triple(
                    "1 in to cm",
                    "2.54",
                    "cm",
                ),
                Triple(
                    "1 кг в г",
                    "1000",
                    "g",
                ),
                Triple(
                    "1 mg to kg",
                    "0.000001",
                    "kg",
                ),
                Triple(
                    "1 t to kg",
                    "1000",
                    "kg",
                ),
                Triple(
                    "1 lb to kg",
                    "0.45359237",
                    "kg",
                ),
                Triple(
                    "1 oz to g",
                    "28.34952313",
                    "g",
                ),
                Triple(
                    "1 litre to millilitres",
                    "1000",
                    "mL",
                ),
                Triple(
                    "1 US gal to l",
                    "3.78541178",
                    "L",
                ),
                Triple(
                    "1 UK gal to l",
                    "4.54609",
                    "L",
                ),
                Triple(
                    "1 tsp to ml",
                    "4.92892159",
                    "mL",
                ),
                Triple(
                    "1 tbsp to ml",
                    "14.78676478",
                    "mL",
                ),
                Triple(
                    "36 км/ч в м/с",
                    "10",
                    "m/s",
                ),
                Triple(
                    "1 mph to m/s",
                    "0.44704",
                    "m/s",
                ),
                Triple(
                    "1 мин в с",
                    "60",
                    "s",
                ),
                Triple(
                    "1 час в мин",
                    "60",
                    "min",
                ),
                Triple(
                    "1 d to h",
                    "24",
                    "h",
                ),
                Triple(
                    "1 ms to s",
                    "0.001",
                    "s",
                ),
                Triple(
                    "1 bar to Pa",
                    "100000",
                    "Pa",
                ),
                Triple(
                    "1 kPa to Pa",
                    "1000",
                    "Pa",
                ),
                Triple(
                    "1 atm to Pa",
                    "101325",
                    "Pa",
                ),
                Triple(
                    "20 C to F",
                    "68",
                    "°F",
                ),
                Triple(
                    "32 F to C",
                    "0",
                    "°C",
                ),
                Triple(
                    "0 K to C",
                    "-273.15",
                    "°C",
                ),
                Triple(
                    "1 B to b",
                    "8",
                    "b",
                ),
                Triple(
                    "1 kB to B",
                    "1000",
                    "B",
                ),
                Triple(
                    "1 MB to B",
                    "1000000",
                    "B",
                ),
                Triple(
                    "1 GB to MB",
                    "1000",
                    "MB",
                ),
                Triple(
                    "1 Mb to MB",
                    "0.125",
                    "MB",
                ),
                Triple(
                    "1 Gb to MB",
                    "125",
                    "MB",
                ),
                Triple(
                    "1 KiB to B",
                    "1024",
                    "B",
                ),
                Triple(
                    "1 MiB to KiB",
                    "1024",
                    "KiB",
                ),
                Triple(
                    "1 GiB to MiB",
                    "1024",
                    "MiB",
                ),
            )
            for ((query, value, unit) in references) {
                for (separator in separators) {
                    val varied = query.replace(
                        Regex("\\s+(?:в|to)\\s+"),
                        separator,
                    )
                    add(
                        varied,
                        value,
                        unit,
                    )
                    add(
                        "CONVERT $varied",
                        value,
                        unit,
                    )
                    add(
                        "Конвертировать $varied",
                        value,
                        unit,
                    )
                }
            }
            val numbers = listOf(
                "0" to "0",
                "-1" to "-1000000",
                "+1" to "1000000",
                "0.5" to "500000",
                "0,5" to "500000",
                "1 000" to "1000000000",
                "1\u00a0000" to "1000000000",
                "1\u202f000" to "1000000000",
                "1,000.5" to "1000500000",
                "1.000,5" to "1000500000",
                "(2+3)" to "5000000",
                "2*3" to "6000000",
                "2×3" to "6000000",
                "2x3" to "6000000",
                "2^3" to "8000000",
                "sqrt(9)" to "3000000",
                "1e-3" to "1000",
                "50%" to "500000",
                "200+10%" to "220000000",
            )
            for ((amount, value) in numbers) {
                for (source in listOf(
                    "м3",
                    "m³",
                    "m^3",
                    "кубических метров",
                )) {
                    add(
                        "$amount $source в см3",
                        value,
                        "cm³",
                    )
                }
            }
            for (
            (query, value) in
            listOf(
                "1 (м3) в см3" to null,
                "1 м³³ в см3" to null,
                "1 м^^3 в см3" to null,
                "1 м^+3 в см3" to null,
                "1 м^3.0 в см3" to null,
                "1 квадратный метр3 в см3" to null,
                "1 кубический метр2 в см2" to null,
                "1 m3. to cm3." to "1000000",
            )
            ) {
                add(
                    query,
                    value,
                    "cm³",
                )
            }
            cases["1,234 м3 в см3"] = Case(
                "1,234 м3 в см3",
                setOf(
                    "1234000" to "cm³",
                    "1234000000" to "cm³",
                ),
            )
            cases["1 gallon to cm3"] = Case(
                "1 gallon to cm3",
                setOf(
                    "3785.411784" to "cm³",
                    "4546.09" to "cm³",
                ),
            )
            cases["1 mb to B"] = Case(
                "1 mb to B",
                setOf(
                    "1000000" to "B",
                    "125000" to "B",
                ),
            )
            for (
            (query, value, unit) in
            listOf(
                Triple(
                    "1 кубический метар в см3",
                    "1000000",
                    "cm³",
                ),
                Triple(
                    "1 метар3 в см3",
                    "1000000",
                    "cm³",
                ),
                Triple(
                    "1 m3 to centimetes3",
                    "1000000",
                    "cm³",
                ),
                Triple(
                    "1 квадратная миля в км2",
                    "2.58998811",
                    "km²",
                ),
                Triple(
                    "1 mi2 to мили квадратной",
                    "1",
                    "mi²",
                ),
                Triple(
                    "1 кубическая миля в mi3",
                    "1",
                    "mi³",
                ),
                Triple(
                    "1 mi3 to мили кубической",
                    "1",
                    "mi³",
                ),
            )
            ) {
                add(
                    query,
                    value,
                    unit,
                )
            }
            for (from in listOf(
                "m",
                "m2",
                "m3",
                "kg",
                "s",
                "C",
                "Pa",
                "B",
            )) {
                for (to in listOf(
                    "m",
                    "m2",
                    "m3",
                    "kg",
                    "s",
                    "C",
                    "Pa",
                    "B",
                )) {
                    if (from != to) {
                        add(
                            "1 $from to $to",
                            null,
                        )
                    }
                }
            }
            for (power in listOf(
                "0",
                "1",
                "4",
                "5",
                "22",
                "33",
                "-2",
                "2.5",
            )) {
                for (unit in listOf(
                    "m",
                    "cm",
                    "метр",
                    "сантиметр",
                )) {
                    add(
                        "1 $unit^$power в см3",
                        null,
                    )
                    add(
                        "1 м3 в $unit^$power",
                        null,
                    )
                    add(
                        "1 ${unit}$power to cm2",
                        null,
                    )
                }
            }
            for (
            query in
            listOf(
                "",
                "1",
                "м3 в см3",
                "one m3 to cm3",
                "1 unknown3 to cm3",
                "1 m3 to unknown3",
                "1 m3 to",
                "1 to cm3",
                "1 m3 to cm3 to mm3",
                "1 m3 => cm3",
                "1 m3 to cm^",
                "1 m^ to cm3",
                "1/0 m3 to cm3",
                "sqrt(-1) m3 to cm3",
                "-1 K to C",
                "-274 C to K",
                "1 km3 to mm3",
                "999999999999999 km3 to m3",
                "1 m3 to cm3".repeat(30),
            )
            ) {
                add(
                    query,
                    null,
                )
            }
            return cases.values.map { arrayOf<Any>(it) }
        }
    }
}
