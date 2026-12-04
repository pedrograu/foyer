package io.github.pedrograu.foyer.home

class HomeButton(private val stockHomes: () -> Map<String, Set<String>>) {
    private var lastOpened = -GAP_MS

    fun isLongPress(downTime: Long, upTime: Long): Boolean = upTime - downTime >= LONG_PRESS_MS

    fun shouldCover(pkg: String, cls: String?, now: Long): Boolean =
        cls != null && cls in stockHomes()[pkg].orEmpty() && now - lastOpened >= GAP_MS

    fun opened(now: Long) {
        lastOpened = now
    }

    companion object {
        const val LONG_PRESS_MS = 500L
        // One Home press can open several stock home windows in a row.
        const val GAP_MS = 600L
    }
}

object HomeButtonSetting {
    const val SERVICE = "io.github.pedrograu.foyer/io.github.pedrograu.foyer.home.HomeButtonService"

    fun isOn(enabledServices: String?): Boolean = services(enabledServices).any { it.equals(SERVICE, ignoreCase = true) }

    fun withService(enabledServices: String?): String = (services(enabledServices) + SERVICE).distinct().joinToString(":")

    private fun services(value: String?): List<String> =
        value.orEmpty().takeIf { it != "null" }.orEmpty().split(':').filter { it.isNotBlank() }
}
