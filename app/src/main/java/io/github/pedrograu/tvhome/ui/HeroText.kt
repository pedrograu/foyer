package io.github.pedrograu.tvhome.ui

import io.github.pedrograu.tvhome.plex.PlexItem
import java.util.Locale

/** Text helpers for the hero area (pure, unit-tested). */
object HeroText {

    /** "1h 52m", "42m", or null for unknown/zero. */
    fun duration(ms: Long?): String? {
        if (ms == null || ms <= 0) return null
        val totalMinutes = (ms / 60_000).toInt().coerceAtLeast(1)
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return when {
            h == 0 -> "${m}m"
            m == 0 -> "${h}h"
            else -> "${h}h ${m}m"
        }
    }

    /**
     * One line under the title, e.g. "S2 · E4  The Crossing  ·  TV-14  ·  48m  ·  ★ 8.1"
     * or "2023  ·  PG-13  ·  1h 52m  ·  ★ 7.9".
     */
    fun meta(item: PlexItem): String {
        val first = if (item.type == "episode" || item.type == "season") item.subtitle else item.year?.toString()
        val rating = item.rating?.takeIf { it > 0f }?.let { "★ " + String.format(Locale.US, "%.1f", it) }
        return listOfNotNull(first, item.contentRating, duration(item.durationMs), rating)
            .filter { it.isNotBlank() }
            .joinToString("  ·  ")
    }

    /** "38 min left" for items in progress. */
    fun remaining(item: PlexItem): String? {
        val duration = item.durationMs ?: return null
        val progress = item.progress ?: return null
        val leftMinutes = ((duration * (1f - progress)) / 60_000).toInt()
        return if (leftMinutes > 0) "$leftMinutes min left" else null
    }
}
