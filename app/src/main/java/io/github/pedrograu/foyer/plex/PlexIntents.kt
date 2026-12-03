package io.github.pedrograu.foyer.plex

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

object PlexIntents {

    const val PLEX_PACKAGE = "com.plexapp.android"

    /**
     * Plex doesn't document its links: this form comes from the Plex app (2026.22). Plex accepts
     * any `plex://` link, so a wrong form just opens Plex, with no error to fall back on.
     * `offset` resumes, like Plex's own Continue Watching links.
     */
    fun open(context: Context, machineId: String, item: PlexItem, fromStart: Boolean = false): Boolean {
        val offset = if (fromStart) null else resumeSeconds(item)
        val deepLink = Intent(Intent.ACTION_VIEW, watchLink(machineId, item.ratingKey, offset))
            .setPackage(PLEX_PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (tryStart(context, deepLink)) return true
        return openPlexApp(context)
    }

    fun watchLink(machineId: String, ratingKey: String, offsetSeconds: Long?): Uri =
        Uri.parse("plex://watch/video").buildUpon()
            .appendQueryParameter("uri", "server://$machineId/com.plexapp.plugins.library/library/metadata/$ratingKey")
            .apply { if (offsetSeconds != null) appendQueryParameter("offset", offsetSeconds.toString()) }
            .build()

    fun resumeSeconds(item: PlexItem): Long? {
        val duration = item.durationMs ?: return null
        val progress = item.progress ?: return null
        return (duration * progress / 1000).toLong().takeIf { it > 0 }
    }

    fun openPlexApp(context: Context): Boolean {
        val intent = context.packageManager.getLeanbackLaunchIntentForPackage(PLEX_PACKAGE)
            ?: context.packageManager.getLaunchIntentForPackage(PLEX_PACKAGE)
            ?: return false
        return tryStart(context, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** A fresh Plex home screen (same process): links sent a moment later play again. */
    fun restartPlex(context: Context): Boolean {
        val intent = context.packageManager.getLeanbackLaunchIntentForPackage(PLEX_PACKAGE)
            ?: context.packageManager.getLaunchIntentForPackage(PLEX_PACKAGE)
            ?: return false
        return tryStart(context, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }

    private fun tryStart(context: Context, intent: Intent): Boolean =
        try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
}
