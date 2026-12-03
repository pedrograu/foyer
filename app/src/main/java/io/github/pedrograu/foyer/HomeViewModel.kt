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
import io.github.pedrograu.foyer.setup.AdbNeedsPairing
import io.github.pedrograu.foyer.setup.SetupStatus
import io.github.pedrograu.foyer.setup.TvSetup
import io.github.pedrograu.foyer.update.AppUpdater
import io.github.pedrograu.foyer.update.Release
import io.github.pedrograu.foyer.update.Releases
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.security.GeneralSecurityException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class SectionContent(
    val all: List<Poster> = emptyList(),
    val continueWatching: List<Poster> = emptyList(),
    val recentlyAdded: List<Poster> = emptyList(),
    val recentlyReleased: List<Poster> = emptyList(),
) {
    val firstPoster: Poster? get() = continueWatching.firstOrNull() ?: recentlyAdded.firstOrNull() ?: recentlyReleased.firstOrNull()
}

data class LibraryState(
    val sections: List<PlexSection> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val content: Map<String, SectionContent> = emptyMap(),
    val loading: Set<String> = emptySet(),
    val error: String? = null,
) {
    val visible: List<PlexSection> get() = sections.filter { it.key !in hidden }
}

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

data class SearchState(
    val query: String = "",
    val results: List<Poster> = emptyList(),
    val searching: Boolean = false,
    val error: String? = null,
)

data class ShowPage(
    val showKey: String,
    val seasonKey: String? = null,
    val preferredSeason: String? = null,
    val show: Poster? = null,
    val next: Poster? = null,
    val seasons: List<Poster> = emptyList(),
    val episodes: List<Poster> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val returnTo: String? = null,
)

data class UpdateState(
    val enabled: Boolean = false,
    val available: Release? = null,
    val busy: Boolean = false,
)

sealed interface HomeSetup {
    data object Intro : HomeSetup
    data object Connecting : HomeSetup
    data object WaitingForAllow : HomeSetup
    data class Done(val status: SetupStatus) : HomeSetup
    data class Failed(val message: String) : HomeSetup
}

data class HomeState(
    val apps: List<AppEntry> = emptyList(),
    val inputs: List<TvInput> = emptyList(),
    val plex: PlexState = PlexState.Loading,
    /** Null for Home, otherwise a library's key. */
    val tab: String? = null,
    val showPage: ShowPage? = null,
    val search: SearchState? = null,
    val notice: String? = null,
    val library: LibraryState = LibraryState(),
    val signIn: SignInState? = null,
    val topBarPackages: List<String>? = null,
    val weather: WeatherNow? = null,
    val weatherPlace: WeatherPlace? = null,
    val weatherSearch: WeatherSearch? = null,
    val serverChoice: ServerChoice? = null,
    val update: UpdateState = UpdateState(),
    val setupStatus: SetupStatus? = null,
    val homeSetup: HomeSetup? = null,
    /** Bumped by each Home press, which opens the apps panel with the first app focused. */
    val homePresses: Int = 0,
) {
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
        val offlineNotice: String? = null,
    ) : PlexState
    data class Error(val message: String) : PlexState
}

