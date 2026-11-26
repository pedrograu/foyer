@file:OptIn(ExperimentalTvMaterial3Api::class, ExperimentalFoundationApi::class)

package io.github.pedrograu.foyer.ui

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.text.format.DateFormat
import android.widget.Toast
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
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import androidx.activity.compose.BackHandler
import io.github.pedrograu.foyer.weather.WeatherPlace
import io.github.pedrograu.foyer.HomeState
import io.github.pedrograu.foyer.LibraryState
import androidx.compose.foundation.lazy.grid.LazyGridState
import io.github.pedrograu.foyer.PlexState
import io.github.pedrograu.foyer.Poster
import io.github.pedrograu.foyer.apps.AppEntry
import io.github.pedrograu.foyer.apps.TvInput
import io.github.pedrograu.foyer.apps.TopBarApps
import io.github.pedrograu.foyer.plex.PlexImages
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
    /** Opens a library's tab, or Home for null. */
    val showTab: (String?) -> Unit = {},
    val refreshLibrary: (String) -> Unit = {},
    val toggleLibrary: (String) -> Unit = {},
    val selectSeason: (String) -> Unit = {},
    val closeShow: () -> Unit = {},
    val retryShow: () -> Unit = {},
    val playFromStart: (Poster) -> Unit = {},
    val setWatched: (Poster, Boolean) -> Unit = { _, _ -> },
    val goToShow: (Poster) -> Unit = {},
    val clearNotice: () -> Unit = {},
    val openSearch: () -> Unit = {},
    val switchInput: (TvInput) -> Unit = {},
    val closeSearch: () -> Unit = {},
    val search: (String) -> Unit = {},
    val openWeatherSearch: () -> Unit = {},
    val closeWeatherSearch: () -> Unit = {},
    val searchWeatherPlace: (String) -> Unit = {},
    /** A place to show the weather for, or null for the guess from the internet address. */
    val chooseWeatherPlace: (WeatherPlace?) -> Unit = {},
)

/** How long focus rests on a tab before it opens. */
private const val TAB_FOCUS_DELAY_MS = 250L

/** Wait for the remote to pause before swapping the background (no image per card scrolled past). */
private const val HERO_DELAY_MS = 250L
internal val HERO_HEIGHT = 228.dp
private val LOGO_HEIGHT = 96.dp

/** Side margin of the screen. Rows scroll through it, so cards slide off the screen edge. */
internal val MARGIN = 48.dp
internal val CARD_WIDTH = 168.dp
internal val CARD_SHAPE = RoundedCornerShape(8.dp)
internal val PILL_SHAPE = RoundedCornerShape(50)

