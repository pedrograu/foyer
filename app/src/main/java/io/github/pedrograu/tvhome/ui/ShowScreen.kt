@file:OptIn(ExperimentalTvMaterial3Api::class)

package io.github.pedrograu.tvhome.ui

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.pedrograu.tvhome.Poster
import io.github.pedrograu.tvhome.ShowPage
import io.github.pedrograu.tvhome.plex.PlexImages

/**
 * A TV show's page, under the top bar and over the show's background: its details, a Play or
 * Resume button for the next episode, season pills (a season opens as soon as focus rests on
 * it) and the open season's episodes. Selecting an episode plays it in Plex.
 */
@Composable
internal fun ShowScreen(
    page: ShowPage,
    accent: State<Color>,
    playFocus: FocusRequester,
    onPlay: (Poster) -> Unit,
    onSeason: (String) -> Unit,
    onRetry: () -> Unit,
    onLongPress: (Poster) -> Unit = {},
    requester: (String) -> FocusRequester = { FocusRequester() },
) {
    val show = page.show
    if (show == null) {
        Spacer(Modifier.height(24.dp))
        if (page.error != null) Notice(page.error, "Try again", onRetry) else Notice("Loading…")
        return
    }
    Column(Modifier.fillMaxSize()) {
        HeroDetails(show, Modifier.padding(horizontal = MARGIN).height(196.dp))
        Spacer(Modifier.height(18.dp))
        // The next episode (in progress or not started), else the open season's first one.
        val target = page.next ?: page.episodes.firstOrNull()
        PlayButton(
            HeroText.playLabel(page.next?.item),
            onClick = { target?.let(onPlay) },
            modifier = Modifier.padding(start = MARGIN).focusRequester(playFocus),
        )
        Spacer(Modifier.height(18.dp))
        if (page.seasons.size > 1) {
            LazyRow(contentPadding = PaddingValues(horizontal = MARGIN), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(page.seasons, key = { it.item.ratingKey }) { season ->
                    val item = season.item
                    TabPill(item.subtitle ?: "Season ${item.index ?: ""}", item.ratingKey == page.seasonKey) { onSeason(item.ratingKey) }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (page.episodes.isEmpty()) {
            Text(if (page.loading) "Loading episodes…" else page.error ?: "", fontSize = 14.sp, color = Palette.muted,
                modifier = Modifier.padding(start = MARGIN, top = 8.dp))
        } else {
            LazyRow(contentPadding = PaddingValues(horizontal = MARGIN), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(page.episodes, key = { it.item.ratingKey }) {
                    EpisodeCard(it, accent, onPlay, onLongPress, Modifier.focusRequester(requester("poster:" + it.item.ratingKey)))
                }
            }
        }
    }
}

/** The page's main button: a drawn ▶ and "Resume S2 · E5" (or "Play …"). */
@Composable
private fun PlayButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(PILL_SHAPE),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.85f),
            contentColor = Palette.background,
            focusedContainerColor = Color.White,
            focusedContentColor = Palette.background,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Row(Modifier.padding(start = 18.dp, end = 22.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            val color = LocalContentColor.current
            Box(Modifier.size(12.dp).drawBehind {
                drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, size.height / 2); lineTo(0f, size.height); close() }, color)
            })
            Spacer(Modifier.width(10.dp))
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** An episode: its still, number, title and length, watch progress, and a tick once watched. */
@Composable
private fun EpisodeCard(
    poster: Poster,
    accent: State<Color>,
    onPlay: (Poster) -> Unit,
    onLongPress: (Poster) -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = poster.item
    Card(
        onClick = { onPlay(poster) },
        onLongClick = { onLongPress(poster) },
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
                contentDescription = item.episodeTitle ?: item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.65f)
                    .background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))),
            )
            Column(Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 9.dp)) {
                Text(item.episodeTitle ?: item.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(HeroText.episodeLine(item), fontSize = 11.sp, color = Palette.soft, maxLines = 1)
            }
            if (item.watched) {
                // A small white tick in a dark circle, top right.
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp).drawBehind {
                    drawCircle(Color.Black.copy(alpha = 0.6f))
                    val tick = Path().apply {
                        moveTo(size.width * 0.28f, size.height * 0.52f)
                        lineTo(size.width * 0.44f, size.height * 0.68f)
                        lineTo(size.width * 0.74f, size.height * 0.36f)
                    }
                    drawPath(tick, Color.White, style = Stroke(width = 1.8.dp.toPx()))
                })
            }
            item.progress?.let { progress ->
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.5f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress).drawBehind { drawRect(accent.value) })
                }
            }
        }
    }
}
