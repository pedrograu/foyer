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

    private val episode = movie.copy(
        type = "episode", subtitle = "S2 · E4  The Crossing", episodeTitle = "The Crossing",
        contentRating = "TV-14", rating = null,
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
    fun movieMetaLineLeavesOutTheAgeRating() {
        assertEquals("2023  ·  1h 52m  ·  ★ 7.9", HeroText.meta(movie))
    }

    @Test
    fun episodeMetaUsesSeasonAndEpisodeOnly() {
        assertEquals("S2 · E4  ·  1h 52m", HeroText.meta(episode))
        assertEquals("S2 · E4", HeroText.label(episode))
    }

    @Test
    fun labels() {
        assertEquals("2023", HeroText.label(movie))
        assertEquals("Season 4", HeroText.label(movie.copy(type = "season", subtitle = "Season 4")))
        // Without an episode title, the label is the subtitle as given.
        assertEquals("S1 · E1", HeroText.label(episode.copy(subtitle = "S1 · E1", episodeTitle = null)))
    }

    @Test
    fun summaryLeadIsTheEpisodeTitle() {
        assertEquals("The Crossing", HeroText.summaryLead(episode))
        assertNull(HeroText.summaryLead(movie))
    }

    @Test
    fun ageRatingHidesNonRatings() {
        assertEquals("PG-13", HeroText.ageRating(movie))
        assertNull(HeroText.ageRating(movie.copy(contentRating = "Not Rated")))
        assertNull(HeroText.ageRating(movie.copy(contentRating = "NR")))
        assertNull(HeroText.ageRating(movie.copy(contentRating = null)))
    }

    @Test
    fun playButtonLabel() {
        assertEquals("Resume S2 · E4", HeroText.playLabel(episode))
        assertEquals("Play S2 · E4", HeroText.playLabel(episode.copy(progress = null)))
        assertEquals("Play", HeroText.playLabel(null))
    }

    @Test
    fun episodeCardLine() {
        assertEquals("E4 · 1h 52m", HeroText.episodeLine(episode.copy(index = 4)))
        assertEquals("E4", HeroText.episodeLine(episode.copy(index = 4, durationMs = null)))
    }

    @Test
    fun showPageOpensOnTheRightSeason() {
        fun season(key: String, index: Int) = movie.copy(ratingKey = key, type = "season", index = index)
        val seasons = listOf(season("s0", 0), season("s1", 1), season("s2", 2))
        assertEquals("s2", HeroText.initialSeason(seasons, preferred = "s2", next = null))
        assertEquals("s2", HeroText.initialSeason(seasons, preferred = null, next = episode.copy(seasonKey = "s2")))
        assertEquals("s1", HeroText.initialSeason(seasons, preferred = "gone", next = null)) // skips Specials
        assertEquals("s0", HeroText.initialSeason(listOf(season("s0", 0)), null, null))
        assertEquals(null, HeroText.initialSeason(emptyList(), null, null))
    }

    @Test
    fun remainingTime() {
        assertEquals("56 min left", HeroText.remaining(movie))
        assertNull(HeroText.remaining(movie.copy(progress = null)))
    }
}