@Composable
fun HomeScreen(state: HomeState, actions: HomeActions, clock: Date? = null) {
    val firstItem = remember { FocusRequester() }
    val plex = state.plex
    val focusTarget = when {
        plex is PlexState.Ready && plex.continueWatching.isNotEmpty() -> "cw"
        plex is PlexState.Ready && plex.recentlyAdded.isNotEmpty() -> "ra"
        plex is PlexState.Ready && plex.recentlyReleased.isNotEmpty() -> "rr"
        plex is PlexState.SignedOut || plex is PlexState.Error -> "notice"
        state.apps.isNotEmpty() -> "apps"
        else -> null
    }

    // The focused card drives the hero, on Home and on a library tab; it only updates once focus
    // has settled. Moving onto the Apps row (or a library's A–Z grid) fades back to the plain
    // background. Each tab starts from its own first title.
    val section = state.library.sections.find { it.key == state.tab }
    var focused by remember(state.tab) { mutableStateOf<Poster?>(null) }
    var offRows by remember(state.tab) { mutableStateOf(false) }
    val firstPoster = when {
        plex !is PlexState.Ready -> null
        section != null -> state.library.content[section.key]?.firstPoster
        else -> plex.continueWatching.firstOrNull() ?: plex.recentlyAdded.firstOrNull() ?: plex.recentlyReleased.firstOrNull()
    }
    val settled by produceState<Poster?>(initialValue = null, focused) {
        val target = focused
        if (target == null) {
            value = null
            return@produceState
        }
        delay(HERO_DELAY_MS)
        value = target
    }
    val hero = if (offRows) null else settled ?: firstPoster
    val focusPoster: (Poster) -> Unit = {
        focused = it
        offRows = false
    }

    // Screen colours follow the hero's art, fading over 600 ms. They are read only while
    // drawing (State, not values), so the fade repaints without recomposing the rows.
    val context = LocalContext.current
    val showPage = state.showPage
    val heroArt = when {
        showPage != null -> showPage.show?.backdropUrl
        state.search != null -> null
        else -> hero?.backdropUrl
    }
    val artTheme by produceState<ArtColors.Theme?>(initialValue = null, heroArt) {
        value = heroArt?.let { loadArtTheme(context, it) }
    }
    val background = animateColorAsState(artTheme?.let { Color(it.background) } ?: Palette.background, tween(600), label = "background")
    val accent = animateColorAsState(artTheme?.let { Color(it.accent) } ?: Palette.accent, tween(600), label = "accent")

    // Each app's icon and card has a focus requester, so focus can follow an icon that moved,
    // or go to its neighbour when it is removed, once the top bar has been redrawn.
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val requester = { key: String -> requesters.getOrPut(key) { FocusRequester() } }
    var refocus by remember { mutableStateOf<Pair<String?, Long>?>(null) }
    val focusOn = { key: String? -> refocus = key to System.nanoTime() }
    LaunchedEffect(refocus) {
        val key = refocus?.first ?: return@LaunchedEffect
        withFrameNanos { }
        val moved = requesters[key]?.let { runCatching { it.requestFocus() }.isSuccess } ?: false
        if (!moved) runCatching { firstItem.requestFocus() }
    }

    // Top-bar edit mode. Holding OK on an app marks its top-bar icon (adding it first if it
    // isn't there); then Left/Right move it, Down removes it, OK or Back finish. There is no
    // menu, so the release of the long press can't land on anything: while editing, an OK
    // release only counts after an OK press made in edit mode.
    var editing by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf<Int?>(null) } // the free place being filled
    var choosingLibraries by remember { mutableStateOf(false) }
    var inSettings by remember { mutableStateOf(false) }
    var showingForecast by remember { mutableStateOf(false) }
    var choosingInput by remember { mutableStateOf(false) }
    var titleMenu by remember { mutableStateOf<Poster?>(null) }
    val openTitleMenu: (Poster) -> Unit = { titleMenu = it }
    val toast = LocalContext.current
    LaunchedEffect(state.notice) {
        state.notice?.let {
            Toast.makeText(toast, it, Toast.LENGTH_SHORT).show()
            actions.clearNotice()
        }
    }
    val okPressed = remember { BooleanArray(1) }
    val startEditing: (AppEntry) -> Unit = start@{ app ->
        val pkg = app.packageName
        if (state.topBarApps.none { it.packageName == pkg }) {
            if (state.topBarApps.size >= TopBarApps.MAX) {
                Toast.makeText(context, "The top bar is full (${TopBarApps.MAX} apps). Remove one first.", Toast.LENGTH_SHORT).show()
                return@start
            }
            actions.addToTopBar(app)
        }
        okPressed[0] = false
        editing = pkg
        focusOn("top:$pkg")
    }
    val editKey: (AppEntry, KeyEvent) -> Boolean = { app, event ->
        val down = event.type == KeyEventType.KeyDown
        val firstPress = down && event.nativeKeyEvent.repeatCount == 0
        val top = "top:" + app.packageName
        when (event.key) {
            Key.DirectionLeft, Key.DirectionRight -> if (down) {
                actions.moveInTopBar(app, if (event.key == Key.DirectionLeft) -1 else +1)
                focusOn(top)
            }
            Key.DirectionDown -> if (firstPress) {
                val bar = state.topBarApps
                val i = bar.indexOfFirst { it.packageName == app.packageName }
                // The next app slides into this place; if there is none, this place becomes a +.
                val next = bar.getOrNull(i + 1)
                actions.removeFromTopBar(app)
                editing = null
                focusOn(next?.let { "top:" + it.packageName } ?: "slot:$i")
            }
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> when {
                firstPress -> okPressed[0] = true
                !down && okPressed[0] -> editing = null
            }
            Key.Back, Key.Escape -> if (!down) editing = null
        }
        true // while editing, every key belongs to the edit
    }

    // Back on the search screen closes it.
    BackHandler(enabled = state.search != null && showPage == null) {
        actions.closeSearch()
        focusOn("search")
    }
    // Back on a library tab returns to Home.
    BackHandler(enabled = state.tab != null && showPage == null && state.search == null) {
        actions.showTab(null)
        focusOn("home")
    }
    // Back on a show page closes it and gives focus back to the title that opened it.
    BackHandler(enabled = showPage != null) {
        val from = showPage?.returnTo
        actions.closeShow()
        focusOn(from?.let { "poster:$it" } ?: "home")
    }
    // The show page's Play button takes focus once the show has loaded.
    val playFocus = remember { FocusRequester() }
    val showLoaded = showPage?.show != null
    LaunchedEffect(showPage?.showKey, showLoaded) {
        if (showLoaded) {
            withFrameNanos { }
            runCatching { playFocus.requestFocus() }
        }
    }
    // Each library tab keeps its scroll position, also while a show page is open over it,
    // and its filters while moving between tabs.
    val gridStates = remember { mutableMapOf<String, LazyGridState>() }
    val filters = remember { mutableStateMapOf<String, LibraryFilter>() }

    LaunchedEffect(focusTarget) {
        if (focusTarget != null) {
            withFrameNanos { }
            runCatching { firstItem.requestFocus() }
        }
    }

    Box(Modifier.fillMaxSize().drawBehind { drawRect(background.value) }) {
        if (plex is PlexState.Ready && showPage != null) {
            Backdrop(showPage.show?.backdropUrl, background)
        } else if (plex is PlexState.Ready && state.search == null) {
            Backdrop(hero?.backdropUrl, background)
        }

        Column(Modifier.fillMaxSize().padding(top = 20.dp)) {
            TopBar(state, actions, clock, editing = editing, onLongPress = startEditing, onEditKey = editKey,
                onAddApp = { picking = it }, onSettings = { inSettings = true }, onWeather = { showingForecast = true }, onInputs = { choosingInput = true },
                requester = requester,
                modifier = Modifier.padding(horizontal = MARGIN))
            if (plex is PlexState.Ready && showPage != null) {
                ShowScreen(showPage, accent, playFocus, actions.openPoster, actions.selectSeason, actions.retryShow,
                    onLongPress = openTitleMenu, requester = requester)
            } else if (plex is PlexState.Ready && state.search != null) {
                SearchScreen(state.search, actions.search, actions.openPoster, openTitleMenu, requester)
            } else if (plex is PlexState.Ready && section != null) {
                val lib = state.library
                val grid = gridStates.getOrPut(section.key) { LazyGridState() }
                LibraryScreen(section, lib.content[section.key], section.key in lib.loading, lib.error, grid, requester, actions.openPoster,
                    hero = hero, accent = accent, onFocusRow = focusPoster, onFocusGrid = { offRows = true },
                    filter = filters[section.key] ?: LibraryFilter(), onFilter = { filters[section.key] = it },
                    onLongPress = openTitleMenu) {
                    actions.refreshLibrary(section.key)
                }
            } else {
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
                                    onFocus = focusPoster, firstFocus = if (focusTarget == "cw") firstItem else null,
                                    onLongPress = openTitleMenu, requester = requester)
                            }()
                        }
                        if (plex.recentlyAdded.isNotEmpty()) item("ra") {
                            keepRowSpec {
                                CardRow("Recently Added", plex.recentlyAdded, accent, actions.openPoster,
                                    onFocus = focusPoster, firstFocus = if (focusTarget == "ra") firstItem else null,
                                    onLongPress = openTitleMenu, requester = requester)
                            }()
                        }
                        if (plex.recentlyReleased.isNotEmpty()) item("rr") {
                            keepRowSpec {
                                CardRow("Recently Released", plex.recentlyReleased, accent, actions.openPoster,
                                    onFocus = focusPoster, firstFocus = if (focusTarget == "rr") firstItem else null,
                                    onLongPress = openTitleMenu, requester = requester)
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
                        AppRow(state.apps, actions.openApp, onFocus = { offRows = true },
                            firstFocus = if (focusTarget == "apps") firstItem else null,
                            onLongPress = startEditing, requester = requester)
                    }()
                }
            }
            }
            }
        }

        // Below the top bar, so it never pushes the tabs off the screen.
        (plex as? PlexState.Ready)?.offlineNotice?.let {
            Text(it, color = Palette.warn, fontSize = 13.sp, maxLines = 1,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 66.dp, end = MARGIN))
        }

        titleMenu?.let { poster ->
            TitleMenu(poster, actions, onDismiss = {
                titleMenu = null
                focusOn("poster:" + poster.item.ratingKey)
            })
        }

        if (choosingInput) {
            val close = {
                choosingInput = false
                focusOn("menu")
            }
            Popup(alignment = Alignment.TopEnd, offset = IntOffset(-with(LocalDensity.current) { MARGIN.roundToPx() }, 0),
                onDismissRequest = close, properties = PopupProperties(focusable = true)) {
                MenuList("Inputs", state.inputs.map { input -> input.label to { close(); actions.switchInput(input) } })
            }
        }

        if (showingForecast) {
            state.weather?.let { now ->
                WeatherForecastPopup(now, state.weatherPlace?.name, onDismiss = {
                    showingForecast = false
                    focusOn("weather")
                })
            }
        }

        if (inSettings) {
            SettingsPanel(
                serverName = (state.plex as? PlexState.Ready)?.serverName,
                weatherPlace = state.weatherPlace?.name,
                onWeather = {
                    inSettings = false
                    actions.openWeatherSearch()
                },
                onLibraries = {
                    inSettings = false
                    choosingLibraries = true
                },
                onSignOut = {
                    inSettings = false
                    actions.signOut()
                },
                onDismiss = {
                    inSettings = false
                    focusOn("menu")
                },
            )
        }

        state.weatherSearch?.let { search ->
            WeatherPanel(search, state.weatherPlace, actions.searchWeatherPlace, actions.chooseWeatherPlace, onDismiss = {
                actions.closeWeatherSearch()
                focusOn("menu")
            })
        }

        if (choosingLibraries) {
            LibrariesPanel(state.library, actions.toggleLibrary, onDismiss = {
                choosingLibraries = false
                focusOn("menu")
            })
        }

        picking?.let { place ->
            val inBar = state.topBarApps.map { it.packageName }.toSet()
            AppPicker(
                apps = state.apps.filter { it.packageName !in inBar },
                onPick = { app ->
                    picking = null
                    actions.addToTopBar(app)
                    focusOn("top:" + app.packageName)
                },
                onDismiss = {
                    picking = null
                    focusOn("slot:$place")
                },
            )
        }
    }
}

