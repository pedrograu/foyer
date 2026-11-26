package io.github.pedrograu.foyer.data

import io.github.pedrograu.foyer.data.ShowPageCleanup.Entry
import io.github.pedrograu.foyer.data.ShowPageCleanup.Libraries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShowPageCleanupTest {

    private val day = 24 * 60 * 60 * 1000L
    private val now = 100 * day

    /** A saved show page: the show, its next episode, two seasons and season 1's episodes. */
    private fun page(show: String, savedAt: Long, episodesAt: Long = savedAt) = listOf(
        Entry(Rows.show(show), show, savedAt),
        Entry(Rows.onDeck(show), "$show-e1", savedAt),
        Entry(Rows.seasons(show), "$show-s1", savedAt),
        Entry(Rows.seasons(show), "$show-s2", savedAt),
        Entry(Rows.episodes("$show-s1"), "$show-e1", episodesAt),
        Entry(Rows.episodes("$show-s1"), "$show-e2", episodesAt),
    )

    private fun rowsOf(show: String) =
        setOf(Rows.show(show), Rows.onDeck(show), Rows.seasons(show), Rows.episodes("$show-s1"))

    @Test
    fun keepsRecentPagesOfShowsStillInTheLibraries() {
        val libraries = Libraries(setOf("a"), fetchedAt = now)
        assertEquals(emptySet<String>(), ShowPageCleanup.rowsToDelete(page("a", now - day), libraries, null, now))
    }

    @Test
    fun forgetsPagesNotOpenedForAMonth() {
        val entries = page("old", now - 31 * day) + page("new", now - 29 * day)
        assertEquals(rowsOf("old"), ShowPageCleanup.rowsToDelete(entries, null, null, now))
    }

    @Test
    fun forgetsShowsThatLeftTheLibraries() {
        val entries = page("kept", now - 2 * day) + page("removed", now - 2 * day)
        val libraries = Libraries(setOf("kept"), fetchedAt = now - day)
        assertEquals(rowsOf("removed"), ShowPageCleanup.rowsToDelete(entries, libraries, null, now))
    }

    @Test
    fun keepsShowsSavedAfterTheLibrariesWereFetched() {
        // Added to Plex since the library was last fetched: missing from it, but not removed.
        val libraries = Libraries(setOf("other"), fetchedAt = now - 3 * day)
        assertEquals(emptySet<String>(), ShowPageCleanup.rowsToDelete(page("added", now - day), libraries, null, now))
    }

    @Test
    fun withoutEveryLibraryOnlyAgeCounts() {
        assertEquals(emptySet<String>(), ShowPageCleanup.rowsToDelete(page("a", now - day), null, null, now))
    }

    @Test
    fun neverForgetsTheOpenShow() {
        val entries = page("open", now - 40 * day)
        val libraries = Libraries(emptySet(), fetchedAt = now)
        assertEquals(emptySet<String>(), ShowPageCleanup.rowsToDelete(entries, libraries, "open", now))
    }

    @Test
    fun forgetsEpisodesOfRemovedSeasonsAndOldEpisodes() {
        val entries = page("a", now - day, episodesAt = now - 31 * day) +
            Entry(Rows.episodes("a-gone"), "a-x", now - day) +
            Entry(Rows.episodes("a-s2"), "a-e9", now - day)
        assertEquals(
            setOf(Rows.episodes("a-s1"), Rows.episodes("a-gone")),
            ShowPageCleanup.rowsToDelete(entries, null, null, now),
        )
    }

    @Test
    fun keepsOldEpisodesOfTheOpenShow() {
        val entries = page("open", now - day, episodesAt = now - 31 * day)
        assertEquals(emptySet<String>(), ShowPageCleanup.rowsToDelete(entries, null, "open", now))
    }

    @Test
    fun librariesNeedEveryTvLibraryFetched() {
        val tv = listOf(Rows.library("1"), Rows.library("2"))
        val one = listOf(Entry(Rows.library("1"), "a", now - day))
        assertNull(ShowPageCleanup.libraries(tv, one))
        assertNull(ShowPageCleanup.libraries(emptyList(), one))

        val both = one + Entry(Rows.library("2"), "b", now - 3 * day) + Entry(Rows.library("2"), "c", now - 3 * day)
        assertEquals(Libraries(setOf("a", "b", "c"), fetchedAt = now - 3 * day), ShowPageCleanup.libraries(tv, both))
    }
}
