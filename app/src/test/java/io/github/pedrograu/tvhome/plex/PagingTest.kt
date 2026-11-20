package io.github.pedrograu.tvhome.plex

import io.github.pedrograu.tvhome.net.HttpStatusException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PagingTest {

    /** A fake server holding [total] titles; any page that includes a [bad] index answers [code]. */
    private fun server(total: Int, bad: Set<Int> = emptySet(), code: Int = 500): suspend (Int, Int) -> List<Int> = { start, size ->
        val range = start until minOf(total, start + size)
        if (range.any { it in bad }) throw HttpStatusException(code)
        range.toList()
    }

    @Test
    fun fetchesEveryPage() = runBlocking {
        assertEquals((0 until 250).toList(), Paging.fetchAll(100, fetch = server(250)))
        assertEquals((0 until 200).toList(), Paging.fetchAll(100, fetch = server(200)))
        assertEquals(emptyList<Int>(), Paging.fetchAll(100, fetch = server(0)))
    }

    @Test
    fun skipsOnlyTheTitlesTheServerCantSend() = runBlocking {
        val result = Paging.fetchAll(100, fetch = server(250, bad = setOf(7, 180)))
        assertEquals((0 until 250).filter { it != 7 && it != 180 }, result)
    }

    @Test
    fun aBadLastTitleStillEndsTheList() = runBlocking {
        assertEquals((0 until 99).toList(), Paging.fetchAll(100, fetch = server(100, bad = setOf(99))))
    }

    @Test
    fun givesUpWhenEverythingFails() {
        assertThrows(HttpStatusException::class.java) {
            runBlocking { Paging.fetchAll(100, maxSkipsInARow = 5, fetch = server(1000, bad = (0 until 1000).toSet())) }
        }
    }

    @Test
    fun otherErrorsAreNotRetried() {
        var calls = 0
        assertThrows(HttpStatusException::class.java) {
            runBlocking { Paging.fetchAll<Int>(100) { _, _ -> calls++; throw HttpStatusException(401) } }
        }
        assertEquals(1, calls)
    }
}
