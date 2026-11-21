package io.github.pedrograu.tvhome.ui

import io.github.pedrograu.tvhome.plex.PlexItem
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/**
 * What a library's grid shows: every title, or only the unwatched ones, or one decade, or both.
 * A show counts as watched once every episode is.
 */
data class LibraryFilter(val unwatched: Boolean = false, val decade: Int? = null) {
    val active: Boolean get() = unwatched || decade != null

    fun matches(item: PlexItem): Boolean =
        (!unwatched || !item.watched) && (decade == null || item.year?.let { it / 10 * 10 } == decade)
}

/** A–Z helpers for the Movies and TV Shows tabs (pure, unit-tested). */
object LibraryIndex {

    /** The decades the library has titles from, newest first (2020, 2010, …). */
    fun decades(items: List<PlexItem>): List<Int> =
        items.mapNotNullTo(HashSet()) { it.year?.let { y -> y / 10 * 10 } }.sortedDescending()

    /** "#" first (titles starting with a digit or symbol), then A–Z. */
    val LETTERS: List<String> = listOf("#") + ('A'..'Z').map { it.toString() }

    /** The key a title sorts by: Plex's sort title ("Office, The") or else the title. */
    fun sortKey(item: PlexItem): String = (item.sortTitle ?: item.title).trim()

    /** A–Z in the given language's order, ignoring case and accents ("Ágora" next to "Agora"). */
    fun sorted(items: List<PlexItem>, locale: Locale = Locale.getDefault()): List<PlexItem> {
        val collator = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }
        return items.sortedWith { a, b ->
            val la = LETTERS.indexOf(letter(a))
            val lb = LETTERS.indexOf(letter(b))
            if (la != lb) la - lb else collator.compare(sortKey(a), sortKey(b))
        }
    }

    /** The index letter of a title: its first letter without accents, or "#". */
    fun letter(item: PlexItem): String {
        val first = sortKey(item).firstOrNull() ?: return "#"
        val plain = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).first().uppercaseChar()
        return if (plain in 'A'..'Z') plain.toString() else "#"
    }

    /**
     * Where to jump for [letter] in an A–Z list: its first title, or the first title after it
     * when no title starts with that letter (the last title if none come after).
     */
    fun indexOf(letter: String, sortedItems: List<PlexItem>): Int {
        if (sortedItems.isEmpty()) return -1
        val target = LETTERS.indexOf(letter).coerceAtLeast(0)
        val i = sortedItems.indexOfFirst { LETTERS.indexOf(letter(it)) >= target }
        return if (i >= 0) i else sortedItems.lastIndex
    }

    /** The letters that have at least one title, for dimming the empty ones. */
    fun lettersPresent(items: List<PlexItem>): Set<String> = items.mapTo(HashSet()) { letter(it) }

    /**
     * The newest releases first, by release or air date ("YYYY-MM-DD", which sorts as text),
     * leaving out titles dated after [today] and titles without a date. Episodes of one show
     * count once (its newest), so a whole season out on one day doesn't fill the row.
     */
    fun released(items: List<PlexItem>, today: String, count: Int = 20): List<PlexItem> =
        items.filter { it.releasedAt != null && it.releasedAt <= today }
            .sortedByDescending { it.releasedAt }
            .distinctBy { it.showKey ?: it.ratingKey }
            .take(count)

    /** The newest titles first. */
    fun newest(items: List<PlexItem>, count: Int = 20): List<PlexItem> =
        items.filter { it.addedAt != null }.sortedByDescending { it.addedAt }.take(count)
}
