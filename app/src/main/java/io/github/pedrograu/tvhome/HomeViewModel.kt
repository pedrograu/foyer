package io.github.pedrograu.tvhome

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.pedrograu.tvhome.apps.AppEntry
import io.github.pedrograu.tvhome.apps.AppRepository
import io.github.pedrograu.tvhome.net.Http
import io.github.pedrograu.tvhome.net.HttpStatusException
import io.github.pedrograu.tvhome.plex.PlexAccount
import io.github.pedrograu.tvhome.plex.PlexItem
import io.github.pedrograu.tvhome.plex.PlexServerApi
import io.github.pedrograu.tvhome.security.TokenStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID

data class HomeState(
    val apps: List<AppEntry> = emptyList(),
    val plex: PlexState = PlexState.Loading,
    /** Non-null while the sign-in screen is shown. */
    val signIn: SignInState? = null,
)

sealed interface PlexState {
    data object SignedOut : PlexState
    data object Loading : PlexState
    data class Ready(
        val serverName: String,
        val machineId: String,
        val continueWatching: List<Poster>,
        val recentlyAdded: List<Poster>,
    ) : PlexState
    data class Error(val message: String) : PlexState
}

/** A Plex item plus its ready-to-load (token-free) poster URL. */
data class Poster(val item: PlexItem, val imageUrl: String?)

data class SignInState(
    val code: String? = null,
    val status: String = "Requesting a code from plex.tv…",
    val failed: Boolean = false,
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val secrets = TokenStore(app)
    private val account = PlexAccount(Http.client, clientId())

    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    private var api: PlexServerApi? = null
    private var lastRefresh = 0L
    private var refreshJob: Job? = null
    private var signInJob: Job? = null

    fun onResume() {
        loadApps()
        if (SystemClock.elapsedRealtime() - lastRefresh > REFRESH_INTERVAL_MS) refreshPlex()
    }

    fun loadApps() {
        viewModelScope.launch {
            val apps = AppRepository.load(getApplication())
            _state.update { it.copy(apps = apps) }
        }
    }

    fun refreshPlex() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val machineId = prefs.getString(KEY_MACHINE_ID, null)
            val serverToken = secrets.get(SECRET_SERVER_TOKEN)
            if (machineId == null || serverToken == null) {
                _state.update { it.copy(plex = PlexState.SignedOut) }
                return@launch
            }
            if (_state.value.plex !is PlexState.Ready) _state.update { it.copy(plex = PlexState.Loading) }

            try {
                val server = api ?: connect(machineId, serverToken)
                val (onDeck, recent) = coroutineScope {
                    val a = async { server.continueWatching() }
                    val b = async { server.recentlyAdded() }
                    a.await() to b.await()
                }
                _state.update {
                    it.copy(
                        plex = PlexState.Ready(
                            serverName = prefs.getString(KEY_SERVER_NAME, null) ?: "Plex",
                            machineId = machineId,
                            continueWatching = onDeck.map { item -> Poster(item, server.posterUrl(item.posterPath)) },
                            recentlyAdded = recent.map { item -> Poster(item, server.posterUrl(item.posterPath)) },
                        ),
                    )
                }
                lastRefresh = SystemClock.elapsedRealtime()
            } catch (e: HttpStatusException) {
                api = null
                if (e.code == 401) {
                    // Token revoked from the Plex account page: forget it and ask to sign in again.
                    forgetPlex()
                } else {
                    _state.update { it.copy(plex = PlexState.Error("Plex server answered with an error (${e.code}).")) }
                }
            } catch (e: IOException) {
                api = null
                _state.update { it.copy(plex = PlexState.Error("Can't reach your Plex server. Is it on?")) }
            } catch (e: PlexSetupException) {
                api = null
                _state.update { it.copy(plex = PlexState.Error(e.message ?: "Plex is not set up.")) }
            }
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
                _state.update { it.copy(signIn = SignInState(status = "Couldn't reach plex.tv. Check the box's internet connection.", failed = true)) }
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
        val serverToken = server.accessToken ?: accountToken
        val uri = account.pickConnection(server, serverToken)
            ?: throw PlexSetupException("Found \"${server.name}\" but can't reach it over HTTPS from this box.")

        secrets.put(SECRET_SERVER_TOKEN, serverToken)
        prefs.edit()
            .putString(KEY_MACHINE_ID, server.machineId)
            .putString(KEY_SERVER_NAME, server.name)
            .putString(KEY_SERVER_URI, uri)
            .apply()
        api = null
        _state.update { it.copy(signIn = null) }
        refreshPlex()
    }

    fun cancelSignIn() {
        signInJob?.cancel()
        _state.update { it.copy(signIn = null) }
    }

    /** Removes every Plex secret from the box. Revoke the device on plex.tv too for a full sign-out. */
    fun signOut() {
        forgetPlex()
    }

    private fun forgetPlex() {
        refreshJob?.cancel()
        secrets.clear()
        prefs.edit().remove(KEY_MACHINE_ID).remove(KEY_SERVER_NAME).remove(KEY_SERVER_URI).apply()
        Http.plexAuth.clear()
        api = null
        _state.update { it.copy(plex = PlexState.SignedOut) }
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
        const val SECRET_ACCOUNT_TOKEN = "plex_account_token"
        const val SECRET_SERVER_TOKEN = "plex_server_token"

        const val REFRESH_INTERVAL_MS = 2 * 60 * 1000L
        const val POLL_INTERVAL_MS = 2_000L
        const val SIGN_IN_TIMEOUT_MS = 10 * 60 * 1000L
    }
}
