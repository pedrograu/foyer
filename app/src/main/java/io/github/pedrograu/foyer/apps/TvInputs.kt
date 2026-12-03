package io.github.pedrograu.foyer.apps

import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager

data class TvInput(val id: String, val label: String)

object TvInputs {

    fun list(context: Context): List<TvInput> {
        val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager ?: return emptyList()
        return runCatching { manager.tvInputList }.getOrDefault(emptyList())
            .filter { it.isPassthroughInput && !it.isHidden(context) }
            .map { TvInput(it.id, label(context, it)) }
    }

    private fun label(context: Context, info: TvInputInfo): String =
        (info.loadCustomLabel(context) ?: info.loadLabel(context)).toString()

    fun switchIntent(input: TvInput): Intent =
        Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(input.id))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
