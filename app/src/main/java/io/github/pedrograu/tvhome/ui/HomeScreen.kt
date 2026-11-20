@file:OptIn(ExperimentalTvMaterial3Api::class, ExperimentalFoundationApi::class)

package io.github.pedrograu.tvhome.ui

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.text.format.DateFormat
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import io.github.pedrograu.tvhome.HomeState
import io.github.pedrograu.tvhome.PlexState
import io.github.pedrograu.tvhome.Poster
import io.github.pedrograu.tvhome.apps.AppEntry
import io.github.pedrograu.tvhome.apps.TopBarApps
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
    val addToTopBar: (AppEntry) -> Unit = {},
    val removeFromTopBar: (AppEntry) -> Unit = {},
    val moveInTopBar: (AppEntry, Int) -> Unit = { _, _ -> },
)

/** The long-press menu of an app, opened from the top bar or from the Apps row. */
private data class AppMenu(val app: AppEntry, val fromTopBar: Boolean)

/** Wait for the remote to pause before swapping the background (no image per card scrolled past). */
private const val HERO_DELAY_MS = 250L
private val HERO_HEIGHT = 228.dp
private val LOGO_HEIGHT = 96.dp

/** Side margin of the screen. Rows scroll through it, so cards slide off the screen edge. */
private val MARGIN = 48.dp
private val CARD_WIDTH = 168.dp
private val CARD_SHAPE = RoundedCornerShape(8.dp)
private val PILL_SHAPE = RoundedCornerShape(50)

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

    // The focused card drives the hero; it only updates once focus has settled.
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

    // Screen colours follow the hero's art, fading over 600 ms. They are read only while
    // drawing (State, not values), so the fade repaints without recomposing the rows.
    val context = LocalContext.current
    val heroArt = hero?.backdropUrl
    val artTheme by produceState<ArtColors.Theme?>(initialValue = null, heroArt) {
        value = heroArt?.let { loadArtTheme(context, it) }
    }
    val background = animateColorAsState(artTheme?.let { Color(it.background) } ?: Palette.background, tween(600), label = "background")
    val accent = animateColorAsState(artTheme?.let { Color(it.accent) } ?: Palette.accent, tween(600), label = "accent")

    // Long-press menus for apps. Each app's icon and card has a focus requester, so focus can
    // go back to it (or to its neighbour) when the menu closes and the top bar has changed.
    var appMenu by remember { mutableStateOf<AppMenu?>(null) }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val requester = { key: String -> requesters.getOrPut(key) { FocusRequester() } }
    var refocus by remember { mutableStateOf<Pair<String?, Long>?>(null) }
    val focusAfterMenu = { key: String? -> refocus = key to System.nanoTime() }
    LaunchedEffect(refocus) {
        val key = refocus?.first ?: return@LaunchedEffect
        withFrameNanos { }
        val moved = requesters[key]?.let { runCatching { it.requestFocus() }.isSuccess } ?: false
        if (!moved) runCatching { firstItem.requestFocus() }
    }

    LaunchedEffect(focusTarget) {
        if (focusTarget != null) {
            withFrameNanos { }
            runCatching { firstItem.requestFocus() }
        }
    }

    Box(Modifier.fillMaxSize().drawBehind { drawRect(background.value) }) {
        if (plex is PlexState.Ready) Backdrop(hero?.backdropUrl, background)

        Column(Modifier.fillMaxSize().padding(top = 20.dp)) {
            TopBar(state, actions, clock, onLongPress = { appMenu = AppMenu(it, fromTopBar = true) }, requester = requester,
                modifier = Modifier.padding(horizontal = MARGIN))
            if (plex is PlexState.Ready) {
                HeroDetails(hero, Modifier.padding(horizontal = MARGIN).height(HERO_HEIGHT))
            } else {
                Spacer(Modifier.height(24.dp))
            }
            Spacer(Modifier.height(20.dp))
            // Rows keep the platform's sideways scrolling; the list of rows uses RowsOnTop.
            val rowSpec = LocalBringIntoViewSpec.current
            val rowsOnTop = rowsOnTop(with(LocalDensity.current) { ROW_TITLE_SPACE.toPx() })
            val keepRowSpec: (@Composable () -> Unit) -> @Composable () -> Unit = { content ->
                { CompositionLocalProvider(LocalBringIntoViewSpec provides rowSpec) { content() } }
            }
            CompositionLocalProvider(LocalBringIntoViewSpec provides rowsOnTop) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(22.dp),
                // Room below the last row, so it too can scroll up to the top.
                contentPadding = PaddingValues(bottom = 240.dp),
            ) {
                when (plex) {
                    is PlexState.Ready -> {
                        if (plex.continueWatching.isNotEmpty()) item("cw") {
                            keepRowSpec {
                                CardRow("Continue Watching", plex.continueWatching, accent, actions.openPoster,
                                    onFocus = focusPoster, firstFocus = if (focusTarget == "cw") firstItem else null)
                            }()
                        }
                        if (plex.recentlyAdded.isNotEmpty()) item("ra") {
                            keepRowSpec {
                                CardRow("Recently Added", plex.recentlyAdded, accent, actions.openPoster,
                                    onFocus = focusPoster, firstFocus = if (focusTarget == "ra") firstItem else null)
                            }()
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
                    keepRowSpec {
                        AppRow(state.apps, actions.openApp, onFocus = { onApps = true },
                            firstFocus = if (focusTarget == "apps") firstItem else null,
                            onLongPress = { appMenu = AppMenu(it, fromTopBar = false) }, requester = requester)
                    }()
                }
            }
            }
        }

        appMenu?.let { menu ->
            AppMenuPopup(menu, state.topBarApps, actions, onClose = { key ->
                appMenu = null
                focusAfterMenu(key)
            })
        }
    }
}

