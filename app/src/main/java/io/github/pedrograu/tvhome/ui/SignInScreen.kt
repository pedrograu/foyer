package io.github.pedrograu.tvhome.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import io.github.pedrograu.tvhome.SignInState

/**
 * plex.tv/link sign-in: the box shows a short code, the user approves it on their phone.
 * No password or token is ever typed on, or shown by, the TV.
 */
@Composable
fun SignInScreen(state: SignInState, onRetry: () -> Unit, onCancel: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(state.failed) { runCatching { focus.requestFocus() } }

    Column(
        Modifier.fillMaxSize().background(Palette.background),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Sign in to Plex", fontSize = 30.sp, color = Color.White)
        Spacer(Modifier.height(24.dp))
        Text("On your phone or computer, go to", fontSize = 16.sp, color = Palette.muted)
        Text("plex.tv/link", fontSize = 26.sp, color = Palette.accent, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(16.dp))
        Text("and enter this code:", fontSize = 16.sp, color = Palette.muted)
        Spacer(Modifier.height(8.dp))
        Text(
            state.code ?: "····",
            fontSize = 56.sp,
            letterSpacing = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = Color.White,
        )
        Spacer(Modifier.height(24.dp))
        Text(state.status, fontSize = 15.sp, color = if (state.failed) Color(0xFFFF8A80) else Palette.muted)
        Spacer(Modifier.height(24.dp))
        Row {
            if (state.failed) {
                Button(onClick = onRetry, modifier = Modifier.focusRequester(focus)) { Text("Get a new code") }
                Spacer(Modifier.width(12.dp))
                OutlinedButton(onClick = onCancel) { Text("Cancel") }
            } else {
                OutlinedButton(onClick = onCancel, modifier = Modifier.focusRequester(focus)) { Text("Cancel") }
            }
        }
    }
}
