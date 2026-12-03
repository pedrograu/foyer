package io.github.pedrograu.foyer.data

/**
 * Show pages are only refreshed when opened, so one is forgotten after [MAX_AGE_MS] unopened, or
 * once the show is missing from TV libraries fetched after the page was saved (so a show added
 * since then isn't mistaken for a removed one). The open show page is never forgotten.
 */
object ShowPageCleanup {

    const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000

    data class Entry(val row: String, val ratingKey: String, val updatedAt: Long)

    data class Libraries(val showKeys: Set<String>, val fetchedAt: Long)

    private val SHOW = Rows.show("")
    private val ON_DECK = Rows.onDeck("")
    private val SEASONS = Rows.seasons("")
    private val EPISODES = Rows.episodes("")

    /** Null until every TV library is fetched: until then a missing show proves nothing. */
    fun libraries(tvLibraryRows: List<String>, saved: List<Entry>): Libraries? {
        if (tvLibraryRows.isEmpty()) return null
        val byRow = saved.groupBy { it.row }
        if (tvLibraryRows.any { byRow[it].isNullOrEmpty() }) return null
        return Libraries(
            showKeys = saved.map { it.ratingKey }.toSet(),
            fetchedAt = tvLibraryRows.minOf { row -> byRow.getValue(row).maxOf { it.updatedAt } },
        )
    }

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

    private fun showKeyOf(row: String): String? =
        listOf(SHOW, ON_DECK, SEASONS).firstOrNull { row.startsWith(it) }?.let { row.removePrefix(it) }
}