/**
 * What an app's long-press menu offers. From the top bar: open, move, remove. From the Apps
 * row: open, and add to or remove from the top bar. Each entry says where focus goes after.
 */
@Composable
private fun AppMenuPopup(menu: AppMenu, topBar: List<AppEntry>, actions: HomeActions, onClose: (focusKey: String?) -> Unit) {
    val app = menu.app
    val index = topBar.indexOfFirst { it.packageName == app.packageName }
    val anchor = (if (menu.fromTopBar) "top:" else "row:") + app.packageName
    val entries = buildList<Triple<String, () -> Unit, String?>> {
        add(Triple("Open", { actions.openApp(app) }, anchor))
        when {
            menu.fromTopBar -> {
                if (index > 0) add(Triple("Move left", { actions.moveInTopBar(app, -1) }, anchor))
                if (index in 0 until topBar.lastIndex) add(Triple("Move right", { actions.moveInTopBar(app, +1) }, anchor))
                val neighbour = topBar.getOrNull(index + 1) ?: topBar.getOrNull(index - 1)
                add(Triple("Remove from top bar", { actions.removeFromTopBar(app) }, neighbour?.let { "top:" + it.packageName }))
            }
            index >= 0 -> add(Triple("Remove from top bar", { actions.removeFromTopBar(app) }, anchor))
            topBar.size >= TopBarApps.MAX -> add(Triple("Top bar is full (${TopBarApps.MAX} apps)", {}, anchor))
            else -> add(Triple("Add to top bar", { actions.addToTopBar(app) }, anchor))
        }
    }
    Popup(
        alignment = Alignment.Center,
        onDismissRequest = { onClose(anchor) },
        properties = PopupProperties(focusable = true),
    ) {
        MenuList(app.label, entries.map { (text, action, focusKey) -> text to { onClose(focusKey); action() } })
    }
}

/** Height of a row's title above its cards. */
private val ROW_TITLE_SPACE = 30.dp

/**
 * How the list of rows scrolls when a card gets focus: always so that the card's row sits at
 * the top of the list (its title just above the cards), never "just enough to show the card".
 * Rows then replace each other under the hero, with no part of the previous row left showing.
 * It is the only scroll, so nothing can interrupt it.
 */
private fun rowsOnTop(titleSpacePx: Float) = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = offset - titleSpacePx
}

/**
 * The focused title's wide art behind the top of the screen, faded into the background colour
 * on the left and bottom so text and rows stay readable whatever the image. Images come from
 * the disk cache (pre-downloaded after each refresh) and are decoded at the screen's
 * 1920×1080, never larger.
 */
@Composable
private fun Backdrop(url: String?, background: State<Color>) {
    Box(Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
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
            Modifier.matchParentSize().drawBehind {
                val bg = background.value
                drawRect(
                    Brush.horizontalGradient(
                        0f to bg.copy(alpha = 0.95f), 0.35f to bg.copy(alpha = 0.75f), 0.7f to bg.copy(alpha = 0.2f), 1f to Color.Transparent,
                    ),
                )
                drawRect(
                    Brush.verticalGradient(
                        0f to bg.copy(alpha = 0.6f), 0.2f to Color.Transparent, 0.6f to bg.copy(alpha = 0.45f), 1f to bg,
                    ),
                )
            },
        )
    }
}

/**
 * Reads the main colour of [url]'s art from a tiny copy (decoded from the disk cache, kept in
 * memory under its own key), so it costs a few hundred pixels, not another full image.
 */
