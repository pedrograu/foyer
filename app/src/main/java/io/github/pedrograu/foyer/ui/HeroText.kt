package io.github.pedrograu.foyer.ui

import io.github.pedrograu.foyer.plex.PlexItem
import java.util.Locale

object HeroText {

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

    fun label(item: PlexItem): String? = when (item.type) {
        "episode" -> {
            val episodeTitle = item.episodeTitle
            val subtitle = item.subtitle
            if (subtitle != null && episodeTitle != null) subtitle.removeSuffix(episodeTitle).trim().ifBlank { null } else subtitle
        }
        "season" -> item.subtitle
        else -> item.year?.toString()
    }

    fun meta(item: PlexItem): String {
        val rating = item.rating?.takeIf { it > 0f }?.let { "★ " + String.format(Locale.US, "%.1f", it) }
        return listOfNotNull(label(item), duration(item.durationMs), rating)
            .filter { it.isNotBlank() }
            .joinToString("  ·  ")
    }

    fun ageRating(item: PlexItem): String? =
        item.contentRating?.trim()?.takeUnless { it.isEmpty() || it.lowercase() in NO_RATING }

    private val NO_RATING = setOf("not rated", "nr", "unrated", "n/a", "none")

    fun summaryLead(item: PlexItem): String? =
        item.episodeTitle?.takeIf { item.type == "episode" && it.isNotBlank() }

    fun playLabel(next: PlexItem?): String {
        val label = next?.let { label(it) } ?: return "Play"
        return if (next.progress != null) "Resume $label" else "Play $label"
    }

    fun episodeLine(item: PlexItem): String =
        listOfNotNull(item.index?.let { "E$it" }, duration(item.durationMs)).joinToString(" · ")

    fun initialSeason(seasons: List<PlexItem>, preferred: String?, next: PlexItem?): String? {
        val keys = seasons.map { it.ratingKey }
        preferred?.takeIf { it in keys }?.let { return it }
        next?.seasonKey?.takeIf { it in keys }?.let { return it }
        return (seasons.firstOrNull { (it.index ?: 1) > 0 } ?: seasons.firstOrNull())?.ratingKey
    }

    fun remaining(item: PlexItem): String? {
        val duration = item.durationMs ?: return null
        val progress = item.progress ?: return null
        val leftMinutes = ((duration * (1f - progress)) / 60_000).toInt()
        return if (leftMinutes > 0) "$leftMinutes min left" else null
    }
}
