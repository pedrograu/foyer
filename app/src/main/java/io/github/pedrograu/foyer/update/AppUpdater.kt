package io.github.pedrograu.foyer.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import io.github.pedrograu.foyer.BuildConfig
import io.github.pedrograu.foyer.net.Http
import io.github.pedrograu.foyer.net.HttpStatusException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class AppUpdater(private val context: Context) {

    private val client: OkHttpClient by lazy { Http.client.newBuilder().readTimeout(60, TimeUnit.SECONDS).build() }
    private val dir get() = File(context.cacheDir, "update")

    suspend fun isReleaseSigned(): Boolean = withContext(Dispatchers.IO) {
        signer(installedInfo()) == BuildConfig.RELEASE_CERT_SHA256
    }

    suspend fun latest(): Release? {
        val request = Request.Builder().url(Releases.LATEST_URL).header("Accept", "application/vnd.github+json").build()
        return Releases.parseLatest(Http.fetch(client, request))
    }

    suspend fun download(release: Release): File? = withContext(Dispatchers.IO) {
        dir.deleteRecursively()
        dir.mkdirs()
        val apk = File(dir, "foyer.apk")
        client.newCall(Request.Builder().url(release.apkUrl).build()).execute().use { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code)
            val body = response.body ?: throw IOException("Empty response")
            apk.outputStream().use { body.byteStream().copyTo(it) }
        }
        apk.takeIf { isGenuine(it, release) } ?: run { dir.deleteRecursively(); null }
    }

    private fun isGenuine(apk: File, release: Release): Boolean {
        val info = archiveInfo(apk) ?: return false
        return info.packageName == context.packageName &&
            info.versionName == release.version &&
            PackageInfoCompat.getLongVersionCode(info) > PackageInfoCompat.getLongVersionCode(installedInfo()) &&
            signer(info) == BuildConfig.RELEASE_CERT_SHA256
    }

    suspend fun install(apk: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            // Honoured only once Foyer installed itself; the first update still asks.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("foyer.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // Mutable: Android adds the outcome to the intent.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val callback = PendingIntent.getBroadcast(context, id, Intent(context, UpdateReceiver::class.java), flags)
            session.commit(callback.intentSender)
        }
    }

    fun clearDownload() {
        dir.deleteRecursively()
    }

    private fun installedInfo(): PackageInfo = context.packageManager.getPackageInfo(context.packageName, SIGNATURE_FLAGS)

    @Suppress("DEPRECATION")
    private fun archiveInfo(apk: File): PackageInfo? =
        context.packageManager.getPackageArchiveInfo(apk.path, SIGNATURE_FLAGS)
            ?.takeIf { Build.VERSION.SDK_INT < 28 || it.signingInfo != null }
            ?: context.packageManager.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNATURES)

    @Suppress("DEPRECATION")
    private fun signer(info: PackageInfo): String? {
        val signatures = info.signingInfo?.takeIf { Build.VERSION.SDK_INT >= 28 }
            ?.apkContentsSigners
            ?: info.signatures
        return signatures?.singleOrNull()?.let { Releases.sha256Hex(it.toByteArray()) }
    }

    companion object {
        val installFailure = MutableStateFlow<String?>(null)

        @Suppress("DEPRECATION")
        private val SIGNATURE_FLAGS =
            if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    }
}

class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                try {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: RuntimeException) {
                    AppUpdater.installFailure.value = "Android didn't show the update. Try again from the menu."
                }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_FAILURE_ABORTED -> AppUpdater.installFailure.value = "Update cancelled."
            else -> AppUpdater.installFailure.value = "The update didn't install. Try again, or use foyer.sh install --latest."
        }
    }
}
