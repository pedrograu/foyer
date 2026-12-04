package io.github.pedrograu.foyer.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import io.github.pedrograu.foyer.HomeSetup

@Composable
fun HomeSetupPanel(
    setup: HomeSetup,
    onStart: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    onDismiss: () -> Unit,
) {
    val (title, body, buttons) = when (setup) {
        HomeSetup.Intro -> Triple(
            "Make Foyer the Home screen",
            "Foyer can do this through the TV's own debugging, no computer needed.\n\n" +
                "1. Settings → System → About: press \"Android TV OS build\" 7 times.\n" +
                "2. Settings → System → Developer options: turn on USB debugging, and Network debugging if you see it.\n" +
                "3. Come back and choose Start. When the TV asks \"Allow USB debugging?\", choose Allow and leave \"Always allow\" unticked.",
            listOf("Start" to onStart, "Open TV settings" to onOpenDeveloperOptions, "Cancel" to onDismiss),
        )
        HomeSetup.Connecting -> Triple("Make Foyer the Home screen", "Connecting to the TV's debugging…", listOf("Cancel" to onDismiss))
        HomeSetup.WaitingForAllow -> Triple(
            "Allow Foyer on the TV",
            "The TV is asking \"Allow USB debugging?\". Choose Allow, and leave \"Always allow\" unticked.",
            listOf("Cancel" to onDismiss),
        )
        is HomeSetup.Done -> Triple("Done", doneMessage(setup), listOf("Close" to onDismiss))
        is HomeSetup.Failed -> Triple("Not done yet", setup.message, listOf("Try again" to onStart, "Close" to onDismiss))
    }
    Popup(alignment = Alignment.Center, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        val first = remember { FocusRequester() }
        LaunchedEffect(setup::class) {
            withFrameNanos { }
            runCatching { first.requestFocus() }
        }
        Column(
            Modifier.width(520.dp).background(Palette.surface, RoundedCornerShape(16.dp)).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = Color.White)
            Text(body, fontSize = 15.sp, lineHeight = 22.sp, color = Palette.soft)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                buttons.forEachIndexed { index, (label, action) ->
                    Surface(
                        onClick = action,
                        modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                        shape = ClickableSurfaceDefaults.shape(PILL_SHAPE),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = Color.White.copy(alpha = 0.12f),
                            contentColor = Color.White,
                            focusedContainerColor = Color.White,
                            focusedContentColor = Palette.background,
                        ),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                    ) {
                        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
                    }
                }
            }
        }
    }
}

private fun doneMessage(done: HomeSetup.Done): String {
    val status = done.status
    val home = when {
        status.opensFoyer -> "Foyer is now the Home screen. Press Home on the remote to check."
        status.homeButton -> "Home on the remote now opens Foyer. On Google TV, hold Home for its side panel.\n\n" +
            "To undo, turn off Foyer Home button in Settings → Accessibility, or uninstall Foyer."
        Build.VERSION.SDK_INT < 29 -> "Press Home on the remote and choose Foyer."
        else -> "This TV still opens its own Home screen first, and didn't let Foyer turn on its Home button."
    }
    val missing = listOfNotNull(
        "reopening Plex".takeIf { !status.overlay },
        "installing updates".takeIf { !status.installs },
    )
    val permissions = if (missing.isEmpty()) "" else "\n\nThe TV didn't allow ${missing.joinToString(" and ")}."
    return "$home$permissions\n\nYou can turn USB debugging off again in Developer options."
}