/**
 * Chooses an app for a free top-bar place: the installed apps not in the top bar, as icons
 * with their names. Back closes it without changing anything.
 */
@Composable
private fun AppPicker(apps: List<AppEntry>, onPick: (AppEntry) -> Unit, onDismiss: () -> Unit) {
    Popup(alignment = Alignment.Center, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { first.requestFocus() }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            modifier = Modifier
                .width(560.dp)
                .heightIn(max = 380.dp)
                .background(Palette.surface, RoundedCornerShape(16.dp))
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(apps.size, key = { apps[it].packageName }) { index ->
                val app = apps[index]
                Surface(
                    onClick = { onPick(app) },
                    modifier = Modifier.let { if (index == 0) it.focusRequester(first) else it },
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = Color.White,
                        focusedContainerColor = Color.White.copy(alpha = 0.15f),
                        focusedContentColor = Color.White,
                    ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AppGlyph(app, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)))
                        Spacer(Modifier.height(6.dp))
                        Text(app.label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** An app's icon, or its initial on a dark square when it has none. */
@Composable
private fun AppGlyph(app: AppEntry, modifier: Modifier = Modifier) {
    Box(modifier.background(Palette.background), contentAlignment = Alignment.Center) {
        val icon = app.icon
        if (icon != null) {
            Image(icon, app.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(app.label.take(1), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * What can be done with a title besides opening it: play from the start (when in progress),
 * mark it watched or unwatched, and go to its show (episodes and seasons).
 */
@Composable
private fun TitleMenu(poster: Poster, actions: HomeActions, onDismiss: () -> Unit) {
    val item = poster.item
    val playable = item.type == "movie" || item.type == "episode"
    val entries = buildList<Pair<String, () -> Unit>> {
        if (playable && item.progress != null) add("Play from the beginning" to { actions.playFromStart(poster) })
        if (playable) add((if (item.progress != null) "Resume" else "Play") to { actions.openPoster(poster) })
        if (!playable) add("Open" to { actions.openPoster(poster) })
        add((if (item.watched) "Mark as unwatched" else "Mark as watched") to { actions.setWatched(poster, !item.watched) })
        if ((item.type == "episode" || item.type == "season") && item.showKey != null) add("Go to show" to { actions.goToShow(poster) })
    }
    Popup(alignment = Alignment.Center, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        MenuList(item.episodeTitle ?: item.title, entries.map { (text, action) -> text to { onDismiss(); action() } })
    }
}

/** Height of a row's title above its cards. */
internal val ROW_TITLE_SPACE = 30.dp

/**
 * How the list of rows scrolls when a card gets focus: always so that the card's row sits at
 * the top of the list (its title just above the cards), never "just enough to show the card".
 * Rows then replace each other under the hero, with no part of the previous row left showing.
 * It is the only scroll, so nothing can interrupt it.
 */
internal fun rowsOnTop(titleSpacePx: Float) = object : BringIntoViewSpec {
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
    // Drawn into its own cached layer: focus animations elsewhere on screen then reuse it
    // instead of redrawing a full-screen picture and two gradients each frame, which costs
    // a low-end TV GPU most of its frame time.
    Box(Modifier.fillMaxWidth().fillMaxHeight(0.85f).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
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
internal fun HeroDetails(poster: Poster?, modifier: Modifier = Modifier) {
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
    editing: String?,
    onLongPress: (AppEntry) -> Unit,
    onEditKey: (AppEntry, KeyEvent) -> Boolean,
    onAddApp: (place: Int) -> Unit,
    onSettings: () -> Unit,
    onWeather: () -> Unit,
    onInputs: () -> Unit,
    requester: (String) -> FocusRequester,
    modifier: Modifier = Modifier,
) {
    val plex = state.plex
    Row(modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            val bar = state.topBarApps
            bar.forEachIndexed { index, app ->
                key(app.packageName) {
                    val marked = app.packageName == editing
                    AppIcon(
                        app, marked, actions.openApp, onLongPress,
                        canMoveLeft = index > 0, canMoveRight = index < bar.lastIndex,
                        Modifier
                            .focusRequester(requester("top:" + app.packageName))
                            .onPreviewKeyEvent { if (marked) onEditKey(app, it) else false },
                    )
                }
            }
            // Free places, each a + that opens the app picker. None while an app is being moved.
            if (editing == null) {
                for (place in bar.size until TopBarApps.MAX) {
                    key("slot:$place") {
                        FreeSlot(onClick = { onAddApp(place) }, modifier = Modifier.focusRequester(requester("slot:$place")))
                    }
                }
            }
        }
        if (plex is PlexState.Ready) {
            // Home and one tab per library; they scroll sideways if they don't all fit.
            Box(Modifier.weight(1f).padding(start = 16.dp), contentAlignment = Alignment.CenterEnd) {
                Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    // A tab, Home or search replaces whatever is open, a show page included.
                    val onPage = state.showPage == null && state.search == null
                    SearchButton(state.search != null && state.showPage == null, {
                        actions.closeShow()
                        actions.openSearch()
                    }, Modifier.focusRequester(requester("search")))
                    Spacer(Modifier.width(4.dp))
                    TabPill("Home", state.tab == null && onPage) {
                        actions.closeShow()
                        actions.closeSearch()
                        actions.showTab(null)
                    }
                    state.library.visible.forEach { section ->
                        key(section.key) {
                            Spacer(Modifier.width(4.dp))
                            TabPill(section.title, state.tab == section.key && onPage) {
                                actions.closeShow()
                                actions.closeSearch()
                                actions.showTab(section.key)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            MenuPill(
                "Menu",
                listOfNotNull(
                    ("Inputs" to onInputs).takeIf { state.inputs.isNotEmpty() },
                    "Foyer settings" to onSettings,
                    "TV settings" to actions.openSettings,
                ),
                modifier = Modifier.focusRequester(requester("menu")),
            )
        } else {
            // Without the tabs to fill the middle, keep the button at the right, by the clock.
            Spacer(Modifier.weight(1f))
            Pill("TV settings", actions.openSettings)
        }
        state.weather?.let {
            Spacer(Modifier.width(10.dp))
            WeatherButton(it, onWeather, Modifier.focusRequester(requester("weather")))
        }
        Spacer(Modifier.width(16.dp))
        Clock(clock)
    }
}

/** A top-bar app icon. [marked]: being moved (edit mode), drawn larger with an amber frame. */
@Composable
private fun AppIcon(
    app: AppEntry,
    marked: Boolean,
    onClick: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    val hints = if (marked) Modifier.drawBehind { editHints(MARKED_SCALE, canMoveLeft, canMoveRight) } else Modifier
    val frame = if (marked) Border(BorderStroke(3.dp, Palette.accent), shape = shape) else Border(BorderStroke(2.dp, Color.White), shape = shape)
    Surface(
        onClick = { onClick(app) },
        onLongClick = { onLongPress(app) },
        modifier = modifier.then(hints).size(34.dp),
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(containerColor = Palette.surface, focusedContainerColor = Palette.surface),
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (marked) MARKED_SCALE else 1.2f),
        border = ClickableSurfaceDefaults.border(focusedBorder = frame),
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

private const val MARKED_SCALE = 1.35f

/** A free top-bar place: an outline with a +. Selecting it opens the app picker. */
@Composable
private fun FreeSlot(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(8.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.size(34.dp),
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Palette.muted,
            focusedContainerColor = Color.White.copy(alpha = 0.15f),
            focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.2f),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Palette.muted.copy(alpha = 0.5f)), shape = shape),
            focusedBorder = Border(BorderStroke(2.dp, Color.White), shape = shape),
        ),
    ) {
        val color = LocalContentColor.current
        Box(Modifier.fillMaxSize().drawBehind {
            val c = center
            val arm = 6.dp.toPx()
            val stroke = 1.8.dp.toPx()
            drawLine(color, Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), stroke)
            drawLine(color, Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), stroke)
        })
    }
}

/**
 * Edit-mode hints around a marked icon, drawn rather than written: arrows left and right
 * (only where it can still move) and a small red ✕ below (Down removes it).
 */
private fun DrawScope.editHints(scale: Float, left: Boolean, right: Boolean) {
    val cx = size.width / 2
    val cy = size.height / 2
    val halfW = size.width * scale / 2
    val halfH = size.height * scale / 2
    val gap = 6.dp.toPx()
    val arrowW = 5.dp.toPx()
    val arrowH = 9.dp.toPx()
    if (left) {
        val x = cx - halfW - gap
        drawPath(Path().apply { moveTo(x, cy - arrowH / 2); lineTo(x - arrowW, cy); lineTo(x, cy + arrowH / 2); close() }, Color.White)
    }
    if (right) {
        val x = cx + halfW + gap
        drawPath(Path().apply { moveTo(x, cy - arrowH / 2); lineTo(x + arrowW, cy); lineTo(x, cy + arrowH / 2); close() }, Color.White)
    }
    val radius = 7.dp.toPx()
    val center = Offset(cx, cy + halfH + gap + radius)
    drawCircle(Palette.warn, radius, center)
    val k = radius * 0.42f
    val stroke = 1.6.dp.toPx()
    drawLine(Color.White, Offset(center.x - k, center.y - k), Offset(center.x + k, center.y + k), stroke)
    drawLine(Color.White, Offset(center.x - k, center.y + k), Offset(center.x + k, center.y - k), stroke)
}

/**
 * Chooses which libraries appear as tabs: every movie and TV library on the server, each with
 * a check box. OK toggles one; Back closes the panel.
 */
@Composable
private fun SettingsPanel(
    serverName: String?,
    weatherPlace: String?,
    onWeather: () -> Unit,
    onLibraries: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Signing out means a new plex.tv/link code to come back, so it asks first, with Cancel
    // focused: a click too many on the remote changes nothing.
    var confirming by remember { mutableStateOf(false) }
    Popup(alignment = Alignment.Center, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        if (confirming) {
            key("confirm") {
                MenuList(
                    "Sign out of Plex?",
                    listOf("Cancel" to { confirming = false }, "Sign out" to onSignOut),
                    note = "To sign in again you'll need a new code from plex.tv/link.",
                )
            }
        } else {
            key("settings") {
                MenuList(
                    "Foyer settings",
                    listOf(
                        (weatherPlace?.let { "Weather: $it" } ?: "Weather") to onWeather,
                        "Libraries" to onLibraries,
                        "Sign out of Plex…" to { confirming = true },
                    ),
                    note = serverName?.let { "Plex server: $it" },
                )
            }
        }
    }
}

@Composable
private fun LibrariesPanel(library: LibraryState, onToggle: (String) -> Unit, onDismiss: () -> Unit) {
    Popup(alignment = Alignment.Center, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { first.requestFocus() }
        }
        Column(
            Modifier.width(360.dp).background(Palette.surface, RoundedCornerShape(16.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Libraries", fontSize = 13.sp, color = Palette.muted, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            if (library.sections.isEmpty()) {
                Text("No movie or TV libraries found yet.", fontSize = 15.sp, color = Color.White,
                    modifier = Modifier.padding(12.dp).focusRequester(first).focusable())
            }
            library.sections.forEachIndexed { index, section ->
                val shown = section.key !in library.hidden
                Surface(
                    onClick = { onToggle(section.key) },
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
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        CheckMark(shown, LocalContentColor.current)
                        Spacer(Modifier.width(12.dp))
                        Text(section.title, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (section.type == "movie") "Movies" else "TV", fontSize = 12.sp, color = LocalContentColor.current.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}

/** A drawn check box: an outline, filled with a tick when [checked]. */
@Composable
private fun CheckMark(checked: Boolean, color: Color) {
    Box(Modifier.size(18.dp).drawBehind {
        val r = 3.dp.toPx()
        if (checked) {
            drawRoundRect(color, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
            val tick = Path().apply {
                moveTo(size.width * 0.25f, size.height * 0.52f)
                lineTo(size.width * 0.43f, size.height * 0.7f)
                lineTo(size.width * 0.76f, size.height * 0.32f)
            }
            // The tick takes the opposite of the box's colour, so it shows on a light or dark row.
            val tickColor = if (color.luminance() > 0.5f) Palette.background else Color.White
            drawPath(tick, tickColor, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
        } else {
            drawRoundRect(color, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()))
        }
    })
}

/** A tab in the top bar: plain text, a white pill when it is the current tab or focused. */
@Composable
internal fun TabPill(label: String, selected: Boolean, onSelect: () -> Unit) {
    // A tab opens as soon as focus rests on it (like OK would), so tabs can be flipped through
    // without pressing anything. The short wait means sliding across tabs on the way somewhere
    // else doesn't load each library.
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused) {
        if (focused && !selected) {
            delay(TAB_FOCUS_DELAY_MS)
            onSelect()
        }
    }
    Surface(
        onClick = onSelect,
        modifier = Modifier.onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(PILL_SHAPE),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Color.White.copy(alpha = 0.9f) else Color.Transparent,
            contentColor = if (selected) Palette.background else Palette.soft,
            focusedContainerColor = Color.White,
            focusedContentColor = Palette.background,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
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

/** A round button with a drawn magnifying glass; opens search. */
@Composable
private fun SearchButton(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(34.dp).semantics { contentDescription = "Search" },
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Color.White.copy(alpha = 0.9f) else Color.Transparent,
            contentColor = if (selected) Palette.background else Palette.soft,
            focusedContainerColor = Color.White,
            focusedContentColor = Palette.background,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
    ) {
        val color = LocalContentColor.current
        Box(Modifier.fillMaxSize().drawBehind {
            val stroke = 1.8.dp.toPx()
            val r = 5.dp.toPx()
            val c = Offset(center.x - 1.5.dp.toPx(), center.y - 1.5.dp.toPx())
            drawCircle(color, r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
            val d = r * 0.71f
            drawLine(color, Offset(c.x + d, c.y + d), Offset(c.x + d + 4.dp.toPx(), c.y + d + 4.dp.toPx()), stroke, cap = StrokeCap.Round)
        })
    }
}

/** A round button with a drawn ☰, the size of an app icon. */
@Composable
private fun WeatherButton(now: io.github.pedrograu.foyer.weather.WeatherNow, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = "Weather: ${now.description}, ${now.degrees}. Show the forecast" },
        shape = ClickableSurfaceDefaults.shape(PILL_SHAPE),
        // Focus lightens the pill rather than turning it white: the icon's clouds are white too.
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Color.White,
            focusedContainerColor = Color.White.copy(alpha = 0.25f),
            focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
    ) {
        WeatherBadge(now, Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
    }
}

@Composable
private fun MenuIcon(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(34.dp).semantics { contentDescription = label },
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.12f),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Palette.background,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
    ) {
        val color = LocalContentColor.current
        Box(Modifier.fillMaxSize().drawBehind {
            val w = 7.dp.toPx()
            val gap = 4.5.dp.toPx()
            val stroke = 1.8.dp.toPx()
            for (k in -1..1) {
                val y = center.y + k * gap
                drawLine(color, Offset(center.x - w, y), Offset(center.x + w, y), stroke, cap = StrokeCap.Round)
            }
        })
    }
}

/** A ☰ button that opens a small menu below it. Back or choosing an entry closes it. */
@Composable
private fun MenuPill(label: String, entries: List<Pair<String, () -> Unit>>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val pill = remember { FocusRequester() }
    Box {
        MenuIcon(label, onClick = { open = true }, modifier = modifier.focusRequester(pill))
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
private fun MenuList(title: String?, entries: List<Pair<String, () -> Unit>>, note: String? = null) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    // A menu opened by holding OK gets that key's repeats and its release: ignore OK until it
    // is pressed afresh here (a repeat of the held key is not a new press).
    val okPressed = remember { BooleanArray(1) }
    Column(
        Modifier
            .onPreviewKeyEvent { e ->
                val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
                when {
                    !ok -> false
                    e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0 -> { okPressed[0] = true; false }
                    else -> !okPressed[0]
                }
            }
            .width(240.dp).background(Palette.surface, RoundedCornerShape(12.dp)).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        title?.let {
            Text(it, fontSize = 13.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        }
        note?.let {
            Text(it, fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 6.dp))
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
internal fun cardBorder() = CardDefaults.border(focusedBorder = Border(BorderStroke(2.dp, Color.White), shape = CARD_SHAPE))

@Composable
internal fun CardRow(
    title: String,
    posters: List<Poster>,
    accent: State<Color>,
    onClick: (Poster) -> Unit,
    onFocus: (Poster) -> Unit,
    firstFocus: FocusRequester?,
    modifier: Modifier = Modifier,
    onLongPress: (Poster) -> Unit = {},
    requester: ((String) -> FocusRequester)? = null,
) {
    Column(modifier) {
        RowTitle(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(horizontal = MARGIN)) {
            itemsIndexed(posters, key = { _, p -> p.item.ratingKey }) { index, poster ->
                TitleCard(
                    poster,
                    accent,
                    onClick = { onClick(poster) },
                    onLongClick = { onLongPress(poster) },
                    modifier = Modifier
                        .let { m -> requester?.let { m.focusRequester(it("poster:" + poster.item.ratingKey)) } ?: m }
                        .onFocusChanged { if (it.isFocused) onFocus(poster) }
                        .let { if (index == 0 && firstFocus != null) it.focusRequester(firstFocus) else it },
                )
            }
        }
    }
}

/** Logos on cards are decoded at this size (px): small, so a row of them costs little memory. */
private const val CARD_LOGO_WIDTH = 240
private const val CARD_LOGO_HEIGHT = 68

/** The name in place of a logo that is loading or failed, at the bottom of the logo's space. */
@Composable
private fun CardTitle(title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Wide card: the title's art, its name and label over a dark fade, and watch progress. */
@Composable
private fun TitleCard(
    poster: Poster,
    accent: State<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: () -> Unit = {},
) {
    val item = poster.item
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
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
                // The title's logo when it has one (the same file as the hero's, decoded small),
                // otherwise its name; while the logo loads or if it fails, the name shows.
                if (poster.logoUrl != null) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(poster.logoUrl)
                            .size(CARD_LOGO_WIDTH, CARD_LOGO_HEIGHT)
                            .build(),
                        contentDescription = item.title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        modifier = Modifier.fillMaxWidth(0.75f).height(30.dp),
                        loading = { CardTitle(item.title) },
                        error = { CardTitle(item.title) },
                    )
                } else {
                    Text(item.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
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
internal fun Notice(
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
