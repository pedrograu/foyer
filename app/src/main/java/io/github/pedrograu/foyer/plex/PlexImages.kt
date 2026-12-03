package io.github.pedrograu.foyer.plex

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Server-resized images, so the TV downloads and decodes little. URLs stay token-free. */
object PlexImages {

    fun poster(baseUri: String?, path: String?): String? = transcode(baseUri, path, POSTER_WIDTH, POSTER_HEIGHT)

    const val POSTER_WIDTH = 220
    const val POSTER_HEIGHT = 330

    fun card(baseUri: String?, path: String?): String? = transcode(baseUri, path, CARD_WIDTH, CARD_HEIGHT)

    const val CARD_WIDTH = 352
    const val CARD_HEIGHT = 198

    /** Android TV draws apps at 1920×1080: smaller is upscaled, larger is wasted. */
    fun backdrop(baseUri: String?, path: String?): String? = transcode(baseUri, path, BACKDROP_WIDTH, BACKDROP_HEIGHT)

    const val BACKDROP_WIDTH = 1920
    const val BACKDROP_HEIGHT = 1080

    /** PNG, so the logo's transparency survives. */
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
