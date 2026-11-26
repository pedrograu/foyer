package io.github.pedrograu.foyer.data

/**
 * Decides which saved show pages to forget. A show page (the show, its next episode, its
 * seasons and each season's episodes) is only refreshed when it is opened, so without this it
 * would stay in the cache after the show leaves Plex, or long after it was last opened.
 *
 * A show page is forgotten when:
 * - it hasn't been opened for [MAX_AGE_MS]; or
 * - the show is in none of the saved TV libraries, and those were fetched after the page was
 *   saved (so a show added since the last library fetch is not mistaken for a removed one).
 *
 * A season's episodes go with their show, when the season is no longer one of its seasons, or
 * when they are as old as [MAX_AGE_MS]. The open show page is never forgotten.
 */
object ShowPageCleanup {

    /** A show page not opened for this long is forgotten. */
    const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000

    /** One saved title: its row name, its Plex key and when the row was saved. */
    data class Entry(val row: String, val ratingKey: String, val updatedAt: Long)

    /** Every show in the saved TV libraries, and when the oldest of those libraries was fetched. */
    data class Libraries(val showKeys: Set<String>, val fetchedAt: Long)

    private val SHOW = Rows.show("")
    private val ON_DECK = Rows.onDeck("")
    private val SEASONS = Rows.seasons("")
    private val EPISODES = Rows.episodes("")

    /**
     * What the saved TV libraries say, from their saved titles, or null when some TV library
     * hasn't been fetched yet (then a show missing from them proves nothing).
     */
    fun libraries(tvLibraryRows: List<String>, saved: List<Entry>): Libraries? {
        if (tvLibraryRows.isEmpty()) return null
        val byRow = saved.groupBy { it.row }
        if (tvLibraryRows.any { byRow[it].isNullOrEmpty() }) return null
        return Libraries(
            showKeys = saved.map { it.ratingKey }.toSet(),
            fetchedAt = tvLibraryRows.minOf { row -> byRow.getValue(row).maxOf { it.updatedAt } },
        )
    }

    /** The show-page rows in [entries] to delete. */
    fun rowsToDelete(entries: List<Entry>, libraries: Libraries?, openShow: String?, now: Long): Set<String> {
        val cutoff = now - MAX_AGE_MS
        val pages = entries.mapNotNull { e -> showKeyOf(e.row)?.let { it to e } }
            .groupBy({ it.first }, { it.second })
        val gone = pages.filter { (showKey, page) ->
            if (showKey == openShow) return@filter false
            val savedAt = page.maxOf { it.updatedAt }
            savedAt < cutoff || (libraries != null && showKey !in libraries.showKeys && savedAt < libraries.fetchedAt)
        }
        val kept = pages - gone.keys
        val keptSeasons = kept.values.flatten().filter { it.row.startsWith(SEASONS) }.map { it.ratingKey }.toSet()
        val openSeasons = kept[openShow].orEmpty().filter { it.row.startsWith(SEASONS) }.map { it.ratingKey }.toSet()
        val goneEpisodes = entries.filter { it.row.startsWith(EPISODES) }.groupBy { it.row }
            .filter { (row, episodes) ->
                val season = row.removePrefix(EPISODES)
                season !in keptSeasons || (season !in openSeasons && episodes.maxOf { it.updatedAt } < cutoff)
            }
        return gone.values.flatten().map { it.row }.toSet() + goneEpisodes.keys
    }

    /** The show of a show, next-episode or seasons row; null for any other row. */
    private fun showKeyOf(row: String): String? =
        listOf(SHOW, ON_DECK, SEASONS).firstOrNull { row.startsWith(it) }?.let { row.removePrefix(it) }
}
