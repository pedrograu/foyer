package io.github.pedrograu.tvhome.plex

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Builds image URLs resized by the Plex server, so the box only downloads (and decodes)
 * small images. URLs never contain the token; it's added as a header by
 * [io.github.pedrograu.tvhome.net.PlexAuthInterceptor].
 */
object PlexImages {

    /** Portrait poster for a row tile. */
    fun poster(baseUri: String?, path: String?): String? = transcode(baseUri, path, POSTER_WIDTH, POSTER_HEIGHT)

    const val POSTER_WIDTH = 300
    const val POSTER_HEIGHT = 450

    /**
     * Wide background for the hero area. 960×540 is plenty for an image that is darkened
     * and sits behind text, and is about 2 MB once decoded (versus 8 MB at 1080p).
     */
    fun backdrop(baseUri: String?, path: String?): String? = transcode(baseUri, path, BACKDROP_WIDTH, BACKDROP_HEIGHT)

    const val BACKDROP_WIDTH = 960
    const val BACKDROP_HEIGHT = 540

    private fun transcode(baseUri: String?, path: String?, width: Int, height: Int): String? {
        if (baseUri.isNullOrBlank() || path.isNullOrBlank()) return null
        val url = "${baseUri.trimEnd('/')}/photo/:/transcode".toHttpUrlOrNull() ?: return null
        return url.newBuilder()
            .addQueryParameter("width", width.toString())
            .addQueryParameter("height", height.toString())
            .addQueryParameter("minSize", "1")
            .addQueryParameter("upscale", "1")
            .addQueryParameter("url", path)
            .build()
            .toString()
    }
}