/** A Plex item and its token-free image URLs. */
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
    private var lastRefresh: Long? = null
    private var refreshJob: Job? = null
    private var signInJob: Job? = null
    private var serverChoiceJob: Job? = null
    private val libraryJobs = mutableMapOf<String, Job>()
    private var showJob: Job? = null
    private var playJob: Job? = null
    private var playWatchJob: Job? = null
    private var searchJob: Job? = null
    private var episodesJob: Job? = null
    private val showRows = MutableStateFlow<Pair<String, String?>?>(null)
    private val lastLibraryRefresh = mutableMapOf<String, Long>()
    private val lastSectionRows = mutableMapOf<String, Long>()
    private val sectionRowJobs = mutableMapOf<String, Job>()
    private val noCardArt: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val weatherApi = WeatherApi(Http.client)
    private var weatherJob: Job? = null
    private var weatherSearchJob: Job? = null
    private var lastWeather: Long? = null
    private val updater = AppUpdater(app)
    private val tvSetup = TvSetup(app)
    private var homeSetupJob: Job? = null
    private var updateJob: Job? = null

    init {
        val savedNow = prefs.getString(KEY_WEATHER_NOW, null)?.let(WeatherParsing::decodeNow)
            ?.takeIf { System.currentTimeMillis() - it.fetchedAt < WEATHER_MAX_AGE_MS }
        _state.update {
            it.copy(weatherPlace = prefs.getString(KEY_WEATHER_PLACE, null)?.let(WeatherParsing::decodePlace), weather = savedNow)
        }
        refreshWeather()
    }

    init {
        viewModelScope.launch {
            if (!updater.isReleaseSigned()) return@launch
            val known = prefs.getString(KEY_UPDATE_VERSION, null)
                ?.takeIf { Releases.isNewer(it, BuildConfig.VERSION_NAME) }?.let(Releases::release)
            _state.update { it.copy(update = it.update.copy(enabled = true, available = known)) }
            checkForUpdate(manual = false)
        }
        if (prefs.getBoolean(KEY_HOME_SETUP_RUNNING, false)) {
            prefs.edit().remove(KEY_HOME_SETUP_RUNNING).apply()
            _state.update { it.copy(homeSetup = HomeSetup.Done(tvSetup.status())) }
        }
        viewModelScope.launch {
            AppUpdater.installFailure.collect { message ->
                if (message == null) return@collect
                AppUpdater.installFailure.value = null
                _state.update { it.copy(notice = message, update = it.update.copy(busy = false)) }
            }
        }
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

        // Before the first refresh, so cached images load at once.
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

    /** Recently Added and Released show each episode's still, so a show's episodes don't look identical. */
    private fun cardPath(row: String, item: PlexItem): String? {
        val kind = Rows.sectionRow(row)?.first
        val stills = row == Rows.RECENTLY_ADDED || row == Rows.RECENTLY_RELEASED ||
            kind == Rows.SectionRow.RECENTLY_ADDED || kind == Rows.SectionRow.RECENTLY_RELEASED
        val art = item.cardArtPath ?: item.artPath
        return if (stills) item.stillPath ?: art else art
    }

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

    fun openShow(item: PlexItem) {
        val showKey = if (item.type == "season") item.showKey ?: return else item.ratingKey
        val preferred = if (item.type == "season") item.ratingKey else null
        _state.update { it.copy(showPage = ShowPage(showKey, preferredSeason = preferred, returnTo = item.ratingKey, loading = true)) }
        showRows.value = showKey to null
        loadShow(showKey)
    }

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
     * Until a refresh succeeds (just after boot, or while the server was down) a row may be stale
     * and Plex fails with "failed to fetch play queue", so the title is first checked on the server.
     */
    fun play(item: PlexItem, open: (PlexItem) -> Unit) {
        if (status.value == Status.Online) {
            openAndMakeSurePlexPlays(item, open)
            return
        }
        if (playJob?.isActive == true) return
        playJob = viewModelScope.launch {
            val machineId = prefs.getString(KEY_MACHINE_ID, null)
            val serverToken = secrets.get(SECRET_SERVER_TOKEN)
            if (machineId == null || serverToken == null) {
                open(item)
                return@launch
            }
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
     * Plex started cold by a link drops it while connecting ("failed to fetch play queue") and
     * ignores the same link resent. A player takes audio focus as soon as it loads a title, so
     * Foyer holds focus while handing over and treats losing it as "Plex is playing"; if that
     * doesn't happen, it restarts Plex and resends. Restarting from the background needs
     * "Display over other apps", which tools/foyer.sh grants.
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

    /** Null when audio focus couldn't be taken, so there is no way to tell. */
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

    private fun titleGone() {
        _state.update { it.copy(notice = "This title changed on your Plex server. Updating…") }
        refreshPlex()
        _state.value.tab?.let(::refreshLibrary)
        if (_state.value.showPage != null) retryShow()
    }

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

    /** Null: the place guessed from the internet address. */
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

    fun checkForUpdate(manual: Boolean) {
        val update = _state.value.update
        if (!update.enabled || update.busy || updateJob?.isActive == true) return
        val now = System.currentTimeMillis()
        val last = prefs.getLong(KEY_UPDATE_CHECKED_AT, 0L)
        if (!manual && now - last in 0..UPDATE_INTERVAL_MS) return
        updateJob = viewModelScope.launch {
            val release = try {
                updater.latest()
            } catch (e: IOException) {
                if (manual) _state.update { it.copy(notice = "Couldn't check for updates. Is the TV online?") }
                return@launch
            } catch (e: JSONException) {
                if (manual) _state.update { it.copy(notice = "Couldn't check for updates.") }
                return@launch
            }
            prefs.edit().putLong(KEY_UPDATE_CHECKED_AT, now).apply()
            val newer = release?.takeIf { Releases.isNewer(it.version, BuildConfig.VERSION_NAME) }
            if (newer == null) updater.clearDownload()
            val announce = newer != null && (manual || prefs.getString(KEY_UPDATE_VERSION, null) != newer.version)
            prefs.edit().putString(KEY_UPDATE_VERSION, newer?.version).apply()
            _state.update {
                it.copy(
                    update = it.update.copy(available = newer),
                    notice = when {
                        announce -> "Foyer ${newer!!.version} is available: Menu → Update Foyer."
                        manual -> "Foyer is up to date (${BuildConfig.VERSION_NAME})."
                        else -> it.notice
                    },
                )
            }
        }
    }

    fun installUpdate() {
        val update = _state.value.update
        val release = update.available ?: return
        if (update.busy) return
        updateJob?.cancel()
        _state.update { it.copy(update = it.update.copy(busy = true), notice = "Downloading Foyer ${release.version}…") }
        updateJob = viewModelScope.launch {
            val failure = try {
                val apk = updater.download(release)
                if (apk == null) {
                    "The download isn't a genuine Foyer release, so it wasn't installed."
                } else {
                    updater.install(apk)
                    null
                }
            } catch (e: IOException) {
                "Couldn't download the update. Try again in a moment."
            } catch (e: SecurityException) {
                "Android didn't let Foyer install the update."
            }
            if (failure != null) _state.update { it.copy(notice = failure, update = it.update.copy(busy = false)) }
        }
    }

    fun openHomeSetup() = _state.update { it.copy(homeSetup = HomeSetup.Intro) }

    fun closeHomeSetup() {
        homeSetupJob?.cancel()
        prefs.edit().remove(KEY_HOME_SETUP_RUNNING).apply()
        _state.update { it.copy(homeSetup = null, setupStatus = tvSetup.status()) }
    }

    fun startHomeSetup() {
        if (homeSetupJob?.isActive == true) return
        val commands = tvSetup.commands()
        if (commands.isEmpty()) return _state.update { it.copy(homeSetup = HomeSetup.Done(tvSetup.status())) }
        _state.update { it.copy(homeSetup = HomeSetup.Connecting) }
        prefs.edit().putBoolean(KEY_HOME_SETUP_RUNNING, true).commit()
        homeSetupJob = viewModelScope.launch {
            val next = try {
                val refused = tvSetup.runAndFindRefused(commands) { _state.update { it.copy(homeSetup = HomeSetup.WaitingForAllow) } }
                if (refused == null) HomeSetup.Done(tvSetup.status())
                else HomeSetup.Failed("The TV refused a step: $refused")
            } catch (e: AdbNeedsPairing) {
                HomeSetup.Failed("This TV only offers wireless debugging with a pairing code, which Foyer can't use yet. A computer can do it: tools/foyer.sh install --latest, then home.")
            } catch (e: ConnectException) {
                HomeSetup.Failed("USB debugging isn't on. Turn it on in Developer options (and Network debugging, if your TV has it), then try again.")
            } catch (e: SocketTimeoutException) {
                if (_state.value.homeSetup == HomeSetup.WaitingForAllow) HomeSetup.Failed("The TV didn't allow Foyer. Try again and choose Allow.")
                else HomeSetup.Failed("The TV's debugging stopped answering. Try again.")
            } catch (e: IOException) {
                HomeSetup.Failed("Lost the connection to the TV's debugging. Try again.")
            } catch (e: GeneralSecurityException) {
                HomeSetup.Failed("This TV can't make the key Foyer needs. A computer can do it: tools/foyer.sh install --latest, then home.")
            }
            prefs.edit().remove(KEY_HOME_SETUP_RUNNING).apply()
            if (isActive) _state.update { it.copy(homeSetup = next, setupStatus = tvSetup.status()) }
        }
    }

    fun clearNotice() = _state.update { it.copy(notice = null) }

    fun closeShow() {
        showJob?.cancel()
        episodesJob?.cancel()
        showRows.value = null
        _state.update { it.copy(showPage = null) }
    }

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

    fun onHomePressed() {
        goHome()
        showAppsPanel()
        if (_state.value.plex !is PlexState.SignedOut) refreshPlex()
    }

    fun showAppsPanel() = _state.update { it.copy(homePresses = it.homePresses + 1) }

    fun goHome() {
        closeShow()
        closeSearch()
        showTab(null)
    }

    fun toggleLibrary(sectionKey: String) {
        val hidden = _state.value.library.hidden.let { if (sectionKey in it) it - sectionKey else it + sectionKey }
        prefs.edit().putString(KEY_HIDDEN_SECTIONS, TopBarApps.encode(hidden.toList())).apply()
        _state.update {
            it.copy(library = it.library.copy(hidden = hidden), tab = if (it.tab in hidden) null else it.tab)
        }
    }

    fun refreshLibrary(sectionKey: String) {
        libraryJobs[sectionKey]?.cancel()
        libraryJobs[sectionKey] = viewModelScope.launch {
            val machineId = prefs.getString(KEY_MACHINE_ID, null)
            val serverToken = secrets.get(SECRET_SERVER_TOKEN)
            if (machineId == null || serverToken == null) return@launch
            setLibraryStatus(sectionKey, loading = true, error = null)
            try {
                val server = api ?: connect(machineId, serverToken)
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

    /** Failures keep the saved rows: the grid's own refresh reports connection problems. */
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
        playWatchJob?.cancel() // back in Foyer: don't reopen Plex
        loadApps()
        refreshWeather()
        checkForUpdate(manual = false)
        _state.update { it.copy(setupStatus = tvSetup.status()) }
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

    /** Episodes and seasons don't carry their show's logo, so it is read from each show. */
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
     * A second background per title, so a card doesn't repeat the hero behind it. Titles with
     * only one are remembered for the session, so `/arts` isn't asked again every refresh.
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

    /** Disk only: just what's on screen is decoded into RAM. */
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
        const val PLAY_CHECK_NOTICE_DELAY_MS = 700L
        /** Plex starts a player within 1–2 s. */
        const val PLAY_CONFIRM_MS = 8_000L
        const val PLAY_RESTART_WAIT_MS = 2_500L
        const val PLAY_RETRIES = 2
        private const val TAG = "Foyer"
        const val LIBRARY_REFRESH_MS = 30 * 60 * 1000L
        const val SEARCH_DELAY_MS = 400L
        const val KEY_WEATHER_PLACE = "weather_place"
        const val KEY_WEATHER_NOW = "weather_now"
        const val WEATHER_INTERVAL_MS = 30 * 60 * 1000L
        const val WEATHER_MAX_AGE_MS = 3 * 60 * 60 * 1000L
        const val POLL_INTERVAL_MS = 2_000L
        const val KEY_HOME_SETUP_RUNNING = "home_setup_running"
        const val KEY_UPDATE_CHECKED_AT = "update_checked_at"
        const val KEY_UPDATE_VERSION = "update_version"
        const val UPDATE_INTERVAL_MS = 24 * 60 * 60 * 1000L
        const val SIGN_IN_TIMEOUT_MS = 10 * 60 * 1000L
    }
}
