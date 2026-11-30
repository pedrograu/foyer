package io.github.pedrograu.foyer.plex

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

object PlexIntents {

    const val PLEX_PACKAGE = "com.plexapp.android"

    /**
     * Tries to play [item] directly in the Plex app; if Plex isn't there to take the link,
     * opens the Plex app's home screen instead.
     *
     * NOTE: Plex doesn't document its links. This form comes from the Plex app itself
     * (version 2026.22): it handles `plex://watch/video?uri=…` and reads the `uri` as
     * `server://<machineId>/com.plexapp.plugins.library/<path>`. Plex accepts any `plex://`
     * link, so a wrong form just opens Plex: there is no error to fall back on.
     *
     * Resuming: Plex's own Continue Watching links add `offset=<seconds>`, so this does too
     * for titles in progress.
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

    /** Where to resume, in whole seconds, or null to start from the beginning. */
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

    /**
     * Brings Plex back to a fresh home screen (same process, new screen). Plex started by a
     * link drops that link while it is still connecting to the server, and then ignores later
     * links too; after this, a link sent a moment later plays.
     */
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
