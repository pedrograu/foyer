package io.github.pedrograu.tvhome.ui

import io.github.pedrograu.tvhome.plex.PlexItem
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** A–Z helpers for the Movies and TV Shows tabs (pure, unit-tested). */
object LibraryIndex {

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

    /** The newest titles first. */
    fun newest(items: List<PlexItem>, count: Int = 20): List<PlexItem> =
        items.filter { it.addedAt != null }.sortedByDescending { it.addedAt }.take(count)
}
