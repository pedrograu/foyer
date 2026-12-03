package io.github.pedrograu.foyer

import android.app.Application
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import io.github.pedrograu.foyer.apps.AppEntry
import io.github.pedrograu.foyer.apps.AppRepository
import io.github.pedrograu.foyer.apps.TopBarApps
import io.github.pedrograu.foyer.apps.TvInput
import io.github.pedrograu.foyer.apps.TvInputs
import io.github.pedrograu.foyer.data.PlexCacheDb
import io.github.pedrograu.foyer.data.RowItemEntity
import io.github.pedrograu.foyer.data.Rows
import io.github.pedrograu.foyer.data.ShowPageCleanup
import io.github.pedrograu.foyer.net.Http
import io.github.pedrograu.foyer.weather.WeatherApi
import io.github.pedrograu.foyer.weather.WeatherNow
import io.github.pedrograu.foyer.weather.WeatherParsing
import io.github.pedrograu.foyer.weather.WeatherPlace
import io.github.pedrograu.foyer.net.HttpStatusException
import io.github.pedrograu.foyer.plex.PlexAccount
import io.github.pedrograu.foyer.plex.PlexImages
import io.github.pedrograu.foyer.plex.PlexIntents
import io.github.pedrograu.foyer.plex.PlexItem
import io.github.pedrograu.foyer.plex.PlexParsing
import io.github.pedrograu.foyer.plex.PlexSection
import io.github.pedrograu.foyer.plex.PlexServer
import io.github.pedrograu.foyer.plex.PlexServerApi
import io.github.pedrograu.foyer.security.TokenStore
import io.github.pedrograu.foyer.ui.HeroText
import io.github.pedrograu.foyer.ui.LibraryIndex
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONException
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** One library's titles for its tab: its rows, then every title A–Z. */
data class SectionContent(
    val all: List<Poster> = emptyList(),
    val continueWatching: List<Poster> = emptyList(),
    val recentlyAdded: List<Poster> = emptyList(),
    val recentlyReleased: List<Poster> = emptyList(),
) {
    /** The title the hero shows before anything has focus. */
    val firstPoster: Poster? get() = continueWatching.firstOrNull() ?: recentlyAdded.firstOrNull() ?: recentlyReleased.firstOrNull()
}

/** The Plex libraries shown as tabs, and what has been loaded of them. */
data class LibraryState(
    /** Every movie and TV library on the server, in the server's order. */
    val sections: List<PlexSection> = emptyList(),
    /** Keys of the libraries the user chose not to show as tabs. */
    val hidden: Set<String> = emptySet(),
    /** Loaded content, by library key. */
    val content: Map<String, SectionContent> = emptyMap(),
    /** Keys of libraries being fetched from the server right now. */
    val loading: Set<String> = emptySet(),
    val error: String? = null,
) {
    val visible: List<PlexSection> get() = sections.filter { it.key !in hidden }
}

/** Choosing the weather's place in Foyer settings: what was typed and the places found. */
data class WeatherSearch(
    val query: String = "",
    val results: List<WeatherPlace> = emptyList(),
    val searching: Boolean = false,
    val error: String? = null,
)

data class ServerOption(val machineId: String, val name: String, val owned: Boolean)

data class ServerChoice(
    val servers: List<ServerOption> = emptyList(),
    val loading: Boolean = true,
    val switchingTo: String? = null,
    val error: String? = null,
)

/** The search screen: what was typed and what the server found. */
data class SearchState(
    val query: String = "",
    val results: List<Poster> = emptyList(),
    val searching: Boolean = false,
    val error: String? = null,
)

/** A TV show's page: the show, its next episode, its seasons and the open season's episodes. */
data class ShowPage(
    val showKey: String,
    /** The open season; null until the seasons are known. */
    val seasonKey: String? = null,
    /** A season to open first (when the page was opened from a season). */
    val preferredSeason: String? = null,
    val show: Poster? = null,
    val next: Poster? = null,
    val seasons: List<Poster> = emptyList(),
    val episodes: List<Poster> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    /** The title that opened the page, to give focus back to on Back. */
    val returnTo: String? = null,
)

data class HomeState(
    val apps: List<AppEntry> = emptyList(),
    /** The TV's HDMI (and similar) inputs; empty on boxes without inputs. */
    val inputs: List<TvInput> = emptyList(),
    val plex: PlexState = PlexState.Loading,
    /** The open tab: null for Home, otherwise a library's key. */
    val tab: String? = null,
    /** An open show page, over the current tab. */
    val showPage: ShowPage? = null,
    /** Non-null while the search screen is open. */
    val search: SearchState? = null,
    /** A short message to show once (e.g. a failed action). */
    val notice: String? = null,
    val library: LibraryState = LibraryState(),
    /** Non-null while the sign-in screen is shown. */
    val signIn: SignInState? = null,
    /** The user's top-bar apps (package names, in order), or null for the default. */
    val topBarPackages: List<String>? = null,
    /** The weather by the clock; null until there is a recent reading. */
    val weather: WeatherNow? = null,
    /** Where the weather is for; null until known. */
    val weatherPlace: WeatherPlace? = null,
    /** Non-null while choosing the weather's place. */
    val weatherSearch: WeatherSearch? = null,
    val serverChoice: ServerChoice? = null,
    /** Counts the remote's Home presses: each one opens the apps panel with the first app focused. */
    val homePresses: Int = 0,
) {
    /** The apps shown in the top bar. */
    val topBarApps: List<AppEntry>
        get() {
            val byPackage = apps.associateBy { it.packageName }
            return TopBarApps.resolve(topBarPackages, apps.map { it.packageName }).mapNotNull { byPackage[it] }
        }
}

sealed interface PlexState {
    data object SignedOut : PlexState
    data object Loading : PlexState
    data class Ready(
        val serverName: String,
        val machineId: String,
        val continueWatching: List<Poster>,
        val recentlyAdded: List<Poster>,
        val recentlyReleased: List<Poster> = emptyList(),
        /** Set when the rows come from the local cache because the server can't be reached. */
        val offlineNotice: String? = null,
    ) : PlexState
    data class Error(val message: String) : PlexState
}

/**
 * A Plex item plus its ready-to-load (token-free) image URLs: card art, hero background, logo,
 * and the portrait poster used by the library grid.
 */
data class Poster(
    val item: PlexItem,
    val cardUrl: String?,
    val backdropUrl: String?,
    val logoUrl: String? = null,
    val posterUrl: String? = null,
)

data class SignInState(
    val code: String? = null,
    val status: String = "Requesting a code from plex.tv…",
    val failed: Boolean = false,
)

