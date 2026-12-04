package io.github.pedrograu.foyer.home

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import io.github.pedrograu.foyer.MainActivity

class HomeButtonService : AccessibilityService() {
    private var homes = emptyMap<String, Set<String>>()
    private val button = HomeButton { homes }

    override fun onServiceConnected() {
        homes = stockHomes()
        serviceInfo = serviceInfo.apply {
            // Never null, which would mean window events from every app.
            packageNames = homes.keys.ifEmpty { setOf(packageName) }.toTypedArray()
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        // Decided on release: some remotes don't send key repeats while Home is held.
        if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
            if (button.isLongPress(event.downTime, event.eventTime)) performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            else openFoyer()
        }
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (button.shouldCover(pkg, event.className?.toString(), SystemClock.uptimeMillis())) openFoyer()
    }

    private fun openFoyer() {
        button.opened(SystemClock.uptimeMillis())
        startActivity(
            Intent(this, MainActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun stockHomes(): Map<String, Set<String>> =
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { it.activityInfo }
            .filter { it.packageName != packageName && it.packageName != "android" }
            // An alias is listed under its own name, but its window carries the target's.
            .groupBy { it.packageName }
            .mapValues { (_, activities) -> activities.flatMap { listOfNotNull(it.name, it.targetActivity) }.toSet() }

    override fun onInterrupt() {}
}
