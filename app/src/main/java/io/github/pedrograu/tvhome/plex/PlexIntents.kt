package io.github.pedrograu.tvhome.plex

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

object PlexIntents {

    const val PLEX_PACKAGE = "com.plexapp.android"

    /**
     * Tries to open [item] directly in the Plex app; if Plex doesn't accept the link,
     * opens the Plex app's home screen instead.
     *
     * NOTE: the deep-link format below is not documented by Plex and is still to be
     * verified on a device. If it doesn't land on the title, only this function changes.
     */
    fun open(context: Context, machineId: String, item: PlexItem): Boolean {
        val deepLink = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("plex://server://$machineId/com.plexapp.plugins.library/library/metadata/${item.ratingKey}"),
        ).setPackage(PLEX_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (tryStart(context, deepLink)) return true
        return openPlexApp(context)
    }

    fun openPlexApp(context: Context): Boolean {
        val intent = context.packageManager.getLeanbackLaunchIntentForPackage(PLEX_PACKAGE)
            ?: context.packageManager.getLaunchIntentForPackage(PLEX_PACKAGE)
            ?: return false
        return tryStart(context, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