private suspend fun loadArtTheme(context: Context, url: String): ArtColors.Theme? {
    val request = ImageRequest.Builder(context)
        .data(url)
        .size(32, 18)
        .allowHardware(false)
        .memoryCacheKey("theme:$url")
        .build()
    val bitmap = ((context.imageLoader.execute(request) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return null
    // A couple of thousand pixels at most (Coil decodes at least 32×18): cheap enough inline.
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    return ArtColors.theme(pixels)
}

@Composable
private fun HeroDetails(poster: Poster?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(0.55f), verticalArrangement = Arrangement.Bottom) {
        if (poster == null) return@Column
        val item = poster.item
        if (poster.logoUrl != null) {
            // The title's logo; while it loads, nothing; if there is none, the title as text.
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(poster.logoUrl)
                    .size(PlexImages.LOGO_WIDTH, PlexImages.LOGO_HEIGHT)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomStart,
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().height(LOGO_HEIGHT),
                loading = {},
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) { TitleText(item.title) }
                },
            )
        } else {
            TitleText(item.title)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeroText.ageRating(item)?.let {
                RatingBox(it)
                Spacer(Modifier.width(12.dp))
            }
            Text(HeroText.meta(item), fontSize = 14.sp, color = Palette.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        item.summary?.let { summary ->
            Spacer(Modifier.height(10.dp))
            val text = buildAnnotatedString {
                HeroText.summaryLead(item)?.let {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = Color.White)) { append("$it: ") }
                }
                append(summary)
            }
            Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = Palette.soft, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        val progress = item.progress
        val remaining = HeroText.remaining(item)
        if (progress != null && remaining != null) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(240.dp).height(3.dp).background(Color.White.copy(alpha = 0.25f), PILL_SHAPE)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Color.White, PILL_SHAPE))
                }
                Spacer(Modifier.width(12.dp))
                Text(remaining, fontSize = 13.sp, color = Palette.soft)
            }
        }
    }
}

/** The title in widely spaced capitals, when there is no logo. */
@Composable
private fun TitleText(title: String, modifier: Modifier = Modifier) {
    Text(
        title.uppercase(), fontSize = 30.sp, lineHeight = 38.sp, letterSpacing = 5.sp,
        fontWeight = FontWeight.Medium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Age rating ("TV-14") in a small outlined box. */
@Composable
private fun RatingBox(text: String) {
    Text(
        text, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Palette.soft,
        modifier = Modifier
            .border(1.dp, Palette.soft.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** One line: app icons on the left; status, the menu and the clock on the right. */
@Composable
private fun TopBar(
    state: HomeState,
    actions: HomeActions,
    clock: Date?,
    onLongPress: (AppEntry) -> Unit,
    requester: (String) -> FocusRequester,
    modifier: Modifier = Modifier,
) {
    val plex = state.plex
    Row(modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            state.topBarApps.forEach { app ->
                key(app.packageName) {
                    AppIcon(app, actions.openApp, onLongPress, Modifier.focusRequester(requester("top:" + app.packageName)))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (plex is PlexState.Ready) {
            plex.offlineNotice?.let {
                Text(it, color = Palette.warn, fontSize = 13.sp)
                Spacer(Modifier.width(16.dp))
            }
            Text(plex.serverName, color = Palette.muted, fontSize = 13.sp)
            Spacer(Modifier.width(12.dp))
            MenuPill(
                "Menu",
                listOf("Refresh" to actions.refresh, "Sign out of Plex" to actions.signOut, "Settings" to actions.openSettings),
            )
        } else {
            Pill("Settings", actions.openSettings)
        }
        Text("·", color = Palette.muted, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 14.dp))
        Clock(clock)
    }
}

@Composable
private fun AppIcon(app: AppEntry, onClick: (AppEntry) -> Unit, onLongPress: (AppEntry) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(8.dp)
    Surface(
        onClick = { onClick(app) },
        onLongClick = { onLongPress(app) },
        modifier = modifier.size(34.dp),
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(containerColor = Palette.surface, focusedContainerColor = Palette.surface),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.2f),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(2.dp, Color.White), shape = shape)),
    ) {
        val icon = app.icon
        if (icon != null) {
            Image(icon, app.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(app.label.take(1), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center))
        }
    }
}

/** Rounded pill button: translucent, turning white when focused. */
@Composable
private fun Pill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(PILL_SHAPE),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.12f),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Palette.background,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
    }
}

