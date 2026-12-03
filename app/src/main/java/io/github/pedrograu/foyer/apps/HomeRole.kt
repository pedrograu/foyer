package io.github.pedrograu.foyer.apps

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build

/** The same role `tools/foyer.sh home` grants over adb; Google TV may refuse an app's own request. */
object HomeRole {

    private fun roleManager(context: Context): RoleManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) context.getSystemService(RoleManager::class.java) else null

    fun isHeld(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching { roleManager(context)?.isRoleHeld(RoleManager.ROLE_HOME) == true }.getOrDefault(false)
    }

    fun canAsk(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val rm = roleManager(context) ?: return false
        return runCatching { rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME) }
            .getOrDefault(false)
    }

    fun requestIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching { roleManager(context)?.createRequestRoleIntent(RoleManager.ROLE_HOME) }.getOrNull()
    }
}
