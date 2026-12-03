package io.github.pedrograu.foyer.apps

object TopBarApps {

    const val DEFAULT_COUNT = 6
    const val MAX = 6

    fun resolve(saved: List<String>?, installed: List<String>): List<String> =
        saved?.filter { it in installed } ?: installed.take(DEFAULT_COUNT)

    fun isFull(current: List<String>) = current.size >= MAX

    fun add(current: List<String>, pkg: String): List<String> =
        if (pkg in current || isFull(current)) current else current + pkg

    fun remove(current: List<String>, pkg: String): List<String> = current - pkg

    fun move(current: List<String>, pkg: String, delta: Int): List<String> {
        val from = current.indexOf(pkg)
        if (from < 0) return current
        val to = (from + delta).coerceIn(0, current.size - 1)
        if (to == from) return current
        return current.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** An empty string means "the user removed them all". */
    fun encode(packages: List<String>): String = packages.joinToString(",")

    fun decode(stored: String?): List<String>? = stored?.split(",")?.filter { it.isNotBlank() }
}
