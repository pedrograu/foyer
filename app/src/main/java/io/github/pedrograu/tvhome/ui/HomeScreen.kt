package io.github.pedrograu.tvhome.ui

import android.text.format.DateFormat
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.pedrograu.tvhome.HomeState
import io.github.pedrograu.tvhome.PlexState
import io.github.pedrograu.tvhome.Poster
import io.github.pedrograu.tvhome.apps.AppEntry
import io.github.pedrograu.tvhome.plex.PlexImages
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

/** Wait for the remote to pause before swapping the background (no image per poster scrolled past). */
private const val HERO_DELAY_MS = 250L
private val HERO_HEIGHT = 168.dp

@Composable
fun HomeScreen(state: HomeState, actions: HomeActions, clock: Date? = null) {
    val firstItem = remember { FocusRequester() }
    val plex = state.plex
    val focusTarget = when {
        plex is PlexState.Ready && plex.continueWatching.isNotEmpty() -> "cw"
        plex is PlexState.Ready && plex.recentlyAdded.isNotEmpty() -> "ra"
        plex is PlexState.SignedOut || plex is PlexState.Error -> "notice"
        state.apps.isNotEmpty() -> "apps"
        else -> null
    }

    // The focused poster drives the hero; it only updates once focus has settled.
    // Moving onto the Apps row fades back to the plain background.
    var focused by remember { mutableStateOf<Poster?>(null) }
    var onApps by remember { mutableStateOf(false) }
    val firstPoster = (plex as? PlexState.Ready)?.let { it.continueWatching.firstOrNull() ?: it.recentlyAdded.firstOrNull() }
    val hero by produceState(initialValue = firstPoster, focused, onApps) {
        if (onApps) {
            value = null
            return@produceState
        }
        val target = focused ?: return@produceState
        delay(HERO_DELAY_MS)
        value = target
    }
    val focusPoster: (Poster) -> Unit = {
        focused = it
        onApps = false
    }

    LaunchedEffect(focusTarget) {
        if (focusTarget != null) {
            withFrameNanos { }
            runCatching { firstItem.requestFocus() }
        }
    }

    Box(Modifier.fillMaxSize().background(Palette.background)) {
        if (plex is PlexState.Ready) Backdrop(hero?.backdropUrl)

        Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 24.dp)) {
            Header(plex, actions, clock)
            if (plex is PlexState.Ready) {
                HeroDetails(hero, Modifier.height(HERO_HEIGHT))
            } else {
                Spacer(Modifier.height(16.dp))
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(bottom = 48.dp),
            ) {
                when (plex) {
                    is PlexState.Ready -> {
                        if (plex.continueWatching.isNotEmpty()) item("cw") {
                            PosterRow("Continue Watching", plex.continueWatching, actions.openPoster,
                                onFocus = focusPoster, firstFocus = if (focusTarget == "cw") firstItem else null)
                        }
                        if (plex.recentlyAdded.isNotEmpty()) item("ra") {
                            PosterRow("Recently Added", plex.recentlyAdded, actions.openPoster,
                                onFocus = focusPoster, firstFocus = if (focusTarget == "ra") firstItem else null)
                        }
                    }
                    PlexState.SignedOut -> item("plex-msg") {
                        Notice("Connect your Plex server to see what's on.", "Sign in to Plex", actions.signIn,
                            if (focusTarget == "notice") firstItem else null)
                    }
                    PlexState.Loading -> item("plex-msg") { Notice("Loading Plex…") }
                    is PlexState.Error -> item("plex-msg") {
                        Notice(plex.message, "Try again", actions.refresh, if (focusTarget == "notice") firstItem else null)
                    }
                }
                item("apps") {
                    AppRow(state.apps, actions.openApp, onFocus = { onApps = true }, firstFocus = if (focusTarget == "apps") firstItem else null)
                }
            }
        }
    }
}

/**
 * The focused title's wide art, top-right, faded into the background colour on the left and
 * bottom so text and rows stay readable whatever the image. Images come from the disk cache
 * (pre-downloaded after each refresh) and are decoded at 960×540 to keep RAM use low.
 */
@Composable
private fun Backdrop(url: String?) {
    val bg = Palette.background
    Box(Modifier.fillMaxWidth().fillMaxHeight(0.8f)) {
        Crossfade(targetState = url, animationSpec = tween(450), label = "backdrop", modifier = Modifier.fillMaxSize()) { target ->
            if (target != null) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(target)
                        .size(PlexImages.BACKDROP_WIDTH, PlexImages.BACKDROP_HEIGHT)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopEnd,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(
                    0f to bg, 0.3f to bg.copy(alpha = 0.92f), 0.65f to bg.copy(alpha = 0.35f), 1f to bg.copy(alpha = 0.1f),
                ),
            ),
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to bg.copy(alpha = 0.6f), 0.25f to Color.Transparent, 0.6f to bg.copy(alpha = 0.55f), 1f to bg,
                ),
            ),
        )
    }
}

