package io.github.pedrograu.foyer.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class WeatherScreenTest {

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

    @Test
    fun timesFollowTheTvClock() {
        assertEquals("07:48", clockLabel("2026-11-27T07:48", is24h = true))
        assertEquals("7:48 AM", clockLabel("2026-11-27T07:48", is24h = false))
        assertEquals("12:05 PM", clockLabel("2026-11-27T12:05", is24h = false))
        assertEquals("12:30 AM", clockLabel("2026-11-27T00:30", is24h = false))
        assertEquals("15", hourLabel("2026-11-27T15:00", is24h = true))
        assertEquals("3 PM", hourLabel("2026-11-27T15:00", is24h = false))
    }

    @Test
    fun longDatesAndUv() {
        assertEquals("Friday 27 November", longDate("2026-11-27"))
        assertEquals("not a date", longDate("not a date"))
        assertEquals("1 · Low", uvLabel(1.4))
        assertEquals("6 · High", uvLabel(5.6))
        assertEquals("11 · Extreme", uvLabel(11.0))
    }

    @Test
    fun animationsStepAt30Fps() {
        // A 6 s loop has 180 steps; the phase only moves when it crosses one.
        assertEquals(0f, stepped(0.004f, 6000))
        assertEquals(1f / 180, stepped(0.006f, 6000))
        // The end of the loop stays below 1, so it never shows the same pose twice.
        assertEquals(179f / 180, stepped(1f, 6000))
    }
}
