package io.github.pedrograu.foyer.setup

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

data class SetupStatus(val homeRole: Boolean, val opensFoyer: Boolean, val overlay: Boolean, val installs: Boolean) {
    val complete: Boolean get() = (homeRole || opensFoyer) && overlay && installs
}

object SetupPlan {
    // Setting REQUEST_INSTALL_PACKAGES makes Android kill Foyer, even to the same value: only
    // when missing, and last.
    fun commands(pkg: String, sdk: Int, status: SetupStatus): List<String> = listOfNotNull(
        "appops set $pkg SYSTEM_ALERT_WINDOW allow".takeIf { !status.overlay },
        "cmd role add-role-holder --user 0 android.app.role.HOME $pkg".takeIf { sdk >= 29 && !status.homeRole },
        "appops set $pkg REQUEST_INSTALL_PACKAGES allow".takeIf { !status.installs },
    )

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
    )

    fun commands(): List<String> = SetupPlan.commands(context.packageName, Build.VERSION.SDK_INT, status())

    suspend fun runAndFindRefused(commands: List<String>, onAllowPrompt: () -> Unit): String? = withContext(Dispatchers.IO) {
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
            commands.firstOrNull { SetupPlan.failed(adb.shell(it)) }
        }
    }

    private companion object {
        const val PORT = 5555
        const val CONNECT_TIMEOUT_MS = 2_000
        const val READ_TIMEOUT_MS = 10_000
        const val ALLOW_TIMEOUT_MS = 120_000
    }
}