/** Connection status, combined with the cached rows to produce [PlexState]. */
private sealed interface Status {
    data object SignedOut : Status
    data object Loading : Status
    data object Online : Status
    data class Unreachable(val message: String) : Status
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val secrets = TokenStore(app)
    private val account = PlexAccount(Http.client, clientId())
    private val rows = PlexCacheDb.get(app).rows()

    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    private val status = MutableStateFlow<Status>(Status.Loading)
    private var api: PlexServerApi? = null
    /** When Plex was last refreshed (elapsedRealtime), null when not yet. */
    private var lastRefresh: Long? = null
    private var refreshJob: Job? = null
    private var signInJob: Job? = null
    private var serverChoiceJob: Job? = null
    private val libraryJobs = mutableMapOf<String, Job>()
    private var showJob: Job? = null
    /** A title being checked on the server before it opens in Plex (see [play]). */
    private var playJob: Job? = null
    /** Checks that Plex really started the title just handed to it (see [openAndMakeSurePlexPlays]). */
    private var playWatchJob: Job? = null
    private var searchJob: Job? = null
    private var episodesJob: Job? = null
    /** The open show page's show and season, which decide which cached rows to watch. */
    private val showRows = MutableStateFlow<Pair<String, String?>?>(null)
    private val lastLibraryRefresh = mutableMapOf<String, Long>()
    /** When each library's rows (Continue Watching, Recently Added, Recently Released) were fetched. */
    private val lastSectionRows = mutableMapOf<String, Long>()
    private val sectionRowJobs = mutableMapOf<String, Job>()
    /** Main backgrounds (by path) whose title has no other one, found this session; see [cardArts]. */
    private val noCardArt: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val weatherApi = WeatherApi(Http.client)
    private var weatherJob: Job? = null
    private var weatherSearchJob: Job? = null
    /** When the weather was last read (elapsedRealtime), null when not yet. */
    private var lastWeather: Long? = null

    init {
        // The last reading shows at once, unless it's too old to be the weather now.
        val savedNow = prefs.getString(KEY_WEATHER_NOW, null)?.let(WeatherParsing::decodeNow)
            ?.takeIf { System.currentTimeMillis() - it.fetchedAt < WEATHER_MAX_AGE_MS }
        _state.update {
            it.copy(weatherPlace = prefs.getString(KEY_WEATHER_PLACE, null)?.let(WeatherParsing::decodePlace), weather = savedNow)
        }
        refreshWeather()
    }

    init {
        _state.update {
            it.copy(
                topBarPackages = TopBarApps.decode(prefs.getString(KEY_TOP_BAR, null)),
                library = LibraryState(
                    sections = prefs.getString(KEY_SECTIONS, null)?.let { json -> runCatching { PlexParsing.sections(json) }.getOrNull() }.orEmpty(),
                    hidden = TopBarApps.decode(prefs.getString(KEY_HIDDEN_SECTIONS, null)).orEmpty().toSet(),
                ),
            )
        }

        // Authorize image loads from the cached address straight away, so cached posters
        // and backgrounds show even before the first refresh finishes.
        val uri = prefs.getString(KEY_SERVER_URI, null)
        val token = secrets.get(SECRET_SERVER_TOKEN)
        val host = uri?.toHttpUrlOrNull()?.host
        if (host != null && token != null) Http.plexAuth.set(host, token)

        viewModelScope.launch {
            combine(rows.observeRows(listOf(Rows.CONTINUE_WATCHING, Rows.RECENTLY_ADDED, Rows.RECENTLY_RELEASED)), status) { cached, status ->
                toPlexState(cached, status)
            }.collect { plex -> _state.update { it.copy(plex = plex) } }
        }
        viewModelScope.launch {
            showRows.flatMapLatest { keys ->
                if (keys == null) flowOf(null) else rows.observeRows(
                    listOfNotNull(Rows.show(keys.first), Rows.onDeck(keys.first), Rows.seasons(keys.first), keys.second?.let(Rows::episodes)),
                ).map { keys to it }
            }.collect { result -> if (result != null) onShowRows(result.first, result.second) }
        }
        viewModelScope.launch {
            rows.observeLibraries()
                .map { cached -> toContent(cached) }
                .flowOn(Dispatchers.Default)
                .collect { content -> _state.update { it.copy(library = it.library.copy(content = content)) } }
        }
    }

    private fun toPlexState(cached: List<RowItemEntity>, status: Status): PlexState {
        val machineId = prefs.getString(KEY_MACHINE_ID, null)
        if (status == Status.SignedOut || machineId == null) return PlexState.SignedOut
        if (cached.isEmpty()) {
            return when (status) {
                is Status.Unreachable -> PlexState.Error(status.message)
                Status.Loading -> PlexState.Loading
                else -> ready(machineId, emptyList(), null)
            }
        }
        return ready(machineId, cached, (status as? Status.Unreachable)?.let { "Offline · showing saved rows" })
    }

    private fun ready(machineId: String, cached: List<RowItemEntity>, notice: String?): PlexState.Ready {
        val base = prefs.getString(KEY_SERVER_URI, null)
        fun row(name: String) = cached.filter { it.row == name }.sortedBy { it.position }.map { e ->
            val item = e.toItem()
            Poster(item, PlexImages.card(base, cardPath(name, item)), PlexImages.backdrop(base, item.artPath), PlexImages.logo(base, item.logoPath))
        }
        return PlexState.Ready(
            serverName = prefs.getString(KEY_SERVER_NAME, null) ?: "Plex",
            machineId = machineId,
            continueWatching = row(Rows.CONTINUE_WATCHING),
            recentlyAdded = row(Rows.RECENTLY_ADDED),
            recentlyReleased = row(Rows.RECENTLY_RELEASED),
            offlineNotice = notice,
        )
    }

    /**
     * Continue Watching shows each show's art; Recently Added and Recently Released show each
     * episode's own still, so several episodes of one show don't look identical. Where it's
     * the art, it's another one than the hero's when the title has one (see [cardArts]).
     */
    private fun cardPath(row: String, item: PlexItem): String? {
        val kind = Rows.sectionRow(row)?.first
        val stills = row == Rows.RECENTLY_ADDED || row == Rows.RECENTLY_RELEASED ||
            kind == Rows.SectionRow.RECENTLY_ADDED || kind == Rows.SectionRow.RECENTLY_RELEASED
        val art = item.cardArtPath ?: item.artPath
        return if (stills) item.stillPath ?: art else art
    }

    /** The cached libraries (already in A–Z order, sorted when they were saved) and their rows. */
    private fun toContent(cached: List<RowItemEntity>): Map<String, SectionContent> {
        val base = prefs.getString(KEY_SERVER_URI, null)
        fun poster(item: PlexItem) = Poster(
            item, PlexImages.card(base, item.artPath), PlexImages.backdrop(base, item.artPath),
            posterUrl = PlexImages.poster(base, item.posterPath),
        )
        fun rowPoster(row: String, item: PlexItem) = Poster(
            item, PlexImages.card(base, cardPath(row, item)), PlexImages.backdrop(base, item.artPath),
            PlexImages.logo(base, item.logoPath), PlexImages.poster(base, item.posterPath),
        )
        val byRow = cached.groupBy { it.row }.mapValues { (_, entities) -> entities.sortedBy { it.position }.map { it.toItem() } }
        val keys = byRow.keys.mapNotNull { Rows.libraryKey(it) ?: Rows.sectionRow(it)?.second }.toSet()
        return keys.associateWith { key ->
            fun row(kind: Rows.SectionRow): List<Poster> {
                val name = Rows.section(kind, key)
                return byRow[name].orEmpty().map { rowPoster(name, it) }
            }
            val all = byRow[Rows.library(key)].orEmpty()
            SectionContent(
                all = all.map(::poster),
                continueWatching = row(Rows.SectionRow.CONTINUE_WATCHING),
                // Until the server's list is saved, the newest titles of the A–Z list stand in.
                recentlyAdded = row(Rows.SectionRow.RECENTLY_ADDED).ifEmpty { LibraryIndex.newest(all).map(::poster) },
                recentlyReleased = row(Rows.SectionRow.RECENTLY_RELEASED),
            )
        }
    }