/** A pill that opens a small menu below it. Back or choosing an entry closes it. */
@Composable
private fun MenuPill(label: String, entries: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    val pill = remember { FocusRequester() }
    Box {
        Pill(label, onClick = { open = true }, modifier = Modifier.focusRequester(pill))
        if (open) {
            val offsetY = with(LocalDensity.current) { 44.dp.roundToPx() }
            val close = {
                open = false
                runCatching { pill.requestFocus() }
            }
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, offsetY),
                onDismissRequest = { close() },
                properties = PopupProperties(focusable = true),
            ) {
                MenuList(null, entries.map { (text, action) -> text to { close(); action() } })
            }
        }
    }
}

/** A small menu panel; the first entry takes focus when it opens. */
@Composable
private fun MenuList(title: String?, entries: List<Pair<String, () -> Unit>>) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    Column(
        Modifier.width(240.dp).background(Palette.surface, RoundedCornerShape(12.dp)).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        title?.let {
            Text(it, fontSize = 13.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        }
        entries.forEachIndexed { index, (text, action) ->
            Surface(
                onClick = action,
                modifier = Modifier.fillMaxWidth().let { if (index == 0) it.focusRequester(first) else it },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.Transparent,
                    contentColor = Color.White,
                    focusedContainerColor = Color.White,
                    focusedContentColor = Palette.background,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            ) {
                Text(text, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
            }
        }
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
    Text(DateFormat.getTimeFormat(context).format(now), fontSize = 16.sp, color = Color.White)
}

@Composable
private fun RowTitle(text: String) {
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Palette.soft,
        modifier = Modifier.padding(start = MARGIN, bottom = 10.dp))
}

/** Thin white frame and a small lift on the focused card. */
@Composable
private fun cardBorder() = CardDefaults.border(focusedBorder = Border(BorderStroke(2.dp, Color.White), shape = CARD_SHAPE))

@Composable
private fun CardRow(
    title: String,
    posters: List<Poster>,
    accent: State<Color>,
    onClick: (Poster) -> Unit,
    onFocus: (Poster) -> Unit,
    firstFocus: FocusRequester?,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        RowTitle(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(horizontal = MARGIN)) {
            itemsIndexed(posters, key = { _, p -> p.item.ratingKey }) { index, poster ->
                TitleCard(
                    poster,
                    accent,
                    onClick = { onClick(poster) },
                    modifier = Modifier
                        .onFocusChanged { if (it.isFocused) onFocus(poster) }
                        .let { if (index == 0 && firstFocus != null) it.focusRequester(firstFocus) else it },
                )
            }
        }
    }
}

/** Wide card: the title's art, its name and label over a dark fade, and watch progress. */
@Composable
private fun TitleCard(poster: Poster, accent: State<Color>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val item = poster.item
    Card(
        onClick = onClick,
        modifier = modifier.width(CARD_WIDTH).aspectRatio(16f / 9f),
        shape = CardDefaults.shape(CARD_SHAPE),
        scale = CardDefaults.scale(focusedScale = 1.08f),
        border = cardBorder(),
    ) {
        Box(Modifier.fillMaxSize().background(Palette.tint(item.ratingKey))) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(poster.cardUrl)
                    .size(PlexImages.CARD_WIDTH, PlexImages.CARD_HEIGHT)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.65f)
                    .background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))),
            )
            Column(Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 9.dp)) {
                Text(item.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                HeroText.label(item)?.let {
                    Text(it, fontSize = 11.sp, color = Palette.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            item.progress?.let { progress ->
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.5f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress).drawBehind { drawRect(accent.value) })
                }
            }
        }
    }
}

@Composable
private fun AppRow(
    apps: List<AppEntry>,
    onClick: (AppEntry) -> Unit,
    onFocus: () -> Unit,
    firstFocus: FocusRequester?,
    onLongPress: (AppEntry) -> Unit,
    requester: (String) -> FocusRequester,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        RowTitle("Apps")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(horizontal = MARGIN)) {
            itemsIndexed(apps, key = { _, a -> a.packageName }) { index, app ->
                Card(
                    onClick = { onClick(app) },
                    onLongClick = { onLongPress(app) },
                    modifier = Modifier
                        .focusRequester(requester("row:" + app.packageName))
                        .width(CARD_WIDTH)
                        .aspectRatio(16f / 9f)
                        .onFocusChanged { if (it.isFocused) onFocus() }
                        .let { if (index == 0 && firstFocus != null) it.focusRequester(firstFocus) else it },
                    shape = CardDefaults.shape(CARD_SHAPE),
                    scale = CardDefaults.scale(focusedScale = 1.08f),
                    border = cardBorder(),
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
        Modifier.padding(horizontal = MARGIN).fillMaxWidth().background(Palette.surface, MaterialTheme.shapes.medium).padding(20.dp),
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

    /** Stable placeholder colour per title, shown behind (or instead of) the card art. */
    fun tint(key: String): Color = tints[Math.floorMod(key.hashCode(), tints.size)]
}
