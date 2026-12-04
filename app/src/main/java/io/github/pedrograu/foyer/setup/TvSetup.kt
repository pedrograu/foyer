package io.github.pedrograu.foyer.setup

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import io.github.pedrograu.foyer.home.HomeButtonSetting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

data class SetupStatus(
    val homeRole: Boolean,
    val opensFoyer: Boolean,
    val overlay: Boolean,
    val installs: Boolean,
    val homeButton: Boolean = false,
) {
    val complete: Boolean get() = (opensFoyer || homeButton) && overlay && installs
}

object SetupPlan {
    fun commands(pkg: String, sdk: Int, status: SetupStatus, enabledServices: String?): List<String> =
        beforeHomeCheck(pkg, sdk, status) + afterHomeCheck(pkg, sdk, status, enabledServices)

    fun beforeHomeCheck(pkg: String, sdk: Int, status: SetupStatus): List<String> = listOfNotNull(
        "appops set $pkg SYSTEM_ALERT_WINDOW allow".takeIf { !status.overlay },
        "cmd role add-role-holder --user 0 android.app.role.HOME $pkg".takeIf { sdk >= 29 && !status.homeRole },
    )

    // Setting REQUEST_INSTALL_PACKAGES makes Android kill Foyer, even to the same value: only
    // when missing, and last.
    fun afterHomeCheck(pkg: String, sdk: Int, status: SetupStatus, enabledServices: String?): List<String> {
        val needsButton = !status.opensFoyer && !status.homeButton
        return listOfNotNull(
            // Android 13+ removes the service of an app installed from a downloaded file right
            // after it is turned on, unless restricted settings are allowed for that app.
            "appops set $pkg ACCESS_RESTRICTED_SETTINGS allow".takeIf { needsButton && sdk >= 33 },
            "settings put secure enabled_accessibility_services '${HomeButtonSetting.withService(enabledServices)}'"
                .takeIf { needsButton },
            "settings put secure accessibility_enabled 1".takeIf { needsButton },
            "appops set $pkg REQUEST_INSTALL_PACKAGES allow".takeIf { !status.installs },
        )
    }

    fun failed(output: String): Boolean =
        listOf("Exception", "Error", "error:", "Unknown", "not found", "Failure").any { it in output }
}

class TvSetup(private val context: Context) {

    fun status(): SetupStatus = SetupStatus(
        homeRole = Build.VERSION.SDK_INT >= 29 &&
            context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true,
        opensFoyer = context.packageManager
            .resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == context.packageName,
        overlay = Settings.canDrawOverlays(context),
        installs = context.packageManager.canRequestPackageInstalls(),
        homeButton = HomeButtonSetting.isOn(enabledServices()),
    )

    private fun enabledServices(): String? =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)

    fun commands(): List<String> = SetupPlan.commands(context.packageName, Build.VERSION.SDK_INT, status(), enabledServices())

    suspend fun runAndFindRefused(onAllowPrompt: () -> Unit): String? = withContext(Dispatchers.IO) {
        val key = AdbKey.generate()
        Socket().use { socket ->
            // A blocked read ignores cancellation; closing the socket ends it.
            coroutineContext[Job]?.invokeOnCompletion { socket.close() }
            socket.connect(InetSocketAddress("127.0.0.1", PORT), CONNECT_TIMEOUT_MS)
            socket.soTimeout = READ_TIMEOUT_MS
            val adb = AdbClient(socket.getInputStream(), socket.getOutputStream(), key)
            adb.connect {
                socket.soTimeout = ALLOW_TIMEOUT_MS
                onAllowPrompt()
            }
            socket.soTimeout = READ_TIMEOUT_MS
            fun firstRefused(commands: List<String>) = commands.firstOrNull { SetupPlan.failed(adb.shell(it)) }
            firstRefused(SetupPlan.beforeHomeCheck(context.packageName, Build.VERSION.SDK_INT, status()))
                ?: firstRefused(SetupPlan.afterHomeCheck(context.packageName, Build.VERSION.SDK_INT, status(), enabledServices()))
        }
    }

    private companion object {
        const val PORT = 5555
        const val CONNECT_TIMEOUT_MS = 2_000
        const val READ_TIMEOUT_MS = 10_000
        const val ALLOW_TIMEOUT_MS = 120_000
    }
}
