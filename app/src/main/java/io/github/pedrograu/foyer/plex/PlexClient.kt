package io.github.pedrograu.foyer.plex

import android.os.Build
import io.github.pedrograu.foyer.BuildConfig
import io.github.pedrograu.foyer.net.Http
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * plex.tv account API: PIN sign-in (the plex.tv/link flow) and server discovery.
 *
 * The flow never asks the user to type a password or a token on the TV:
 * 1. [createPin] gets a short code, shown on screen.
 * 2. The user enters it at plex.tv/link on their phone or computer and approves.
 * 3. [checkPin] returns the account token once approved.
 */
class PlexAccount(private val http: OkHttpClient, private val clientId: String) {

    suspend fun createPin(): PlexPin {
        val request = plexTv("https://plex.tv/api/v2/pins?strong=false")
            .post(ByteArray(0).toRequestBody(null))
            .build()
        return PlexParsing.pin(Http.fetch(http, request))
    }

    suspend fun checkPin(pin: PlexPin): String? {
        val request = plexTv("https://plex.tv/api/v2/pins/${pin.id}").get().build()
        return PlexParsing.pinToken(Http.fetch(http, request))
    }

    suspend fun servers(accountToken: String): List<PlexServer> {
        val request = plexTv("https://plex.tv/api/v2/resources?includeHttps=1&includeRelay=0&includeIPv6=0")
            .header("X-Plex-Token", accountToken)
            .get()
            .build()
        return PlexParsing.servers(Http.fetch(http, request))
    }

    /** Returns the first connection URI that answers, trying local HTTPS first. */
    suspend fun pickConnection(server: PlexServer, serverToken: String): String? =
        PlexParsing.connectionOrder(server).firstOrNull { probe(it.uri, serverToken) }?.uri

    suspend fun probe(baseUri: String, serverToken: String): Boolean {
        val quick = http.newBuilder().callTimeout(4, TimeUnit.SECONDS).build()
        val request = Request.Builder()
            .url("${baseUri.trimEnd('/')}/identity")
            .header("Accept", "application/json")
            .header("X-Plex-Token", serverToken)
            .build()
        return runCatching { Http.fetch(quick, request) }.isSuccess
    }

    private fun plexTv(url: String): Request.Builder =
        Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("X-Plex-Product", "Foyer")
            .header("X-Plex-Version", BuildConfig.VERSION_NAME)
            .header("X-Plex-Client-Identifier", clientId)
            .header("X-Plex-Platform", "Android")
            .header("X-Plex-Device", "Android TV")
            .header("X-Plex-Device-Name", Build.MODEL ?: "Android TV")
}

/**
 * Plex Media Server API. The token is added by [io.github.pedrograu.foyer.net.PlexAuthInterceptor],
 * which must be configured for this server's host before use.
 */
class PlexServerApi(private val http: OkHttpClient, baseUri: String) {

    private companion object {
        const val LIBRARY_PAGE = 100
    }

    val base = baseUri.trimEnd('/')
    val host: String = base.toHttpUrl().host

    suspend fun continueWatching(): List<PlexItem> = items("/library/onDeck")

    suspend fun recentlyAdded(): List<PlexItem> = items("/library/recentlyAdded")

    /** One library's Continue Watching. */
    suspend fun sectionContinueWatching(sectionKey: String): List<PlexItem> = items("/library/sections/$sectionKey/onDeck")

    /** One library's newest additions. */
    suspend fun sectionRecentlyAdded(sectionKey: String): List<PlexItem> = items("/library/sections/$sectionKey/recentlyAdded")

    /**
     * One library's titles by release date, newest first: movies, or episodes (by air date) for
     * a TV library. A few more than a row holds, as several episodes of one show count once.
     */
    suspend fun sectionReleased(section: PlexSection): List<PlexItem> =
        items(
            "/library/sections/${section.key}/all", 0, 60,
            mapOf("type" to if (section.type == "show") "4" else "1", "sort" to "originallyAvailableAt:desc"),
        )

    suspend fun sections(): List<PlexSection> {
        val request = Request.Builder().url("$base/library/sections".toHttpUrl()).header("Accept", "application/json").get().build()
        return PlexParsing.sections(Http.fetch(http, request))
    }

    /**
     * Every title in a library, in pages so no single response gets huge. A page the server
     * fails to send (500) is retried in smaller pieces; see [Paging].
     */
    suspend fun sectionItems(sectionKey: String): List<PlexItem> =
        Paging.fetchAll(LIBRARY_PAGE) { start, size -> items("/library/sections/$sectionKey/all", start, size) }

    /**
     * Marks a title watched or unwatched. For a show or season this covers every episode.
     * (Plex's own clients use these GET requests.)
     */
    suspend fun setWatched(ratingKey: String, watched: Boolean) {
        val url = "$base/:/${if (watched) "scrobble" else "unscrobble"}".toHttpUrl().newBuilder()
            .addQueryParameter("identifier", "com.plexapp.plugins.library")
            .addQueryParameter("key", ratingKey)
            .build()
        Http.fetch(http, Request.Builder().url(url).get().build())
    }

    /** Movies and shows matching [query], most relevant first. */
    suspend fun search(query: String): List<PlexItem> {
        val url = "$base/hubs/search".toHttpUrl().newBuilder()
            .addQueryParameter("query", query)
            .addQueryParameter("limit", "30")
            .build()
        return PlexParsing.searchResults(Http.fetch(http, Request.Builder().url(url).header("Accept", "application/json").get().build()))
    }

    /** A show's own details and the episode to play next (see [PlexParsing.onDeck]). */
    suspend fun showDetails(showKey: String): Pair<PlexItem?, PlexItem?> {
        val url = "$base/library/metadata/$showKey".toHttpUrl().newBuilder().addQueryParameter("includeOnDeck", "1").build()
        val json = Http.fetch(http, Request.Builder().url(url).header("Accept", "application/json").get().build())
        return PlexParsing.items(json).firstOrNull() to PlexParsing.onDeck(json)
    }

    /** A show's seasons, or a season's episodes, in order. */
    suspend fun children(ratingKey: String): List<PlexItem> =
        Paging.fetchAll(LIBRARY_PAGE) { start, size -> items("/library/metadata/$ratingKey/children", start, size) }

    /** One title's own details, e.g. a show's, to find its logo. */
    suspend fun metadata(ratingKey: String): PlexItem? = items("/library/metadata/$ratingKey").firstOrNull()

    /** Another background for a movie or show, for its cards (see [PlexParsing.otherArt]). */
    suspend fun otherArt(ratingKey: String): String? {
        val request = Request.Builder().url("$base/library/metadata/$ratingKey/arts".toHttpUrl())
            .header("Accept", "application/json").get().build()
        return PlexParsing.otherArt(Http.fetch(http, request))
    }

    private suspend fun items(path: String, start: Int = 0, size: Int = 24, params: Map<String, String> = emptyMap()): List<PlexItem> {
        val url = "$base$path".toHttpUrl().newBuilder()
            .apply { params.forEach { (name, value) -> addQueryParameter(name, value) } }
            .addQueryParameter("X-Plex-Container-Start", start.toString())
            .addQueryParameter("X-Plex-Container-Size", size.toString())
            .build()
        val request = Request.Builder().url(url).header("Accept", "application/json").get().build()
        return PlexParsing.items(Http.fetch(http, request))
    }
}
