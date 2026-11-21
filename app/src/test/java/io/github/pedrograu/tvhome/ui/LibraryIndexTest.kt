package io.github.pedrograu.tvhome.ui

import io.github.pedrograu.tvhome.plex.PlexItem
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class LibraryIndexTest {

    private fun item(title: String, sort: String? = null, added: Long? = null) =
        PlexItem(ratingKey = title, type = "movie", title = title, subtitle = null, posterPath = null, progress = null,
            sortTitle = sort, addedAt = added)

    @Test
    fun lettersIgnoreAccentsAndUseTheSortTitle() {
        assertEquals("C", LibraryIndex.letter(item("Cómo conocí a vuestra madre")))
        assertEquals("A", LibraryIndex.letter(item("Ágora")))
        assertEquals("O", LibraryIndex.letter(item("The Office", sort = "Office, The")))
        assertEquals("#", LibraryIndex.letter(item("12 Monkeys")))
        assertEquals("#", LibraryIndex.letter(item("")))
    }

    @Test
    fun sortsDigitsFirstThenAToZIgnoringAccentsAndCase() {
        val sorted = LibraryIndex.sorted(
            listOf(item("zeta"), item("Ágora"), item("1899"), item("Bravo"), item("agua"), item("The Office", "Office, The")),
            Locale.US,
        ).map { it.title }
        assertEquals(listOf("1899", "Ágora", "agua", "Bravo", "The Office", "zeta"), sorted)
    }

    @Test
    fun jumpsToTheLetterOrTheNextOne() {
        val list = LibraryIndex.sorted(listOf(item("Alpha"), item("Bravo"), item("Delta"), item("9 Lives")), Locale.US)
        assertEquals(0, LibraryIndex.indexOf("#", list))
        assertEquals(2, LibraryIndex.indexOf("B", list))
        assertEquals(3, LibraryIndex.indexOf("C", list)) // no C: the next title, Delta
        assertEquals(3, LibraryIndex.indexOf("Z", list)) // nothing after: the last title
        assertEquals(-1, LibraryIndex.indexOf("A", emptyList()))
    }

    private fun released(key: String, date: String?, show: String? = null) =
        PlexItem(ratingKey = key, type = if (show != null) "episode" else "movie", title = key, subtitle = null, posterPath = null,
            progress = null, releasedAt = date, showKey = show)

    @Test
    fun recentlyReleasedNewestFirstWithoutFutureOrUndatedTitles() {
        val items = listOf(
            released("Old", "2020-01-01"), released("Today", "2026-11-21"), released("Future", "2026-12-01"),
            released("Undated", null), released("Last week", "2026-11-14"),
        )
        assertEquals(listOf("Today", "Last week", "Old"), LibraryIndex.released(items, today = "2026-11-21").map { it.title })
    }

    @Test
    fun recentlyReleasedShowsEachShowOnce() {
        val items = listOf(
            released("S1E1", "2026-11-20", show = "a"), released("S1E2", "2026-11-20", show = "a"),
            released("Film", "2026-11-19"), released("Other", "2026-11-18", show = "b"), released("S0E9", "2026-01-01", show = "a"),
        )
        assertEquals(listOf("S1E1", "Film", "Other"), LibraryIndex.released(items, today = "2026-11-21").map { it.title })
        assertEquals(listOf("S1E1", "Film"), LibraryIndex.released(items, today = "2026-11-21", count = 2).map { it.title })
    }

    private fun titled(title: String, year: Int?, watched: Boolean = false) =
        PlexItem(ratingKey = title, type = "movie", title = title, subtitle = null, posterPath = null, progress = null,
            year = year, watched = watched)

    @Test
    fun decadesNewestFirst() {
        val items = listOf(titled("A", 1999), titled("B", 2024), titled("C", 2020), titled("D", null), titled("E", 1990))
        assertEquals(listOf(2020, 1990), LibraryIndex.decades(items))
    }

    @Test
    fun filtersByUnwatchedAndDecade() {
        val items = listOf(titled("Seen 2021", 2021, watched = true), titled("New 2023", 2023), titled("Old 1995", 1995), titled("No year", null))
        fun shown(f: LibraryFilter) = items.filter(f::matches).map { it.title }
        assertEquals(items.map { it.title }, shown(LibraryFilter()))
        assertEquals(listOf("New 2023", "Old 1995", "No year"), shown(LibraryFilter(unwatched = true)))
        assertEquals(listOf("Seen 2021", "New 2023"), shown(LibraryFilter(decade = 2020)))
        assertEquals(listOf("New 2023"), shown(LibraryFilter(unwatched = true, decade = 2020)))
    }

    @Test
    fun newestFirst() {
        val newest = LibraryIndex.newest(listOf(item("Old", added = 10), item("New", added = 30), item("Mid", added = 20), item("Unknown")), 2)
        assertEquals(listOf("New", "Mid"), newest.map { it.title })
    }
}
