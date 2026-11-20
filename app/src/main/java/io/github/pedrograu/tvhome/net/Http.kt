package io.github.pedrograu.tvhome.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One shared HTTP client for API calls and poster images. */
object Http {

    val plexAuth = PlexAuthInterceptor()

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(plexAuth)
            .build()
    }

    /** Runs the request off the main thread and returns the body, or throws [IOException]. */
    suspend fun fetch(client: OkHttpClient, request: Request): String = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code)
            response.body?.string() ?: throw IOException("Empty response")
        }
    }
}

class HttpStatusException(val code: Int) : IOException("HTTP $code")

/**
 * Adds the Plex server token as an `X-Plex-Token` header, and only for HTTPS requests to
 * the selected server's host. This keeps the token out of every URL (so it never ends up in
 * the image cache keys or in logs) and stops it from being sent anywhere else.
 */
class PlexAuthInterceptor : Interceptor {

    @Volatile private var host: String? = null
    @Volatile private var token: String? = null

    fun set(host: String, token: String) {
        this.token = token
        this.host = host
    }

    fun clear() {
        host = null
        token = null
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val allowedHost = host
        val currentToken = token
        val attach = allowedHost != null && currentToken != null &&
            request.url.isHttps && request.url.host == allowedHost &&
            request.header(HEADER) == null
        return if (attach) {
            chain.proceed(request.newBuilder().header(HEADER, currentToken!!).build())
        } else {
            chain.proceed(request)
        }
    }

    private companion object {
        const val HEADER = "X-Plex-Token"
    }
}
