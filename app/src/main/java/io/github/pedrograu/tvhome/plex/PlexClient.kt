package io.github.pedrograu.tvhome.plex

import android.os.Build
import io.github.pedrograu.tvhome.BuildConfig
import io.github.pedrograu.tvhome.net.Http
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
            .header("X-Plex-Product", "TV Home")
            .header("X-Plex-Version", BuildConfig.VERSION_NAME)
            .header("X-Plex-Client-Identifier", clientId)
            .header("X-Plex-Platform", "Android")
            .header("X-Plex-Device", "Android TV")
            .header("X-Plex-Device-Name", Build.MODEL ?: "Android TV")
}

/**
 * Plex Media Server API. The token is added by [io.github.pedrograu.tvhome.net.PlexAuthInterceptor],
 * which must be configured for this server's host before use.
 */
class PlexServerApi(private val http: OkHttpClient, baseUri: String) {

    private val base = baseUri.trimEnd('/')
    val host: String = base.toHttpUrl().host

    suspend fun continueWatching(): List<PlexItem> = items("/library/onDeck")

    suspend fun recentlyAdded(): List<PlexItem> = items("/library/recentlyAdded")

    /** Poster URL resized by the server, so the box only downloads small images. */
    fun posterUrl(path: String?, width: Int = 300, height: Int = 450): String? {
        if (path.isNullOrBlank()) return null
        return "$base/photo/:/transcode".toHttpUrl().newBuilder()
            .addQueryParameter("width", width.toString())
            .addQueryParameter("height", height.toString())
            .addQueryParameter("minSize", "1")
            .addQueryParameter("upscale", "1")
            .addQueryParameter("url", path)
            .build()
            .toString()
    }

    private suspend fun items(path: String): List<PlexItem> {
        val url = "$base$path".toHttpUrl().newBuilder()
            .addQueryParameter("X-Plex-Container-Start", "0")
            .addQueryParameter("X-Plex-Container-Size", "24")
            .build()
        val request = Request.Builder().url(url).header("Accept", "application/json").get().build()
        return PlexParsing.items(Http.fetch(http, request))
    }
}