    /** Images for a title on a show page: its still (or art) for cards, art, logo and poster. */
    private fun showPoster(item: PlexItem): Poster {
        val base = prefs.getString(KEY_SERVER_URI, null)
        return Poster(
            item, PlexImages.card(base, item.stillPath ?: item.artPath), PlexImages.backdrop(base, item.artPath),
            PlexImages.logo(base, item.logoPath), PlexImages.poster(base, item.posterPath),
        )
    }

    private fun onShowRows(keys: Pair<String, String?>, cached: List<RowItemEntity>) {
        val (showKey, seasonKey) = keys
        fun row(name: String) = cached.filter { it.row == name }.sortedBy { it.position }.map { it.toItem() }
        val show = row(Rows.show(showKey)).firstOrNull()
        val next = row(Rows.onDeck(showKey)).firstOrNull()
        val seasons = row(Rows.seasons(showKey))
        val episodes = seasonKey?.let { row(Rows.episodes(it)) }.orEmpty()
        val page = _state.value.showPage?.takeIf { it.showKey == showKey } ?: return
        _state.update {
            it.copy(
                showPage = page.copy(
                    show = show?.let(::showPoster),
                    next = next?.let(::showPoster),
                    seasons = seasons.map(::showPoster),
                    episodes = episodes.map(::showPoster),
                ),
            )
        }
        if (page.seasonKey == null) HeroText.initialSeason(seasons, page.preferredSeason, next)?.let(::selectSeason)
    }

    /**
     * Opens a show's page, from the show itself or one of its seasons (that season opens
     * first). What was saved before shows at once; the server is asked for fresh details.
     */
    fun openShow(item: PlexItem) {
        val showKey = if (item.type == "season") item.showKey ?: return else item.ratingKey
        val preferred = if (item.type == "season") item.ratingKey else null
        _state.update { it.copy(showPage = ShowPage(showKey, preferredSeason = preferred, returnTo = item.ratingKey, loading = true)) }
        showRows.value = showKey to null
        loadShow(showKey)
    }

    /** Asks the server again for the open show page (after an error). */
    fun retryShow() {
        val page = _state.value.showPage ?: return
        _state.update { it.copy(showPage = page.copy(loading = true, error = null)) }
        loadShow(page.showKey)
        page.seasonKey?.let { season ->
            _state.update { it.copy(showPage = it.showPage?.copy(seasonKey = null)) }
            selectSeason(season)
        }
    }

    private fun loadShow(showKey: String) {
        showJob?.cancel()
        showJob = viewModelScope.launch {
            fetchForShow(showKey) { server ->
                val (show, next) = server.showDetails(showKey)
                val seasons = server.children(showKey)
                val now = System.currentTimeMillis()
                rows.replaceRow(Rows.show(showKey), listOfNotNull(show).map { RowItemEntity.from(Rows.show(showKey), 0, it, now) })
                rows.replaceRow(Rows.onDeck(showKey), listOfNotNull(next).map { RowItemEntity.from(Rows.onDeck(showKey), 0, it, now) })
                rows.replaceRow(Rows.seasons(showKey), seasons.mapIndexed { i, s -> RowItemEntity.from(Rows.seasons(showKey), i, s, now) })
            }
        }
    }

    /** Shows a season's episodes on the open show page. */
    fun selectSeason(seasonKey: String) {
        val page = _state.value.showPage ?: return
        if (page.seasonKey == seasonKey) return
        _state.update { it.copy(showPage = page.copy(seasonKey = seasonKey)) }
        showRows.value = page.showKey to seasonKey
        episodesJob?.cancel()
        episodesJob = viewModelScope.launch {
            fetchForShow(page.showKey) { server ->
                val episodes = server.children(seasonKey)
                val now = System.currentTimeMillis()
                rows.replaceRow(Rows.episodes(seasonKey), episodes.mapIndexed { i, e -> RowItemEntity.from(Rows.episodes(seasonKey), i, e, now) })
            }
        }
    }

    /**
     * Marks a title watched or unwatched on the server, then refreshes what shows it: the
     * Home rows, the open library tab and the open show page.
     */
    fun setWatched(item: PlexItem, watched: Boolean) {
        viewModelScope.launch {
            val machineId = prefs.getString(KEY_MACHINE_ID, null) ?: return@launch
            val serverToken = secrets.get(SECRET_SERVER_TOKEN) ?: return@launch
            try {
                (api ?: connect(machineId, serverToken)).setWatched(item.ratingKey, watched)
            } catch (e: IOException) {
                api = null
                _state.update { it.copy(notice = "Couldn't reach your Plex server.") }
                return@launch
            } catch (e: PlexSetupException) {
                return@launch
            }
            refreshPlex()
            _state.value.tab?.let(::refreshLibrary)
            if (_state.value.showPage != null) retryShow()
        }
    }

    /**
     * Hands [item] to Plex through [open]. Once a refresh has succeeded, it opens right away.
     * Before that (just after the TV starts, or while the server was unreachable) the row may
     * be from before the server last changed, and the network or server may not be up yet; Plex
     * then fails with "failed to fetch play queue". So Foyer first asks the server for the title
     * and opens it only if the server has it, with its current details (e.g. where to resume).
     */
    fun play(item: PlexItem, open: (PlexItem) -> Unit) {
        if (status.value == Status.Online) {
            openAndMakeSurePlexPlays(item, open)
            return
        }
        if (playJob?.isActive == true) return // already checking a title
        playJob = viewModelScope.launch {
            val machineId = prefs.getString(KEY_MACHINE_ID, null)
            val serverToken = secrets.get(SECRET_SERVER_TOKEN)
            if (machineId == null || serverToken == null) {
                open(item) // not signed in to a server: nothing to check against
                return@launch
            }
            // Only say so if the check is slow: usually it takes a moment and Plex opens.
            val slow = launch {
                delay(PLAY_CHECK_NOTICE_DELAY_MS)
                _state.update { it.copy(notice = "Connecting to your Plex server…") }
            }
            val fresh = try {
                (api ?: connect(machineId, serverToken)).metadata(item.ratingKey)
            } catch (e: HttpStatusException) {
                slow.cancel()
                when (e.code) {
                    401 -> forgetPlex()
                    404 -> titleGone()
                    else -> _state.update { it.copy(notice = "Plex server answered with an error (${e.code}).") }
                }
                return@launch
            } catch (e: IOException) {
                slow.cancel()
                api = null
                _state.update { it.copy(notice = "Can't reach your Plex server yet. Try again in a moment.") }
                return@launch
            } catch (e: PlexSetupException) {
                slow.cancel()
                _state.update { it.copy(notice = e.message ?: "Plex is not set up.") }
                return@launch
            }
            slow.cancel()
            if (fresh == null) {
                titleGone()
                return@launch
            }
            openAndMakeSurePlexPlays(fresh, open)
            // The server answers: bring the rows up to date, so the next title opens right away.
            if (refreshJob?.isActive != true) refreshPlex()
        }
    }

