@file:OptIn(ExperimentalTvMaterial3Api::class, ExperimentalFoundationApi::class)

package io.github.pedrograu.tvhome.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.pedrograu.tvhome.Poster
import io.github.pedrograu.tvhome.SectionContent
import io.github.pedrograu.tvhome.plex.PlexSection
import io.github.pedrograu.tvhome.plex.PlexImages
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val COLUMNS = 7

/**
 * A library's tab, laid out like Home: the focused title's details (the hero), the library's
 * Continue Watching, Recently Added and Recently Released as rows of wide cards, then the whole
 * library as an A–Z poster grid, with a letter strip on the right to jump. Empty rows are left
 * out. In the grid the hero folds away, so the posters get the screen. Holding Up or Down
 * shows the current letter in large type. Posters load only as they come into view, at a
 * small fixed size, so a big library stays light on memory.
 */
@Composable
internal fun LibraryScreen(
    section: PlexSection,
    content: SectionContent?,
    loading: Boolean,
    error: String?,
    grid: LazyGridState,
    requester: (String) -> FocusRequester,
    onOpen: (Poster) -> Unit,
    hero: Poster? = null,
    accent: State<Color>? = null,
    onFocusRow: (Poster) -> Unit = {},
    onFocusGrid: () -> Unit = {},
    filter: LibraryFilter = LibraryFilter(),
    onFilter: (LibraryFilter) -> Unit = {},
    onLongPress: (Poster) -> Unit = {},
    onRetry: () -> Unit,
) {
    val library = content?.all.orEmpty()
    val rowsShown = listOf(
        "cw" to ("Continue Watching" to content?.continueWatching.orEmpty()),
        "ra" to ("Recently Added" to content?.recentlyAdded.orEmpty()),
        "rr" to ("Recently Released" to content?.recentlyReleased.orEmpty()),
    ).filter { it.second.second.isNotEmpty() }
    val allTitle = if (section.type == "movie") "All movies" else "All shows"
    val tab = section.key

    if (library.isEmpty()) {
        Spacer(Modifier.height(24.dp))
        when {
            loading -> Notice("Loading ${section.title}…")
            error != null -> Notice(error, "Try again", onRetry)
            else -> Notice("${section.title} is empty.")
        }
        return
    }

    val decades = remember(library) { LibraryIndex.decades(library.map { it.item }) }
    // A decade that is no longer in the library doesn't hide everything.
    val shown = filter.copy(decade = filter.decade?.takeIf { it in decades })
    val posters = remember(library, shown) { if (shown.active) library.filter { shown.matches(it.item) } else library }
    val items = remember(posters) { posters.map { it.item } }
    val present = remember(items) { LibraryIndex.lettersPresent(items) }
    val scope = rememberCoroutineScope()
    val cardAccent = accent ?: remember { mutableStateOf(Palette.accent) }
    val headers = rowsShown.size + 1

    // While focus is on the rows, the focused row scrolls to the top (as on Home) and the hero
    // shows above it; in the grid, the platform's usual scrolling. Set straight from focus
    // changes, so the scroll that the focus change starts already sees it.
    val inRows = remember(tab) { mutableStateOf(true) }
    val platformSpec = LocalBringIntoViewSpec.current
    val titleSpace = with(LocalDensity.current) { ROW_TITLE_SPACE.toPx() }
    val gridSpec = remember(platformSpec, titleSpace) {
        val onTop = rowsOnTop(titleSpace)
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                (if (inRows.value) onTop else platformSpec).calculateScrollDistance(offset, size, containerSize)
        }
    }

    // Jumping to a letter: scroll there, then move focus onto that title once it is drawn.
    var jumpTo by remember(tab) { mutableStateOf<Int?>(null) }
    val jumpFocus = remember { FocusRequester() }
    LaunchedEffect(jumpTo) {
        if (jumpTo == null) return@LaunchedEffect
        withFrameNanos { }
        runCatching { jumpFocus.requestFocus() }
    }

    // While Up or Down is held, show the letter of the titles going past.
    var scrubbing by remember { mutableStateOf(false) }
    LaunchedEffect(scrubbing) {
        if (scrubbing) {
            delay(5_000) // in case the key release never arrives
            scrubbing = false
        }
    }

    val heroShown = hero != null && rowsShown.isNotEmpty()
    Column(Modifier.fillMaxSize()) {
    AnimatedVisibility(
        visible = heroShown,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        Column {
            HeroDetails(hero, Modifier.padding(horizontal = MARGIN).height(HERO_HEIGHT))
            Spacer(Modifier.height(4.dp))
        }
    }
    Box(Modifier.fillMaxSize().padding(top = 16.dp)) {
        Row(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalBringIntoViewSpec provides gridSpec) {
            LazyVerticalGrid(
                state = grid,
                columns = GridCells.Fixed(COLUMNS),
                modifier = Modifier
                    .weight(1f)
                    .onPreviewKeyEvent { e ->
                        if (e.key == Key.DirectionDown || e.key == Key.DirectionUp) {
                            scrubbing = e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount > 0
                        }
                        false
                    },
                contentPadding = PaddingValues(start = MARGIN, end = 12.dp, top = 4.dp, bottom = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                rowsShown.forEach { (key, row) ->
                    val (title, cards) = row
                    item(key = key, span = { GridItemSpan(maxLineSpan) }) {
                        // The row brings its own side margin, so it is drawn from the screen edge.
                        // Its own sideways scrolling is the platform's.
                        CompositionLocalProvider(LocalBringIntoViewSpec provides platformSpec) {
                            Box(Modifier.extendStart(MARGIN)) {
                                CardRow(title, cards, cardAccent, onOpen,
                                    onFocus = {
                                        inRows.value = true
                                        onFocusRow(it)
                                    },
                                    firstFocus = null, onLongPress = onLongPress, requester = requester)
                            }
                        }
                    }
                }
                item(key = "all", span = { GridItemSpan(maxLineSpan) }) {
                    CompositionLocalProvider(LocalBringIntoViewSpec provides platformSpec) {
                        FilterBar(
                            title = if (shown.active) "$allTitle · ${posters.size}" else allTitle,
                            filter = shown, decades = decades, onFilter = onFilter,
                            onFocus = {
                                inRows.value = false
                                onFocusGrid()
                            },
                        )
                    }
                }
                if (posters.isEmpty()) {
                    item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                        Text("No titles match these filters.", fontSize = 15.sp, color = Palette.muted,
                            modifier = Modifier.padding(vertical = 24.dp))
                    }
                }
                itemsIndexed(posters, key = { _, p -> "p" + p.item.ratingKey }) { index, poster ->
                    PosterCard(
                        poster, onOpen, onLongPress,
                        Modifier
                            .focusRequester(requester("poster:" + poster.item.ratingKey))
                            .onFocusChanged {
                                if (it.isFocused) {
                                    inRows.value = false
                                    onFocusGrid()
                                }
                            }
                            .let { if (index == jumpTo) it.focusRequester(jumpFocus) else it },
                    )
                }
            }
            }
            // The letters only fit once the hero has folded away; their place is kept meanwhile,
            // so the grid doesn't change width.
            Box(Modifier.fillMaxHeight().width(36.dp)) {
                if (!heroShown) LetterStrip(present) { letter ->
                    val i = LibraryIndex.indexOf(letter, items)
                    if (i >= 0) scope.launch {
                        grid.scrollToItem(i + headers)
                        jumpTo = i
                    }
                }
            }
        }

        if (scrubbing && items.isNotEmpty()) {
            val first = (grid.firstVisibleItemIndex - headers).coerceIn(0, items.lastIndex)
            Text(
                LibraryIndex.letter(items[first]),
                fontSize = 72.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 36.dp, vertical = 12.dp),
            )
        }
    }
    }
}

