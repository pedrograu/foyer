package io.github.pedrograu.tvhome.apps

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import io.github.pedrograu.tvhome.plex.PlexIntents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
    /** 16:9 TV banner when the app has one, for the Apps row. */
    val banner: ImageBitmap?,
    /** Square icon, for the top bar (and the Apps row when there is no banner). */
    val icon: ImageBitmap?,
) {
    fun launchIntent(): Intent =
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            .setClassName(packageName, activityName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
}

object AppRepository {

    /** Installed TV apps (the ones with a TV launcher entry), Plex first, then A–Z. */
    suspend fun load(context: Context): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        pm.queryIntentActivities(query, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { info ->
                val activity = info.activityInfo
                val banner = activity.loadBanner(pm) ?: activity.applicationInfo.loadBanner(pm)
                AppEntry(
                    packageName = activity.packageName,
                    activityName = activity.name,
                    label = info.loadLabel(pm).toString(),
                    banner = banner?.toImage(320, 180),
                    icon = info.loadIcon(pm)?.toImage(96, 96),
                )
            }
            .sortedWith(compareBy<AppEntry> { it.packageName != PlexIntents.PLEX_PACKAGE }.thenBy { it.label.lowercase() })
    }

    private fun Drawable.toImage(width: Int, height: Int): ImageBitmap? =
        runCatching { toBitmap(width, height).asImageBitmap() }.getOrNull()
}
