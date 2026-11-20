package io.github.pedrograu.tvhome.ui

import io.github.pedrograu.tvhome.plex.PlexItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeroTextTest {

    private val movie = PlexItem(
        ratingKey = "1", type = "movie", title = "Film", subtitle = "2023", posterPath = null,
        year = 2023, contentRating = "PG-13", rating = 7.94f, durationMs = 112 * 60_000L, progress = 0.5f,
    )

    @Test
    fun durations() {
        assertEquals("1h 52m", HeroText.duration(112 * 60_000L))
        assertEquals("42m", HeroText.duration(42 * 60_000L))
        assertEquals("2h", HeroText.duration(120 * 60_000L))
        assertNull(HeroText.duration(0))
        assertNull(HeroText.duration(null))
    }

    @Test
    fun movieMetaLine() {
        assertEquals("2023  ·  PG-13  ·  1h 52m  ·  ★ 7.9", HeroText.meta(movie))
    }

    @Test
    fun episodeMetaUsesEpisodeLabel() {
        val episode = movie.copy(type = "episode", subtitle = "S2 · E4  The Crossing", contentRating = null, rating = null)
        assertEquals("S2 · E4  The Crossing  ·  1h 52m", HeroText.meta(episode))
    }

    @Test
    fun remainingTime() {
        assertEquals("56 min left", HeroText.remaining(movie))
        assertNull(HeroText.remaining(movie.copy(progress = null)))
    }
}
