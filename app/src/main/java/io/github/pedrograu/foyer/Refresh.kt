package io.github.pedrograu.foyer

object Refresh {
    /**
     * Whether something last done at [last] is due again after [interval]. Times are
     * `SystemClock.elapsedRealtime()`, which counts from when the TV started, so "never"
     * must be null: as 0 it would look recent for the first [interval] after a restart.
     */
    fun isDue(last: Long?, now: Long, interval: Long): Boolean = last == null || now - last > interval
}
