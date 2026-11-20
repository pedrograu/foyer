package io.github.pedrograu.tvhome.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TopBarAppsTest {

    private val installed = listOf("plex", "netflix", "youtube", "vlc", "spotify", "kodi", "prime", "disney")

    @Test
    fun defaultIsTheFirstSix() {
        assertEquals(installed.take(6), TopBarApps.resolve(null, installed))
    }

    @Test
    fun savedChoiceKeepsItsOrderAndDropsUninstalledApps() {
        assertEquals(listOf("vlc", "plex"), TopBarApps.resolve(listOf("vlc", "gone", "plex"), installed))
        assertEquals(emptyList<String>(), TopBarApps.resolve(emptyList(), installed))
    }

    @Test
    fun addAndRemove() {
        assertEquals(listOf("plex", "vlc"), TopBarApps.add(listOf("plex"), "vlc"))
        assertEquals(listOf("plex"), TopBarApps.add(listOf("plex"), "plex"))
        assertEquals(listOf("vlc"), TopBarApps.remove(listOf("plex", "vlc"), "plex"))
    }

    @Test
    fun addStopsWhenFull() {
        val full = (1..TopBarApps.MAX).map { "app$it" }
        assertEquals(full, TopBarApps.add(full, "one-more"))
    }

    @Test
    fun moveLeftAndRightWithinBounds() {
        val list = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), TopBarApps.move(list, "b", -1))
        assertEquals(listOf("a", "c", "b"), TopBarApps.move(list, "b", +1))
        assertEquals(list, TopBarApps.move(list, "a", -1))
        assertEquals(list, TopBarApps.move(list, "c", +1))
        assertEquals(list, TopBarApps.move(list, "missing", +1))
    }

    @Test
    fun encodeAndDecode() {
        assertEquals(listOf("a", "b"), TopBarApps.decode(TopBarApps.encode(listOf("a", "b"))))
        assertEquals(emptyList<String>(), TopBarApps.decode(""))
        assertNull(TopBarApps.decode(null))
    }
}
