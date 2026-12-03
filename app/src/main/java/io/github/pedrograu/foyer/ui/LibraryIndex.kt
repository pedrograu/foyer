package io.github.pedrograu.foyer.ui

import io.github.pedrograu.foyer.plex.PlexItem
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** A show counts as watched once every episode is. */
data class LibraryFilter(val unwatched: Boolean = false, val decade: Int? = null) {
    val active: Boolean get() = unwatched || decade != null

    fun matches(item: PlexItem): Boolean =
        (!unwatched || !item.watched) && (decade == null || item.year?.let { it / 10 * 10 } == decade)
}

object LibraryIndex {

    fun decades(items: List<PlexItem>): List<Int> =
        items.mapNotNullTo(HashSet()) { it.year?.let { y -> y / 10 * 10 } }.sortedDescending()

    val LETTERS: List<String> = listOf("#") + ('A'..'Z').map { it.toString() }

    fun sortKey(item: PlexItem): String = (item.sortTitle ?: item.title).trim()

    fun sorted(items: List<PlexItem>, locale: Locale = Locale.getDefault()): List<PlexItem> {
        val collator = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }
        return items.sortedWith { a, b ->
            val la = LETTERS.indexOf(letter(a))
            val lb = LETTERS.indexOf(letter(b))
            if (la != lb) la - lb else collator.compare(sortKey(a), sortKey(b))
        }
    }

    fun letter(item: PlexItem): String {
        val first = sortKey(item).firstOrNull() ?: return "#"
        val plain = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).first().uppercaseChar()
        return if (plain in 'A'..'Z') plain.toString() else "#"
    }

    fun indexOf(letter: String, sortedItems: List<PlexItem>): Int {
        if (sortedItems.isEmpty()) return -1
        val target = LETTERS.indexOf(letter).coerceAtLeast(0)
        val i = sortedItems.indexOfFirst { LETTERS.indexOf(letter(it)) >= target }
        return if (i >= 0) i else sortedItems.lastIndex
    }

    fun lettersPresent(items: List<PlexItem>): Set<String> = items.mapTo(HashSet()) { letter(it) }

    /** Episodes of one show count once, so a season out on one day doesn't fill the row. */
    fun released(items: List<PlexItem>, today: String, count: Int = 20): List<PlexItem> =
        items.filter { it.releasedAt != null && it.releasedAt <= today }
            .sortedByDescending { it.releasedAt }
            .distinctBy { it.showKey ?: it.ratingKey }
            .take(count)

    fun newest(items: List<PlexItem>, count: Int = 20): List<PlexItem> =
        items.filter { it.addedAt != null }.sortedByDescending { it.addedAt }.take(count)
}
