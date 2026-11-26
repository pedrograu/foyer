package io.github.pedrograu.foyer.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class WeatherForecastTest {

    @Test
    fun dayRainNeverShowsZeroPercentNextToRain() {
        assertEquals("80% · 4.2 mm", dayRain(4.2, 80, "mm"))
        // Seen on a real forecast: 0% chance with 0.9 mm forecast. Only the amount shows.
        assertEquals("0.9 mm", dayRain(0.9, 0, "mm"))
        assertEquals("0.9 mm", dayRain(0.9, null, "mm"))
        assertEquals("10%", dayRain(0.0, 10, "mm"))
        assertEquals("Dry", dayRain(0.0, 0, "mm"))
        assertEquals("Dry", dayRain(0.0, null, "mm"))
        assertEquals("30% · 0.12 in", dayRain(0.12, 30, "in"))
    }

    @Test
    fun dayNamesAreEnglishWhateverTheTvLanguage() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("es-ES"))
            assertEquals("Sat", dayName("2026-11-28"))
            assertEquals("0.9 mm", dayRain(0.9, null, "mm"))
        } finally {
            Locale.setDefault(before)
        }
    }
}
