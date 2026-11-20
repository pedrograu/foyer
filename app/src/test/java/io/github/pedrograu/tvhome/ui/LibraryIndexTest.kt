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

    @Test
    fun newestFirst() {
        val newest = LibraryIndex.newest(listOf(item("Old", added = 10), item("New", added = 30), item("Mid", added = 20), item("Unknown")), 2)
        assertEquals(listOf("New", "Mid"), newest.map { it.title })
    }
}
