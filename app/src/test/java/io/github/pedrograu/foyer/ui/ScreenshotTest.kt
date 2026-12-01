package io.github.pedrograu.foyer.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.intercept.Interceptor
import coil.request.ImageResult
import coil.request.SuccessResult
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import io.github.pedrograu.foyer.weather.WeatherDay
import io.github.pedrograu.foyer.weather.WeatherHour
import io.github.pedrograu.foyer.weather.WeatherNow
import io.github.pedrograu.foyer.weather.WeatherPlace
import io.github.pedrograu.foyer.HomeState
import io.github.pedrograu.foyer.LibraryState
import io.github.pedrograu.foyer.SectionContent
import io.github.pedrograu.foyer.ShowPage
import io.github.pedrograu.foyer.plex.PlexSection
import io.github.pedrograu.foyer.PlexState
import io.github.pedrograu.foyer.Poster
import io.github.pedrograu.foyer.SignInState
import io.github.pedrograu.foyer.apps.AppEntry
import io.github.pedrograu.foyer.plex.PlexItem
import coil.memory.MemoryCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Calendar

/**
 * Renders the real Compose screens at 1080p TV size for the README (docs/images/).
 * Record one screen per run; in a single JVM, image loads of later tests can miss the frame:
 *   ./gradlew recordPaparazziDebug --tests '*ScreenshotTest.home'
 * Output: app/src/test/snapshots/images/ (git-ignored; copy the ones you want to docs/images/).
 *
 * Titles and artwork are invented sample data; the "artwork" is drawn procedurally here.
 */
class ScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.NEXUS_5.copy(
            screenWidth = 1920,
            screenHeight = 1080,
            xdpi = 320,
            ydpi = 320,
            density = Density.XHIGH,
            orientation = ScreenOrientation.LANDSCAPE,
            softButtons = false,
        ),
        theme = "android:Theme.DeviceDefault.NoActionBar",
        maxPercentDifference = 0.1,
    )

    @Before
    fun fakeImages() {
        val context = paparazzi.context
        val loader = ImageLoader.Builder(context)
            .dispatcher(Dispatchers.Unconfined)
            .components { add(FakeArt(context)) }
            .build()
        Coil.setImageLoader(loader)
        // Warm the memory cache so every image is drawn in the first (and only) rendered frame,
        // including the ones inside lazy rows.
        val art = FakeArt(context)
        val posters = ready().let { it.continueWatching + it.recentlyAdded + it.recentlyReleased } +
            library().content.values.flatMap { it.all + it.continueWatching + it.recentlyAdded + it.recentlyReleased } +
            showPage().let { listOfNotNull(it.show) + it.episodes }
        posters.flatMap { listOf(it.cardUrl, it.backdropUrl, it.posterUrl) }.filterNotNull().forEach { url ->
            loader.memoryCache!![MemoryCache.Key(url)] = MemoryCache.Value(art.render(url))
        }
    }

    @Test
    fun home() = snap {
        HomeScreen(HomeState(apps = apps, weather = weather, plex = ready(), library = library()), noActions, clock = clock)
    }

    /** Home with the apps panel pulled down (Up from the top bar, or the remote's Home button). */
    @Test
    fun homeApps() = snap {
        HomeScreen(HomeState(apps = apps, weather = forecast, weatherPlace = WeatherPlace("Lisbon", 38.72, -9.14, "PT", fromInternet = true), plex = ready(), library = library()), noActions, clock = clock, panelAtStart = true)
    }

    @Test
    fun movies() = snap {
        HomeState(apps = apps, weather = weather, plex = ready(), tab = "1", library = library()).let { HomeScreen(it, noActions, clock = clock) }
    }

    /** The A–Z grid with a filter on (as when focus has moved into the grid and the hero folded away). */
    @Test
    fun moviesFiltered() = snap {
        val lib = library()
        Column {
            Spacer(Modifier.height(80.dp))
            LibraryScreen(lib.sections[0], lib.content["1"]!!.copy(continueWatching = emptyList(), recentlyAdded = emptyList(), recentlyReleased = emptyList()),
                loading = false, error = null, grid = LazyGridState(), requester = { FocusRequester() }, onOpen = {},
                filter = LibraryFilter(unwatched = true, decade = 2020), onRetry = {})
        }
    }

    @Test
    fun show() = snap {
        HomeScreen(HomeState(apps = apps, weather = weather, plex = ready(), tab = "2", library = library(), showPage = showPage()), noActions, clock = clock)
    }

    @Test
    fun homeOffline() = snap {
        HomeScreen(HomeState(apps = apps, weather = weather, plex = ready(offline = true), library = library()), noActions, clock = clock)
    }

    /** The weather screen, opened from the weather by the clock, on a showery afternoon. */
    @Test
    fun weather() = snap {
        WeatherScreen(forecast, "Lisbon", localTime = "2026-11-20T15:40")
    }

    @Test
    fun signedOut() = snap {
        HomeScreen(HomeState(apps = apps, weather = weather, plex = PlexState.SignedOut), noActions, clock = clock)
    }

    @Test
    fun signIn() = snap {
        SignInScreen(SignInState(code = "K7QF", status = "Waiting for you to approve…"), onRetry = {}, onCancel = {})
    }

    @Test
    fun heroTransitions() {
        val view = ComposeView(paparazzi.context).apply {
            setContent {
                CompositionLocalProvider(LocalInspectionMode provides false) {
                    MaterialTheme(colorScheme = darkColorScheme()) {
                        val focusManager = LocalFocusManager.current
                        // Right, right, down to Recently Added, down to Recently Released, down to Apps
                        // (background fades out).
                        LaunchedEffect(Unit) {
                            listOf(FocusDirection.Right, FocusDirection.Right, FocusDirection.Down, FocusDirection.Down, FocusDirection.Down)
                                .forEach { direction ->
                                    delay(1_600)
                                    focusManager.moveFocus(direction)
                                }
                        }
                        HomeScreen(HomeState(apps = apps, weather = weather, plex = ready(), library = library()), noActions, clock = clock)
                    }
                }
            }
        }
        // Animated PNG; docs/images/home.gif is made from it with ffmpeg (see the update-screenshots skill).
        paparazzi.gif(view, name = "hero", start = 0, end = 10_000, fps = 12)
    }

    private fun snap(content: @Composable () -> Unit) {
        val view = ComposeView(paparazzi.context).apply {
            setContent {
                // Let Coil run its (fake, synchronous) loads instead of preview placeholders.
                CompositionLocalProvider(LocalInspectionMode provides false) {
                    MaterialTheme(colorScheme = darkColorScheme()) { content() }
                }
            }
        }
        // Render 1 s in, so image loads, the hero delay and the cross-fade have settled.
        paparazzi.snapshot(view, offsetMillis = 1_000)
    }

    private val SHOW_SUMMARY = "Two strangers share a remote lighthouse through one long winter, and the logbook left by the keepers before them."

    private val weather = WeatherNow(14.2, 2, isDay = true, fahrenheit = false, fetchedAt = 0)

    /** A showery afternoon and a mixed week, so the chart and every day have something to show. */
    private val forecast: WeatherNow by lazy {
        val days = listOf(
            WeatherDay("2026-11-20", 61, 15.2, 9.1, 4.2, 80, "2026-11-20T07:38", "2026-11-20T17:20", 22.0, 1.6),
            WeatherDay("2026-11-21", 3, 14.0, 8.4, 0.3, 30, "2026-11-21T07:39", "2026-11-21T17:19", 15.0, 1.9),
            WeatherDay("2026-11-22", 2, 16.1, 8.0, 0.0, 10, "2026-11-22T07:40", "2026-11-22T17:19", 11.0, 2.4),
            WeatherDay("2026-11-23", 0, 17.4, 7.2, 0.0, 0, "2026-11-23T07:41", "2026-11-23T17:18", 9.0, 2.8),
            WeatherDay("2026-11-24", 0, 18.0, 8.1, 0.0, 0, "2026-11-24T07:42", "2026-11-24T17:18", 8.0, 2.9),
            WeatherDay("2026-11-25", 81, 14.6, 9.9, 6.8, 90, "2026-11-25T07:43", "2026-11-25T17:17", 31.0, 1.2),
            WeatherDay("2026-11-26", 95, 13.2, 9.0, 12.4, 85, "2026-11-26T07:44", "2026-11-26T17:17", 44.0, 0.9),
        )
        // Today's rain comes through in the afternoon; the temperature follows a day's curve.
        val rain = listOf(0, 0, 0, 0, 5, 5, 10, 10, 15, 20, 25, 35, 50, 65, 80, 85, 75, 55, 35, 20, 10, 5, 5, 0)
        val hours = days.flatMapIndexed { d, day ->
            (0 until 24).map { h ->
                val warmth = (1 - kotlin.math.cos((h - 3) / 24.0 * 2 * Math.PI)) / 2 // 0 at 3:00, 1 at 15:00
                val chance = if (d == 0) rain[h] else (day.rainChance ?: 0) * (if (h in 10..18) 1 else 0) / 2
                WeatherHour(
                    "${day.date}T%02d:00".format(h), chance, if (chance >= 55) 0.4 + chance / 100.0 else 0.0,
                    temperature = day.low + (day.high - day.low) * warmth,
                    code = if (chance >= 50) day.code.coerceAtLeast(61) else if (d == 0 && h < 11) 2 else day.code,
                    isDay = h in 8..17,
                )
            }
        }
        WeatherNow(13.6, 61, isDay = true, fahrenheit = false, fetchedAt = 0, days = days, hours = hours,
            feelsLike = 11.9, humidity = 84, wind = 17.0)
    }

    private val clock = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 20, 20, 45, 0) }.time

    private val noActions = HomeActions({}, {}, {}, {}, {}, {})

    private val apps by lazy { appsList() }

    private fun appsList() = listOf("Plex", "Netflix", "YouTube", "Disney+", "Prime Video", "VLC", "Spotify")
        .mapIndexed { i, name -> AppEntry(packageName = "app.$name", activityName = "Main", label = name, banner = null, icon = fakeIcon(i, name)) }

    /** A plain coloured square with the app's initial: invented, not any real app's icon. */
    private fun fakeIcon(index: Int, name: String): ImageBitmap {
        val colors = intArrayOf(0xFF2B4A6F.toInt(), 0xFF6B2F3A.toInt(), 0xFF3D5A40.toInt(), 0xFF4A3F6B.toInt(),
            0xFF2F5E5E.toInt(), 0xFF6A4A33.toInt(), 0xFF5C3D5E.toInt())
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(colors[index % colors.size])
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 52f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        c.drawText(name.take(1), 48f, 66f, paint)
        return bmp.asImageBitmap()
    }

    private fun ready(offline: Boolean = false) = PlexState.Ready(
        serverName = "Home NAS",
        machineId = "m",
        continueWatching = listOf(
            poster("1", "episode", "Harbor Lights", "S2 · E4  The Crossing", progress = 0.62f, rating = 8.4f, rated = "TV-14", minutes = 52,
                summary = "A storm closes the harbor the night the ferry is due, and Mara has to choose between the rescue crew and the one person who knows where the missing boat went."),
            poster("2", "movie", "Quiet Valley", "2023", progress = 0.35f, rating = 7.1f, rated = "PG-13", minutes = 112, year = 2023,
                summary = "A retired cartographer returns to the valley she mapped forty years ago."),
            poster("3", "episode", "Signal & Noise", "S1 · E7  Static", progress = 0.8f, minutes = 44),
            poster("4", "movie", "The Long Road", "2021", progress = 0.15f, minutes = 128, year = 2021),
            poster("5", "episode", "Paper Moons", "S3 · E1  Return", progress = 0.5f, minutes = 38),
            poster("6", "episode", "Field Notes", "S1 · E2  Rain", progress = 0.9f, minutes = 30),
            poster("7", "movie", "Cold Front", "2024", progress = 0.2f, minutes = 101, year = 2024),
            poster("8", "movie", "Saltwater", "2022", progress = 0.4f, minutes = 95, year = 2022),
        ),
        recentlyAdded = listOf(
            poster("11", "movie", "Lanterns", "2024", year = 2024),
            poster("12", "season", "Night Shift", "Season 4"),
            poster("13", "movie", "Orchard", "2020", year = 2020),
            poster("14", "movie", "Glass City", "2024", year = 2024),
            poster("15", "season", "Low Tide", "Season 2"),
            poster("16", "movie", "Ember", "2023", year = 2023),
            poster("17", "movie", "Northbound", "2025", year = 2025),
            poster("18", "movie", "Tin Roof", "2019", year = 2019),
        ),
        recentlyReleased = listOf(
            poster("21", "episode", "Harbor Lights", "S2 · E5  Undertow", minutes = 51),
            poster("22", "movie", "Northbound", "2025", year = 2025),
            poster("23", "episode", "Paper Moons", "S3 · E2  Tides", minutes = 40),
            poster("24", "movie", "Glass City", "2024", year = 2024),
            poster("25", "episode", "Low Tide", "S2 · E8  Slack Water", minutes = 47),
            poster("26", "movie", "Lanterns", "2024", year = 2024),
            poster("27", "movie", "Ember", "2023", year = 2023),
        ),
        offlineNotice = if (offline) "Offline · showing saved rows" else null,
    )

    /** An invented show with three seasons; the second is open, its fifth episode in progress. */
    private fun showPage(): ShowPage {
        fun item(key: String, type: String, title: String, index: Int? = null, ep: String? = null, progress: Float? = null, watched: Boolean = false) =
            PlexItem(ratingKey = key, type = type, title = title, subtitle = if (type == "season") "Season $index" else ep?.let { "S2 · E$index  $it" },
                episodeTitle = ep, posterPath = null, artPath = "/a/show", summary = if (type == "show") SHOW_SUMMARY else null,
                year = 2023, contentRating = "TV-14", rating = if (type == "show") 8.6f else null, durationMs = 48 * 60_000L,
                progress = progress, watched = watched, index = index, seasonKey = if (ep != null) "s2" else null)
        val show = item("show", "show", "Lighthouse Keepers")
        val episodes = listOf("Low Water", "The Lamp Room", "Fog Bell", "Supply Run", "Northern Light", "Two Keepers", "Last Ferry")
            .mapIndexed { i, t -> item("e$i", "episode", "Lighthouse Keepers", index = i + 1, ep = t, progress = if (i == 4) 0.3f else null, watched = i < 4) }
        fun poster(it: PlexItem) = Poster(it, cardUrl = "card:${it.ratingKey}", backdropUrl = "art:show")
        return ShowPage(
            showKey = "show", seasonKey = "s2", show = poster(show), next = poster(episodes[4]),
            seasons = (1..3).map { poster(item("s$it", "season", "Lighthouse Keepers", index = it)) },
            episodes = episodes.map(::poster),
        )
    }

    /** An invented movie library: its rows on top, then A–Z. */
    private fun library(): LibraryState {
        val titles = listOf(
            "A Quiet Harbor", "After the Rain", "Amber Fields", "Atlas", "Blue Hour", "Borderlands", "Bright Water",
            "Canyon Road", "Cold Front", "Copper Sky", "Daybreak", "Driftwood", "Echo Park Nights", "Ember",
            "Far North", "Field Notes", "Glass City", "Golden Mile", "Harvest Moon", "High Tide", "Iron Gate",
        )
        val movies = titles.mapIndexed { i, t ->
            val key = "m$i"
            Poster(
                item = PlexItem(ratingKey = key, type = "movie", title = t, subtitle = null, posterPath = "/p/$key", artPath = "/a/$key",
                    year = 2015 + i % 10, progress = if (i % 6 == 2) 0.4f else null, addedAt = 1_700_000_000L + i * 997L % 13),
                cardUrl = "card:$key", backdropUrl = "art:$key", posterUrl = "poster:$key:$t",
            )
        }
        return LibraryState(
            sections = listOf(PlexSection("1", "movie", "Movies"), PlexSection("2", "show", "TV Shows"), PlexSection("3", "show", "Anime")),
            content = mapOf(
                "1" to SectionContent(
                    all = movies,
                    continueWatching = movies.filter { it.item.progress != null },
                    recentlyAdded = movies.sortedByDescending { it.item.addedAt }.take(8),
                    recentlyReleased = movies.sortedByDescending { it.item.year }.take(8),
                ),
            ),
        )
    }

    private fun poster(
        key: String, type: String, title: String, subtitle: String,
        progress: Float? = null, rating: Float? = null, rated: String? = null, minutes: Int? = null,
        year: Int? = null, summary: String? = null,
    ) = Poster(
        item = PlexItem(
            ratingKey = key, type = type, title = title, subtitle = subtitle,
            episodeTitle = if (type == "episode") subtitle.substringAfter("  ") else null,
            posterPath = "/p/$key", artPath = "/a/$key", summary = summary, year = year,
            contentRating = rated, rating = rating, durationMs = minutes?.let { it * 60_000L }, progress = progress,
        ),
        cardUrl = "card:$key",
        backdropUrl = "art:$key",
    )
}