    /**
     * Plex started by a link (it wasn't running, e.g. the TV freed its memory) drops the link
     * while it is still connecting to the server: a black screen, then "failed to fetch play
     * queue". It then ignores the same link sent again. So Foyer watches whether Plex starts a
     * player, and if not, gives Plex a fresh home screen, waits a moment, and hands it the title
     * again.
     *
     * A player asks Android for audio focus as soon as it starts loading a title (Plex does about
     * a second after the link), long before sound plays. So Foyer holds audio focus while handing
     * the title over and takes losing it as "Plex is playing". Restarting Plex from the
     * background needs "Display over other apps", which tools/foyer.sh grants; without it Android
     * refuses and nothing else happens. Coming back to Foyer stops the watching.
     */
    private fun openAndMakeSurePlexPlays(item: PlexItem, open: (PlexItem) -> Unit) {
        playWatchJob?.cancel()
        playWatchJob = viewModelScope.launch {
            repeat(PLAY_RETRIES + 1) { attempt ->
                if (attempt > 0) {
                    Log.i(TAG, "play ${item.ratingKey}: Plex didn't start a player, restarting it (attempt $attempt)")
                    if (!PlexIntents.restartPlex(getApplication())) return@launch
                    delay(PLAY_RESTART_WAIT_MS)
                }
                val started = openAndWaitForPlayer { open(item) }
                Log.i(TAG, "play ${item.ratingKey}: attempt $attempt, player started=$started")
                if (started != false) return@launch // started, or no way to tell
            }
        }
    }

