package io.github.pedrograu.tvhome.plex

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Builds image URLs resized by the Plex server, so the TV only downloads (and decodes)
 * small images. URLs never contain the token; it's added as a header by
 * [io.github.pedrograu.tvhome.net.PlexAuthInterceptor].
 */
object PlexImages {

    /** Portrait poster for the library grid: a grid poster is about 216×324 px on a 1080p screen. */
    fun poster(baseUri: String?, path: String?): String? = transcode(baseUri, path, POSTER_WIDTH, POSTER_HEIGHT)

    const val POSTER_WIDTH = 220
    const val POSTER_HEIGHT = 330

    /** Wide (16:9) art for a row card: the card is about 336×189 px on a 1080p screen. */
    fun card(baseUri: String?, path: String?): String? = transcode(baseUri, path, CARD_WIDTH, CARD_HEIGHT)

    const val CARD_WIDTH = 352
    const val CARD_HEIGHT = 198

    /**
     * Wide background for the hero area, at 1080p: Android TV draws apps at 1920×1080, so
     * anything smaller is visibly upscaled and anything larger is wasted. About 8 MB once
     * decoded; the small Coil memory cache bounds how many are kept.
     */
    fun backdrop(baseUri: String?, path: String?): String? = transcode(baseUri, path, BACKDROP_WIDTH, BACKDROP_HEIGHT)

    const val BACKDROP_WIDTH = 1920
    const val BACKDROP_HEIGHT = 1080

    /**
     * Title logo for the hero, fitted inside 840×240 px (the logo area is 420×120 dp) and kept
     * as PNG so its transparency survives.
     */
    fun logo(baseUri: String?, path: String?): String? = transcode(baseUri, path, LOGO_WIDTH, LOGO_HEIGHT, fit = true)

    const val LOGO_WIDTH = 840
    const val LOGO_HEIGHT = 240

    /** [fit]: fit inside the box, as PNG; otherwise cover it (cropped by the screen), as JPEG. */
    private fun transcode(baseUri: String?, path: String?, width: Int, height: Int, fit: Boolean = false): String? {
        if (baseUri.isNullOrBlank() || path.isNullOrBlank()) return null
        val url = "${baseUri.trimEnd('/')}/photo/:/transcode".toHttpUrlOrNull() ?: return null
        return url.newBuilder()
            .addQueryParameter("width", width.toString())
            .addQueryParameter("height", height.toString())
            .apply { if (fit) addQueryParameter("format", "png") else addQueryParameter("minSize", "1") }
            .addQueryParameter("upscale", "1")
            .addQueryParameter("url", path)
            .build()
            .toString()
    }
}
