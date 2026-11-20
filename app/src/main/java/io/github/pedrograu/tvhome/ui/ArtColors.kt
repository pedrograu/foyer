package io.github.pedrograu.tvhome.ui

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Picks the screen's colours from the focused title's art (pure, unit-tested): a dark
 * background and a bright accent in the art's main hue, so the whole screen leans towards
 * the picture. The input is a handful of ARGB pixels from a tiny copy of the backdrop.
 */
object ArtColors {

    /** ARGB colours for the screen. */
    data class Theme(val background: Int, val accent: Int)

    private const val BINS = 24

    /** Null when the art has no clear colour (black and white, very dark): keep the default. */
    fun theme(pixels: IntArray): Theme? {
        val weight = DoubleArray(BINS)
        val hueSum = DoubleArray(BINS)
        for (p in pixels) {
            val (h, s, v) = hsv(p)
            if (s < 0.15f || v < 0.15f) continue // grey, near black or near white: no hue to follow
            val w = (s * v).toDouble()
            val bin = ((h / 360f) * BINS).toInt().coerceIn(0, BINS - 1)
            weight[bin] += w
            hueSum[bin] += h * w
        }
        // The strongest hue, counting its neighbours, so a hue split across two bins still wins.
        val best = (0 until BINS).maxByOrNull { weight[it] + 0.5 * (weight[(it + 1) % BINS] + weight[(it + BINS - 1) % BINS]) }
            ?: return null
        val total = weight.sum()
        if (total == 0.0 || weight[best] < total * 0.08 || total < pixels.size * 0.02) return null
        val hue = (hueSum[best] / weight[best]).toFloat()
        return Theme(
            background = hsvToArgb(hue, 0.45f, 0.13f),
            accent = hsvToArgb(hue, 0.6f, 0.95f),
        )
    }

    /** Hue 0–360, saturation and value 0–1. */
    fun hsv(argb: Int): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val d = max - min
        val h = when {
            d == 0f -> 0f
            max == r -> 60f * (((g - b) / d) % 6f)
            max == g -> 60f * (((b - r) / d) + 2f)
            else -> 60f * (((r - g) / d) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        return Triple(h, if (max == 0f) 0f else d / max, max)
    }

    fun hsvToArgb(h: Float, s: Float, v: Float): Int {
        val c = v * s
        val x = c * (1 - abs((h / 60f) % 2f - 1))
        val m = v - c
        val (r, g, b) = when ((h / 60f).toInt().coerceIn(0, 5)) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun ch(f: Float) = ((f + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }
}
