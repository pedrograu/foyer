package io.github.pedrograu.tvhome.apps

/**
 * Which apps the top bar shows, as an ordered list of package names (pure, unit-tested).
 * The top bar has [MAX] places; free ones show a + to add an app. Until the user changes it,
 * it shows the first [DEFAULT_COUNT] installed apps.
 */
object TopBarApps {

    const val DEFAULT_COUNT = 6
    const val MAX = 6

    /** The packages to show: the saved choice minus uninstalled apps, or the default. */
    fun resolve(saved: List<String>?, installed: List<String>): List<String> =
        saved?.filter { it in installed } ?: installed.take(DEFAULT_COUNT)

    fun isFull(current: List<String>) = current.size >= MAX

    fun add(current: List<String>, pkg: String): List<String> =
        if (pkg in current || isFull(current)) current else current + pkg

    fun remove(current: List<String>, pkg: String): List<String> = current - pkg

    /** Moves [pkg] by [delta] places (−1 left, +1 right), staying within the list. */
    fun move(current: List<String>, pkg: String, delta: Int): List<String> {
        val from = current.indexOf(pkg)
        if (from < 0) return current
        val to = (from + delta).coerceIn(0, current.size - 1)
        if (to == from) return current
        return current.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** Stored as one string; an empty string means "the user removed them all". */
    fun encode(packages: List<String>): String = packages.joinToString(",")

    fun decode(stored: String?): List<String>? = stored?.split(",")?.filter { it.isNotBlank() }
}