@Composable
private fun HeroDetails(poster: Poster?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(0.58f), verticalArrangement = Arrangement.Bottom) {
        if (poster == null) return@Column
        val item = poster.item
        Text(item.title, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(HeroText.meta(item), fontSize = 14.sp, color = Palette.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            HeroText.remaining(item)?.let {
                Spacer(Modifier.width(12.dp))
                Text(it, fontSize = 14.sp, color = Palette.accent, fontWeight = FontWeight.Medium)
            }
        }
        item.summary?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, fontSize = 14.sp, lineHeight = 20.sp, color = Palette.soft, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Header(plex: PlexState, actions: HomeActions, clock: Date?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Clock(clock)
        Spacer(Modifier.weight(1f))
        if (plex is PlexState.Ready) {
            plex.offlineNotice?.let {
                Text(it, color = Palette.warn, fontSize = 14.sp)
                Spacer(Modifier.width(16.dp))
            }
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
private fun Clock(fixed: Date?) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(fixed ?: Date()) }
    if (fixed == null) {
        LaunchedEffect(Unit) {
            while (true) {
                now = Date()
                delay(15_000)
            }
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
private fun PosterRow(
    title: String,
    posters: List<Poster>,
    onClick: (Poster) -> Unit,
    onFocus: (Poster) -> Unit,
    firstFocus: FocusRequester?,
) {
    Column {
        RowTitle(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(end = 48.dp)) {
            itemsIndexed(posters, key = { _, p -> p.item.ratingKey }) { index, poster ->
                Column(Modifier.width(120.dp)) {
                    Card(
                        onClick = { onClick(poster) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .onFocusChanged { if (it.isFocused) onFocus(poster) }
                            .let { if (index == 0 && firstFocus != null) it.focusRequester(firstFocus) else it },
                    ) {
                        Box(Modifier.fillMaxSize().background(Palette.tint(poster.item.ratingKey))) {
                            // Shown when there is no artwork (or while it loads).
                            Text(
                                poster.item.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                            )
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(poster.imageUrl)
                                    .size(PlexImages.POSTER_WIDTH, PlexImages.POSTER_HEIGHT)
                                    .build(),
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
private fun AppRow(apps: List<AppEntry>, onClick: (AppEntry) -> Unit, onFocus: () -> Unit, firstFocus: FocusRequester?) {
    Column {
        RowTitle("Apps")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(end = 48.dp)) {
            itemsIndexed(apps, key = { _, a -> a.packageName }) { index, app ->
                Card(
                    onClick = { onClick(app) },
                    modifier = Modifier
                        .width(176.dp)
                        .aspectRatio(16f / 9f)
                        .onFocusChanged { if (it.isFocused) onFocus() }
                        .let { if (index == 0 && firstFocus != null) it.focusRequester(firstFocus) else it },
                ) {
                    Box(Modifier.fillMaxSize().background(Palette.surface), contentAlignment = Alignment.Center) {
                        if (app.banner != null) {
                            Image(app.banner, app.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                app.icon?.let { Image(it, null, modifier = Modifier.size(40.dp)) }
                                Spacer(Modifier.height(6.dp))
                                Text(app.label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Notice(
    message: String,
    buttonLabel: String? = null,
    onClick: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
) {
    Row(
        Modifier.fillMaxWidth().background(Palette.surface, MaterialTheme.shapes.medium).padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
        if (buttonLabel != null && onClick != null) {
            Button(
                onClick = onClick,
                colors = ButtonDefaults.colors(containerColor = Palette.accent, contentColor = Palette.background),
                modifier = if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
            ) { Text(buttonLabel, fontWeight = FontWeight.SemiBold) }
        }
    }
}

object Palette {
    val background = Color(0xFF0E1116)
    val surface = Color(0xFF1A1F27)
    val muted = Color(0xFF9AA4B2)
    val soft = Color(0xFFD5DAE1)
    val accent = Color(0xFFE5A00D)
    val warn = Color(0xFFFF8A80)

    private val tints = listOf(
        Color(0xFF2B4A6F), Color(0xFF6A4A33), Color(0xFF3D5A40), Color(0xFF6B2F3A),
        Color(0xFF4A3F6B), Color(0xFF2F5E5E), Color(0xFF5C3D5E), Color(0xFF34495E),
    )

    /** Stable placeholder colour per title, shown behind (or instead of) the poster art. */
    fun tint(key: String): Color = tints[Math.floorMod(key.hashCode(), tints.size)]
}
