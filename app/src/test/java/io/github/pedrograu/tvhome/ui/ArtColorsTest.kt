package io.github.pedrograu.tvhome.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtColorsTest {

    private fun pixels(vararg colors: Pair<Int, Int>): IntArray =
        colors.flatMap { (color, count) -> List(count) { color } }.toIntArray()

    private fun hue(argb: Int) = ArtColors.hsv(argb).first

    @Test
    fun followsTheMainHue() {
        // Mostly red with some blue: red wins.
        val theme = ArtColors.theme(pixels(0xFFC0302A.toInt() to 60, 0xFF2040A0.toInt() to 20, 0xFF101010.toInt() to 20))
        assertNotNull(theme)
        val h = hue(theme!!.accent)
        assertTrue("accent hue $h should be red", h < 15f || h > 345f)
        assertTrue("background hue should match", hue(theme.background).let { it < 15f || it > 345f })
    }

    @Test
    fun backgroundIsDarkAndAccentIsBright() {
        val theme = ArtColors.theme(pixels(0xFF2E7D32.toInt() to 50))!!
        assertTrue(ArtColors.hsv(theme.background).third < 0.2f)
        assertTrue(ArtColors.hsv(theme.accent).third > 0.9f)
    }

    @Test
    fun greyOrDarkArtKeepsTheDefault() {
        assertNull(ArtColors.theme(pixels(0xFF808080.toInt() to 50, 0xFF050505.toInt() to 50, 0xFFFFFFFF.toInt() to 20)))
        assertNull(ArtColors.theme(IntArray(0)))
    }

    @Test
    fun hsvRoundTrip() {
        val c = 0xFF3366CC.toInt()
        val (h, s, v) = ArtColors.hsv(c)
        assertEquals(c, ArtColors.hsvToArgb(h, s, v))
    }
}
