package io.github.pedrograu.foyer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshTest {

    private val minute = 60 * 1000L

    @Test
    fun neverDoneIsDueEvenJustAfterTheTvStarts() {
        // 25 minutes after a restart, with a 30-minute interval: "never" must still be due.
        assertTrue(Refresh.isDue(last = null, now = 25 * minute, interval = 30 * minute))
    }

    @Test
    fun dueOnlyOnceTheIntervalHasPassed() {
        assertFalse(Refresh.isDue(last = 10 * minute, now = 30 * minute, interval = 30 * minute))
        assertTrue(Refresh.isDue(last = 10 * minute, now = 41 * minute, interval = 30 * minute))
    }
}
