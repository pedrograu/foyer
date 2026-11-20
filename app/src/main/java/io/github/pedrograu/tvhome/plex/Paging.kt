package io.github.pedrograu.tvhome.plex

import io.github.pedrograu.tvhome.net.HttpStatusException

/**
 * Fetches a whole list page by page (pure logic, unit-tested with a fake fetch).
 *
 * Some Plex servers answer 500 for a page that contains a title they can't serialize. Then
 * the page is retried in smaller pieces, down to single titles, and a single title that still
 * fails is skipped, so one bad title doesn't hide a whole library. After [maxSkipsInARow]
 * skipped titles in a row the server is clearly failing for everything, and the error is
 * thrown.
 */
object Paging {

    suspend fun <T> fetchAll(
        pageSize: Int,
        maxSkipsInARow: Int = 10,
        fetch: suspend (start: Int, size: Int) -> List<T>,
    ): List<T> {
        val all = mutableListOf<T>()
        var start = 0
        var size = pageSize
        var skipsInARow = 0
        while (true) {
            val page = try {
                fetch(start, size)
            } catch (e: HttpStatusException) {
                if (e.code != 500) throw e
                if (size > 1) {
                    size = maxOf(1, size / 4)
                } else {
                    if (++skipsInARow > maxSkipsInARow) throw e
                    start += 1
                }
                continue
            }
            skipsInARow = 0
            all += page
            start += page.size
            if (page.size < size) return all
            size = minOf(pageSize, size * 4)
        }
    }
}