    /**
     * Runs [open] while holding audio focus, and waits for a player to take the focus: true if
     * one did within [PLAY_CONFIRM_MS], false if not, null if Foyer couldn't get focus to watch.
     */
    private suspend fun openAndWaitForPlayer(open: () -> Unit): Boolean? {
        val audio = getApplication<Application>().getSystemService(AudioManager::class.java)
        val taken = CompletableDeferred<Unit>()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build(),
            )
            .setOnAudioFocusChangeListener { change -> if (change < 0) taken.complete(Unit) }
            .build()
        val watching = audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return try {
            open()
            if (watching) withTimeoutOrNull(PLAY_CONFIRM_MS) { taken.await() } != null else null
        } finally {
            audio.abandonAudioFocusRequest(request)
        }
    }

    /** The title asked for is no longer on the server, e.g. it was re-scanned: update the rows. */
    private fun titleGone() {
        _state.update { it.copy(notice = "This title changed on your Plex server. Updating…") }
        refreshPlex()
        _state.value.tab?.let(::refreshLibrary)
        if (_state.value.showPage != null) retryShow()
    }

    /**
     * Reads the weather now, at most every [WEATHER_INTERVAL_MS] unless [force]d. Without a
     * place chosen in Foyer settings, the place is guessed once from the TV's internet address.
     * Failures keep the last reading: the weather is a nicety, never an error on screen.
     */
    fun refreshWeather(force: Boolean = false) {
        if (!force && (weatherJob?.isActive == true || !Refresh.isDue(lastWeather, SystemClock.elapsedRealtime(), WEATHER_INTERVAL_MS))) return
        weatherJob?.cancel()
        weatherJob = viewModelScope.launch {
            try {
                val place = _state.value.weatherPlace ?: weatherApi.guessPlace()?.also { guessed ->
                    prefs.edit().putString(KEY_WEATHER_PLACE, WeatherParsing.encodePlace(guessed)).apply()
                    _state.update { it.copy(weatherPlace = guessed) }
                } ?: return@launch
                val now = weatherApi.now(place, System.currentTimeMillis())
                prefs.edit().putString(KEY_WEATHER_NOW, WeatherParsing.encodeNow(now)).apply()
                lastWeather = SystemClock.elapsedRealtime()
                _state.update { it.copy(weather = now) }
            } catch (e: IOException) {
                return@launch
            } catch (e: JSONException) {
                return@launch
            }
        }
    }

    fun openWeatherSearch() = _state.update { it.copy(weatherSearch = WeatherSearch()) }

    fun closeWeatherSearch() {
        weatherSearchJob?.cancel()
        _state.update { it.copy(weatherSearch = null) }
    }

    fun searchWeatherPlace(query: String) {
        _state.update { it.copy(weatherSearch = (it.weatherSearch ?: WeatherSearch()).copy(query = query)) }
        weatherSearchJob?.cancel()
        if (query.isBlank()) {
            _state.update { it.copy(weatherSearch = it.weatherSearch?.copy(results = emptyList(), searching = false, error = null)) }
            return
        }
        weatherSearchJob = viewModelScope.launch {
            delay(SEARCH_DELAY_MS)
            _state.update { it.copy(weatherSearch = it.weatherSearch?.copy(searching = true, error = null)) }
            val (places, error) = try {
                weatherApi.search(query.trim(), Locale.getDefault().language) to null
            } catch (e: IOException) {
                emptyList<WeatherPlace>() to "Can't reach the weather service."
            } catch (e: JSONException) {
                emptyList<WeatherPlace>() to "Couldn't read the places found."
            }
            _state.update { it.copy(weatherSearch = it.weatherSearch?.copy(results = places, searching = false, error = error)) }
        }
    }

    /** Shows the weather for [place], or for the place guessed from the internet address when null. */
    fun chooseWeatherPlace(place: WeatherPlace?) {
        closeWeatherSearch()
        prefs.edit().apply {
            if (place == null) remove(KEY_WEATHER_PLACE) else putString(KEY_WEATHER_PLACE, WeatherParsing.encodePlace(place.copy(fromInternet = false)))
            remove(KEY_WEATHER_NOW)
        }.apply()
        _state.update { it.copy(weatherPlace = place?.copy(fromInternet = false), weather = null) }
        refreshWeather(force = true)
    }

    fun openSearch() = _state.update { it.copy(search = it.search ?: SearchState()) }

    fun closeSearch() {
        searchJob?.cancel()
        _state.update { it.copy(search = null) }
    }

    /** Searches as the user types, once typing pauses (no request per key). */
    fun search(query: String) {
        _state.update { it.copy(search = (it.search ?: SearchState()).copy(query = query)) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _state.update { it.copy(search = it.search?.copy(results = emptyList(), searching = false, error = null)) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DELAY_MS)
            _state.update { it.copy(search = it.search?.copy(searching = true, error = null)) }
            val machineId = prefs.getString(KEY_MACHINE_ID, null) ?: return@launch
            val serverToken = secrets.get(SECRET_SERVER_TOKEN) ?: return@launch
            val result = try {
                (api ?: connect(machineId, serverToken)).search(query.trim())
            } catch (e: IOException) {
                api = null
                _state.update { it.copy(search = it.search?.copy(searching = false, error = "Can't reach your Plex server.")) }
                return@launch
            } catch (e: JSONException) {
                _state.update { it.copy(search = it.search?.copy(searching = false, error = "Couldn't read the results.")) }
                return@launch
            } catch (e: PlexSetupException) {
                return@launch
            }
            _state.update { it.copy(search = it.search?.copy(results = result.map(::showPoster), searching = false)) }
        }
    }

    fun clearNotice() = _state.update { it.copy(notice = null) }

    fun closeShow() {
        showJob?.cancel()
        episodesJob?.cancel()
        showRows.value = null
        _state.update { it.copy(showPage = null) }
    }

    /** Runs a show-page request, keeping the page's loading and error state up to date. */
    private suspend fun fetchForShow(showKey: String, block: suspend (PlexServerApi) -> Unit) {
        fun status(loading: Boolean, error: String?) = _state.update {
            val page = it.showPage?.takeIf { p -> p.showKey == showKey } ?: return@update it
            it.copy(showPage = page.copy(loading = loading, error = error))
        }
        val machineId = prefs.getString(KEY_MACHINE_ID, null)
        val serverToken = secrets.get(SECRET_SERVER_TOKEN)
        if (machineId == null || serverToken == null) return
        try {
            block(api ?: connect(machineId, serverToken))
            status(false, null)
        } catch (e: HttpStatusException) {
            api = null
            if (e.code == 401) forgetPlex() else status(false, "Plex server answered with an error (${e.code}).")
        } catch (e: IOException) {
            api = null
            status(false, "Can't reach your Plex server. Is it on?")
        } catch (e: JSONException) {
            status(false, "Couldn't read this show from your Plex server.")
        } catch (e: PlexSetupException) {
            api = null
            status(false, e.message ?: "Plex is not set up.")
        }
    }

    /**
     * Opens a library's tab (or Home, for null). The whole library is fetched again when it is
     * stale; its rows, which change more often, sooner.
     */
    fun showTab(sectionKey: String?) {
        _state.update { it.copy(tab = sectionKey) }
        if (sectionKey != null) {
            val now = SystemClock.elapsedRealtime()
            if (Refresh.isDue(lastLibraryRefresh[sectionKey], now, LIBRARY_REFRESH_MS)) {
                refreshLibrary(sectionKey)
            } else if (Refresh.isDue(lastSectionRows[sectionKey], now, REFRESH_INTERVAL_MS)) {
                sectionRowJobs[sectionKey]?.cancel()
                sectionRowJobs[sectionKey] = viewModelScope.launch {
                    val machineId = prefs.getString(KEY_MACHINE_ID, null) ?: return@launch
                    val serverToken = secrets.get(SECRET_SERVER_TOKEN) ?: return@launch
                    val server = try {
                        api ?: connect(machineId, serverToken)
                    } catch (e: IOException) {
                        api = null
                        return@launch
                    } catch (e: PlexSetupException) {
                        return@launch
                    }
                    refreshSectionRows(server, sectionKey)
                }
            }
        }
    }

    /** The Home button: back to the Home tab, closing any open show page or search. */
    /** Home on the remote: back to the home rows, freshly loaded (there's no Refresh button). */
    fun onHomePressed() {
        goHome()
        showAppsPanel()
        if (_state.value.plex !is PlexState.SignedOut) refreshPlex()
    }

    /** Opens the apps panel with the first app focused (see [HomeState.homePresses]). */
    fun showAppsPanel() = _state.update { it.copy(homePresses = it.homePresses + 1) }

    fun goHome() {
        closeShow()
        closeSearch()
        showTab(null)
    }

    /** Shows or hides a library's tab. */
    fun toggleLibrary(sectionKey: String) {
        val hidden = _state.value.library.hidden.let { if (sectionKey in it) it - sectionKey else it + sectionKey }
        prefs.edit().putString(KEY_HIDDEN_SECTIONS, TopBarApps.encode(hidden.toList())).apply()
        _state.update {
            it.copy(library = it.library.copy(hidden = hidden), tab = if (it.tab in hidden) null else it.tab)
        }
    }

    /** Fetches one library from the server and saves it, A–Z, in the cache. */
    fun refreshLibrary(sectionKey: String) {
        libraryJobs[sectionKey]?.cancel()
        libraryJobs[sectionKey] = viewModelScope.launch {
            val machineId = prefs.getString(KEY_MACHINE_ID, null)
            val serverToken = secrets.get(SECRET_SERVER_TOKEN)
            if (machineId == null || serverToken == null) return@launch
            setLibraryStatus(sectionKey, loading = true, error = null)
            try {
                val server = api ?: connect(machineId, serverToken)
                // The rows above the grid come in alongside; they don't hold up the grid.
                sectionRowJobs[sectionKey]?.cancel()
                sectionRowJobs[sectionKey] = launch { refreshSectionRows(server, sectionKey) }
                val items = server.sectionItems(sectionKey).distinctBy { it.ratingKey }
                val sorted = withContext(Dispatchers.Default) { LibraryIndex.sorted(items) }
                val row = Rows.library(sectionKey)
                val now = System.currentTimeMillis()
                rows.replaceRow(row, sorted.mapIndexed { i, item -> RowItemEntity.from(row, i, item, now) })
                lastLibraryRefresh[sectionKey] = SystemClock.elapsedRealtime()
                setLibraryStatus(sectionKey, loading = false, error = null)
            } catch (e: HttpStatusException) {
                api = null
                if (e.code == 401) forgetPlex() else setLibraryStatus(sectionKey, false, "Plex server answered with an error (${e.code}).")
            } catch (e: IOException) {
                api = null
                setLibraryStatus(sectionKey, false, "Can't reach your Plex server. Is it on?")
            } catch (e: JSONException) {
                setLibraryStatus(sectionKey, false, "Couldn't read this library from your Plex server.")
            } catch (e: PlexSetupException) {
                api = null
                setLibraryStatus(sectionKey, false, e.message ?: "Plex is not set up.")
            }
        }
    }

    /**
     * Fetches and saves a library's Continue Watching, Recently Added and Recently Released.
     * A failure keeps the saved rows: the grid's own refresh reports connection problems.
     */
    private suspend fun refreshSectionRows(server: PlexServerApi, sectionKey: String) {
        val section = _state.value.library.sections.find { it.key == sectionKey } ?: return
        try {
            val lists = coroutineScope {
                val deck = async { server.sectionContinueWatching(sectionKey) }
                val added = async { server.sectionRecentlyAdded(sectionKey) }
                val released = async { LibraryIndex.released(server.sectionReleased(section), today()) }
                mapOf(
                    Rows.SectionRow.CONTINUE_WATCHING to deck.await(),
                    Rows.SectionRow.RECENTLY_ADDED to added.await(),
                    Rows.SectionRow.RECENTLY_RELEASED to released.await(),
                )
            }
            val logos = showLogos(server, lists.values.flatten())
            val arts = cardArts(server, lists.values.flatten())
            val now = System.currentTimeMillis()
            val saved = lists.map { (kind, items) ->
                val row = Rows.section(kind, sectionKey)
                val withLogos = items.map { withCardArt(withLogo(it, logos), arts) }
                rows.replaceRow(row, withLogos.mapIndexed { i, item -> RowItemEntity.from(row, i, item, now) })
                withLogos.map { row to it }
            }
            lastSectionRows[sectionKey] = SystemClock.elapsedRealtime()
            prefetchImages(server.base, saved.flatten())
        } catch (e: IOException) {
            return
        } catch (e: JSONException) {
            return
        }
    }

    /**
     * Home's Recently Released: each library's newest releases (also saved as that library's
     * row), merged by date. One small request per library; one that fails is left out.
     */
    private suspend fun refreshReleased(server: PlexServerApi) {
        val sections = _state.value.library.sections
        val today = today()
        val perSection = coroutineScope {
            sections.map { section ->
                async {
                    val items = try {
                        LibraryIndex.released(server.sectionReleased(section), today)
                    } catch (e: IOException) {
                        null
                    } catch (e: JSONException) {
                        null
                    }
                    section.key to items
                }
            }.awaitAll()
        }.mapNotNull { (key, items) -> items?.let { key to it } }
        if (perSection.isEmpty() && sections.isNotEmpty()) return
        val logos = showLogos(server, perSection.flatMap { it.second })
        val arts = cardArts(server, perSection.flatMap { it.second })
        fun decorated(item: PlexItem) = withCardArt(withLogo(item, logos), arts)
        val now = System.currentTimeMillis()
        perSection.forEach { (key, items) ->
            val row = Rows.section(Rows.SectionRow.RECENTLY_RELEASED, key)
            rows.replaceRow(row, items.map(::decorated).mapIndexed { i, item -> RowItemEntity.from(row, i, item, now) })
        }
        val merged = LibraryIndex.released(perSection.flatMap { it.second }, today).map(::decorated)
        rows.replaceRow(Rows.RECENTLY_RELEASED, merged.mapIndexed { i, item -> RowItemEntity.from(Rows.RECENTLY_RELEASED, i, item, now) })
        prefetchImages(server.base, merged.map { Rows.RECENTLY_RELEASED to it })
    }

    private fun today(): String = LocalDate.now().toString()

    private fun withLogo(item: PlexItem, logos: Map<String, String>): PlexItem =
        if (item.logoPath == null) item.copy(logoPath = logos[item.showKey]) else item

    private fun withCardArt(item: PlexItem, arts: Map<String, String>): PlexItem =
        item.copy(cardArtPath = item.artPath?.let { arts[it] })

    private fun setLibraryStatus(sectionKey: String, loading: Boolean, error: String?) =
        _state.update {
            val lib = it.library
            it.copy(library = lib.copy(loading = if (loading) lib.loading + sectionKey else lib.loading - sectionKey, error = error))
        }

    /**
     * Reads which movie and TV libraries the server has (one small request, with each normal
     * refresh), keeps the list for the tabs, and forgets the saved titles of libraries that
     * are gone.
     */
    private suspend fun refreshSections(server: PlexServerApi) {
        val sections = try {
            server.sections()
        } catch (e: IOException) {
            return
        } catch (e: JSONException) {
            return
        }
        val gone = _state.value.library.sections.map { it.key } - sections.map { it.key }.toSet()
        gone.forEach { key -> Rows.allForSection(key).forEach { rows.deleteRow(it) } }
        prefs.edit().putString(KEY_SECTIONS, PlexParsing.encodeSections(sections)).apply()
        _state.update {
            val keys = sections.map { s -> s.key }.toSet()
            it.copy(library = it.library.copy(sections = sections), tab = it.tab?.takeIf { t -> t in keys })
        }
    }

    /**
     * Forgets saved show pages whose show left Plex, or that haven't been opened for a month
     * (see [ShowPageCleanup]). Show pages are otherwise only refreshed when opened again.
     */
    private suspend fun pruneShowPages() {
        val tvLibraries = _state.value.library.sections.filter { it.type == "show" }.map { Rows.library(it.key) }
        val libraries = ShowPageCleanup.libraries(tvLibraries, if (tvLibraries.isEmpty()) emptyList() else rows.entries(tvLibraries))
        val entries = rows.showPageEntries()
        val openShow = _state.value.showPage?.showKey
        val gone = withContext(Dispatchers.Default) {
            ShowPageCleanup.rowsToDelete(entries, libraries, openShow, System.currentTimeMillis())
        }
        // SQLite caps the number of values in one query.
        gone.chunked(500).forEach { rows.deleteRows(it) }
    }

    fun onResume() {
        playWatchJob?.cancel() // back in Foyer: whatever Plex did, don't reopen it
        loadApps()
        refreshWeather()
        // A refresh already running (e.g. started by Home on the remote) isn't restarted.
        if (refreshJob?.isActive != true && Refresh.isDue(lastRefresh, SystemClock.elapsedRealtime(), REFRESH_INTERVAL_MS)) refreshPlex()
    }

    fun loadApps() {
        viewModelScope.launch {
            val apps = AppRepository.load(getApplication())
            val inputs = withContext(Dispatchers.IO) { TvInputs.list(getApplication()) }
            _state.update { it.copy(apps = apps, inputs = inputs) }
        }
    }

    fun addToTopBar(app: AppEntry) = editTopBar { TopBarApps.add(it, app.packageName) }

    fun removeFromTopBar(app: AppEntry) = editTopBar { TopBarApps.remove(it, app.packageName) }

    fun moveInTopBar(app: AppEntry, delta: Int) = editTopBar { TopBarApps.move(it, app.packageName, delta) }

    /** Applies [change] to the top bar as shown now, and saves the result on the device. */
    private fun editTopBar(change: (List<String>) -> List<String>) {
        val shown = _state.value.topBarApps.map { it.packageName }
        val next = change(shown)
        if (next == shown && _state.value.topBarPackages != null) return
        prefs.edit().putString(KEY_TOP_BAR, TopBarApps.encode(next)).apply()
        _state.update { it.copy(topBarPackages = next) }
    }

    fun refreshPlex() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val machineId = prefs.getString(KEY_MACHINE_ID, null)
            val serverToken = secrets.get(SECRET_SERVER_TOKEN)
            if (machineId == null || serverToken == null) {
                status.value = Status.SignedOut
                return@launch
            }

            try {
                val server = api ?: connect(machineId, serverToken)
                val (deckItems, recentItems) = coroutineScope {
                    val a = async { server.continueWatching() }
                    val b = async { server.recentlyAdded() }
                    a.await() to b.await()
                }
                val logos = showLogos(server, deckItems + recentItems)
                val arts = cardArts(server, deckItems + recentItems)
                val onDeck = deckItems.map { withCardArt(withLogo(it, logos), arts) }
                val recent = recentItems.map { withCardArt(withLogo(it, logos), arts) }
                val now = System.currentTimeMillis()
                rows.replaceRow(Rows.CONTINUE_WATCHING, onDeck.mapIndexed { i, item -> RowItemEntity.from(Rows.CONTINUE_WATCHING, i, item, now) })
                rows.replaceRow(Rows.RECENTLY_ADDED, recent.mapIndexed { i, item -> RowItemEntity.from(Rows.RECENTLY_ADDED, i, item, now) })
                status.value = Status.Online
                lastRefresh = SystemClock.elapsedRealtime()
                refreshSections(server)
                pruneShowPages()
                prefetchImages(server.base, onDeck.map { Rows.CONTINUE_WATCHING to it } + recent.map { Rows.RECENTLY_ADDED to it })
                refreshReleased(server)
            } catch (e: HttpStatusException) {
                api = null
                if (e.code == 401) {
                    // Token revoked from the Plex account page: forget everything, ask to sign in again.
                    forgetPlex()
                } else {
                    status.value = Status.Unreachable("Plex server answered with an error (${e.code}).")
                }
            } catch (e: IOException) {
                api = null
                status.value = Status.Unreachable("Can't reach your Plex server. Is it on?")
            } catch (e: PlexSetupException) {
                api = null
                status.value = Status.Unreachable(e.message ?: "Plex is not set up.")
            }
        }
    }

    /**
     * Episodes and seasons don't list their show's logo, so it is read from each show's own
     * details: one small request per show in the rows, in parallel. Failures just mean no logo.
     */
    private suspend fun showLogos(server: PlexServerApi, items: List<PlexItem>): Map<String, String> = coroutineScope {
        items.filter { it.logoPath == null }.mapNotNull { it.showKey }.distinct()
            .map { key ->
                async {
                    val logo = try {
                        server.metadata(key)?.logoPath
                    } catch (e: IOException) {
                        null
                    } catch (e: JSONException) {
                        null
                    }
                    key to logo
                }
            }
            .mapNotNull { it.await().let { (key, logo) -> logo?.let { key to it } } }
            .toMap()
    }

    /**
     * A second background for each title's cards, by its main background's path, so a card
     * doesn't repeat the hero behind it. Found ones are kept in the cache and reused; the
     * others are read from the title's `/arts` (the show's, for episodes and seasons): one
     * small request per title, in parallel. Titles with just one background are remembered
     * for the session, so they aren't asked about every refresh. Failures just mean no
     * second background.
     */
    private suspend fun cardArts(server: PlexServerApi, items: List<PlexItem>): Map<String, String> = coroutineScope {
        val owners = items.mapNotNull { item ->
            val owner = if (item.type == "episode" || item.type == "season") item.showKey else item.ratingKey
            item.artPath?.let { path -> owner?.let { path to it } }
        }.toMap()
        // SQLite caps the number of values in one query.
        val known = owners.keys.chunked(500).flatMap { rows.cardArts(it) }.associate { it.artPath to it.cardArtPath }
        val found = (owners - known.keys - noCardArt).map { (path, owner) ->
            async {
                val other = try {
                    server.otherArt(owner)
                } catch (e: IOException) {
                    return@async null
                } catch (e: JSONException) {
                    return@async null
                }
                if (other == null) noCardArt.add(path)
                other?.let { path to it }
            }
        }.awaitAll().filterNotNull()
        known + found
    }

    /**
     * Downloads card art, hero backgrounds and logos to the disk cache in the background, so moving
     * focus shows the background from local storage instead of waiting for the network.
     * Memory cache is skipped here: only what's on screen gets decoded into RAM.
     */
    private fun prefetchImages(base: String, items: List<Pair<String, PlexItem>>) {
        val context = getApplication<Application>()
        val loader = context.imageLoader
        val urls = items.flatMap { (row, item) ->
            listOf(PlexImages.card(base, cardPath(row, item)), PlexImages.backdrop(base, item.artPath), PlexImages.logo(base, item.logoPath))
        }
        urls.filterNotNull().distinct().forEach { url ->
            loader.enqueue(
                ImageRequest.Builder(context)
                    .data(url)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build(),
            )
        }
    }

    /** Reuses the last working address; rediscovers it through plex.tv if it stopped answering. */
    private suspend fun connect(machineId: String, serverToken: String): PlexServerApi {
        val cachedUri = prefs.getString(KEY_SERVER_URI, null)
        val uri = if (cachedUri != null && account.probe(cachedUri, serverToken)) {
            cachedUri
        } else {
            val accountToken = secrets.get(SECRET_ACCOUNT_TOKEN) ?: throw PlexSetupException("Please sign in to Plex again.")
            val server = account.servers(accountToken).firstOrNull { it.machineId == machineId }
                ?: throw PlexSetupException("Your Plex server is no longer on this account.")
            account.pickConnection(server, serverToken)
                ?: throw PlexSetupException("Can't reach your Plex server over a secure (HTTPS) connection.")
        }
        prefs.edit().putString(KEY_SERVER_URI, uri).apply()
        return PlexServerApi(Http.client, uri).also {
            Http.plexAuth.set(it.host, serverToken)
            api = it
        }
    }

    fun startSignIn() {
        signInJob?.cancel()
        _state.update { it.copy(signIn = SignInState()) }
        signInJob = viewModelScope.launch {
            try {
                val pin = account.createPin()
                _state.update { it.copy(signIn = SignInState(code = pin.code, status = "Waiting for you to approve…")) }

                val deadline = SystemClock.elapsedRealtime() + SIGN_IN_TIMEOUT_MS
                while (SystemClock.elapsedRealtime() < deadline) {
                    delay(POLL_INTERVAL_MS)
                    val token = runCatching { account.checkPin(pin) }.getOrNull() ?: continue
                    _state.update { it.copy(signIn = it.signIn?.copy(status = "Signed in. Finding your server…")) }
                    finishSignIn(token)
                    return@launch
                }
                _state.update { it.copy(signIn = SignInState(status = "The code expired.", failed = true)) }
            } catch (e: IOException) {
                _state.update { it.copy(signIn = SignInState(status = "Couldn't reach plex.tv. Check this device's internet connection.", failed = true)) }
            } catch (e: PlexSetupException) {
                _state.update { it.copy(signIn = SignInState(status = e.message ?: "Sign-in failed.", failed = true)) }
            }
        }
    }

    private suspend fun finishSignIn(accountToken: String) {
        secrets.put(SECRET_ACCOUNT_TOKEN, accountToken)
        val servers = account.servers(accountToken)
        val server = servers.firstOrNull { it.owned } ?: servers.firstOrNull()
            ?: throw PlexSetupException("No Plex Media Server found on this account.")
        useServer(server, accountToken)
        _state.update { it.copy(signIn = null) }
    }

    private suspend fun useServer(server: PlexServer, accountToken: String) {
        val serverToken = server.accessToken ?: accountToken
        val uri = account.pickConnection(server, serverToken)
            ?: throw PlexSetupException("Found \"${server.name}\" but can't reach it over HTTPS from this device.")

        secrets.put(SECRET_SERVER_TOKEN, serverToken)
        prefs.edit()
            .putString(KEY_MACHINE_ID, server.machineId)
            .putString(KEY_SERVER_NAME, server.name)
            .putString(KEY_SERVER_URI, uri)
            .apply()
        api = null
        status.value = Status.Loading
        refreshPlex()
    }

    fun openServers() {
        serverChoiceJob?.cancel()
        _state.update { it.copy(serverChoice = ServerChoice()) }
        serverChoiceJob = viewModelScope.launch {
            val error = try {
                val options = availableServers().map { ServerOption(it.machineId, it.name, it.owned) }
                _state.update { it.copy(serverChoice = it.serverChoice?.copy(servers = options, loading = false)) }
                return@launch
            } catch (e: IOException) {
                "Couldn't reach plex.tv. Check this device's internet connection."
            } catch (e: JSONException) {
                "Couldn't read the list of servers."
            } catch (e: PlexSetupException) {
                e.message
            }
            _state.update { it.copy(serverChoice = it.serverChoice?.copy(loading = false, error = error)) }
        }
    }

    fun closeServers() {
        serverChoiceJob?.cancel()
        _state.update { it.copy(serverChoice = null) }
    }

    // The current server stays until the new one answers, so an unreachable one changes nothing.
    fun chooseServer(machineId: String) {
        if (machineId == prefs.getString(KEY_MACHINE_ID, null)) return closeServers()
        serverChoiceJob?.cancel()
        _state.update { it.copy(serverChoice = it.serverChoice?.copy(switchingTo = machineId, error = null)) }
        serverChoiceJob = viewModelScope.launch {
            val error = try {
                val accountToken = secrets.get(SECRET_ACCOUNT_TOKEN) ?: throw PlexSetupException("Please sign in to Plex again.")
                val server = availableServers().firstOrNull { it.machineId == machineId }
                    ?: throw PlexSetupException("That server is no longer on this account.")
                val serverToken = server.accessToken ?: accountToken
                if (account.pickConnection(server, serverToken) == null) {
                    throw PlexSetupException("Can't reach \"${server.name}\" over HTTPS from this device.")
                }
                refreshJob?.cancel()
                forgetServerData(keepHidden = false).join()
                useServer(server, accountToken)
                _state.update { it.copy(serverChoice = null) }
                return@launch
            } catch (e: IOException) {
                "Couldn't reach plex.tv. Check this device's internet connection."
            } catch (e: JSONException) {
                "Couldn't read the list of servers."
            } catch (e: PlexSetupException) {
                e.message
            }
            _state.update { it.copy(serverChoice = it.serverChoice?.copy(switchingTo = null, error = error)) }
        }
    }

    private suspend fun availableServers(): List<PlexServer> {
        val accountToken = secrets.get(SECRET_ACCOUNT_TOKEN) ?: throw PlexSetupException("Please sign in to Plex again.")
        return PlexParsing.serverOrder(account.servers(accountToken))
    }

    fun cancelSignIn() {
        signInJob?.cancel()
        _state.update { it.copy(signIn = null) }
    }

    /** Removes every Plex secret, the cached rows and cached images from the device. */
    fun signOut() {
        refreshJob?.cancel()
        forgetPlex()
    }

    private fun forgetPlex() {
        secrets.clear()
        forgetServerData(keepHidden = true)
        status.value = Status.SignedOut
    }

    // Library keys only mean something on their own server, so a switch drops the hidden ones.
    @OptIn(ExperimentalCoilApi::class)
    private fun forgetServerData(keepHidden: Boolean): Job {
        prefs.edit().remove(KEY_MACHINE_ID).remove(KEY_SERVER_NAME).remove(KEY_SERVER_URI).remove(KEY_SECTIONS).apply()
        if (!keepHidden) prefs.edit().remove(KEY_HIDDEN_SECTIONS).apply()
        Http.plexAuth.clear()
        api = null
        libraryJobs.values.forEach { it.cancel() }
        libraryJobs.clear()
        lastLibraryRefresh.clear()
        sectionRowJobs.values.forEach { it.cancel() }
        sectionRowJobs.clear()
        lastSectionRows.clear()
        noCardArt.clear()
        lastRefresh = null
        closeShow()
        closeSearch()
        _state.update { it.copy(tab = null, library = LibraryState(hidden = if (keepHidden) it.library.hidden else emptySet())) }
        val context = getApplication<Application>()
        return viewModelScope.launch {
            withContext(Dispatchers.IO) {
                rows.clear()
                context.imageLoader.memoryCache?.clear()
                context.imageLoader.diskCache?.clear()
            }
        }
    }

    private fun clientId(): String =
        prefs.getString(KEY_CLIENT_ID, null)
            ?: UUID.randomUUID().toString().also { prefs.edit().putString(KEY_CLIENT_ID, it).apply() }

    private class PlexSetupException(message: String) : Exception(message)

    private companion object {
        const val KEY_CLIENT_ID = "client_id"
        const val KEY_MACHINE_ID = "plex_machine_id"
        const val KEY_SERVER_NAME = "plex_server_name"
        const val KEY_SERVER_URI = "plex_server_uri"
        const val KEY_TOP_BAR = "top_bar_apps"
        const val KEY_SECTIONS = "plex_sections"
        const val KEY_HIDDEN_SECTIONS = "hidden_sections"
        const val SECRET_ACCOUNT_TOKEN = "plex_account_token"
        const val SECRET_SERVER_TOKEN = "plex_server_token"

        const val REFRESH_INTERVAL_MS = 2 * 60 * 1000L
        /** How long a check before playing may take before Foyer says it is connecting. */
        const val PLAY_CHECK_NOTICE_DELAY_MS = 700L
        /** How long Plex may take to start a player for a title (it takes 1–2 s) before Foyer
         *  gives it a fresh start. */
        const val PLAY_CONFIRM_MS = 8_000L
        /** After a fresh Plex home screen, how long before handing it the title again. */
        const val PLAY_RESTART_WAIT_MS = 2_500L
        const val PLAY_RETRIES = 2
        private const val TAG = "Foyer"
        const val LIBRARY_REFRESH_MS = 30 * 60 * 1000L
        const val SEARCH_DELAY_MS = 400L
        const val KEY_WEATHER_PLACE = "weather_place"
        const val KEY_WEATHER_NOW = "weather_now"
        const val WEATHER_INTERVAL_MS = 30 * 60 * 1000L
        /** A saved reading older than this isn't shown when Foyer starts. */
        const val WEATHER_MAX_AGE_MS = 3 * 60 * 60 * 1000L
        const val POLL_INTERVAL_MS = 2_000L
        const val SIGN_IN_TIMEOUT_MS = 10 * 60 * 1000L
    }
}