/**
 * The grid's title and its filters: Unwatched (on or off) and one decade at a time. Selecting the
 * selected decade again clears it. The buttons scroll sideways when a library spans many decades.
 */
@Composable
private fun FilterBar(title: String, filter: LibraryFilter, decades: List<Int>, onFilter: (LibraryFilter) -> Unit, onFocus: () -> Unit) {
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Palette.soft, maxLines = 1)
        Spacer(Modifier.width(20.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
            item("unwatched") {
                FilterChip("Unwatched", filter.unwatched, onFocus) { onFilter(filter.copy(unwatched = !filter.unwatched)) }
            }
            if (decades.size > 1) items(decades, key = { "d$it" }) { decade ->
                FilterChip("${decade}s", filter.decade == decade, onFocus) {
                    onFilter(filter.copy(decade = if (filter.decade == decade) null else decade))
                }
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onFocus: () -> Unit, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.onFocusChanged { if (it.isFocused) onFocus() },
        shape = ClickableSurfaceDefaults.shape(PILL_SHAPE),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Palette.accent.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.08f),
            contentColor = if (selected) Palette.background else Palette.soft,
            focusedContainerColor = Color.White,
            focusedContentColor = Palette.background,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Text(if (selected) "✓ $label" else label, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
    }
}

/** A portrait poster card for the library grid, with watch progress for titles in progress. */
@Composable
internal fun PosterCard(poster: Poster, onOpen: (Poster) -> Unit, onLongPress: (Poster) -> Unit, modifier: Modifier = Modifier) {
    val item = poster.item
    Card(
        onClick = { onOpen(poster) },
        onLongClick = { onLongPress(poster) },
        modifier = modifier.fillMaxWidth().aspectRatio(2f / 3f),
        shape = CardDefaults.shape(CARD_SHAPE),
        scale = CardDefaults.scale(focusedScale = 1.08f),
        border = cardBorder(),
    ) {
        Box(Modifier.fillMaxSize().background(Palette.tint(item.ratingKey))) {
            // Shown when there is no artwork (or while it loads).
            Text(item.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 3,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(poster.posterUrl)
                    .size(PlexImages.POSTER_WIDTH, PlexImages.POSTER_HEIGHT)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            item.progress?.let { progress ->
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.5f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress).drawBehind { drawRect(Palette.accent) })
                }
            }
        }
    }
}

/** "#" and A–Z down the right edge. Letters with no titles are dimmed and skipped by focus. */
@Composable
private fun LetterStrip(present: Set<String>, onLetter: (String) -> Unit) {
    Column(
        Modifier.fillMaxHeight().width(36.dp).padding(end = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LibraryIndex.LETTERS.forEach { letter ->
            if (letter in present) {
                Surface(
                    onClick = { onLetter(letter) },
                    modifier = Modifier.size(20.dp),
                    shape = ClickableSurfaceDefaults.shape(CircleShape),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = Palette.soft,
                        focusedContainerColor = Color.White,
                        focusedContentColor = Palette.background,
                    ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.3f),
                ) {
                    Text(letter, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.align(Alignment.Center))
                }
            } else {
                Text(letter, fontSize = 11.sp, color = Palette.muted.copy(alpha = 0.35f))
            }
        }
    }
}

/** Widens the content into the space on its left, so it starts [by] further left. */
private fun Modifier.extendStart(by: Dp) = layout { measurable, constraints ->
    val extra = by.roundToPx()
    if (!constraints.hasBoundedWidth) {
        val p = measurable.measure(constraints)
        return@layout layout(p.width, p.height) { p.place(0, 0) }
    }
    val p = measurable.measure(constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(p.width - extra, p.height) { p.place(-extra, 0) }
}
