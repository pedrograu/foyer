package io.github.pedrograu.tvhome.ui

import io.github.pedrograu.tvhome.plex.PlexItem
import java.util.Locale

/** Text helpers for the hero area and cards (pure, unit-tested). */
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
     * Short label for a card and the start of the meta line: "S2 · E4" for an episode (its
     * title goes in front of the summary instead), "Season 4" for a season, else the year.
     */
    fun label(item: PlexItem): String? = when (item.type) {
        "episode" -> {
            val episodeTitle = item.episodeTitle
            val subtitle = item.subtitle
            if (subtitle != null && episodeTitle != null) subtitle.removeSuffix(episodeTitle).trim().ifBlank { null } else subtitle
        }
        "season" -> item.subtitle
        else -> item.year?.toString()
    }

    /**
     * One line under the title, e.g. "S2 · E4  ·  48m  ·  ★ 8.1" or "2023  ·  1h 52m  ·  ★ 7.9".
     * The age rating is shown on its own, in an outlined box.
     */
    fun meta(item: PlexItem): String {
        val rating = item.rating?.takeIf { it > 0f }?.let { "★ " + String.format(Locale.US, "%.1f", it) }
        return listOfNotNull(label(item), duration(item.durationMs), rating)
            .filter { it.isNotBlank() }
            .joinToString("  ·  ")
    }

    /** The age rating for the outlined box, or null when it says nothing ("Not Rated", "NR"). */
    fun ageRating(item: PlexItem): String? =
        item.contentRating?.trim()?.takeUnless { it.isEmpty() || it.lowercase() in NO_RATING }

    private val NO_RATING = setOf("not rated", "nr", "unrated", "n/a", "none")

    /** Bold lead-in before the summary: the episode's title, for episodes. */
    fun summaryLead(item: PlexItem): String? =
        item.episodeTitle?.takeIf { item.type == "episode" && it.isNotBlank() }

    /** "38 min left" for items in progress. */
    fun remaining(item: PlexItem): String? {
        val duration = item.durationMs ?: return null
        val progress = item.progress ?: return null
        val leftMinutes = ((duration * (1f - progress)) / 60_000).toInt()
        return if (leftMinutes > 0) "$leftMinutes min left" else null
    }
}
