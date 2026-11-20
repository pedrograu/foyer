package io.github.pedrograu.tvhome.ui

import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import io.github.pedrograu.tvhome.HomeState
import io.github.pedrograu.tvhome.PlexState
import io.github.pedrograu.tvhome.Poster
import io.github.pedrograu.tvhome.apps.AppEntry
import kotlinx.coroutines.delay
import java.util.Date

class HomeActions(
    val openApp: (AppEntry) -> Unit,
    val openPoster: (Poster) -> Unit,
    val signIn: () -> Unit,
    val signOut: () -> Unit,
    val refresh: () -> Unit,
    val openSettings: () -> Unit,
)

@Composable
fun HomeScreen(state: HomeState, actions: HomeActions) {
    val firstItem = remember { FocusRequester() }
    val plex = state.plex
    val focusTarget = when {
        plex is PlexState.Ready && plex.continueWatching.isNotEmpty() -> "cw"
        plex is PlexState.Ready && plex.recentlyAdded.isNotEmpty() -> "ra"
        state.apps.isNotEmpty() -> "apps"
        else -> null
    }

    // Put focus on the first poster (or app) whenever the first row changes.
    LaunchedEffect(focusTarget) {
        if (focusTarget != null) {
            withFrameNanos { }
            runCatching { firstItem.requestFocus() }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.background)
            .padding(start = 48.dp, end = 48.dp, top = 24.dp),
    ) {
        Header(plex, actions)
        Spacer(Modifier.height(12.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(20.dp),
            contentPadding = PaddingValues(bottom = 48.dp),
        ) {
            when (plex) {
                is PlexState.Ready -> {
                    if (plex.continueWatching.isNotEmpty()) item("cw") {
                        PosterRow("Continue Watching", plex.continueWatching, actions.openPoster,
                            if (focusTarget == "cw") firstItem else null)
                    }
                    if (plex.recentlyAdded.isNotEmpty()) item("ra") {
                        PosterRow("Recently Added", plex.recentlyAdded, actions.openPoster,
                            if (focusTarget == "ra") firstItem else null)
                    }
                }
                PlexState.SignedOut -> item("plex-msg") {
                    Notice("Connect your Plex server to see what's on.", "Sign in to Plex", actions.signIn)
                }
                PlexState.Loading -> item("plex-msg") { Notice("Loading Plex…") }
                is PlexState.Error -> item("plex-msg") { Notice(plex.message, "Try again", actions.refresh) }
            }
            item("apps") {
                AppRow(state.apps, actions.openApp, if (focusTarget == "apps") firstItem else null)
            }
        }
    }
}

@Composable
private fun Header(plex: PlexState, actions: HomeActions) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Clock()
        Spacer(Modifier.weight(1f))
        if (plex is PlexState.Ready) {
            Text(plex.serverName, color = Palette.muted, fontSize = 14.sp)
            Spacer(Modifier.width(16.dp))
            OutlinedButton(onClick = actions.refresh) { Text("Refresh") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = actions.signOut) { Text("Sign out of Plex") }
            Spacer(Modifier.width(8.dp))
        }
        OutlinedButton(onClick = actions.openSettings) { Text("Settings") }
    }
}

@Composable
private fun Clock() {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(15_000)
        }
    }
    Column {
        Text(DateFormat.getTimeFormat(context).format(now), fontSize = 34.sp, fontWeight = FontWeight.Light, color = Color.White)
        Text(DateFormat.format("EEEE, d MMMM", now).toString(), fontSize = 14.sp, color = Palette.muted)
    }
}

@Composable
private fun RowTitle(text: String) {
    Text(text, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = Color.White,
        modifier = Modifier.padding(bottom = 10.dp))
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PosterRow(title: String, posters: List<Poster>, onClick: (Poster) -> Unit, firstFocus: FocusRequester?) {
    Column {
        RowTitle(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(end = 48.dp)) {
            itemsIndexed(posters, key = { _, p -> p.item.ratingKey }) { index, poster ->
                Column(Modifier.width(140.dp)) {
                    Card(
                        onClick = { onClick(poster) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .let { if (index == 0 && firstFocus != null) it.focusRequester(firstFocus) else it },
                    ) {
                        Box(Modifier.fillMaxSize().background(Palette.surface)) {
                            AsyncImage(
                                model = poster.imageUrl,
                                contentDescription = poster.item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            poster.item.progress?.let { progress ->
                                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x99000000))) {
                                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Palette.accent))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(poster.item.title, fontSize = 13.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    poster.item.subtitle?.let {
                        Text(it, fontSize = 11.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun AppRow(apps: List<AppEntry>, onClick: (AppEntry) -> Unit, firstFocus: FocusRequester?) {
    Column {
        RowTitle("Apps")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(end = 48.dp)) {
            itemsIndexed(apps, key = { _, a -> a.packageName }) { index, app ->
                Card(
                    onClick = { onClick(app) },
                    modifier = Modifier
                        .width(176.dp)
                        .aspectRatio(16f / 9f)
                        .let { if (index == 0 && firstFocus != null) it.focusRequester(firstFocus) else it },
                ) {
                    Box(Modifier.fillMaxSize().background(Palette.surface), contentAlignment = Alignment.Center) {
                        if (app.banner != null) {
                            Image(app.banner, app.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                app.icon?.let { Image(it, null, modifier = Modifier.size(40.dp)) }
                                Spacer(Modifier.height(6.dp))
                                Text(app.label, fontSize = 12.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Notice(message: String, buttonLabel: String? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().background(Palette.surface, MaterialTheme.shapes.medium).padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
        if (buttonLabel != null && onClick != null) {
            Button(onClick = onClick) { Text(buttonLabel) }
        }
    }
}

object Palette {
    val background = Color(0xFF0E1116)
    val surface = Color(0xFF1A1F27)
    val muted = Color(0xFF9AA4B2)
    val accent = Color(0xFFE5A00D)
}