/** Returns procedurally drawn "artwork" for the fake URLs above, synchronously. */
private class FakeArt(private val context: android.content.Context) : Interceptor {

    private val palettes = listOf(
        intArrayOf(0xFF1D3B5C.toInt(), 0xFFE58F4B.toInt(), 0xFF0F2236.toInt()),
        intArrayOf(0xFF3A2C4F.toInt(), 0xFFF2C46D.toInt(), 0xFF1C1428.toInt()),
        intArrayOf(0xFF214A3C.toInt(), 0xFFB9D98A.toInt(), 0xFF10261E.toInt()),
        intArrayOf(0xFF5A2430.toInt(), 0xFFF0A07A.toInt(), 0xFF2A0F16.toInt()),
        intArrayOf(0xFF20465A.toInt(), 0xFF9FD4E8.toInt(), 0xFF0E222D.toInt()),
    )

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val bitmap = render(chain.request.data.toString())
        return SuccessResult(BitmapDrawable(context.resources, bitmap), chain.request, DataSource.MEMORY)
    }

    fun render(data: String): Bitmap {
        val parts = data.split(":")
        val key = parts.getOrElse(1) { "0" }
        val palette = palettes[Math.floorMod(key.hashCode(), palettes.size)]
        return if (parts[0] == "art" || parts[0] == "card") landscape(palette, key) else poster(palette, parts.getOrElse(2) { "" })
    }

    private fun landscape(p: IntArray, key: String): Bitmap {
        val w = 960; val h = 540
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        // Light sky at the top (the part of the art the hero shows), darker towards the horizon.
        paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), p[1], p[0], Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        paint.color = 0xFFFFF6E6.toInt()
        val n = Math.floorMod(key.hashCode() * 31, 4)
        c.drawCircle(w * (0.55f + 0.1f * n), h * (0.25f + 0.05f * n), 50f + 6f * n, paint)
        paint.color = blend(p[2], p[0], 0.35f)
        c.drawPath(hills(w, h, 0.58f, 0.18f), paint)
        paint.color = p[2]
        c.drawPath(hills(w, h, 0.72f, 0.12f), paint)
        return bmp
    }

    private fun poster(p: IntArray, title: String): Bitmap {
        val w = 300; val h = 450
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), p[1], p[0], Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        paint.color = p[2]
        c.drawPath(hills(w, h, 0.62f, 0.1f), paint)
        paint.color = 0xFFFFFFFF.toInt()
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 34f
        var y = h - 70f
        title.uppercase().split(" ").chunked(2).map { it.joinToString(" ") }.forEach { line ->
            c.drawText(line, 22f, y, paint)
            y += 40f
        }
        return bmp
    }

    private fun hills(w: Int, h: Int, base: Float, amp: Float): Path = Path().apply {
        moveTo(0f, h * base)
        cubicTo(w * 0.25f, h * (base - amp), w * 0.45f, h * (base + amp), w * 0.7f, h * (base - amp / 2))
        cubicTo(w * 0.85f, h * (base - amp), w * 0.95f, h * base, w.toFloat(), h * (base - amp / 3))
        lineTo(w.toFloat(), h.toFloat())
        lineTo(0f, h.toFloat())
        close()
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(x: Int, s: Int) = (x shr s) and 0xFF
        fun mix(s: Int) = (ch(a, s) * (1 - t) + ch(b, s) * t).toInt()
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }
}
