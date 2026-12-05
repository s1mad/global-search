package com.simad.global_search

import com.simad.global_search.core.math.conversion.UnitConverter
import org.junit.Assert.*
import org.junit.Test

class UnitConversionsTest {
    @Test
    fun convertsMetricAndImperialUnitsInBothLanguages() {
        assertEquals(
            "1609.344",
            UnitConverter.convert("1 mile to m")?.value,
        )
        assertEquals(
            "100",
            UnitConverter.convert("1 metre to centimetres")?.value,
        )
        assertEquals(
            "1000",
            UnitConverter.convert("1 liter to milliliters")?.value,
        )
        assertEquals(
            "6.21371192",
            UnitConverter.convert("10 км в мили")?.value,
        )
        assertEquals(
            "176.36980975",
            UnitConverter.convert("80 кг в фунты")?.value,
        )
        assertEquals(
            "3600",
            UnitConverter.convert("1 час в секунды")?.value,
        )
        assertEquals(
            "1",
            UnitConverter.convert("10000 м² в га")?.value,
        )
        assertEquals(
            "10",
            UnitConverter.convert("36 км/ч в м/с")?.value,
        )
    }

    @Test
    fun temperatureConversionsIncludeOffsetsAndAbsoluteZero() {
        assertEquals(
            "68",
            UnitConverter.convert("20 C to F")?.value,
        )
        assertEquals(
            "68",
            UnitConverter.convert("20 С в F")?.value,
        )
        assertEquals(
            "0",
            UnitConverter.convert("32 F в С")?.value,
        )
        assertEquals(
            "60",
            UnitConverter.convert("1 мин в с")?.value,
        )
        assertEquals(
            "0",
            UnitConverter.convert("32 F to C")?.value,
        )
        assertEquals(
            "-273.15",
            UnitConverter.convert("0 K to C")?.value,
        )
        assertNull(UnitConverter.convert("-274 C to K"))
        assertEquals(
            "0.001",
            UnitConverter.convert("1 мл в л")?.value,
        )
    }

    @Test
    fun rejectsIncompatibleUnknownAndOversizedConversions() {
        assertNull(UnitConverter.convert("1 кг в км"))
        assertEquals(
            2,
            UnitConverter.convertAll("1 gallon to l").size,
        )
        assertNull(UnitConverter.convert("100 EUR to USD"))
        assertNull(UnitConverter.convert("9".repeat(129) + " km to m"))
        assertNull(UnitConverter.convert("999999999999999 km to m"))
    }
}
