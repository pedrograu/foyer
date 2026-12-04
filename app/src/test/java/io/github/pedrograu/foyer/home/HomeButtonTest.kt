package io.github.pedrograu.foyer.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeButtonTest {

    private val googleTv = "com.google.android.apps.tv.launcherx"
    private val home = "com.google.android.apps.tv.launcherx.home.HomeActivity"
    private val button = HomeButton { mapOf(googleTv to setOf(home)) }

    @Test
    fun aShortPressOpensFoyerAndAHeldOneIsLeftToTheTv() {
        assertFalse(button.isLongPress(downTime = 1_000, upTime = 1_200))
        assertTrue(button.isLongPress(downTime = 1_000, upTime = 1_500))
    }

    @Test
    fun coversOnlyTheStockHomeScreen() {
        assertTrue(button.shouldCover(googleTv, home, now = 10_000))
        assertFalse(button.shouldCover(googleTv, "com.google.android.apps.tv.launcherx.dashboard.DashboardActivity", now = 10_000))
        assertFalse(button.shouldCover("com.plexapp.android", home, now = 10_000))
        assertFalse(button.shouldCover(googleTv, null, now = 10_000))
    }

    @Test
    fun onePressThatOpensSeveralHomeWindowsOpensFoyerOnce() {
        button.opened(now = 10_000)
        assertFalse(button.shouldCover(googleTv, home, now = 10_300))
        assertTrue(button.shouldCover(googleTv, home, now = 10_700))
    }

    @Test
    fun addsTheServiceToTheOnesAlreadyOn() {
        assertEquals(HomeButtonSetting.SERVICE, HomeButtonSetting.withService(null))
        assertEquals(HomeButtonSetting.SERVICE, HomeButtonSetting.withService("null"))
        assertEquals("a/.B:${HomeButtonSetting.SERVICE}", HomeButtonSetting.withService("a/.B"))
        assertEquals("a/.B:${HomeButtonSetting.SERVICE}", HomeButtonSetting.withService("a/.B:${HomeButtonSetting.SERVICE}"))
        assertTrue(HomeButtonSetting.isOn("a/.B:${HomeButtonSetting.SERVICE}"))
        assertFalse(HomeButtonSetting.isOn("a/.B"))
        assertFalse(HomeButtonSetting.isOn(null))
    }
}
